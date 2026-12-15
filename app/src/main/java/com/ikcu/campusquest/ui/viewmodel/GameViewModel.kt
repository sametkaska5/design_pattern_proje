package com.ikcu.campusquest.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ikcu.campusquest.AppContainer
import com.ikcu.campusquest.data.repository.GameProgressRepository
import com.ikcu.campusquest.data.repository.ScenarioRepository
import com.ikcu.campusquest.domain.GameEngine
import com.ikcu.campusquest.domain.ScanStationOutcome
import com.ikcu.campusquest.domain.adapter.InputSource
import com.ikcu.campusquest.domain.builder.Scenario
import com.ikcu.campusquest.domain.model.ClueEntry
import com.ikcu.campusquest.domain.model.GameSession
import com.ikcu.campusquest.domain.model.TaskProgress
import com.ikcu.campusquest.domain.observer.GameEvent
import com.ikcu.campusquest.domain.observer.GameEventObserver
import com.ikcu.campusquest.domain.state.QuestActionResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val isLoading: Boolean = true,
    val scenarios: List<Scenario> = emptyList(),
    val activeScenario: Scenario? = null,
    val activeSession: GameSession? = null,
    val progressMap: Map<String, TaskProgress> = emptyMap(),
    val clues: List<ClueEntry> = emptyList(),
    val allSessions: List<GameSession> = emptyList(),
    val bannerMessage: String? = null,
    val isErrorBanner: Boolean = false,
    val loadError: String? = null,
    val lastRevealedHint: String? = null
) {
    val totalScore: Int
        get() = progressMap.values.sumOf { it.earnedScore }
}

/**
 * MVVM Mimari Deseni (ViewModel) + Observer Deseni Abonesi:
 * Oyun olaylarını (GameEvent) dinleyerek kullanıcıya anlık bildirimler sunar.
 */
class GameViewModel(
    private val scenarioRepository: ScenarioRepository,
    private val progressRepository: GameProgressRepository,
    private val gameEngine: GameEngine
) : ViewModel(), GameEventObserver {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var sessionObserverJob: Job? = null

    init {
        gameEngine.eventPublisher.subscribe(this)
        loadInitialData()
    }

    override fun onCleared() {
        gameEngine.eventPublisher.unsubscribe(this)
        super.onCleared()
    }

    override fun onGameEvent(event: GameEvent) {
        val message = when (event) {
            is GameEvent.TaskStarted -> "${event.stationName} istasyonu başlatıldı!"
            is GameEvent.TaskCompleted -> "${event.taskTitle} tamamlandı! (+${event.earnedScore} puan)"
            is GameEvent.HintUnlocked -> "${event.taskId} için İpucu #${event.hintIndex} açıldı."
            is GameEvent.ScenarioCompleted -> "Tebrikler! Senaryo tamamlandı. Toplam puan: ${event.totalScore}"
        }
        showBanner(message)
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            try {
                val scenarios = scenarioRepository.getAllScenarios()
                val activeSession = progressRepository.getActiveSession()

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadError = null,
                        scenarios = scenarios,
                        activeSession = activeSession,
                        activeScenario = activeSession?.let { s -> scenarioRepository.getScenarioById(s.scenarioId) }
                    )
                }

                launch {
                    progressRepository.observeAllSessions().collect { sessions ->
                        _uiState.update { it.copy(allSessions = sessions) }
                    }
                }

                if (activeSession != null) {
                    observeSessionDetails(activeSession.id)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadError = "Veriler yüklenirken hata oluştu: ${e.localizedMessage ?: "Bilinmeyen hata"}"
                    )
                }
            }
        }
    }

    private fun observeSessionDetails(sessionId: Long) {
        sessionObserverJob?.cancel()
        sessionObserverJob = viewModelScope.launch {
            combine(
                progressRepository.observeTaskProgress(sessionId),
                progressRepository.observeClues(sessionId)
            ) { progress, clues ->
                progress to clues
            }.collect { (progress, clues) ->
                val updatedSession = progressRepository.getSessionById(sessionId)
                _uiState.update {
                    it.copy(
                        activeSession = updatedSession,
                        progressMap = progress,
                        clues = clues
                    )
                }
            }
        }
    }

    fun startNewGame(scenarioId: String, onStarted: () -> Unit = {}) {
        viewModelScope.launch {
            val scenario = scenarioRepository.getScenarioById(scenarioId) ?: return@launch
            val session = progressRepository.startNewSession(scenario)
            _uiState.update {
                it.copy(
                    activeSession = session,
                    activeScenario = scenario,
                    bannerMessage = "Yeni oturum başlatıldı: ${scenario.title}",
                    isErrorBanner = false
                )
            }
            observeSessionDetails(session.id)
            onStarted()
        }
    }

    fun resumeSession(sessionId: Long, onResumed: () -> Unit = {}) {
        viewModelScope.launch {
            val session = progressRepository.resumeSession(sessionId) ?: return@launch
            val scenario = scenarioRepository.getScenarioById(session.scenarioId)
            _uiState.update {
                it.copy(
                    activeSession = session,
                    activeScenario = scenario,
                    bannerMessage = "Oturuma devam ediliyor.",
                    isErrorBanner = false
                )
            }
            observeSessionDetails(session.id)
            onResumed()
        }
    }

    fun processStationCode(
        rawCode: String,
        source: InputSource,
        onTaskReadyToOpen: (String) -> Unit
    ) {
        val sessionId = _uiState.value.activeSession?.id ?: return
        viewModelScope.launch {
            when (val outcome = gameEngine.processStationCode(sessionId, rawCode, source)) {
                is ScanStationOutcome.Activated -> {
                    onTaskReadyToOpen(outcome.taskId)
                }
                is ScanStationOutcome.AlreadyInProgress -> {
                    showBanner(outcome.message)
                    onTaskReadyToOpen(outcome.taskId)
                }
                is ScanStationOutcome.AlreadyCompleted -> {
                    showBanner(outcome.message)
                    onTaskReadyToOpen(outcome.taskId)
                }
                is ScanStationOutcome.Rejected -> showBanner(outcome.message, isError = true)
            }
        }
    }

    fun submitAnswer(taskId: String, rawAnswer: String) {
        val sessionId = _uiState.value.activeSession?.id ?: return
        viewModelScope.launch {
            when (val result = gameEngine.submitAnswer(sessionId, taskId, rawAnswer)) {
                is QuestActionResult.AnswerAccepted -> showBanner(result.message)
                is QuestActionResult.AnswerRejected -> showBanner(result.message, isError = true)
                is QuestActionResult.ActionDenied -> showBanner(result.message, isError = true)
                else -> Unit
            }
        }
    }

    fun requestHint(taskId: String, hintIndex: Int) {
        val sessionId = _uiState.value.activeSession?.id ?: return
        viewModelScope.launch {
            when (val result = gameEngine.requestHint(sessionId, taskId, hintIndex)) {
                is QuestActionResult.HintRevealed -> {
                    _uiState.update {
                        it.copy(
                            lastRevealedHint = result.hintText,
                            bannerMessage = if (result.newlyUnlocked) {
                                "İpucu #$hintIndex açıldı (-10 puan)."
                            } else {
                                "İpucu #$hintIndex tekrar görüntülendi (ek ceza yok)."
                            },
                            isErrorBanner = false
                        )
                    }
                }
                is QuestActionResult.ActionDenied -> showBanner(result.message, isError = true)
                else -> Unit
            }
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    private fun showBanner(message: String, isError: Boolean = false) {
        _uiState.update { it.copy(bannerMessage = message, isErrorBanner = isError) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GameViewModel(
                scenarioRepository = container.scenarioRepository,
                progressRepository = container.progressRepository,
                gameEngine = container.gameEngine
            ) as T
        }
    }
}
