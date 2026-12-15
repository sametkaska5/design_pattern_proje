package com.ikcu.campusquest.data.repository

import com.ikcu.campusquest.domain.builder.Scenario
import com.ikcu.campusquest.domain.builder.ScenarioBuilder
import com.ikcu.campusquest.domain.model.AnswerType
import com.ikcu.campusquest.domain.model.HintItem
import com.ikcu.campusquest.domain.model.QuestDefinition

/**
 * Senaryo verilerini sağlayan Repository.
 * Senaryoları ScenarioBuilder aracılığıyla oluşturup doğrular.
 */
interface ScenarioRepository {
    fun getAllScenarios(): List<Scenario>
    fun getScenarioById(id: String): Scenario?
}

class DefaultScenarioRepository : ScenarioRepository {

    private val scenarios: List<Scenario> by lazy {
        listOf(buildMainCampusScenario())
    }

    override fun getAllScenarios(): List<Scenario> = scenarios

    override fun getScenarioById(id: String): Scenario? =
        scenarios.find { it.id.equals(id, ignoreCase = true) }

    private fun buildMainCampusScenario(): Scenario {
        return ScenarioBuilder()
            .setId("MAIN")
            .setTitle("Kayıp Araştırma Dosyası")
            .setDescription(
                "İKÇÜ kampüsündeki beş istasyonu keşfedin, birbirinden bağımsız ipuçlarını toplayın, " +
                    "kilitli kutuyu açın ve kayıp araştırma dosyasını güvenli arşivden kurtarın."
            )
            .addGroup(
                id = "G1",
                title = "Bölüm 1: Kampüs Keşfi ve İpuçları",
                description = "Başlangıç notunu çözün, ardından Kütüphane ve Laboratuvar'daki kod parçalarını toplayın."
            )
            .addGroup(
                id = "G2",
                title = "Bölüm 2: Arşiv Kilidi ve Final",
                description = "Toplanan iki parçayı birleştirin ve güvenli arşivdeki son şifreyi çözün."
            )
            .addTask(
                QuestDefinition(
                    id = "T1",
                    title = "Başlangıç Notu",
                    stationName = "Araştırma Ofisi",
                    stationCode = "CQ:MAIN:T1",
                    puzzlePrompt = "İstanbul hangi yılda fethedilmiştir?",
                    answerType = AnswerType.MULTIPLE_CHOICE,
                    choices = listOf(
                        "1071",
                        "1299",
                        "1453",
                        "1517"
                    ),
                    correctAnswer = "1453",
                    hints = listOf(
                        HintItem(1, "İstanbul'un fethi, Orta Çağ'ın sonu ve Yeni Çağ'ın başlangıcı olarak kabul edilir."),
                        HintItem(2, "İstanbul, Fatih Sultan Mehmet tarafından 15. yüzyılın ortasında fethedilmiştir.")
                    ),
                    discoveredClue = "İpucu 1: Kütüphane (T2) ve Laboratuvar (T3) istasyonlarından iki kod parçası toplanmalı.",
                    prerequisiteIds = emptyList(),
                    groupId = "G1"
                )
            )
            .addTask(
                QuestDefinition(
                    id = "T2",
                    title = "Coğrafya Sorusu",
                    stationName = "Kütüphane",
                    stationCode = "CQ:MAIN:T2",
                    puzzlePrompt = "Dünyanın en uzun nehri hangisidir?",
                    answerType = AnswerType.SHORT_TEXT,
                    correctAnswer = "NIL",
                    caseSensitive = false,
                    hints = listOf(
                        HintItem(1, "Bu nehir Afrika kıtasındadır ve Akdeniz'e dökülür."),
                        HintItem(2, "Mısır'dan geçen bu nehrin adı 3 harflidir ve 'N' ile başlar.")
                    ),
                    discoveredClue = "İlk Kod Parçası (T2): NIL",
                    prerequisiteIds = listOf("T1"),
                    groupId = "G1"
                )
            )
            .addTask(
                QuestDefinition(
                    id = "T3",
                    title = "Ayrık Matematik Sorusu",
                    stationName = "Laboratuvar",
                    stationCode = "CQ:MAIN:T3",
                    puzzlePrompt = "A = {a, b, c, d, e} kümesinin kaç tane alt kümesi vardır? " +
                        "(Boş küme ve kümenin kendisi de dahil.)",
                    answerType = AnswerType.NUMERIC,
                    correctAnswer = "32",
                    numericTolerance = 0.0,
                    hints = listOf(
                        HintItem(1, "n elemanlı bir kümenin alt küme sayısı 2ⁿ formülüyle bulunur."),
                        HintItem(2, "A kümesi 5 elemanlıdır; 2⁵ = 2 x 2 x 2 x 2 x 2 işlemini yapın.")
                    ),
                    discoveredClue = "İkinci Kod Parçası (T3): 32",
                    prerequisiteIds = listOf("T1"),
                    groupId = "G1"
                )
            )
            .addTask(
                QuestDefinition(
                    id = "T4",
                    title = "Kilitli Kutu",
                    stationName = "Öğrenci Merkezi",
                    stationCode = "CQ:MAIN:T4",
                    puzzlePrompt = "Kilitli kutuyu açmak için Kütüphane'den (T2) ve Laboratuvar'dan (T3) elde ettiğiniz " +
                        "iki kod parçasını aralarına tire (-) koyarak birleştirin (Örnek biçim: PARCA1-PARCA2).",
                    answerType = AnswerType.SHORT_TEXT,
                    correctAnswer = "NIL-32",
                    caseSensitive = false,
                    hints = listOf(
                        HintItem(1, "İpucu Günlüğü'nüzden T2 ve T3 istasyonlarında keşfettiğiniz parçalara bakın."),
                        HintItem(2, "İlk parça NIL, ikinci parça 32'dir; aralarına '-' koyarak yazın.")
                    ),
                    discoveredClue = "Kutu Açıldı! Son formül: 32 sayısının rakamları toplamını 3 ile çarpıp 15 ekleyin.",
                    prerequisiteIds = listOf("T2", "T3"),
                    groupId = "G2"
                )
            )
            .addTask(
                QuestDefinition(
                    id = "T5",
                    title = "Son Arşiv Anahtarı",
                    stationName = "Güvenli Arşiv",
                    stationCode = "CQ:MAIN:T5",
                    puzzlePrompt = "Güvenli arşivi açmak için Öğrenci Merkezi'ndeki kutudan çıkan formülü hesaplayın: " +
                        "32 sayısının rakamları toplamını 3 ile çarpıp 15 ekleyin.",
                    answerType = AnswerType.NUMERIC,
                    correctAnswer = "30",
                    numericTolerance = 0.0,
                    hints = listOf(
                        HintItem(1, "32 sayısının rakamları toplamı 3 + 2 = 5'tir."),
                        HintItem(2, "5 x 3 = 15; üzerine 15 eklerseniz son şifreyi bulursunuz.")
                    ),
                    discoveredClue = "TEBRİKLER! Kayıp Araştırma Dosyası güvenli arşivden başarıyla kurtarıldı.",
                    prerequisiteIds = listOf("T4"),
                    groupId = "G2"
                )
            )
            .build()
    }
}
