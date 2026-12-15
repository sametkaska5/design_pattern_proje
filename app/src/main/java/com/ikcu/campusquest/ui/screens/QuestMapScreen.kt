package com.ikcu.campusquest.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ikcu.campusquest.domain.composite.QuestTaskNode
import com.ikcu.campusquest.domain.model.QuestStatus
import com.ikcu.campusquest.ui.viewmodel.MainUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestMapScreen(
    uiState: MainUiState,
    onBackHome: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenTask: (String) -> Unit,
    onOpenJournal: () -> Unit,
    onOpenResults: () -> Unit
) {
    val scenario = uiState.activeScenario
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(scenario?.title ?: "Görev Haritası")
                        Text(
                            text = "Toplam Puan: ${uiState.totalScore} / ${scenario?.maxPossibleScore ?: 500}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackHome) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Geri",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenScanner,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = "QR Tara")
            }
        },
        bottomBar = {
            BottomAppBar {
                NavigationBarItem(
                    selected = false,
                    onClick = onOpenScanner,
                    icon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null) },
                    label = { Text("QR Tara") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onOpenJournal,
                    icon = { Icon(Icons.Default.Book, contentDescription = null) },
                    label = { Text("Günlük (${uiState.clues.size})") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onOpenResults,
                    icon = { Icon(Icons.Default.EmojiEvents, contentDescription = null) },
                    label = { Text("Sonuçlar") }
                )
            }
        }
    ) { padding ->
        if (scenario == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Aktif senaryo bulunamadı.")
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(scenario.groups, key = { it.id }) { group ->
                val completed = group.completedCount(uiState.progressMap)
                val total = group.totalTaskCount()
                val ratio = group.completionRatio(uiState.progressMap)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = group.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$completed / $total",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (group.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = group.description,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        group.children.filterIsInstance<QuestTaskNode>().forEach { taskNode ->
                            val task = taskNode.definition
                            val progress = uiState.progressMap[task.id]
                            val status = progress?.status ?: QuestStatus.LOCKED

                            val (statusText, statusColor, statusIcon) = when (status) {
                                QuestStatus.LOCKED -> Triple("Kilitli", Color.Gray, Icons.Default.Lock)
                                QuestStatus.READY -> Triple("Hazır (QR Bekliyor)", Color(0xFF0284C7), Icons.Default.RadioButtonUnchecked)
                                QuestStatus.IN_PROGRESS -> Triple("Devam Ediyor", Color(0xFFD97706), Icons.Default.PlayCircle)
                                QuestStatus.COMPLETED -> Triple("Tamamlandı (${progress?.earnedScore ?: 0}p)", Color(0xFF16A34A), Icons.Default.CheckCircle)
                            }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable { onOpenTask(task.id) },
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.background
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = statusIcon,
                                        contentDescription = statusText,
                                        tint = statusColor
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 12.dp)
                                    ) {
                                        Text(
                                            text = "${task.id}: ${task.title}",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "İstasyon: ${task.stationName}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        if (task.prerequisiteIds.isNotEmpty()) {
                                            Text(
                                                text = "Önkoşul: ${task.prerequisiteIds.joinToString(", ")}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.Gray
                                            )
                                        }
                                    }
                                    AssistChip(
                                        onClick = { onOpenTask(task.id) },
                                        label = { Text(statusText, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
