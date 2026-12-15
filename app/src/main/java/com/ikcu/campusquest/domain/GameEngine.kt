package com.ikcu.campusquest.domain

import com.ikcu.campusquest.data.repository.GameProgressRepository
import com.ikcu.campusquest.data.repository.ScenarioRepository
import com.ikcu.campusquest.domain.adapter.InputSource
import com.ikcu.campusquest.domain.adapter.StationCodeParseResult
import com.ikcu.campusquest.domain.adapter.StationCodePort
import com.ikcu.campusquest.domain.builder.Scenario
import com.ikcu.campusquest.domain.model.ClueEntry
import com.ikcu.campusquest.domain.model.QuestStatus
import com.ikcu.campusquest.domain.model.TaskProgress
import com.ikcu.campusquest.domain.observer.GameEvent
import com.ikcu.campusquest.domain.observer.GameEventPublisher
import com.ikcu.campusquest.domain.state.QuestActionResult
import com.ikcu.campusquest.domain.state.QuestStateContext
import com.ikcu.campusquest.domain.state.QuestStateFactory
import com.ikcu.campusquest.domain.strategy.ScoringStrategy
import com.ikcu.campusquest.domain.strategy.StandardScoringStrategy

sealed interface ScanStationOutcome {
    data class Activated(val taskId: String, val message: String) : ScanStationOutcome
    data class AlreadyCompleted(val taskId: String, val message: String) : ScanStationOutcome
    data class AlreadyInProgress(val taskId: String, val message: String) : ScanStationOutcome
    data class Rejected(val message: String) : ScanStationOutcome
}

/**
 * Uygulama mantığını (State, Adapter, Strategy, Observer, Repository) koordine eden motor.
 * Sunum katmanından (Compose / ViewModel) tamamen bağımsızdır.
 */
class GameEngine(
    private val scenarioRepository: ScenarioRepository,
    private val progressRepository: GameProgressRepository,
    private val stationCodePort: StationCodePort,
    val eventPublisher: GameEventPublisher,
    var scoringStrategy: ScoringStrategy = StandardScoringStrategy()
) {
    private data class LoadedTask(
        val scenario: Scenario,
        val taskDef: com.ikcu.campusquest.domain.model.QuestDefinition,
        val progressMap: Map<String, TaskProgress>,
        val currentProgress: TaskProgress,
        val state: com.ikcu.campusquest.domain.state.QuestState,
        val context: QuestStateContext
    )

    private sealed interface TaskLookupResult {
        data class Found(val data: LoadedTask) : TaskLookupResult
        data class Error(val message: String) : TaskLookupResult
    }

    /**
     * Oturum, senaryo, görev ve durum nesnelerini tek yerden yükler.
     */
    private suspend fun loadTask(
        sessionId: Long,
        taskId: String,
        expectedScenarioId: String? = null
    ): TaskLookupResult {
        val session = progressRepository.getSessionById(sessionId)
            ?: return TaskLookupResult.Error("Etkin oyun oturumu bulunamadı.")

        val scenario = scenarioRepository.getScenarioById(session.scenarioId)
            ?: return TaskLookupResult.Error("Senaryo bulunamadı: ${session.scenarioId}")

        if (expectedScenarioId != null && !expectedScenarioId.equals(scenario.id, ignoreCase = true)) {
            return TaskLookupResult.Error(
                "Bu kod '$expectedScenarioId' senaryosuna ait, aktif senaryo '${scenario.id}'."
            )
        }

        val taskDef = scenario.tasksById[taskId]
            ?: return TaskLookupResult.Error("Bilinmeyen görev kodu: '$taskId'.")

        val progressMap = progressRepository.getTaskProgress(sessionId)
        val currentProgress = progressMap[taskId]
            ?: return TaskLookupResult.Error("Görev ilerlemesi bulunamadı.")

        val unmetPrereqs = taskDef.prerequisiteIds.filter { prereqId ->
            progressMap[prereqId]?.status != QuestStatus.COMPLETED
        }
        val context = QuestStateContext(
            definition = taskDef,
            progress = currentProgress,
            unmetPrerequisites = unmetPrereqs,
            scoringStrategy = scoringStrategy
        )
        val state = QuestStateFactory.fromStatus(currentProgress.status)

        return TaskLookupResult.Found(
            LoadedTask(scenario, taskDef, progressMap, currentProgress, state, context)
        )
    }

    suspend fun processStationCode(
        sessionId: Long,
        rawCode: String,
        source: InputSource
    ): ScanStationOutcome {
        val parsedResult = stationCodePort.parse(rawCode, source)
        if (parsedResult is StationCodeParseResult.InvalidFormat) {
            return ScanStationOutcome.Rejected(parsedResult.reason)
        }
        val parsed = (parsedResult as StationCodeParseResult.Success).parsed

        val loaded = when (val lookup = loadTask(sessionId, parsed.taskId, parsed.scenarioId)) {
            is TaskLookupResult.Error -> return ScanStationOutcome.Rejected(lookup.message)
            is TaskLookupResult.Found -> lookup.data
        }

        return when (val action = loaded.state.scanStationCode(loaded.context)) {
            is QuestActionResult.Started -> {
                progressRepository.saveTaskProgress(sessionId, action.updatedProgress)
                eventPublisher.publish(
                    GameEvent.TaskStarted(sessionId, loaded.taskDef.id, loaded.taskDef.stationName)
                )
                ScanStationOutcome.Activated(loaded.taskDef.id, action.message)
            }
            is QuestActionResult.ActionDenied -> when {
                action.isAlreadyCompleted ->
                    ScanStationOutcome.AlreadyCompleted(loaded.taskDef.id, action.message)
                loaded.currentProgress.status == QuestStatus.IN_PROGRESS ->
                    ScanStationOutcome.AlreadyInProgress(loaded.taskDef.id, action.message)
                else -> ScanStationOutcome.Rejected(action.message)
            }
            else -> ScanStationOutcome.Rejected("Beklenmeyen durum geçişi.")
        }
    }

    suspend fun submitAnswer(
        sessionId: Long,
        taskId: String,
        rawAnswer: String
    ): QuestActionResult {
        val loaded = when (val lookup = loadTask(sessionId, taskId)) {
            is TaskLookupResult.Error -> return QuestActionResult.ActionDenied(lookup.message)
            is TaskLookupResult.Found -> lookup.data
        }

        val result = loaded.state.submitAnswer(loaded.context, rawAnswer)
        when (result) {
            is QuestActionResult.AnswerAccepted -> saveCompletedTask(sessionId, loaded, result)
            is QuestActionResult.AnswerRejected ->
                progressRepository.saveTaskProgress(sessionId, result.updatedProgress)
            else -> Unit
        }
        return result
    }

    private suspend fun saveCompletedTask(
        sessionId: Long,
        loaded: LoadedTask,
        result: QuestActionResult.AnswerAccepted
    ) {
        val updatedMap = loaded.progressMap.toMutableMap()
        updatedMap[loaded.taskDef.id] = result.updatedProgress

        val unlockedTasks = findNewlyUnlockedTasks(loaded.scenario, updatedMap)
        val allCompleted = loaded.scenario.orderedTaskIds.all {
            updatedMap[it]?.status == QuestStatus.COMPLETED
        }
        val completedAt = if (allCompleted) System.currentTimeMillis() else null

        val clueEntry = ClueEntry(
            questId = loaded.taskDef.id,
            questTitle = loaded.taskDef.title,
            stationName = loaded.taskDef.stationName,
            clueText = loaded.taskDef.discoveredClue,
            timestampMillis = System.currentTimeMillis()
        )

        // Önce veritabanına kaydet, sonra Observer dinleyicilerine haber ver
        progressRepository.completeTaskAtomically(
            sessionId = sessionId,
            completedTask = result.updatedProgress,
            newlyUnlockedTasks = unlockedTasks,
            clueEntry = clueEntry,
            scenarioCompletedAtMillis = completedAt
        )

        eventPublisher.publish(
            GameEvent.TaskCompleted(
                sessionId = sessionId,
                taskId = loaded.taskDef.id,
                taskTitle = loaded.taskDef.title,
                earnedScore = result.earnedScore,
                clueText = loaded.taskDef.discoveredClue
            )
        )

        if (allCompleted) {
            val totalScore = updatedMap.values.sumOf { it.earnedScore }
            eventPublisher.publish(GameEvent.ScenarioCompleted(sessionId, totalScore))
        }
    }

    suspend fun requestHint(
        sessionId: Long,
        taskId: String,
        hintIndex: Int
    ): QuestActionResult {
        val loaded = when (val lookup = loadTask(sessionId, taskId)) {
            is TaskLookupResult.Error -> return QuestActionResult.ActionDenied(lookup.message)
            is TaskLookupResult.Found -> lookup.data
        }

        val result = loaded.state.requestHint(loaded.context, hintIndex)
        if (result is QuestActionResult.HintRevealed && result.newlyUnlocked) {
            progressRepository.saveTaskProgress(sessionId, result.updatedProgress)
            eventPublisher.publish(GameEvent.HintUnlocked(sessionId, taskId, hintIndex))
        }
        return result
    }

    private fun findNewlyUnlockedTasks(
        scenario: Scenario,
        updatedMap: Map<String, TaskProgress>
    ): List<TaskProgress> {
        return scenario.orderedTaskIds
            .mapNotNull { updatedMap[it] }
            .filter { progress ->
                if (progress.status != QuestStatus.LOCKED) return@filter false
                val prereqs = scenario.tasksById.getValue(progress.questId).prerequisiteIds
                prereqs.all { updatedMap[it]?.status == QuestStatus.COMPLETED }
            }
            .map { it.copy(status = QuestStatus.READY) }
    }
}
