# Muer TV — Android / Android Auto proje dosyaları

Bu ZIP, GitHub Actions ile debug APK oluşturmak için hazırlanmış yeni bir Android Studio kaynak projesidir.

> Önemli kaynak notu: Yüklenen `ManOs Player_1.0.24_tr.hizli.tv.zip` dosyası düzenlenebilir Android Studio projesi değil, APK'dan çıkarılmış bir arşivdi. Bu nedenle mevcut uygulamanın derlenmiş kodunu değiştirmek yerine, içindeki M3U listelerinden yararlanılarak Muer TV yeniden oluşturuldu.

## Uygulamadaki bölümler

- **Muer TV görünümü:** Uygulama adı, koyu lacivert arayüz, camgöbeği/mor renkler ve sağlanan neon logo.
- **Kürtçe radyo:** Denge Zelal FM, Radio Kurdi Türkü/Pop/Arabesk, Denge Cudi, Axa Rojava, Govend Radyo ve Radio Duhok FM. Bazı akış adresleri üçüncü taraf radyo dizinlerinden alınmıştır; yayıncılar adresleri değiştirebilir veya yayını kapatabilir.
- **Tüm radyolar:** Kullanıcının yüklediği arşivdeki `radyolar.m3u` dosyasından gelen 126 kayıt ve Kürtçe radyo listesi.
- **Kürtçe TV:** TRT Kurdî doğrudan HLS yayını, Rûdaw ve Kurdistan24 resmî canlı yayın sayfaları. Diyar TV ayrıca bölgesel akış olarak listelenmiştir; yayın dili değişebilir.
- **TV oynatma:** Doğrudan video akışları telefondaki oynatıcıda açılır. Resmî canlı sayfalar uygulama içi web görünümünde açılır; tarayıcıya geçiş seçeneği de vardır.
- **Güncellenebilir yayın listeleri:** Radyo/TV bölümlerinde dosyadan M3U içe aktarma veya HTTP(S) M3U adresi girerek listeyi internetten indirme seçeneği vardır. İçe aktarılan liste cihazda saklanır.
- **Muer sesli asistan:** Mikrofon düğmesine basınca Türkçe ses tanıma açılır. “Muer, Kürtçe radyo aç”, “Muer, TRT Kurdî aç”, “Muer, arabam nerede?” ve “Muer, radyoyu durdur” gibi basit komutları tanır ve Türkçe sesli yanıt verir.
- **Arabam nerede?:** Kullanıcı “Park yerimi şimdi kaydet” düğmesine basarak telefonun konumunu kaydeder. Son kayıt koordinatları ve mümkünse adresi gösterilir; harita/yol tarifi açılabilir ve konum sesli okunabilir. Konum yalnızca cihazda tutulur.
- **Ekran boyutları:** Telefon arayüzü dikey/yatay ve yeniden boyutlandırılabilir pencere görünümüne uyum sağlayacak şekilde hazırlanmıştır.
- **Android Auto:** Media3 `MediaLibraryService` üzerinden Kürtçe ve diğer radyo yayınları araç medya listesine sunulur.

## Android Auto ile ilgili gerçek kısıtlar

1. Android Auto'da bu proje **radyo/ses** sunar. Normal TV/video oynatma Android Auto'da desteklenen bir medya uygulaması özelliği değildir. TV bölümü telefonda kalır. Android Automotive OS için park hâlinde video ayrı bir platform/kategori konusudur; Android Auto ile aynı şey değildir.
2. Android Auto araç ekranının medya düzenini kendisi belirler. Uygulama araç ekranına özel “yarım ekran/tam ekran” yerleşimini zorlayamaz. Telefon uygulaması yeniden boyutlandırılabilir; Android Auto arayüzünde ekran düzeni araç/host tarafından yönetilir.
3. Muer mikrofonu kullanıcı düğmeye bastığında dinler. Uygulama kapalıyken devamlı uyanık kelime dinlemesi yapmaz.
4. Park yeri, kullanıcı kaydetme düğmesine bastığında alınır. Araç kontağının her kapatılışını tüm telefon ve araçlarda güvenilir biçimde algılamak mümkün olmadığından otomatik kontak algılama iddiası yoktur.
5. Radyo ve TV akışları yayıncıların kontrolündedir. Listede bulunmaları yayının şu anda kesin çalıştığı anlamına gelmez. Bir URL çalışmayı bırakırsa M3U içe aktarma/güncelleme ile değiştirilebilir.
6. Rûdaw/Kurdistan24 bağlantıları resmî canlı sayfalara gider; sayfa oynatımı WebView uyumluluğuna bağlıdır.

## GitHub'a tek seferde yükleme ve APK alma

1. ZIP'i bilgisayarına indirip çıkar.
2. GitHub'da boş bir depo (repository) oluştur.
3. ZIP'in içindeki **MuerTV-GitHub klasörünün tüm içeriğini** deponun ana sayfasına yükle. Yalnızca ZIP dosyasını yükleme.
4. `.github` klasörünün de yüklendiğini kontrol et. Bu klasör gizli görünebilir ama APK iş akışı için gereklidir.
5. Ana dal `main` ise dosyaları kaydettiğinde **Eylemler** bölümündeki `Build Muer TV APK` iş akışı otomatik çalışır. Çalışmazsa **Eylemler → Build Muer TV APK → İş akışını çalıştır** yolunu izle.
6. İş akışı yeşil tamamlandığında çalıştırma sayfasındaki **Yapıtlar** bölümünden `MuerTV-debug-apk` dosyasını indir.
7. İndirdiğin arşivi çıkar ve içindeki `app-debug.apk` dosyasını telefona kur.

İş akışı JDK 17, Android SDK 35 ve Gradle 8.11.1 kullanır. Debug APK üretir. Play Store için imzalı release APK ayrı imzalama anahtarı/ayarları gerektirir.

## Yayın listesi güncelleme

Uygulamadaki **M3U içe aktar** düğmesi cihazındaki liste dosyasını alır. **İnternetten M3U bağlantısı ile güncelle** düğmesi güvenilir bir HTTP(S) M3U listesi adresini indirip o bölümdeki mevcut listeyi değiştirir. Varsayılan APK listelerini değiştirmek için aşağıdaki dosyaları düzenleyip yeni APK oluştur:

- `app/src/main/assets/kurtce-radyolar.m3u`
- `app/src/main/assets/radyolar.m3u`
- `app/src/main/assets/kurtce-tv.m3u`

## Ana proje dosyaları

- `app/src/main/java/com/muertv/app/MainActivity.kt` — telefon arayüzü, sesli komutlar, TV oynatma, konum kaydı ve M3U güncelleme.
- `app/src/main/java/com/muertv/app/PlaybackService.kt` — Android Auto medya kütüphanesi ve radyo oynatma servisi.
- `app/src/main/AndroidManifest.xml` — izinler, uygulama etkinliği ve medya servisi.
- `app/src/main/res/` — uygulama simgesi ve tema kaynakları.
- `app/src/main/assets/` — radyo ve TV M3U listeleri.
- `.github/workflows/build.yml` — GitHub Actions APK derleme akışı.

## Test durumu

Bu teslim kaynak kodu ve GitHub Actions iş akışını içerir. Bu ortamda Android SDK/Gradle derleme ortamı ve gerçek Android Auto baş ünitesi olmadığı için APK'nın burada derlendiği veya araçta test edildiği iddia edilmez. Önce GitHub Actions derlemesini çalıştır. Derleme hata verirse **Eylemler** sayfasındaki hata logunu paylaş; hata satırına göre düzeltme yapılabilir.

## APK derleme notu

- `app/build.gradle.kts` içinde `compileSdk = 36` kullanılır. `targetSdk = 35` bilerek korunmuştur.
- GitHub Actions, `platforms;android-36` ve `build-tools;36.0.0` paketlerini kurar.
- Android Gradle Plugin 8.10.0, Gradle 8.11.1 ve Java 17 ile eşleştirilmiştir.
- GitHub deposunda `.github/workflows/build.yml` dosyası bulunmalıdır. Gizli klasör yüklenmediyse bu dosyayı GitHub arayüzünden oluşturun.
