package com.ikcu.campusquest.domain.strategy

import kotlin.math.max

/**
 * Strategy Tasarım Deseni (Puanlama Politikası):
 * Görev etkinleştirme ve cevap kontrolünden bağımsız olarak puanlama kurallarını kapsüller.
 */
interface ScoringStrategy {
    val policyName: String
    fun calculateScore(usedHintCount: Int, wrongAttempts: Int): Int
}

/**
 * Bireysel projeler için zorunlu puanlama politikası (Bölüm 2.6):
 * GörevPuanı = max(0, 100 - 10H - 5W)
 */
class StandardScoringStrategy : ScoringStrategy {
    override val policyName: String = "Standart Puanlama (100 - 10H - 5W)"

    override fun calculateScore(usedHintCount: Int, wrongAttempts: Int): Int {
        return max(0, 100 - 10 * usedHintCount - 5 * wrongAttempts)
    }
}

/**
 * Genişletilebilirlik örneği: İkinci bir puanlama politikası.
 */
class LenientScoringStrategy : ScoringStrategy {
    override val policyName: String = "Esnek Puanlama (100 - 5H - 2W)"

    override fun calculateScore(usedHintCount: Int, wrongAttempts: Int): Int {
        return max(0, 100 - 5 * usedHintCount - 2 * wrongAttempts)
    }
}
