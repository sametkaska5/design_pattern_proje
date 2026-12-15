# Tasarım Dokümanı — Kampüs Görev Avı (Campus Quest)

**Ders:** Tasarım Desenleri (2026) — Vize Ödevi  
**Proje Türü:** Bireysel  
**Platform:** Android (Kotlin, Jetpack Compose, Room SQLite, CameraX + ML Kit)

---

## 1. Mimari Tasarım (MVVM)

Uygulama, sunum katmanını iş kurallarından ve kalıcı veri erişiminden tamamen ayırmak amacıyla **MVVM (Model-View-ViewModel)** mimarisiyle tasarlanmıştır:

- **View (UI Katmanı — `ui/screens/*.kt`):** Jetpack Compose ekranları (`ScenarioHomeScreen`, `QuestMapScreen`, `QrScannerScreen`, `QuestDetailScreen`, `ClueJournalScreen`, `ResultsHistoryScreen`) yalnızca `MainUiState` durumunu gözlemler ve kullanıcı etkileşimlerini `GameViewModel`'e iletir. İş kuralı barındırmaz.
- **ViewModel (`ui/viewmodel/GameViewModel.kt`):** UI durumunu `StateFlow<MainUiState>` olarak yönetir, `GameEngine` ile konuşur ve `GameEventObserver` arayüzünü uygulayarak oyun olaylarını kullanıcı bildirimlerine dönüştürür.
- **Domain Katmanı (`domain/*.kt`):** `GameEngine`, tasarım desenleri (`Builder`, `Composite`, `Adapter`, `State`, `Observer`, `Strategy`) ve saf iş kurallarını içerir. Android SDK veya Room sınıflarına doğrudan bağımlılığı yoktur.
- **Data Katmanı (`data/local/*.kt`, `data/repository/*.kt`):** Room (SQLite) veritabanı ve `Repository` implementasyonları yer alır.

---

## 2. Veri Modeli (Room / SQLite)

Kalıcı depolama üç ilişkisel tablo üzerinden sağlanır:
1. **`sessions` (`SessionEntity`):** `id` (PK), `scenarioId`, `scenarioTitle`, `startedAtMillis`, `completedAtMillis`, `isActive`.
2. **`task_progress` (`TaskProgressEntity`):** `(sessionId, questId)` (Composite PK, `sessions.id` üzerine CASCADE FK), `status` (`LOCKED | READY | IN_PROGRESS | COMPLETED`), `wrongAttempts`, `openedHintsCsv`, `earnedScore`, `completedAtMillis`.
3. **`clue_journal` (`ClueJournalEntity`):** `id` (PK), `sessionId` (CASCADE FK), `questId`, `questTitle`, `stationName`, `clueText`, `timestampMillis`.

Görevin tamamlanması, puanın kaydedilmesi, kilidi açılan sonraki görevlerin `READY` yapılması ve ipucu günlüğü kaydı `@Transaction` (`completeTaskAtomically`) içinde **atomik** olarak gerçekleştirilir.

---

## 3. Uygulanan Tasarım Desenleri ve Gerekçeleri

### 3.1. Repository Deseni (`GameProgressRepository`, `ScenarioRepository`)
- **Problem:** Oyun motorunun ve ViewModel'in doğrudan SQLite/Room DAO detaylarına bağımlı olması test edilebilirliği ve veri kaynağı değişimini zorlaştırır.
- **Sınıflar ve Arayüzler:** `GameProgressRepository` (arayüz), `RoomGameProgressRepository` (Room/SQLite uygulaması), `ScenarioRepository` (arayüz), `DefaultScenarioRepository`, `CampusQuestDao`.
- **Çözüm ve Gerekçe:** `GameProgressRepository` arayüzü kalıcı oturum, görev ilerlemesi ve ipucu günlüğü işlemlerini soyutlar. Üretimde `RoomGameProgressRepository`, birim testlerinde ise `InMemoryProgressRepository` kullanılır.
- **Çalışan Kullanım Senaryosu:** `GameEngine.submitAnswer()` doğru cevabı onayladığında doğrudan DAO çağırmaz; `progressRepository.completeTaskAtomically(...)` metodunu çağırır. Bu sayede aynı `GameEngine` kodu hem Android cihazda SQLite'a yazar hem de JUnit testlerinde bellek içi depoda çalışır.

### 3.2. Builder Deseni — Oluşturucu (`ScenarioBuilder`)
- **Problem:** Senaryolar; gruplar, görevler ve karmaşık önkoşul grafları içerir. Hatalı tanımlanmış (yinelenen ID, var olmayan önkoşul, döngüsel bağımlılık) bir senaryonun oyun sırasında çökmesine veya kilitlenmesine yol açılmamalıdır.
- **Sınıflar ve Arayüzler:** `ScenarioBuilder`, `Scenario`, `ScenarioValidationException`, `QuestDefinition`.
- **Çözüm ve Gerekçe:** `ScenarioBuilder`, senaryoyu adım adım oluşturur ve `build()` aşamasında tüm yapısal doğrulamaları (DFS ile döngü tespiti dahil) yapar; hatalı durumlarda `ScenarioValidationException` fırlatır.
- **Çalışan Kullanım Senaryosu:** `DefaultScenarioRepository.buildMainCampusScenario()` içinde `ScenarioBuilder().setId("MAIN").addGroup("G1", ...).addTask(t1)...build()` zinciriyle 5 görev ve 2 grup kurulur. Eğer `T1 -> T2 -> T1` gibi döngüsel bir önkoşul eklenirse `build()` aşamasında DFS bunu yakalar ve senaryo oluşturulmadan reddedilir.

### 3.3. Composite Deseni — Yapısal (`QuestComponent`, `QuestTaskNode`, `QuestGroupNode`)
- **Problem:** Görevler adlandırılmış gruplar altında toplanmalı ve grup tamamlanma oranı içerdiği görevlerden hesaplanmalıdır; ancak grup üyeliği görev önkoşullarından bağımsız olmalıdır.
- **Sınıflar ve Arayüzler:** `QuestComponent` (arayüz), `QuestTaskNode` (yaprak), `QuestGroupNode` (bileşik düğüm).
- **Çözüm ve Gerekçe:** `QuestComponent` arayüzü altında tekil görevler (`QuestTaskNode`) ve görev grupları (`QuestGroupNode`) aynı `totalTaskCount()`, `completedCount()` ve `completionRatio()` sözleşmesini uygular.
- **Çalışan Kullanım Senaryosu:** `QuestMapScreen`, `scenario.groups` listesindeki her `QuestGroupNode` için `group.completionRatio(progressMap)` çağırarak ilerleme çubuğunu çizer. `G1` (`T1`, `T2`, `T3`) %100 tamamlandığında bile `G2` içindeki görevlerin açılıp açılmaması grup üyeliğine değil, yalnızca görev önkoşullarına (`T2` ve `T3` tamamlandı mı?) bağlıdır.

### 3.4. Adapter Deseni — Yapısal (`StationCodePort`, `StationCodeAdapter`)
- **Problem:** ML Kit barkod tarayıcıdan gelen ham metin ile kullanıcının elle girdiği kodu farklı kaynaklardan gelse de aynı biçimlendirme ve doğrulama iş akışından geçmelidir.
- **Sınıflar ve Arayüzler:** `StationCodePort` (hedef arayüz), `StationCodeAdapter` (uyarlayıcı), `ParsedStationCode`, `StationCodeParseResult`, `InputSource`.
- **Çözüm ve Gerekçe:** `StationCodeAdapter`, `StationCodePort` arayüzünü uygulayarak hem `CAMERA_QR` hem `MANUAL_ENTRY` girdilerini ortak `ParsedStationCode` modeline uyarlar.
- **Çalışan Kullanım Senaryosu:** `QrScannerScreen` üzerinden kamera ile `"  cq:main:t2  "` okutulduğunda veya elle girildiğinde `StationCodeAdapter.parse(...)` girdiyi temizleyip büyük harfe çevirir, `CQ:MAIN:T2` biçimini doğrular ve `ParsedStationCode(scenarioId="MAIN", taskId="T2")` döndürür; geçersiz bir kodda ise `InvalidFormat` döndürerek puanı ve ilerlemeyi korur.

### 3.5. State Deseni — Davranışsal (`QuestState` ve alt durumlar)
- **Problem:** Bir görevin `Kilitli`, `Hazır`, `Devam Ediyor` ve `Tamamlandı` durumlarında izin verilen işlemler (tarama, cevap gönderme, ipucu isteme) keskin kurallara bağlıdır. Büyük `if/when` blokları yerine her durumun kendi davranışını kapsüllemesi gerekir.
- **Sınıflar ve Arayüzler:** `QuestState` (arayüz), `LockedState`, `ReadyState`, `InProgressState`, `CompletedState`, `QuestStateFactory`, `QuestStateContext`, `QuestActionResult`.
- **Çözüm ve Gerekçe:** Her durum kendi sınıfında izin verilen eylemleri uygular; örneğin `LockedState` her eylemi reddeder, `CompletedState` ise tekrar puan/ödül verilmesini engeller.
- **Çalışan Kullanım Senaryosu:** Oyuncu `T4` kilitliyken (`LockedState`) QR kodunu okutursa `LockedState.scanStationCode()` metodu karşılanmamış önkoşulları (`T2, T3`) belirten `ActionDenied` döndürür. `T2` ve `T3` bitip `T4` `ReadyState` olduğunda aynı tarama `Started` döndürerek görevi `InProgressState`'e geçirir.

### 3.6. Observer Deseni — Davranışsal (`GameEventPublisher`, `GameEventObserver`)
- **Problem:** Görev başlatma, tamamlama veya ipucu açma olaylarından sonra UI bildirimleri ve dinleyiciler güncellenmelidir; ancak bu bildirimler yalnızca başarılı veritabanı kaydından sonra tetiklenmelidir.
- **Sınıflar ve Arayüzler:** `GameEventPublisher` (yayımcı), `GameEventObserver` (abone arayüzü), `GameEvent` (`TaskStarted`, `TaskCompleted`, `HintUnlocked`, `ScenarioCompleted`), `GameViewModel` (abone).
- **Çözüm ve Gerekçe:** `GameEngine`, atomik DB işlemi tamamlandıktan sonra `GameEventPublisher.publish(...)` çağırır. `GameViewModel` abone olarak kullanıcıya anlık geri bildirim gösterir; aboneler bağımsız olarak puan hesaplamaz veya eklemez.
- **Çalışan Kullanım Senaryosu:** `T1` doğru cevaplandığında `GameEngine`, önce `completeTaskAtomically()` ile Room kaydını bitirir, ardından `GameEvent.TaskCompleted` olayını yayımlar. `GameViewModel.onGameEvent()` bu olayı yakalayıp Snackbar bildirimi gösterir.

### 3.7. Strategy Deseni — Davranışsal (`ScoringStrategy`, `AnswerValidationStrategy`)
- **Problem:** Puanlama formülü ve cevap doğrulama mantığı görev etkinleştirme/durum yönetiminden bağımsız olarak değiştirilebilmelidir.
- **Sınıflar ve Arayüzler:**
  - Puanlama: `ScoringStrategy` (arayüz), `StandardScoringStrategy`, `LenientScoringStrategy`.
  - Doğrulama: `AnswerValidationStrategy` (arayüz), `MultipleChoiceValidationStrategy`, `NumericValidationStrategy`, `ShortTextValidationStrategy`, `AnswerValidatorRegistry`.
- **Çözüm ve Gerekçe:**
  - `ScoringStrategy`: Bireysel zorunlu politika `StandardScoringStrategy` ($\max(0, 100 - 10H - 5W)$) varsayılan olarak kullanılır; `LenientScoringStrategy` alternatif olarak hazırdır.
  - `AnswerValidationStrategy`: Cevap türüne göre `AnswerValidatorRegistry` üzerinden uygun doğrulayıcı seçilir.
- **Çalışan Kullanım Senaryosu:** `T3` görevi `NUMERIC` türünde olduğu için `NumericValidationStrategy` seçilir; kullanıcının `" 32,0 "` girdisi normalize edilerek `32.0` ile karşılaştırılır ve `StandardScoringStrategy.calculateScore(H=1, W=2)` çağrısıyla `80` puan hesaplanır.

---

## 4. Önemli Oyun ve Doğrulama Kuralları

- **Cevap Doğrulama ve Büyük/Küçük Harf Politikası:**
  - **Çoktan Seçmeli (`MULTIPLE_CHOICE`):** Baş ve son boşluklar yoksayılır (`trim()`), büyük/küçük harf duyarsız (`ignoreCase = true`) karşılaştırılır.
  - **Kısa Metin (`SHORT_TEXT`):** Baş ve son boşluklar yoksayılır, ardışık boşluklar tek boşluğa indirgenir. Ana senaryodaki `T2` ve `T4` görevleri `caseSensitive = false` (büyük/küçük harf duyarsız) olarak yapılandırılmıştır; `QuestDefinition.caseSensitive = true` ile görev bazında duyarlılık açılabilir.
  - **Sayısal Cevap (`NUMERIC`):** Baş ve son boşluklar yoksayılır, virgül (`,`) ondalık ayırıcısı noktaya (`.`) dönüştürülür. Sayısal tolerans varsayılan olarak `0.0` (tam sayısal eşitlik; ör. `32` ve `32.0` eşit kabul edilir) olarak ayarlanmıştır; `QuestDefinition.numericTolerance` ile görev bazında tolerans aralığı tanımlanabilir.
- **QR Kod Politikası:** QR kodları yalnızca `CQ:<SENARYO>:<GÖREV>` biçiminde istasyon kimliği taşır, doğru cevabı içermez. Geçersiz veya farklı senaryoya ait kodlar ilerlemeyi ve `wrongAttempts` sayacını değiştirmez.
- **İpucu ve Puanlama Politikası:** İpuçları yalnızca `IN_PROGRESS` durumunda açılabilir (en fazla 2 ipucu). Aynı ipucunun tekrar görüntülenmesi ek ceza (`H`) oluşturmaz. Puanlama $\max(0, 100 - 10H - 5W)$ formülüyle hesaplanır ve her oturumda her görev için yalnızca bir kez verilir.

---

## 5. Genişletilebilirlik

- **Yeni Görev Türü Ekleme:** `AnswerType` enum'ına yeni tür eklenir, `AnswerValidationStrategy` arayüzünü uygulayan yeni bir sınıf yazılır ve `AnswerValidatorRegistry` haritasına kaydedilir. Mevcut `GameEngine` ve `State` sınıflarında değişiklik gerekmez.
- **Yeni Giriş Yöntemi Ekleme (ör. NFC):** `InputSource` enum'ına yeni kaynak eklenir ve `StationCodePort` üzerinden `GameEngine.processStationCode(...)` çağrılır.
- **Yeni Puanlama Kuralı Ekleme:** `ScoringStrategy` arayüzünü uygulayan yeni bir sınıf yazılıp `GameEngine.scoringStrategy` özelliğine atanır.

---

## 6. Bilinen Sınırlılıklar
- Uygulama çevrimdışı tek oyunculu yerel profil için tasarlanmıştır; çevrimiçi liderlik tablosu bulunmamaktadır.
- Android Emülatör üzerinde kamera donanımı bulunmadığında QR tarama ekranındaki **Manuel İstasyon Kodu Girişi** kullanılmalıdır.

---

## 7. UML Diyagramları

### 7.1. UML Sınıf Diyagramı (Çekirdek Domain ve Desenler)

```mermaid
classDiagram
    class GameEngine {
        -scenarioRepository: ScenarioRepository
        -progressRepository: GameProgressRepository
        -stationCodePort: StationCodePort
        +eventPublisher: GameEventPublisher
        +scoringStrategy: ScoringStrategy
        +processStationCode(sessionId, rawCode, source)
        +submitAnswer(sessionId, taskId, rawAnswer)
        +requestHint(sessionId, taskId, hintIndex)
    }

    class ScenarioBuilder {
        +setId(id)
        +setTitle(title)
        +addGroup(id, title, desc)
        +addTask(task)
        +build(): Scenario
    }

    class QuestComponent {
        <<interface>>
        +totalTaskCount(): Int
        +completedCount(map): Int
        +completionRatio(map): Float
    }
    class QuestGroupNode {
        -children: List~QuestComponent~
        +addChild(c)
    }
    class QuestTaskNode {
        +definition: QuestDefinition
    }
    QuestComponent <|.. QuestGroupNode
    QuestComponent <|.. QuestTaskNode
    QuestGroupNode o-- QuestComponent

    class QuestState {
        <<interface>>
        +scanStationCode(ctx)
        +submitAnswer(ctx, rawAnswer)
        +requestHint(ctx, hintIndex)
    }
    class LockedState
    class ReadyState
    class InProgressState
    class CompletedState
    QuestState <|.. LockedState
    QuestState <|.. ReadyState
    QuestState <|.. InProgressState
    QuestState <|.. CompletedState

    class ScoringStrategy {
        <<interface>>
        +calculateScore(H, W): Int
    }
    class StandardScoringStrategy
    ScoringStrategy <|.. StandardScoringStrategy

    class StationCodePort {
        <<interface>>
        +parse(rawInput, source)
    }
    class StationCodeAdapter
    StationCodePort <|.. StationCodeAdapter

    class GameEventPublisher {
        +subscribe(observer)
        +publish(event)
    }
    class GameProgressRepository {
        <<interface>>
        +startNewSession(scenario)
        +completeTaskAtomically(...)
    }

    GameEngine --> StationCodePort
    GameEngine --> GameEventPublisher
    GameEngine --> ScoringStrategy
    GameEngine --> GameProgressRepository
    GameEngine ..> QuestState
    ScenarioBuilder ..> QuestGroupNode
```

### 7.2. UML Durum Diyagramı (Görev Yaşam Döngüsü)

```mermaid
stateDiagram-v2
    [*] --> LOCKED: Önkoşullar tamamlanmadı
    [*] --> READY: Önkoşul yok
    LOCKED --> READY: Tüm önkoşullar COMPLETED olduğunda
    READY --> IN_PROGRESS: Geçerli QR / İstasyon kodu tarandı
    IN_PROGRESS --> IN_PROGRESS: Yanlış cevap (wrongAttempts++) / İpucu açıldı
    IN_PROGRESS --> COMPLETED: Doğru cevap + Atomik DB kaydı
    COMPLETED --> COMPLETED: Tekrar tarama/cevap (Ödül verilmez)
```

### 7.3. UML Sıralama Diyagramı (Doğru Cevap Gönderimi)

```mermaid
sequenceDiagram
    actor Oyuncu
    participant UI as QuestDetailScreen
    participant VM as GameViewModel
    participant Engine as GameEngine
    participant State as InProgressState
    participant Repo as RoomGameProgressRepository
    participant Bus as GameEventPublisher

    Oyuncu->>UI: Cevabı Gönder
    UI->>VM: submitAnswer(taskId, answer)
    VM->>Engine: submitAnswer(sessionId, taskId, answer)
    Engine->>State: submitAnswer(context, answer)
    State-->>Engine: AnswerAccepted(updatedProgress, score)
    Engine->>Repo: completeTaskAtomically(...)
    Repo-->>Engine: Kayıt Başarılı
    Engine->>Bus: publish(TaskCompleted)
    Bus-->>VM: onGameEvent(TaskCompleted)
    VM-->>UI: Banner & Güncel StateFlow
```
