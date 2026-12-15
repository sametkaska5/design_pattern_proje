package com.ikcu.campusquest.data.repository

import com.ikcu.campusquest.data.local.CampusQuestDao
import com.ikcu.campusquest.data.local.ClueJournalEntity
import com.ikcu.campusquest.data.local.SessionEntity
import com.ikcu.campusquest.data.local.TaskProgressEntity
import com.ikcu.campusquest.domain.builder.Scenario
import com.ikcu.campusquest.domain.model.ClueEntry
import com.ikcu.campusquest.domain.model.GameSession
import com.ikcu.campusquest.domain.model.QuestStatus
import com.ikcu.campusquest.domain.model.TaskProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Repository Tasarım Deseni:
 * Kalıcı oyun ilerlemesi, oturum geçmişi ve ipucu günlüğü verilerine erişimi soyutlar.
 */
interface GameProgressRepository {
    suspend fun startNewSession(scenario: Scenario): GameSession
    suspend fun getActiveSession(): GameSession?
    suspend fun getSessionById(sessionId: Long): GameSession?
    suspend fun resumeSession(sessionId: Long): GameSession?
    fun observeAllSessions(): Flow<List<GameSession>>
    suspend fun getAllSessions(): List<GameSession>

    suspend fun getTaskProgress(sessionId: Long): Map<String, TaskProgress>
    fun observeTaskProgress(sessionId: Long): Flow<Map<String, TaskProgress>>
    suspend fun saveTaskProgress(sessionId: Long, progress: TaskProgress)

    suspend fun completeTaskAtomically(
        sessionId: Long,
        completedTask: TaskProgress,
        newlyUnlockedTasks: List<TaskProgress>,
        clueEntry: ClueEntry,
        scenarioCompletedAtMillis: Long?
    )

    suspend fun getClues(sessionId: Long): List<ClueEntry>
    fun observeClues(sessionId: Long): Flow<List<ClueEntry>>
}

class RoomGameProgressRepository(
    private val dao: CampusQuestDao
) : GameProgressRepository {

    override suspend fun startNewSession(scenario: Scenario): GameSession {
        val now = System.currentTimeMillis()
        val initialTasks = scenario.orderedTaskIds.map { taskId ->
            val def = scenario.tasksById.getValue(taskId)
            val initialStatus = if (def.prerequisiteIds.isEmpty()) {
                QuestStatus.READY
            } else {
                QuestStatus.LOCKED
            }
            TaskProgressEntity(
                sessionId = 0L,
                questId = taskId,
                status = initialStatus.name,
                wrongAttempts = 0,
                openedHintsCsv = "",
                earnedScore = 0,
                completedAtMillis = null
            )
        }
        val sessionEntity = SessionEntity(
            scenarioId = scenario.id,
            scenarioTitle = scenario.title,
            startedAtMillis = now,
            completedAtMillis = null,
            isActive = true
        )
        val sessionId = dao.createSessionWithTasks(sessionEntity, initialTasks)
        return GameSession(
            id = sessionId,
            scenarioId = scenario.id,
            scenarioTitle = scenario.title,
            startedAtMillis = now,
            completedAtMillis = null,
            isActive = true,
            totalScore = 0
        )
    }

    override suspend fun getActiveSession(): GameSession? {
        val entity = dao.getActiveSession() ?: return null
        val score = dao.getTotalScoreForSession(entity.id)
        return entity.toDomain(score)
    }

    override suspend fun getSessionById(sessionId: Long): GameSession? {
        val entity = dao.getSessionById(sessionId) ?: return null
        val score = dao.getTotalScoreForSession(entity.id)
        return entity.toDomain(score)
    }

    override suspend fun resumeSession(sessionId: Long): GameSession? {
        val entity = dao.getSessionById(sessionId) ?: return null
        dao.deactivateAllSessions()
        dao.updateSessionStatus(sessionId, isActive = true, completedAtMillis = entity.completedAtMillis)
        val score = dao.getTotalScoreForSession(sessionId)
        return entity.copy(isActive = true).toDomain(score)
    }

    override fun observeAllSessions(): Flow<List<GameSession>> =
        dao.observeAllSessions().map { list ->
            list.map { entity ->
                val score = dao.getTotalScoreForSession(entity.id)
                entity.toDomain(score)
            }
        }

    override suspend fun getAllSessions(): List<GameSession> =
        dao.getAllSessions().map { entity ->
            val score = dao.getTotalScoreForSession(entity.id)
            entity.toDomain(score)
        }

    override suspend fun getTaskProgress(sessionId: Long): Map<String, TaskProgress> =
        dao.getTaskProgressForSession(sessionId).associate { it.questId to it.toDomain() }

    override fun observeTaskProgress(sessionId: Long): Flow<Map<String, TaskProgress>> =
        dao.observeTaskProgressForSession(sessionId).map { list ->
            list.associate { it.questId to it.toDomain() }
        }

    override suspend fun saveTaskProgress(sessionId: Long, progress: TaskProgress) {
        dao.upsertTaskProgress(progress.toEntity(sessionId))
    }

    override suspend fun completeTaskAtomically(
        sessionId: Long,
        completedTask: TaskProgress,
        newlyUnlockedTasks: List<TaskProgress>,
        clueEntry: ClueEntry,
        scenarioCompletedAtMillis: Long?
    ) {
        dao.completeTaskAtomically(
            completedTask = completedTask.toEntity(sessionId),
            unlockedTasks = newlyUnlockedTasks.map { it.toEntity(sessionId) },
            clue = ClueJournalEntity(
                sessionId = sessionId,
                questId = clueEntry.questId,
                questTitle = clueEntry.questTitle,
                stationName = clueEntry.stationName,
                clueText = clueEntry.clueText,
                timestampMillis = clueEntry.timestampMillis
            ),
            scenarioCompletedAtMillis = scenarioCompletedAtMillis
        )
    }

    override suspend fun getClues(sessionId: Long): List<ClueEntry> =
        dao.getCluesForSession(sessionId).map { it.toDomain() }

    override fun observeClues(sessionId: Long): Flow<List<ClueEntry>> =
        dao.observeCluesForSession(sessionId).map { list -> list.map { it.toDomain() } }

    private fun SessionEntity.toDomain(totalScore: Int) = GameSession(
        id = id,
        scenarioId = scenarioId,
        scenarioTitle = scenarioTitle,
        startedAtMillis = startedAtMillis,
        completedAtMillis = completedAtMillis,
        isActive = isActive,
        totalScore = totalScore
    )

    private fun TaskProgressEntity.toDomain(): TaskProgress {
        val hints = if (openedHintsCsv.isBlank()) {
            emptySet()
        } else {
            openedHintsCsv.split(",").mapNotNull { it.toIntOrNull() }.toSet()
        }
        return TaskProgress(
            questId = questId,
            status = QuestStatus.valueOf(status),
            wrongAttempts = wrongAttempts,
            openedHintIndices = hints,
            earnedScore = earnedScore,
            completedAtMillis = completedAtMillis
        )
    }

    private fun TaskProgress.toEntity(sessionId: Long) = TaskProgressEntity(
        sessionId = sessionId,
        questId = questId,
        status = status.name,
        wrongAttempts = wrongAttempts,
        openedHintsCsv = openedHintIndices.sorted().joinToString(","),
        earnedScore = earnedScore,
        completedAtMillis = completedAtMillis
    )

    private fun ClueJournalEntity.toDomain() = ClueEntry(
        questId = questId,
        questTitle = questTitle,
        stationName = stationName,
        clueText = clueText,
        timestampMillis = timestampMillis
    )
}
