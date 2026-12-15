package com.ikcu.campusquest.domain.state

import com.ikcu.campusquest.domain.model.QuestDefinition
import com.ikcu.campusquest.domain.model.QuestStatus
import com.ikcu.campusquest.domain.model.TaskProgress
import com.ikcu.campusquest.domain.strategy.AnswerValidatorRegistry
import com.ikcu.campusquest.domain.strategy.ScoringStrategy

/**
 * State Tasarım Deseni:
 * Görev ilerlemesinin her durumunda (Kilitli, Hazır, Devam Ediyor, Tamamlandı)
 * izin verilen eylemleri ve geçiş kurallarını kapsüller.
 */
data class QuestStateContext(
    val definition: QuestDefinition,
    val progress: TaskProgress,
    val unmetPrerequisites: List<String>,
    val scoringStrategy: ScoringStrategy
)

sealed interface QuestActionResult {
    data class Started(val updatedProgress: TaskProgress, val message: String) : QuestActionResult
    data class AnswerAccepted(
        val updatedProgress: TaskProgress,
        val earnedScore: Int,
        val message: String
    ) : QuestActionResult
    data class AnswerRejected(val updatedProgress: TaskProgress, val message: String) : QuestActionResult
    data class HintRevealed(
        val updatedProgress: TaskProgress,
        val hintText: String,
        val newlyUnlocked: Boolean
    ) : QuestActionResult
    data class ActionDenied(val message: String, val isAlreadyCompleted: Boolean = false) : QuestActionResult
}

interface QuestState {
    val status: QuestStatus
    fun scanStationCode(context: QuestStateContext): QuestActionResult
    fun submitAnswer(context: QuestStateContext, rawAnswer: String): QuestActionResult
    fun requestHint(context: QuestStateContext, hintIndex: Int): QuestActionResult
}

object LockedState : QuestState {
    override val status: QuestStatus = QuestStatus.LOCKED

    private fun blockedMessage(context: QuestStateContext): String {
        val missing = if (context.unmetPrerequisites.isEmpty()) {
            "önceki görevler"
        } else {
            context.unmetPrerequisites.joinToString(", ")
        }
        return "Bu görev kilitli. Önce şu önkoşulları tamamlayın: $missing."
    }

    override fun scanStationCode(context: QuestStateContext): QuestActionResult =
        QuestActionResult.ActionDenied(blockedMessage(context))

    override fun submitAnswer(context: QuestStateContext, rawAnswer: String): QuestActionResult =
        QuestActionResult.ActionDenied(blockedMessage(context))

    override fun requestHint(context: QuestStateContext, hintIndex: Int): QuestActionResult =
        QuestActionResult.ActionDenied(blockedMessage(context))
}

object ReadyState : QuestState {
    override val status: QuestStatus = QuestStatus.READY

    override fun scanStationCode(context: QuestStateContext): QuestActionResult {
        val updated = context.progress.copy(status = QuestStatus.IN_PROGRESS)
        return QuestActionResult.Started(
            updatedProgress = updated,
            message = "${context.definition.stationName} istasyonu etkinleştirildi!"
        )
    }

    override fun submitAnswer(context: QuestStateContext, rawAnswer: String): QuestActionResult =
        QuestActionResult.ActionDenied("Önce istasyon QR kodunu tarayarak veya kodunu girerek görevi başlatın.")

    override fun requestHint(context: QuestStateContext, hintIndex: Int): QuestActionResult =
        QuestActionResult.ActionDenied("İpuçları yalnızca görev başlatıldıktan sonra kullanılabilir.")
}

object InProgressState : QuestState {
    override val status: QuestStatus = QuestStatus.IN_PROGRESS

    override fun scanStationCode(context: QuestStateContext): QuestActionResult {
        // Etkin bir görevin tekrar taranması ilerlemesini korur (Bölüm 2.3).
        return QuestActionResult.ActionDenied(
            message = "${context.definition.title} zaten devam ediyor. İlerlemeniz korundu."
        )
    }

    override fun submitAnswer(context: QuestStateContext, rawAnswer: String): QuestActionResult {
        if (rawAnswer.isBlank()) {
            return QuestActionResult.ActionDenied("Lütfen boş olmayan bir cevap girin.")
        }
        val validator = AnswerValidatorRegistry.forType(context.definition.answerType)
        return if (validator.isCorrect(rawAnswer, context.definition)) {
            val score = context.scoringStrategy.calculateScore(
                usedHintCount = context.progress.openedHintIndices.size,
                wrongAttempts = context.progress.wrongAttempts
            )
            val updated = context.progress.copy(
                status = QuestStatus.COMPLETED,
                earnedScore = score,
                completedAtMillis = System.currentTimeMillis()
            )
            QuestActionResult.AnswerAccepted(
                updatedProgress = updated,
                earnedScore = score,
                message = "Tebrikler! Doğru cevap. Kazanılan puan: $score"
            )
        } else {
            val updated = context.progress.copy(
                wrongAttempts = context.progress.wrongAttempts + 1
            )
            QuestActionResult.AnswerRejected(
                updatedProgress = updated,
                message = "Yanlış cevap. Tekrar deneyin! (Toplam yanlış deneme: ${updated.wrongAttempts})"
            )
        }
    }

    override fun requestHint(context: QuestStateContext, hintIndex: Int): QuestActionResult {
        val hint = context.definition.hints.find { it.index == hintIndex }
            ?: return QuestActionResult.ActionDenied("Geçersiz ipucu numarası: $hintIndex.")

        val alreadyOpened = context.progress.openedHintIndices.contains(hintIndex)
        val updatedHints = context.progress.openedHintIndices + hintIndex
        val updatedProgress = context.progress.copy(openedHintIndices = updatedHints)

        return QuestActionResult.HintRevealed(
            updatedProgress = updatedProgress,
            hintText = hint.text,
            newlyUnlocked = !alreadyOpened
        )
    }
}

object CompletedState : QuestState {
    override val status: QuestStatus = QuestStatus.COMPLETED

    override fun scanStationCode(context: QuestStateContext): QuestActionResult {
        return QuestActionResult.ActionDenied(
            message = "${context.definition.title} zaten tamamlandı (Kazanılan puan: ${context.progress.earnedScore}). Tekrar ödül verilmez.",
            isAlreadyCompleted = true
        )
    }

    override fun submitAnswer(context: QuestStateContext, rawAnswer: String): QuestActionResult {
        return QuestActionResult.ActionDenied(
            message = "Bu görev zaten tamamlandı. Tekrar puan kazanılamaz.",
            isAlreadyCompleted = true
        )
    }

    override fun requestHint(context: QuestStateContext, hintIndex: Int): QuestActionResult {
        val hint = context.definition.hints.find { it.index == hintIndex }
            ?: return QuestActionResult.ActionDenied("Geçersiz ipucu numarası.")
        return if (context.progress.openedHintIndices.contains(hintIndex)) {
            QuestActionResult.HintRevealed(
                updatedProgress = context.progress,
                hintText = hint.text,
                newlyUnlocked = false
            )
        } else {
            QuestActionResult.ActionDenied("Tamamlanmış görevde yeni ipucu açılamaz.")
        }
    }
}

object QuestStateFactory {
    fun fromStatus(status: QuestStatus): QuestState = when (status) {
        QuestStatus.LOCKED -> LockedState
        QuestStatus.READY -> ReadyState
        QuestStatus.IN_PROGRESS -> InProgressState
        QuestStatus.COMPLETED -> CompletedState
    }
}
