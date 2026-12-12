# Muer TV 2.0 — Android / Android Auto

## Arayüz ve içerik
- Telefon uygulamasında ayrı kategoriler: Kürtçe Radyo, Türkiye Radyoları, Tüm Radyolar, Kürtçe TV, Türkiye TV, Yabancı TV ve Film Kanalları.
- Radyo ve TV sayfalarında isim/kategori araması.
- Türkiye TV listesinde Haber, Spor, Müzik, Çocuk, Belgesel ve diğer M3U grup başlıkları ikonlarla ayrılır.
- Yurt dışı grupları `tv-yabanci.m3u` içine ayrıldı.
- Üstte yalnızca zarf ikonu bulunur; dokununca `nuyaneren00@gmail.com` bağlantısı gösterilir, bağlantı Gmail veya varsayılan e-posta uygulamasında alıcı alanı doldurulmuş yeni ileti açar.
- TV ekranında özel tam ekran oynatıcı bulunur.

## Android Auto ve ekran kapalıyken çalışma
- Android Auto, `MediaLibraryService` üzerinden Tüm Radyolar, Türkiye Radyoları ve Kürtçe Radyolar klasörlerini gösterir.
- Android Auto'nun medya arama özelliği radyo adlarını/kategori metinlerini arar.
- Ses oynatma `MediaLibraryService` içinde yaşar; Android Auto'ya bağlandıktan sonra telefon ekranı kapansa da radyo sesi hizmet üzerinden sürer. Android işletim sistemi, güç tasarrufu veya bağlantı kesilmesi yine yayını etkileyebilir.
- Android Auto'nun araç ekranı telefon uygulamasının keyfî/aynı Activity arayüzünü yansıtmaz; sistemin sürüşe uygun medya gezinme arayüzünü oluşturur.
- **Android Auto video oynatmayı desteklemez.** Google'ın güncel araç uygulaması kategori tablosunda Android Auto için medya kategorisi sesle sınırlıdır; video uygulaması Android Automotive OS'te ve araç park halindeyken desteklenir. Bu nedenle TV/film araç ekranına veya sürüşte video moduna eklenmedi. Telefon uygulamasında TV/film kataloğu ve tam ekran oynatıcı durur.

## Sesli asistan
- Mikrofon düğmesine dokunup yalnızca `Hey` veya `Muer` derseniz asistan `Sizi dinliyorum Efendim` diye cevap verir ve komut için yeniden dinler.
- Mikrofon düğmesine bastıktan sonra `TRT 1 aç`, `Türkiye radyolarını aç`, `arabam nerede` gibi komutları Hey/Muer demeden doğrudan söyleyebilirsiniz.
- Uygulama kapalıyken sürekli arka planda özel uyanma kelimesi dinlemez. Android Auto sesli araması, MediaLibraryService araması üzerinden çalışır; standart Android Auto/Google Assistant davranışına bağlıdır.

## Her değişiklikte sürüm güncellemesi
- `main` veya `master` dalına her push geldiğinde GitHub Actions yeni `2.0.RUN_NUMBER` sürümünü üretir.
- Aynı çalışmada `MuerTV.apk` adlı GitHub Release varlığı yayımlanır.
- Uygulama açılırken/ön plana dönerken GitHub Releases son sürümünü kontrol eder; daha yeni tag bulunursa tek `Güncelle` eylemiyle APK indirilip Android paket yükleyicisine aktarılır.
- Güncellemenin eski sürümün üzerine kurulabilmesi için aynı uygulama kimliği (`com.muertv.app`), artan versionCode ve aynı imza sertifikası gerekir.
- Bu paket, test/sideload amaçlı aynı debug keystore'u kullanır. Önceki Actions APK'ları her koşuda değişen varsayılan debug anahtarıyla imzalanmışsa, bu sabit anahtarlı sürüme ilk geçişte eski uygulamayı bir kez kaldırıp yeni APK'yı yüklemek gerekebilir. Bu sabit imza sonrasındaki bu depodan gelen sürümler birbirinin üzerine güncellenebilir. Play Store için bu debug imzası kullanılmamalıdır.

## GitHub Actions
1. ZIP'i açın, `MuerTV-GitHub` içeriğini depoda kök dizine yükleyin.
2. `.github/workflows/build.yml` dosyasını da yüklediğinizi kontrol edin. Gizli klasör görünmezse GitHub web arayüzünde tam yol ile dosyayı elle oluşturun.
3. `Actions` içinde `Build Muer TV APK` işlemini izleyin.
4. Debug APK `MuerTV-debug-apk` yapıtında, otomatik güncelleme APK'sı GitHub Releases bölümünde `MuerTV.apk` olarak bulunur.

## Kullanıcıya ait dosyalar
- `radyolar-turkiye.m3u`, `kurtce-radyolar.m3u`
- `tv-turkiye.m3u`, `tv-yabanci.m3u`, `kurtce-tv.m3u`, `film-kanallari.m3u`
- Orijinal kaynak listeler ayrıca korunur.

Yayınların çevrimiçi kalması yayın sağlayıcılarına bağlıdır. M3U listeleri üçüncü taraf kaynaklardan geldiği için her kanalın her zaman çalışacağı garanti edilemez.


## 2.1 arayüz güncellemesi

- Ana ekran Radyo, TV ve Filmler için üç sade kategori kutusuna ayrıldı.
- Alt gezinme çubuğunda yalnızca seçili bölüm mavi renkle vurgulanır.
- Destek düğmesi artık zarf simgesi; adres `nanek9225@gmail.com`.
- Ayarlar ekranından içerik dosyası adları kaldırıldı.
- M3U `tvg-logo` / `logo` bilgileri oynatıcıya taşınır; logo yoksa Muer TV logosu kullanılır.
- Radyo ekranında seçilen istasyonun logosu ve adıyla şimdi çalıyor kartı gösterilir.
- TV / film oynatıcısında kanal logosu ve adı görünür; tam ekran oynatıcıda da logo aktarılır.
- GitHub Actions sürüm hattı 2.1.x olarak yükseltildi.

## Araç ekranı notu

Android Auto medya deneyimi radyo ve diğer ses içerikleri için tasarlanmıştır. Video/film görüntüsünü Android Auto'da sürüş sırasında göstermeye yönelik bir özellik eklenmemiştir. Video kategorileri telefon uygulamasında açılır. Android Automotive OS için park halindeki video uygulaması ayrı bir dağıtım ve uyumluluk çalışması gerektirir.
