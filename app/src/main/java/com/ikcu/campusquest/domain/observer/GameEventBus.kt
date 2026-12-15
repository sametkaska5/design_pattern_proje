package com.ikcu.campusquest.domain.observer

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Observer Tasarım Deseni:
 * Oyun olaylarını (görev başlangıcı, tamamlanma, ipucu açılışı, senaryo bitişi)
 * başarılı veritabanı kaydından sonra ilgili dinleyicilere yayımlar.
 */
sealed interface GameEvent {
    data class TaskStarted(
        val sessionId: Long,
        val taskId: String,
        val stationName: String
    ) : GameEvent

    data class TaskCompleted(
        val sessionId: Long,
        val taskId: String,
        val taskTitle: String,
        val earnedScore: Int,
        val clueText: String
    ) : GameEvent

    data class HintUnlocked(
        val sessionId: Long,
        val taskId: String,
        val hintIndex: Int
    ) : GameEvent

    data class ScenarioCompleted(
        val sessionId: Long,
        val totalScore: Int
    ) : GameEvent
}

fun interface GameEventObserver {
    fun onGameEvent(event: GameEvent)
}

class GameEventPublisher {
    private val observers = CopyOnWriteArrayList<GameEventObserver>()

    fun subscribe(observer: GameEventObserver) {
        if (!observers.contains(observer)) {
            observers.add(observer)
        }
    }

    fun unsubscribe(observer: GameEventObserver) {
        observers.remove(observer)
    }

    fun publish(event: GameEvent) {
        for (observer in observers) {
            observer.onGameEvent(event)
        }
    }
}
