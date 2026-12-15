package com.ikcu.campusquest

import com.ikcu.campusquest.data.repository.DefaultScenarioRepository
import com.ikcu.campusquest.data.repository.GameProgressRepository
import com.ikcu.campusquest.domain.GameEngine
import com.ikcu.campusquest.domain.ScanStationOutcome
import com.ikcu.campusquest.domain.adapter.InputSource
import com.ikcu.campusquest.domain.adapter.StationCodeAdapter
import com.ikcu.campusquest.domain.builder.Scenario
import com.ikcu.campusquest.domain.builder.ScenarioBuilder
import com.ikcu.campusquest.domain.builder.ScenarioValidationException
import com.ikcu.campusquest.domain.model.AnswerType
import com.ikcu.campusquest.domain.model.ClueEntry
import com.ikcu.campusquest.domain.model.GameSession
import com.ikcu.campusquest.domain.model.HintItem
import com.ikcu.campusquest.domain.model.QuestDefinition
import com.ikcu.campusquest.domain.model.QuestStatus
import com.ikcu.campusquest.domain.model.TaskProgress
import com.ikcu.campusquest.domain.observer.GameEvent
import com.ikcu.campusquest.domain.observer.GameEventPublisher
import com.ikcu.campusquest.domain.state.QuestActionResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Zorunlu Kabul Kontrolleri (1-6) ve Tasarım Desenleri Doğrulama Testleri.
 */
class CampusQuestAcceptanceTest {

    private class InMemoryProgressRepository : GameProgressRepository {
        private var nextId = 1L
        private val sessions = linkedMapOf<Long, GameSession>()
        private val progressBySession = hashMapOf<Long, MutableMap<String, TaskProgress>>()
        private val cluesBySession = hashMapOf<Long, MutableList<ClueEntry>>()
        private val sessionsFlow = MutableStateFlow<List<GameSession>>(emptyList())

        override suspend fun startNewSession(scenario: Scenario): GameSession {
            val id = nextId++
            sessions.replaceAll { _, s -> s.copy(isActive = false) }
            val session = GameSession(
                id = id,
                scenarioId = scenario.id,
                scenarioTitle = scenario.title,
                startedAtMillis = System.currentTimeMillis(),
                isActive = true
            )
            sessions[id] = session
            val initialMap = linkedMapOf<String, TaskProgress>()
            scenario.orderedTaskIds.forEach { taskId ->
                val def = scenario.tasksById.getValue(taskId)
                initialMap[taskId] = TaskProgress(
                    questId = taskId,
                    status = if (def.prerequisiteIds.isEmpty()) QuestStatus.READY else QuestStatus.LOCKED
                )
            }
            progressBySession[id] = initialMap
            cluesBySession[id] = mutableListOf()
            sessionsFlow.value = sessions.values.toList()
            return session
        }

        override suspend fun getActiveSession(): GameSession? =
            sessions.values.lastOrNull { it.isActive }

        override suspend fun getSessionById(sessionId: Long): GameSession? = sessions[sessionId]

        override suspend fun resumeSession(sessionId: Long): GameSession? {
            val target = sessions[sessionId] ?: return null
            sessions.replaceAll { _, s -> s.copy(isActive = false) }
            val active = target.copy(isActive = true)
            sessions[sessionId] = active
            return active
        }

        override fun observeAllSessions(): Flow<List<GameSession>> = sessionsFlow

        override suspend fun getAllSessions(): List<GameSession> = sessions.values.toList()

        override suspend fun getTaskProgress(sessionId: Long): Map<String, TaskProgress> =
            progressBySession[sessionId]?.toMap() ?: emptyMap()

        override fun observeTaskProgress(sessionId: Long): Flow<Map<String, TaskProgress>> =
            sessionsFlow.map { getTaskProgress(sessionId) }

        override suspend fun saveTaskProgress(sessionId: Long, progress: TaskProgress) {
            progressBySession.getOrPut(sessionId) { linkedMapOf() }[progress.questId] = progress
        }

        override suspend fun completeTaskAtomically(
            sessionId: Long,
            completedTask: TaskProgress,
            newlyUnlockedTasks: List<TaskProgress>,
            clueEntry: ClueEntry,
            scenarioCompletedAtMillis: Long?
        ) {
            val map = progressBySession.getOrPut(sessionId) { linkedMapOf() }
            map[completedTask.questId] = completedTask
            newlyUnlockedTasks.forEach { map[it.questId] = it }
            cluesBySession.getOrPut(sessionId) { mutableListOf() }.add(clueEntry)
            val total = map.values.sumOf { it.earnedScore }
            sessions[sessionId]?.let {
                sessions[sessionId] = it.copy(
                    completedAtMillis = scenarioCompletedAtMillis,
                    totalScore = total
                )
            }
        }

        override suspend fun getClues(sessionId: Long): List<ClueEntry> =
            cluesBySession[sessionId]?.toList() ?: emptyList()

        override fun observeClues(sessionId: Long): Flow<List<ClueEntry>> =
            sessionsFlow.map { getClues(sessionId) }
    }

    private fun createEngine(repo: GameProgressRepository = InMemoryProgressRepository()): Triple<GameEngine, GameProgressRepository, DefaultScenarioRepository> {
        val scenarioRepo = DefaultScenarioRepository()
        val engine = GameEngine(
            scenarioRepository = scenarioRepo,
            progressRepository = repo,
            stationCodePort = StationCodeAdapter(),
            eventPublisher = GameEventPublisher()
        )
        return Triple(engine, repo, scenarioRepo)
    }

    @Test
    fun check1_t2AndT3CanBeCompletedInAnyOrder_andT4StaysLockedUntilBothDone() = runTest {
        val (engine, repo, scenarioRepo) = createEngine()
        val scenario = scenarioRepo.getScenarioById("MAIN")!!
        val session = repo.startNewSession(scenario)

        // T1'i başlat ve tamamla
        assertTrue(engine.processStationCode(session.id, "CQ:MAIN:T1", InputSource.CAMERA_QR) is ScanStationOutcome.Activated)
        assertTrue(engine.submitAnswer(session.id, "T1", "1453") is QuestActionResult.AnswerAccepted)

        // Önce T3'ü tamamla (T2 henüz yapılmadı)
        assertTrue(engine.processStationCode(session.id, "CQ:MAIN:T3", InputSource.CAMERA_QR) is ScanStationOutcome.Activated)
        assertTrue(engine.submitAnswer(session.id, "T3", "32") is QuestActionResult.AnswerAccepted)

        // T4 hala kilitli olmalı, kodu taransa bile reddedilmeli
        assertEquals(QuestStatus.LOCKED, repo.getTaskProgress(session.id)["T4"]?.status)
        assertTrue(engine.processStationCode(session.id, "CQ:MAIN:T4", InputSource.MANUAL_ENTRY) is ScanStationOutcome.Rejected)

        // Şimdi T2'yi tamamla
        assertTrue(engine.processStationCode(session.id, "CQ:MAIN:T2", InputSource.CAMERA_QR) is ScanStationOutcome.Activated)
        assertTrue(engine.submitAnswer(session.id, "T2", " nil ") is QuestActionResult.AnswerAccepted)

        // Artık T4 READY olmalı
        assertEquals(QuestStatus.READY, repo.getTaskProgress(session.id)["T4"]?.status)
    }

    @Test
    fun check2_wrongAnswersAndInvalidQrCodesDoNotAdvanceProgress() = runTest {
        val (engine, repo, scenarioRepo) = createEngine()
        val scenario = scenarioRepo.getScenarioById("MAIN")!!
        val session = repo.startNewSession(scenario)

        // Geçersiz QR kodu
        val badQr = engine.processStationCode(session.id, "INVALID_QR_123", InputSource.CAMERA_QR)
        assertTrue(badQr is ScanStationOutcome.Rejected)
        assertEquals(QuestStatus.READY, repo.getTaskProgress(session.id)["T1"]?.status)
        assertEquals(0, repo.getTaskProgress(session.id)["T1"]?.wrongAttempts)

        // T1'i başlat ve yanlış cevap ver
        engine.processStationCode(session.id, "CQ:MAIN:T1", InputSource.CAMERA_QR)
        val wrong = engine.submitAnswer(session.id, "T1", "1071")
        assertTrue(wrong is QuestActionResult.AnswerRejected)
        val t1Progress = repo.getTaskProgress(session.id)["T1"]!!
        assertEquals(QuestStatus.IN_PROGRESS, t1Progress.status)
        assertEquals(1, t1Progress.wrongAttempts)
    }

    @Test
    fun check3_reopeningSameHintDoesNotApplyPenaltyAgain() = runTest {
        val (engine, repo, scenarioRepo) = createEngine()
        val scenario = scenarioRepo.getScenarioById("MAIN")!!
        val session = repo.startNewSession(scenario)

        engine.processStationCode(session.id, "CQ:MAIN:T1", InputSource.CAMERA_QR)

        val firstOpen = engine.requestHint(session.id, "T1", 1)
        assertTrue(firstOpen is QuestActionResult.HintRevealed && firstOpen.newlyUnlocked)

        val secondOpen = engine.requestHint(session.id, "T1", 1)
        assertTrue(secondOpen is QuestActionResult.HintRevealed && !secondOpen.newlyUnlocked)

        // Puan hesabı: 1 farklı ipucu, 0 yanlış -> 100 - 10 = 90
        val accepted = engine.submitAnswer(session.id, "T1", "1453") as QuestActionResult.AnswerAccepted
        assertEquals(90, accepted.earnedScore)
    }

    @Test
    fun check4_repeatedCorrectAnswersOrScansDoNotAwardExtraPoints() = runTest {
        val (engine, repo, scenarioRepo) = createEngine()
        val scenario = scenarioRepo.getScenarioById("MAIN")!!
        val session = repo.startNewSession(scenario)

        var completedEvents = 0
        engine.eventPublisher.subscribe { event ->
            if (event is GameEvent.TaskCompleted) completedEvents++
        }

        engine.processStationCode(session.id, "CQ:MAIN:T1", InputSource.CAMERA_QR)
        engine.submitAnswer(session.id, "T1", "1453")

        // Tekrar tarama ve tekrar cevap gönderme
        val rescan = engine.processStationCode(session.id, "CQ:MAIN:T1", InputSource.CAMERA_QR)
        assertTrue(rescan is ScanStationOutcome.AlreadyCompleted)
        val resubmit = engine.submitAnswer(session.id, "T1", "1453")
        assertTrue(resubmit is QuestActionResult.ActionDenied)

        assertEquals(1, completedEvents)
        assertEquals(100, repo.getTaskProgress(session.id).values.sumOf { it.earnedScore })
    }

    @Test
    fun check5_restartingAppRestoresProgressAndClues() = runTest {
        val persistentRepo = InMemoryProgressRepository()
        val (engine1, _, scenarioRepo) = createEngine(persistentRepo)
        val scenario = scenarioRepo.getScenarioById("MAIN")!!
        val session = persistentRepo.startNewSession(scenario)

        engine1.processStationCode(session.id, "CQ:MAIN:T1", InputSource.CAMERA_QR)
        engine1.submitAnswer(session.id, "T1", "1453")

        // Uygulama yeniden başlatıldı: aynı kalıcı repo ile yeni motor
        val (_, restoredRepo, _) = createEngine(persistentRepo)
        val active = restoredRepo.getActiveSession()!!
        val progress = restoredRepo.getTaskProgress(active.id)
        val clues = restoredRepo.getClues(active.id)

        assertEquals(QuestStatus.COMPLETED, progress["T1"]?.status)
        assertEquals(100, progress["T1"]?.earnedScore)
        assertEquals(1, clues.size)
        assertEquals("T1", clues.first().questId)
    }

    @Test(expected = ScenarioValidationException::class)
    fun check6_builderRejectsDuplicateIds() {
        val sampleTask = QuestDefinition(
            id = "T1",
            title = "Test",
            stationName = "Ofis",
            stationCode = "CQ:S:T1",
            puzzlePrompt = "Soru",
            answerType = AnswerType.SHORT_TEXT,
            correctAnswer = "A",
            hints = listOf(HintItem(1, "İpucu")),
            discoveredClue = "Clue",
            groupId = "G1"
        )
        ScenarioBuilder()
            .setId("S")
            .setTitle("Test")
            .addGroup("G1", "Grup 1")
            .addTask(sampleTask)
            .addTask(sampleTask.copy(stationCode = "CQ:S:T1B"))
            .build()
    }

    @Test(expected = ScenarioValidationException::class)
    fun check6_builderRejectsMissingPrerequisite() {
        ScenarioBuilder()
            .setId("S")
            .setTitle("Test")
            .addGroup("G1", "Grup 1")
            .addTask(
                QuestDefinition(
                    id = "T1",
                    title = "Test",
                    stationName = "Ofis",
                    stationCode = "CQ:S:T1",
                    puzzlePrompt = "Soru",
                    answerType = AnswerType.SHORT_TEXT,
                    correctAnswer = "A",
                    hints = listOf(HintItem(1, "İpucu")),
                    discoveredClue = "Clue",
                    prerequisiteIds = listOf("T99"),
                    groupId = "G1"
                )
            )
            .build()
    }

    @Test(expected = ScenarioValidationException::class)
    fun check6_builderRejectsCircularPrerequisites() {
        val base = QuestDefinition(
            id = "T1",
            title = "T1",
            stationName = "A",
            stationCode = "CQ:S:T1",
            puzzlePrompt = "Soru",
            answerType = AnswerType.SHORT_TEXT,
            correctAnswer = "A",
            hints = listOf(HintItem(1, "İpucu")),
            discoveredClue = "Clue",
            prerequisiteIds = listOf("T2"),
            groupId = "G1"
        )
        ScenarioBuilder()
            .setId("S")
            .setTitle("Test")
            .addGroup("G1", "Grup 1")
            .addTask(base)
            .addTask(base.copy(id = "T2", stationCode = "CQ:S:T2", prerequisiteIds = listOf("T1")))
            .build()
    }

    @Test
    fun compositeGroupCompletionAndFullScenarioFlow() = runTest {
        val (engine, repo, scenarioRepo) = createEngine()
        val scenario = scenarioRepo.getScenarioById("MAIN")!!
        val session = repo.startNewSession(scenario)

        var scenarioCompletedScore: Int? = null
        engine.eventPublisher.subscribe { event ->
            if (event is GameEvent.ScenarioCompleted) {
                scenarioCompletedScore = event.totalScore
            }
        }

        // Yanlış senaryo kodu reddedilmeli
        val wrongScenario = engine.processStationCode(session.id, "CQ:OTHER:T1", InputSource.MANUAL_ENTRY)
        assertTrue(wrongScenario is ScanStationOutcome.Rejected)

        // T1 tamamla (100 puan)
        engine.processStationCode(session.id, "CQ:MAIN:T1", InputSource.CAMERA_QR)
        engine.submitAnswer(session.id, "T1", "1453")

        // T2 tamamla (1 ipucu + 1 yanlış = 85 puan)
        engine.processStationCode(session.id, "CQ:MAIN:T2", InputSource.MANUAL_ENTRY)
        engine.requestHint(session.id, "T2", 1)
        engine.submitAnswer(session.id, "T2", "YANLIS")
        engine.submitAnswer(session.id, "T2", " nil ")

        // T3 tamamla (100 puan)
        engine.processStationCode(session.id, "CQ:MAIN:T3", InputSource.CAMERA_QR)
        engine.submitAnswer(session.id, "T3", "32.0")

        // G1 grubu (%100), G2 grubu (%0) olmalı
        val progressAfterG1 = repo.getTaskProgress(session.id)
        val g1 = scenario.groups.first { it.id == "G1" }
        val g2 = scenario.groups.first { it.id == "G2" }
        assertEquals(3, g1.completedCount(progressAfterG1))
        assertEquals(1f, g1.completionRatio(progressAfterG1), 0.001f)
        assertEquals(0, g2.completedCount(progressAfterG1))

        // T4 ve T5 tamamla
        engine.processStationCode(session.id, "CQ:MAIN:T4", InputSource.CAMERA_QR)
        engine.submitAnswer(session.id, "T4", "nil-32")
        engine.processStationCode(session.id, "CQ:MAIN:T5", InputSource.MANUAL_ENTRY)
        engine.submitAnswer(session.id, "T5", "30")

        assertEquals(485, scenarioCompletedScore)
        assertEquals(485, repo.getSessionById(session.id)?.totalScore)

        // Yeni oturum sıfırdan başlamalı, önceki oturum geçmişte kalmalı
        val newSession = repo.startNewSession(scenario)
        assertEquals(0, repo.getTaskProgress(newSession.id).values.sumOf { it.earnedScore })
        assertEquals(2, repo.getAllSessions().size)
        assertEquals(485, repo.getSessionById(session.id)?.totalScore)
    }
}
