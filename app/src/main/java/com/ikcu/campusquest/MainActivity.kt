package com.ikcu.campusquest

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ikcu.campusquest.ui.screens.ClueJournalScreen
import com.ikcu.campusquest.ui.screens.QrScannerScreen
import com.ikcu.campusquest.ui.screens.QuestDetailScreen
import com.ikcu.campusquest.ui.screens.QuestMapScreen
import com.ikcu.campusquest.ui.screens.ResultsHistoryScreen
import com.ikcu.campusquest.ui.screens.ScenarioHomeScreen
import com.ikcu.campusquest.ui.theme.CampusQuestTheme
import com.ikcu.campusquest.ui.viewmodel.GameViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appContainer = (application as CampusQuestApp).container
        setContent {
            CampusQuestTheme {
                val viewModel: GameViewModel = viewModel(
                    factory = GameViewModel.Factory(appContainer)
                )
                CampusQuestNavApp(viewModel)
            }
        }
    }
}

@Composable
private fun CampusQuestNavApp(viewModel: GameViewModel) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.bannerMessage) {
        val msg = uiState.bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = if (uiState.isErrorBanner) Color(0xFFB91C1C) else Color(0xFF1E293B),
                    contentColor = Color.White
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(navController = navController, startDestination = "home") {
                composable("home") {
                    ScenarioHomeScreen(
                        uiState = uiState,
                        onStartNewGame = { scenarioId ->
                            viewModel.startNewGame(scenarioId) {
                                navController.navigate("map")
                            }
                        },
                        onContinueActiveGame = {
                            navController.navigate("map")
                        },
                        onOpenHistory = {
                            navController.navigate("results")
                        }
                    )
                }

                composable("map") {
                    QuestMapScreen(
                        uiState = uiState,
                        onBackHome = { navController.popBackStack("home", inclusive = false) },
                        onOpenScanner = { navController.navigate("scanner") },
                        onOpenTask = { taskId -> navController.navigate("task/$taskId") },
                        onOpenJournal = { navController.navigate("journal") },
                        onOpenResults = { navController.navigate("results") }
                    )
                }

                composable("scanner") {
                    QrScannerScreen(
                        onBack = { navController.popBackStack() },
                        onCodeSubmitted = { code, source ->
                            viewModel.processStationCode(code, source) { taskId ->
                                navController.popBackStack()
                                navController.navigate("task/$taskId")
                            }
                        }
                    )
                }

                composable(
                    route = "task/{taskId}",
                    arguments = listOf(navArgument("taskId") { type = NavType.StringType })
                ) { entry ->
                    val taskId = entry.arguments?.getString("taskId") ?: return@composable
                    QuestDetailScreen(
                        taskId = taskId,
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenScanner = { navController.navigate("scanner") },
                        onSubmitAnswer = { answer -> viewModel.submitAnswer(taskId, answer) },
                        onRequestHint = { hintIndex -> viewModel.requestHint(taskId, hintIndex) }
                    )
                }

                composable("journal") {
                    ClueJournalScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("results") {
                    ResultsHistoryScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onResumeSession = { sessionId ->
                            viewModel.resumeSession(sessionId) {
                                navController.navigate("map") {
                                    popUpTo("home")
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
