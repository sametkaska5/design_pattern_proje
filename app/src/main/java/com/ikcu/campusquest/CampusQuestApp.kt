package com.ikcu.campusquest

import android.app.Application
import com.ikcu.campusquest.data.local.AppDatabase
import com.ikcu.campusquest.data.repository.DefaultScenarioRepository
import com.ikcu.campusquest.data.repository.GameProgressRepository
import com.ikcu.campusquest.data.repository.RoomGameProgressRepository
import com.ikcu.campusquest.data.repository.ScenarioRepository
import com.ikcu.campusquest.domain.GameEngine
import com.ikcu.campusquest.domain.adapter.StationCodeAdapter
import com.ikcu.campusquest.domain.observer.GameEventPublisher

class AppContainer(application: Application) {
    private val database: AppDatabase by lazy { AppDatabase.getInstance(application) }

    val scenarioRepository: ScenarioRepository by lazy { DefaultScenarioRepository() }
    val progressRepository: GameProgressRepository by lazy {
        RoomGameProgressRepository(database.campusQuestDao())
    }
    val eventPublisher: GameEventPublisher by lazy { GameEventPublisher() }
    val stationCodeAdapter: StationCodeAdapter by lazy { StationCodeAdapter() }

    val gameEngine: GameEngine by lazy {
        GameEngine(
            scenarioRepository = scenarioRepository,
            progressRepository = progressRepository,
            stationCodePort = stationCodeAdapter,
            eventPublisher = eventPublisher
        )
    }
}

class CampusQuestApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
