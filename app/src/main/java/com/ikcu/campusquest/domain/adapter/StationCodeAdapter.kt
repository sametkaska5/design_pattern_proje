/** Adapter Pattern, farklı kaynaklardan gelen verilerin uygulamanın kullanabileceği ortak bir
 arayüze uyarlanmasını sağlar. burada qr kod ve elle yazma işlemi içn geçerli **/



package com.ikcu.campusquest.domain.adapter

/**
 * Giriş kaynağı: Kamera QR taraması veya manuel kod girişi.
 */
enum class InputSource {
    CAMERA_QR,
    MANUAL_ENTRY
}

/**
 * Doğrulanmış ve ayrıştırılmış istasyon kodu.
 */
data class ParsedStationCode(
    val scenarioId: String,
    val taskId: String,
    val canonicalCode: String,
    val source: InputSource
)

sealed interface StationCodeParseResult {
    data class Success(val parsed: ParsedStationCode) : StationCodeParseResult
    data class InvalidFormat(val reason: String) : StationCodeParseResult
}

/**
 * Adapter Tasarım Deseni:
 * Üçüncü taraf QR kütüphanesinin (ML Kit) ürettiği ham metni veya kullanıcının
 * elle girdiği kodu, uygulamanın ortak istasyon kodu arayüzüne uyarlar.
 */
interface StationCodePort {
    fun parse(rawInput: String, source: InputSource): StationCodeParseResult
}

class StationCodeAdapter : StationCodePort {
    override fun parse(rawInput: String, source: InputSource): StationCodeParseResult {
        val normalized = rawInput.trim().uppercase()
        if (normalized.isEmpty()) {
            return StationCodeParseResult.InvalidFormat("İstasyon kodu boş olamaz.")
        }

        // Beklenen biçim: CQ:<SCENARIO_ID>:<TASK_ID> (ör. CQ:MAIN:T1)
        val parts = normalized.split(":")
        if (parts.size != 3 || parts[0] != "CQ" || parts[1].isBlank() || parts[2].isBlank()) {
            return StationCodeParseResult.InvalidFormat(
                "Hatalı kod biçimi ('$rawInput'). Beklenen biçim: CQ:SENARYO:GÖREV (ör. CQ:MAIN:T1)."
            )
        }

        return StationCodeParseResult.Success(
            ParsedStationCode(
                scenarioId = parts[1],
                taskId = parts[2],
                canonicalCode = normalized,
                source = source
            )
        )
    }
}
