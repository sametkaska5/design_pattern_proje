# Gösterim Materyali ve Öğretim Elemanı Cevap Anahtarı

## Senaryo: Kayıp Araştırma Dosyası (`MAIN`)

- **Grup 1 (`G1`):** Bölüm 1: Kampüs Keşfi ve İpuçları (`T1`, `T2`, `T3`)
- **Grup 2 (`G2`):** Bölüm 2: Arşiv Kilidi ve Final (`T4`, `T5`)

### İstasyon Kodları (QR İçerikleri) ve Cevap Anahtarı

> [!NOTE]
> Hiçbir QR kodu doğru cevabı içermez; yalnızca `CQ:<SENARYO>:<GÖREV>` biçiminde istasyon kimliği taşır.

| Görev | İstasyon | QR / Manuel Kodu | Önkoşul | Cevap Türü | Doğru Cevap | İpucu 1 | İpucu 2 | Keşfedilen İpucu Parçası |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **T1** | Araştırma Ofisi | `CQ:MAIN:T1` | Yok | Çoktan Seçmeli (Genel Kültür: İstanbul hangi yılda fethedilmiştir?) | `1453` | İstanbul'un fethi, Orta Çağ'ın sonu ve Yeni Çağ'ın başlangıcı olarak kabul edilir. | İstanbul, Fatih Sultan Mehmet tarafından 15. yüzyılın ortasında fethedilmiştir. | Not: Kütüphane (T2) ve Laboratuvar (T3) istasyonlarından iki kod parçası toplanmalı. |
| **T2** | Kütüphane | `CQ:MAIN:T2` | `T1` | Kısa Metin (Case-insensitive) | `NIL` (Soru: Dünyanın en uzun nehri hangisidir?) | Bu nehir Afrika kıtasındadır ve Akdeniz'e dökülür. | Mısır'dan geçen bu nehrin adı 3 harflidir ve 'N' ile başlar. | İlk Kod Parçası (T2): `NIL` |
| **T3** | Laboratuvar | `CQ:MAIN:T3` | `T1` | Sayısal (Tolerans: 0) | `32` (Soru: A = {a, b, c, d, e} kümesinin kaç alt kümesi vardır?) | n elemanlı bir kümenin alt küme sayısı 2ⁿ formülüyle bulunur. | A kümesi 5 elemanlıdır; 2⁵ = 2 x 2 x 2 x 2 x 2 işlemini yapın. | İkinci Kod Parçası (T3): `32` |
| **T4** | Öğrenci Merkezi | `CQ:MAIN:T4` | `T2`, `T3` | Kısa Metin (Case-insensitive) | `NIL-32` | İpucu Günlüğü'nüzden T2 ve T3 parçalarına bakın. | İlk parça NIL, ikinci parça 32'dir; aralarına '-' koyun. | Kutu Açıldı! Son formül: 32 sayısının rakamları toplamını 3 ile çarpıp 15 ekleyin. |
| **T5** | Güvenli Arşiv | `CQ:MAIN:T5` | `T4` | Sayısal (Tolerans: 0) | `30` | 32 sayısının rakamları toplamı 3 + 2 = 5'tir. | 5 x 3 = 15; üzerine 15 eklerseniz son şifreyi bulursunuz. | TEBRİKLER! Kayıp Araştırma Dosyası güvenli arşivden başarıyla kurtarıldı. |

---

## Zorunlu Kabul Kontrolleri Özeti

Tüm kabul kontrolleri `CampusQuestAcceptanceTest.kt` içinde otomatik JUnit testleri ile doğrulanmıştır:

1. **T2 ve T3 sırası / T4 kilidi:** `check1_t2AndT3CanBeCompletedInAnyOrder_andT4StaysLockedUntilBothDone` — T1 sonrası önce T3 tamamlandığında T4'ün `LOCKED` kaldığı ve kod taransa bile reddedildiği; T2 tamamlanınca T4'ün `READY` olduğu doğrulanmıştır.
2. **Yanlış cevaplar ve geçersiz QR kodları:** `check2_wrongAnswersAndInvalidQrCodesDoNotAdvanceProgress` — Geçersiz QR kodu durumu ve yanlış deneme sayısını değiştirmez; yanlış cevap `wrongAttempts` sayacını artırır ve görevi `IN_PROGRESS` bırakır.
3. **Aynı ipucunun tekrar açılması:** `check3_reopeningSameHintDoesNotApplyPenaltyAgain` — İpucu #1 iki kez istendiğinde yalnızca ilkinde `newlyUnlocked = true` olur, puan hesabı 1 ipucu üzerinden (`90`) yapılır.
4. **Tekrarlanan doğru cevap / tarama:** `check4_repeatedCorrectAnswersOrScansDoNotAwardExtraPoints` — Tamamlanmış görev tekrar tarandığında veya tekrar cevap gönderildiğinde ek puan verilmez ve Observer tekrar `TaskCompleted` olayı yayımlamaz.
5. **Uygulama yeniden başlatma kalıcılığı:** `check5_restartingAppRestoresProgressAndClues` — Oturum, görev durumları, kazanılan puanlar ve ipucu günlüğü yeniden başlatma sonrasında eksiksiz geri yüklenir.
6. **Senaryo doğrulama (Builder):** `check6_builderRejectsDuplicateIds`, `check6_builderRejectsMissingPrerequisite`, `check6_builderRejectsCircularPrerequisites` — Yinelenen ID, bilinmeyen önkoşul ve döngüsel bağımlılıklar `ScenarioValidationException` ile reddedilir.
7. **Tam senaryo akışı ve Composite grup hesaplaması:** `compositeGroupCompletionAndFullScenarioFlow` — Yanlış senaryo kodu reddedilir, T1-T5 tam akışı 485 puanla tamamlanır (`ScenarioCompleted` olayı yayımlanır), `G1`/`G2` grup oranları dinamik hesaplanır ve yeni oturum geçmişi koruyarak sıfırdan başlar.

### Test Çalıştırma Sonucu
- Komut: `.\gradlew.bat testDebugUnitTest assembleDebug`
- Test paketi: `com.ikcu.campusquest.CampusQuestAcceptanceTest`
- Sonuç: **9/9 test geçti** (`skipped="0"`, `failures="0"`, `errors="0"`, süre: `0.209s`).
- Derleme: `app/build/outputs/apk/debug/app-debug.apk` başarıyla oluşturuldu (`BUILD SUCCESSFUL`).
