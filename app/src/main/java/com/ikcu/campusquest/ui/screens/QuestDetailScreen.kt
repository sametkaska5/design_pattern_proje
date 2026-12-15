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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ikcu.campusquest.domain.model.AnswerType
import com.ikcu.campusquest.domain.model.QuestStatus
import com.ikcu.campusquest.ui.viewmodel.MainUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestDetailScreen(
    taskId: String,
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenScanner: () -> Unit,
    onSubmitAnswer: (String) -> Unit,
    onRequestHint: (Int) -> Unit
) {
    val task = uiState.activeScenario?.tasksById?.get(taskId)
    val progress = uiState.progressMap[taskId]
    var answerInput by remember(taskId) { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(task?.let { "${it.id} - ${it.title}" } ?: "Görev Detayı") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
        }
    ) { padding ->
        if (task == null || progress == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Görev bilgisi yüklenemedi.")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "İstasyon: ${task.stationName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Durum: ${statusLabel(progress.status)}",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Yanlış Deneme: ${progress.wrongAttempts} • Kullanılan İpucu: ${progress.openedHintIndices.size}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            when (progress.status) {
                QuestStatus.LOCKED -> {
                    val unmet = task.prerequisiteIds.filter {
                        uiState.progressMap[it]?.status != QuestStatus.COMPLETED
                    }
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Bu Görev Kilitli",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Karşılanmamış önkoşullar: ${unmet.joinToString(", ")}. " +
                                    "Önce bu görevleri tamamlamalısınız.",
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                QuestStatus.READY -> {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "İstasyon QR Taraması Bekleniyor",
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tüm önkoşullar sağlandı. Bulmacayı görmek ve cevaplamak için " +
                                    "${task.stationName} istasyonunun QR kodunu tarayın veya kodunu girin."
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onOpenScanner,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                                Text("  QR Tarama / Kod Girişi Aç")
                            }
                        }
                    }
                }

                QuestStatus.IN_PROGRESS -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Bulmaca",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = task.puzzlePrompt)
                            Spacer(modifier = Modifier.height(14.dp))

                            when (task.answerType) {
                                AnswerType.MULTIPLE_CHOICE -> {
                                    task.choices.forEach { choice ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { answerInput = choice }
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = answerInput == choice,
                                                onClick = { answerInput = choice }
                                            )
                                            Text(text = choice)
                                        }
                                    }
                                }
                                AnswerType.NUMERIC -> {
                                    OutlinedTextField(
                                        value = answerInput,
                                        onValueChange = { answerInput = it },
                                        label = { Text("Sayısal Cevap") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                AnswerType.SHORT_TEXT -> {
                                    OutlinedTextField(
                                        value = answerInput,
                                        onValueChange = { answerInput = it },
                                        label = { Text("Cevap (Büyük/küçük harf duyarsız)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { onSubmitAnswer(answerInput) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Cevabı Gönder")
                            }
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "İpuçları",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            task.hints.forEach { hint ->
                                val isOpened = progress.openedHintIndices.contains(hint.index)
                                if (isOpened) {
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "İpucu #${hint.index} (Açıldı - Tekrar bakmak ücretsiz)",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(text = hint.text)
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onRequestHint(hint.index) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Lightbulb, contentDescription = null)
                                        Text("  İpucu #${hint.index} Aç (-10 Puan)")
                                    }
                                }
                            }
                        }
                    }
                }

                QuestStatus.COMPLETED -> {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFFDCFCE7)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Görev Tamamlandı!",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF166534)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Kazanılan Puan: ${progress.earnedScore} / 100",
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF166534)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Keşfedilen İpucu Parçası:",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = task.discoveredClue,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun statusLabel(status: QuestStatus): String = when (status) {
    QuestStatus.LOCKED -> "Kilitli"
    QuestStatus.READY -> "Hazır"
    QuestStatus.IN_PROGRESS -> "Devam Ediyor"
    QuestStatus.COMPLETED -> "Tamamlandı"
}
