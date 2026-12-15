package com.ikcu.campusquest.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scenarioId: String,
    val scenarioTitle: String,
    val startedAtMillis: Long,
    val completedAtMillis: Long? = null,
    val isActive: Boolean = true
)

@Entity(
    tableName = "task_progress",
    primaryKeys = ["sessionId", "questId"],
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class TaskProgressEntity(
    val sessionId: Long,
    val questId: String,
    val status: String,
    val wrongAttempts: Int,
    val openedHintsCsv: String,
    val earnedScore: Int,
    val completedAtMillis: Long?
)

@Entity(
    tableName = "clue_journal",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ClueJournalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val questId: String,
    val questTitle: String,
    val stationName: String,
    val clueText: String,
    val timestampMillis: Long
)
