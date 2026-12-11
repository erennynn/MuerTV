# Muer TV 2.0.5 – Kotlin derleme düzeltmesi

Bu pakette `app/src/main/java/com/muertv/app/MainActivity.kt` dosyasındaki `searchField()` fonksiyonunda bulunan geçersiz `singleLine = true` ataması `setSingleLine(true)` olarak değiştirildi.

Bu değişiklik Android `EditText` / `TextView` API'sinin desteklediği metot çağrısını kullanır ve GitHub Actions'taki `Unresolved reference: singleLine` Kotlin hatasını hedefler.

## GitHub'a yükleme

ZIP'i açın ve içindeki `MuerTV-GitHub` klasörünün tüm içeriğini deponun ana dizinine yükleyin. `.github/workflows/build.yml` gizli klasörünü de GitHub'a dahil edin. Ardından Actions iş akışını yeniden çalıştırın.

Not: Bu ortamda Android SDK/Gradle derlemesi çalıştırılamadığı için yeni APK burada doğrulanmadı. Bu yama, gönderdiğiniz hata kaydındaki tek kesin Kotlin derleme hatasını düzeltir.
