package com.ikcu.campusquest.domain.strategy

import com.ikcu.campusquest.domain.model.AnswerType
import com.ikcu.campusquest.domain.model.QuestDefinition
import kotlin.math.abs

/**
 * Strategy Tasarım Deseni (Cevap Doğrulama):
 * Görev türüne göre cevap doğrulama mantığını soyutlar.
 * Yeni bir görev türü eklendiğinde yalnızca yeni bir strateji eklemek yeterlidir.
 */
interface AnswerValidationStrategy {
    fun isCorrect(rawInput: String, definition: QuestDefinition): Boolean
}

class MultipleChoiceValidationStrategy : AnswerValidationStrategy {
    override fun isCorrect(rawInput: String, definition: QuestDefinition): Boolean {
        val cleaned = rawInput.trim()
        return cleaned.equals(definition.correctAnswer.trim(), ignoreCase = true)
    }
}

class NumericValidationStrategy : AnswerValidationStrategy {
    override fun isCorrect(rawInput: String, definition: QuestDefinition): Boolean {
        val normalizedInput = rawInput.trim().replace(',', '.')
        val normalizedExpected = definition.correctAnswer.trim().replace(',', '.')
        val parsedInput = normalizedInput.toDoubleOrNull() ?: return false
        val parsedExpected = normalizedExpected.toDoubleOrNull() ?: return false
        return abs(parsedInput - parsedExpected) <= definition.numericTolerance
    }
}

class ShortTextValidationStrategy : AnswerValidationStrategy {
    override fun isCorrect(rawInput: String, definition: QuestDefinition): Boolean {
        val collapsedInput = rawInput.trim().replace(Regex("\\s+"), " ")
        val collapsedExpected = definition.correctAnswer.trim().replace(Regex("\\s+"), " ")
        return if (definition.caseSensitive) {
            collapsedInput == collapsedExpected
        } else {
            collapsedInput.equals(collapsedExpected, ignoreCase = true)
        }
    }
}

object AnswerValidatorRegistry {
    private val strategies: Map<AnswerType, AnswerValidationStrategy> = mapOf(
        AnswerType.MULTIPLE_CHOICE to MultipleChoiceValidationStrategy(),
        AnswerType.NUMERIC to NumericValidationStrategy(),
        AnswerType.SHORT_TEXT to ShortTextValidationStrategy()
    )

    fun forType(type: AnswerType): AnswerValidationStrategy {
        return strategies[type]
            ?: throw IllegalArgumentException("Desteklenmeyen cevap türü: $type")
    }
}
