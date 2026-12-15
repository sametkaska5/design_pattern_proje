package com.ikcu.campusquest.domain.model

/**
 * Görevin yaşam döngüsü durumları (Bölüm 2.4).
 */
enum class QuestStatus {
    LOCKED,
    READY,
    IN_PROGRESS,
    COMPLETED
}

/**
 * Desteklenen cevap türleri (Bölüm 2.2: çoktan seçmeli, sayısal, kısa metin/şifre).
 */
enum class AnswerType {
    MULTIPLE_CHOICE,
    NUMERIC,
    SHORT_TEXT
}

/**
 * Bir göreve ait tekil ipucu tanımı.
 */
data class HintItem(
    val index: Int,
    val text: String
)

/**
 * Senaryo içindeki sabit görev tanımı.
 */
data class QuestDefinition(
    val id: String,
    val title: String,
    val stationName: String,
    val stationCode: String,
    val puzzlePrompt: String,
    val answerType: AnswerType,
    val choices: List<String> = emptyList(),
    val correctAnswer: String,
    val numericTolerance: Double = 0.0,
    val caseSensitive: Boolean = false,
    val hints: List<HintItem>,
    val discoveredClue: String,
    val prerequisiteIds: List<String> = emptyList(),
    val groupId: String
)

/**
 * Bir oturumda oyuncunun belirli bir görevdeki ilerlemesi.
 */
data class TaskProgress(
    val questId: String,
    val status: QuestStatus,
    val wrongAttempts: Int = 0,
    val openedHintIndices: Set<Int> = emptySet(),
    val earnedScore: Int = 0,
    val completedAtMillis: Long? = null
)

/**
 * İpucu günlüğüne kaydedilen keşfedilmiş ipucu parçası.
 */
data class ClueEntry(
    val questId: String,
    val questTitle: String,
    val stationName: String,
    val clueText: String,
    val timestampMillis: Long
)

/**
 * Oyuncu oyun oturumu özeti.
 */
data class GameSession(
    val id: Long,
    val scenarioId: String,
    val scenarioTitle: String,
    val startedAtMillis: Long,
    val completedAtMillis: Long? = null,
    val isActive: Boolean = true,
    val totalScore: Int = 0
)
