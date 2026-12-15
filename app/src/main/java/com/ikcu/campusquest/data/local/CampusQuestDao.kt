package com.ikcu.campusquest.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CampusQuestDao {

    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Query("UPDATE sessions SET isActive = 0")
    suspend fun deactivateAllSessions()

    @Query("UPDATE sessions SET isActive = :isActive, completedAtMillis = :completedAtMillis WHERE id = :sessionId")
    suspend fun updateSessionStatus(sessionId: Long, isActive: Boolean, completedAtMillis: Long?)

    @Query("SELECT * FROM sessions WHERE isActive = 1 ORDER BY startedAtMillis DESC LIMIT 1")
    suspend fun getActiveSession(): SessionEntity?

    @Query("SELECT * FROM sessions WHERE id = :sessionId")
    suspend fun getSessionById(sessionId: Long): SessionEntity?

    @Query("SELECT * FROM sessions ORDER BY startedAtMillis DESC")
    fun observeAllSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY startedAtMillis DESC")
    suspend fun getAllSessions(): List<SessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTaskProgress(progress: TaskProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTaskProgressList(progressList: List<TaskProgressEntity>)

    @Query("SELECT * FROM task_progress WHERE sessionId = :sessionId")
    suspend fun getTaskProgressForSession(sessionId: Long): List<TaskProgressEntity>

    @Query("SELECT * FROM task_progress WHERE sessionId = :sessionId")
    fun observeTaskProgressForSession(sessionId: Long): Flow<List<TaskProgressEntity>>

    @Insert
    suspend fun insertClue(clue: ClueJournalEntity): Long

    @Query("SELECT * FROM clue_journal WHERE sessionId = :sessionId ORDER BY timestampMillis ASC")
    suspend fun getCluesForSession(sessionId: Long): List<ClueJournalEntity>

    @Query("SELECT * FROM clue_journal WHERE sessionId = :sessionId ORDER BY timestampMillis ASC")
    fun observeCluesForSession(sessionId: Long): Flow<List<ClueJournalEntity>>

    @Query("SELECT COALESCE(SUM(earnedScore), 0) FROM task_progress WHERE sessionId = :sessionId")
    suspend fun getTotalScoreForSession(sessionId: Long): Int

    @Transaction
    suspend fun createSessionWithTasks(
        session: SessionEntity,
        initialTasks: List<TaskProgressEntity>
    ): Long {
        deactivateAllSessions()
        val sessionId = insertSession(session)
        val boundTasks = initialTasks.map { it.copy(sessionId = sessionId) }
        upsertTaskProgressList(boundTasks)
        return sessionId
    }

    @Transaction
    suspend fun completeTaskAtomically(
        completedTask: TaskProgressEntity,
        unlockedTasks: List<TaskProgressEntity>,
        clue: ClueJournalEntity,
        scenarioCompletedAtMillis: Long?
    ) {
        upsertTaskProgress(completedTask)
        if (unlockedTasks.isNotEmpty()) {
            upsertTaskProgressList(unlockedTasks)
        }
        insertClue(clue)
        if (scenarioCompletedAtMillis != null) {
            updateSessionStatus(
                sessionId = completedTask.sessionId,
                isActive = true,
                completedAtMillis = scenarioCompletedAtMillis
            )
        }
    }
}
