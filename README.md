# Kampüs Görev Avı (Campus Quest) — Tasarım Desenleri Vize Projesi

İzmir Katip Çelebi Üniversitesi — Tasarım Desenleri (2026) dersi kapsamında **bireysel** olarak geliştirilen Android (Kotlin + Jetpack Compose) mobil keşif oyunu.

## Teknoloji Yığını
- **Dil:** Kotlin 2.1.10 (JVM 17)
- **Platform:** Android (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 36`)
- **Arayüz:** Jetpack Compose (Material 3) + Navigation Compose
- **Mimari:** MVVM (`GameViewModel` + `StateFlow`)
- **Kalıcı Veritabanı:** Room (SQLite) + KSP
- **QR Tarama:** CameraX (`1.4.1`) + Google ML Kit Barcode Scanning (`17.3.0`) + Manuel Kod Girişi desteği

## Uygulanan Tasarım Desenleri
1. **Mimari:** MVVM (`MainActivity` / Compose Ekranları ↔ `GameViewModel` ↔ `GameEngine` ↔ `Repository`)
2. **Veri Erişimi:** Repository (`GameProgressRepository`, `RoomGameProgressRepository`, `ScenarioRepository`)
3. **Oluşturucu (Creational):** Builder (`ScenarioBuilder` — DAG döngü kontrolü, yinelenen ID ve eksik önkoşul doğrulaması)
4. **Yapısal (Structural):**
   - Composite (`QuestComponent`, `QuestTaskNode`, `QuestGroupNode`)
   - Adapter (`StationCodePort`, `StationCodeAdapter` — kamera QR ve manuel girişi birleştirir)
5. **Davranışsal (Behavioral):**
   - State (`QuestState`: `LockedState`, `ReadyState`, `InProgressState`, `CompletedState`)
   - Observer (`GameEventPublisher`, `GameEventObserver`, `GameEvent`)
   - Strategy (`ScoringStrategy`: `StandardScoringStrategy` / `LenientScoringStrategy`; `AnswerValidationStrategy`: `MultipleChoiceValidationStrategy`, `NumericValidationStrategy`, `ShortTextValidationStrategy`)

## Kurulum ve Çalıştırma
1. Projeyi Android Studio (Meerkat veya üzeri, JDK 17+) ile `C:\projeler\dp_odev` dizininden açın.
2. Gradle senkronizasyonunun tamamlanmasını bekleyin.
3. Android Emulator veya fiziksel bir Android cihaz (API 26+) seçip **Run** (`app`) ile çalıştırın.
4. Emülatörde kamera yoksa QR Tarama ekranındaki **Manuel İstasyon Kodu Girişi** alanına `CQ:MAIN:T1` .. `CQ:MAIN:T5` kodlarını girerek tüm akışı test edebilirsiniz.

### Komut Satırı ile Test ve Derleme
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```
Debug APK çıktısı: `app/build/outputs/apk/debug/app-debug.apk`

## Dokümantasyon ve Gösterim Materyalleri
- [Tasarım Dokümanı](docs/Tasarim_Dokumani.md) (PDF'e dönüştürülmeye hazır, UML Sınıf + Durum + Sıralama diyagramları içerir)
- [Gösterim Materyali ve Cevap Anahtarı](docs/Gosterim_Materyali_ve_Cevap_Anahtari.md)

## Yapay Zeka Kullanımı ve Kaynakça
- Proje mimarisinin iskeleti, birim test şablonları ve dokümantasyon düzenlemesi sırasında yapay zeka asistanından destek alınmıştır; tüm iş kuralları, tasarım desenleri ve kod yapısı gözden geçirilip test edilmiştir.
- Kaynaklar:
  - Gamma et al., *Design Patterns: Elements of Reusable Object-Oriented Software* (1995)
  - Freeman et al., *Head First Design Patterns* (2004)
  - Refactoring.Guru — Design Patterns (https://refactoring.guru/)
  - Android Developers — Room, CameraX, Jetpack Compose & ML Kit Barcode Scanning resmi belgeleri
