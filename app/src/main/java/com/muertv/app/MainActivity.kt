package com.muertv.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.android.material.button.MaterialButton
import com.google.common.util.concurrent.ListenableFuture
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor

@UnstableApi
class MainActivity : AppCompatActivity() {
    private val bg = Color.rgb(8, 13, 27)
    private val panel = Color.rgb(18, 27, 48)
    private val cyan = Color.rgb(0, 221, 235)
    private val purple = Color.rgb(179, 76, 255)
    private val white = Color.rgb(242, 245, 255)
    private val muted = Color.rgb(165, 178, 204)

    private lateinit var content: FrameLayout
    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var tvPlayer: ExoPlayer? = null
    private var tvPlayerView: PlayerView? = null
    private var currentRadioName: String = "Henüz radyo seçilmedi"
    private var radioKurdishMode = true
    private var importTarget = MuerCatalog.KEY_RADIO_KURDISH
    private var tts: TextToSpeech? = null
    private var lastSavedLat: Double? = null
    private var lastSavedLon: Double? = null

    private val openM3u = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            if (raw.isNullOrBlank() || M3uParser.parse(raw).isEmpty()) {
                toast("Bu dosyada geçerli M3U yayını bulamadım")
            } else {
                MuerCatalog.saveImported(this, importTarget, raw)
                toast("Liste içe aktarıldı")
                when (importTarget) {
                    MuerCatalog.KEY_TV -> showTv()
                    else -> showRadio(radioKurdishMode)
                }
            }
        } catch (error: Exception) {
            toast("Dosya okunamadı: ${error.localizedMessage ?: "bilinmeyen hata"}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = 0
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale("tr", "TR")
        }
        buildShell()
        connectMediaController()
        showHome()
    }

    private fun buildShell() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }
        val logo = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        header.addView(logo, LinearLayout.LayoutParams(dp(58), dp(58)))
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        heading.addView(label("Muer TV", 24, white, true))
        heading.addView(label("Radyo • Kürtçe TV • Araç modu", 12, muted, false))
        header.addView(heading, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val voice = button("🎙", true) { startVoiceInput() }
        voice.minWidth = dp(54)
        header.addView(voice, LinearLayout.LayoutParams(dp(58), dp(48)))
        root.addView(header)

        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(8))
            setBackgroundColor(Color.rgb(11, 18, 35))
        }
        listOf("Radyo", "TV", "Arabam", "Muer").forEachIndexed { i, title ->
            nav.addView(button(title, i == 0) {
                when (i) {
                    0 -> showRadio(true)
                    1 -> showTv()
                    2 -> showCar()
                    else -> showAssistant()
                }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        root.addView(nav)
        setContentView(root)
    }

    private fun connectMediaController() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                controller = future.get()
            } catch (_: Exception) {
                toast("Radyo servisi başlatılamadı")
            }
        }, Executor { it.run() })
    }

    private fun showHome() {
        releaseTvPlayer()
        val column = pageColumn()
        addText(column, "Eğlence ve yol modu tek yerde", 21, white, true)
        addText(column, "Kürtçe radyoları dinle, canlı TV yayınlarını telefonda aç ve park yerini kaydet.", 14, muted)
        addFeature(column, "📻  Kürtçe radyo", "Radio Kurdi, Denge Zelal ve diğer istasyonlar") { showRadio(true) }
        addFeature(column, "📺  Kürtçe TV", "TRT Kurdî ve resmî canlı yayın sayfaları") { showTv() }
        addFeature(column, "📍  Arabam nerede?", "Park ettiğin konumu kaydet ve haritada aç") { showCar() }
        addFeature(column, "🎙  Muer sesli asistan", "Mikrofonu açıp Muer diye seslen") { showAssistant() }
        addText(column, "Araç modu", 18, cyan, true)
        addText(column, "Android Auto'da radyo sesleri araç ekranının medya arayüzünde görünür. TV videosu araç ekranına gönderilmez.", 13, muted)
        addText(column, "Ekran desteği", 18, cyan, true)
        addText(column, "Telefon ekranı yatay, dikey ve bölünmüş pencere boyutlarına uyum sağlar. Araç ekranındaki yerleşimi Android Auto kendi yönetir.", 13, muted)
    }

    private fun showRadio(kurdishOnly: Boolean) {
        releaseTvPlayer()
        radioKurdishMode = kurdishOnly
        val column = pageColumn()
        addText(column, "Radyo", 22, white, true)
        addText(column, "Android Auto'da da kullanılabilen ses yayınları", 13, muted)
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.addView(button("Kürtçe", kurdishOnly) { showRadio(true) }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { setMargins(0, 0, dp(6), 0) })
        tabs.addView(button("Tüm radyolar", !kurdishOnly) { showRadio(false) }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { setMargins(dp(6), 0, 0, 0) })
        column.addView(tabs)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("Listeyi yenile", false) { showRadio(kurdishOnly) }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(0, 0, dp(5), 0) })
        actions.addView(button("M3U içe aktar", false) {
            importTarget = if (kurdishOnly) MuerCatalog.KEY_RADIO_KURDISH else MuerCatalog.KEY_RADIO_ALL
            openM3u.launch(arrayOf("*/*"))
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(5), 0, 0, 0) })
        column.addView(actions)
        column.addView(button("İnternetten M3U bağlantısı ile güncelle", false) {
            val key = if (kurdishOnly) MuerCatalog.KEY_RADIO_KURDISH else MuerCatalog.KEY_RADIO_ALL
            showM3uUrlDialog(key, false)
        })
        val stations = if (kurdishOnly) MuerCatalog.radiosKurdish(this) else MuerCatalog.radiosAll(this)
        addText(column, "${stations.size} istasyon", 13, cyan, true)
        addNowPlaying(column)
        stations.forEachIndexed { index, station ->
            val row = rowCard()
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(8), dp(10)) }
            info.addView(label(station.name, 15, white, true))
            info.addView(label(station.group.ifBlank { if (kurdishOnly) "Kürtçe radyo" else "Radyo" }, 11, muted, false))
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(button("▶", true) { playRadio(station) }, LinearLayout.LayoutParams(dp(62), dp(46)))
            column.addView(row)
        }
    }

    private fun addNowPlaying(column: LinearLayout) {
        val row = rowCard()
        val text = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), 0, dp(8)) }
        text.addView(label("Şimdi çalıyor", 11, cyan, true))
        text.addView(label(currentRadioName, 14, white, true))
        row.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(button("Duraklat", false) { controller?.pause() }, LinearLayout.LayoutParams(dp(108), dp(44)))
        column.addView(row)
    }

    private fun playRadio(station: StreamEntry) {
        val mediaController = controller
        if (mediaController == null) {
            toast("Radyo servisi bağlanıyor, tekrar dene")
            connectMediaController()
            return
        }
        try {
            val item = MediaItem.Builder()
                .setMediaId(station.id)
                .setUri(station.url)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(station.name)
                        .setArtist("Muer TV • Radyo")
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .build()
                )
                .build()
            mediaController.setMediaItem(item)
            mediaController.prepare()
            mediaController.play()
            currentRadioName = station.name
            toast("Açılıyor: ${station.name}")
        } catch (error: Exception) {
            toast("Yayın açılamadı: ${error.localizedMessage ?: "bağlantı hatası"}")
        }
    }

    private fun showTv() {
        releaseTvPlayer()
        val column = pageColumn()
        addText(column, "Kürtçe TV", 22, white, true)
        addText(column, "Resmî yayın adresleri ve M3U listesi. Yayınların erişilebilirliği yayıncıya bağlıdır.", 13, muted)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("Listeyi yenile", false) { showTv() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(0, 0, dp(5), 0) })
        actions.addView(button("TV M3U içe aktar", false) {
            importTarget = MuerCatalog.KEY_TV
            openM3u.launch(arrayOf("*/*"))
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(5), 0, 0, 0) })
        column.addView(actions)
        column.addView(button("İnternetten M3U bağlantısı ile güncelle", false) {
            showM3uUrlDialog(MuerCatalog.KEY_TV, true)
        })
        val channels = MuerCatalog.tv(this)
        addText(column, "${channels.size} kanal / canlı yayın sayfası", 13, cyan, true)
        channels.forEach { channel ->
            val row = rowCard()
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(8), dp(10)) }
            info.addView(label(channel.name, 15, white, true))
            info.addView(label(channel.group.ifBlank { "Kürtçe TV" }, 11, muted, false))
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(button("Aç", true) { playTv(channel) }, LinearLayout.LayoutParams(dp(70), dp(46)))
            column.addView(row)
        }
        addText(column, "Not: Rûdaw ve Kurdistan24 bağlantıları yayıncıların resmî canlı sayfalarını açar; TRT Kurdî ve Diyar TV doğrudan akış adresleridir.", 12, muted)
    }

    private fun playTv(channel: StreamEntry) {
        val direct = MuerCatalog.isDirectMedia(channel.url)
        if (!direct) {
            showTvWebPage(channel)
            return
        }
        releaseTvPlayer()
        val column = pageColumn()
        addText(column, channel.name, 20, white, true)
        addText(column, "TV yayını telefon ekranında açılır. Android Auto ekranına video aktarılmaz.", 12, muted)
        val playerView = PlayerView(this).apply {
            useController = true
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
        }
        column.addView(playerView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(230)))
        tvPlayer = ExoPlayer.Builder(this).build().also { player ->
            playerView.player = player
            player.setMediaItem(MediaItem.fromUri(channel.url))
            player.prepare()
            player.playWhenReady = true
        }
        tvPlayerView = playerView
        column.addView(button("TV listesine dön", false) { showTv() })
    }

    private fun showTvWebPage(channel: StreamEntry) {
        releaseTvPlayer()
        val column = pageColumn()
        addText(column, channel.name, 20, white, true)
        addText(column, "Resmî canlı yayın sayfası", 12, muted)
        column.addView(button("Tarayıcıda aç", false) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(channel.url))) } catch (_: Exception) { toast("Bağlantı açılamadı") }
        })
        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = true
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()
            loadUrl(channel.url)
        }
        column.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(520)))
        column.addView(button("TV listesine dön", false) { showTv() })
    }

    private fun showM3uUrlDialog(targetKey: String, isTv: Boolean) {
        val input = EditText(this).apply {
            hint = "https://ornek.com/kanallar.m3u"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("M3U listesini internetten güncelle")
            .setMessage("Yalnızca güvendiğin yayın listelerinin HTTPS veya HTTP bağlantısını kullan.")
            .setView(input)
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("İndir ve uygula") { _, _ ->
                val address = input.text.toString().trim()
                if (!address.startsWith("https://", true) && !address.startsWith("http://", true)) {
                    toast("Geçerli bir HTTP veya HTTPS adresi gir")
                    return@setPositiveButton
                }
                toast("Liste indiriliyor...")
                Thread {
                    var connection: HttpURLConnection? = null
                    try {
                        connection = URL(address).openConnection() as HttpURLConnection
                        connection.connectTimeout = 12_000
                        connection.readTimeout = 15_000
                        connection.instanceFollowRedirects = true
                        connection.setRequestProperty("User-Agent", "MuerTV-Android/1.0")
                        val code = connection.responseCode
                        if (code !in 200..299) throw IllegalStateException("Sunucu HTTP $code döndürdü")
                        val body = StringBuilder()
                        BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { reader ->
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (body.length + line.length > 2_000_000) {
                                    throw IllegalStateException("M3U dosyası çok büyük")
                                }
                                body.append(line).append('\n')
                            }
                        }
                        val playlist = body.toString()
                        if (M3uParser.parse(playlist).isEmpty()) {
                            throw IllegalStateException("Bağlantıda geçerli M3U kanalı bulunamadı")
                        }
                        runOnUiThread {
                            MuerCatalog.saveImported(this, targetKey, playlist)
                            toast("M3U listesi güncellendi")
                            if (isTv) showTv() else showRadio(radioKurdishMode)
                        }
                    } catch (error: Exception) {
                        runOnUiThread { toast("Liste güncellenemedi: ${error.message ?: "bağlantı hatası"}") }
                    } finally {
                        connection?.disconnect()
                    }
                }.start()
            }
            .show()
    }

    private fun showCar() {
        releaseTvPlayer()
        val column = pageColumn()
        addText(column, "Arabam nerede?", 22, white, true)
        addText(column, "Park ettiğin yeri kaydet. Daha sonra son kayıtlı noktayı sesli dinle veya haritada aç.", 13, muted)
        column.addView(button("📍  Park yerimi şimdi kaydet", true) { saveParkLocation() })
        val prefs = getSharedPreferences("muer_park", Context.MODE_PRIVATE)
        val lat = prefs.getString("lat", null)?.toDoubleOrNull()
        val lon = prefs.getString("lon", null)?.toDoubleOrNull()
        val savedAt = prefs.getLong("saved_at", 0L)
        if (lat != null && lon != null) {
            lastSavedLat = lat
            lastSavedLon = lon
            addText(column, "Son kayıtlı park konumu", 17, cyan, true)
            addText(column, "Enlem: %.6f\nBoylam: %.6f".format(Locale.US, lat, lon), 15, white, true)
            if (savedAt > 0L) addText(column, "Kaydedilme: ${DateFormat.getDateTimeInstance().format(Date(savedAt))}", 12, muted)
            column.addView(button("Haritada yol tarifi aç", false) { openSavedLocation(lat, lon) })
            column.addView(button("Muer konumumu söylesin", false) { speakCarLocation(lat, lon) })
        } else {
            addText(column, "Henüz park yeri kaydedilmedi.", 14, muted)
        }
        addText(column, "Konum notu", 17, cyan, true)
        addText(column, "Uygulama aracın kontağının kapandığını her telefonda güvenilir biçimde algılayamaz. Bu sürümde konumu sen kaydettiğinde saklar; otomatik kapanış algısı yapıyormuş gibi davranmaz.", 12, muted)
    }

    private fun saveParkLocation() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 501)
            return
        }
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val provider = when {
                    lm.getProviders(true).contains(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                    lm.getProviders(true).contains(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                    else -> null
                }
                if (provider == null) {
                    persistLastKnown(lm)
                } else {
                    lm.getCurrentLocation(provider, null, mainExecutor) { location ->
                        if (location != null) persistLocation(location) else persistLastKnown(lm)
                    }
                }
            } else {
                persistLastKnown(lm)
            }
        } catch (error: SecurityException) {
            toast("Konum izni gerekli")
        } catch (error: Exception) {
            toast("Konum alınamadı: ${error.localizedMessage ?: "hata"}")
        }
    }

    private fun persistLastKnown(manager: LocationManager) {
        try {
            val location = manager.getProviders(true)
                .mapNotNull { provider -> manager.getLastKnownLocation(provider) }
                .maxByOrNull { it.time }
            if (location != null) persistLocation(location) else toast("Konum bulunamadı. GPS'i açıp tekrar dene.")
        } catch (_: SecurityException) {
            toast("Konum izni gerekli")
        }
    }

    private fun persistLocation(location: Location) {
        getSharedPreferences("muer_park", Context.MODE_PRIVATE).edit()
            .putString("lat", location.latitude.toString())
            .putString("lon", location.longitude.toString())
            .putLong("saved_at", System.currentTimeMillis())
            .apply()
        lastSavedLat = location.latitude
        lastSavedLon = location.longitude
        toast("Park yeri kaydedildi")
        showCar()
        speak("Park yerini kaydettim.")
    }

    private fun openSavedLocation(lat: Double, lon: Double) {
        val uri = Uri.parse("google.navigation:q=$lat,$lon")
        try { startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps")) }
        catch (_: Exception) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon"))) }
    }

    private fun speakCarLocation(lat: Double, lon: Double) {
        val coordinates = "Enlem ${"%.5f".format(Locale.US, lat)}, boylam ${"%.5f".format(Locale.US, lon)}."
        if (!Geocoder.isPresent()) {
            speak("Son kayıtlı park konumun. $coordinates")
            return
        }
        if (Build.VERSION.SDK_INT >= 33) {
            Geocoder(this, Locale.getDefault()).getFromLocation(lat, lon, 1) { results ->
                val address = results.firstOrNull()?.getAddressLine(0)
                runOnUiThread {
                    if (address.isNullOrBlank()) speak("Son kayıtlı park konumun. $coordinates")
                    else speak("Son kayıtlı park konumun: $address")
                }
            }
        } else {
            Thread {
                val address = try {
                    @Suppress("DEPRECATION")
                    Geocoder(this, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()?.getAddressLine(0)
                } catch (_: Exception) { null }
                runOnUiThread {
                    if (address.isNullOrBlank()) speak("Son kayıtlı park konumun. $coordinates")
                    else speak("Son kayıtlı park konumun: $address")
                }
            }.start()
        }
    }

    private fun showAssistant() {
        releaseTvPlayer()
        val column = pageColumn()
        addText(column, "Muer sesli asistan", 22, white, true)
        addText(column, "Mikrofonu başlat, ardından ‘Muer’ diye seslen ve komutunu söyle.", 14, muted)
        column.addView(button("🎙  Muer'i dinlemeye başlat", true) { startVoiceInput() })
        addText(column, "Örnek komutlar", 17, cyan, true)
        listOf(
            "Muer, Kürtçe radyo aç",
            "Muer, TRT Kurdî aç",
            "Muer, arabam nerede?",
            "Muer, radyoyu durdur",
            "Muer, nasılsın?"
        ).forEach { addText(column, "•  $it", 14, white) }
        addText(column, "Mikrofon yalnızca sen düğmeye bastığında dinlemeye başlar. Uygulama kapalıyken sürekli arka planda ‘Muer’ kelimesini dinlemez.", 12, muted)
    }

    private fun startVoiceInput() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) {
            toast("Bu cihazda mikrofon bulunamadı")
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 502)
            return
        }
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Muer diye seslen ve komutunu söyle")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            startActivityForResult(intent, 503)
        } catch (_: Exception) {
            toast("Ses tanıma hizmeti bu cihazda kullanılamıyor")
        }
    }

    @Deprecated("Activity result is kept compatible with Android voice recognition services")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 503 || resultCode != Activity.RESULT_OK) return
        val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        handleVoiceCommand(spoken)
    }

    private fun handleVoiceCommand(raw: String) {
        val spoken = raw.lowercase(Locale("tr", "TR"))
        val command = spoken.replace("muer", "").replace("müer", "").trim().trim(',', '.', ' ')
        if (command.isBlank()) {
            speak("Buradayım. Ne açmamı istersin?")
            return
        }
        val normalized = normalizeSpeech(command)
        when {
            normalized.contains("durdur") || normalized.contains("duraklat") || normalized.contains("kapat") -> {
                controller?.pause()
                tvPlayer?.pause()
                speak("Yayını duraklattım.")
            }
            normalized.contains("arabam") || normalized.contains("araba nerede") || normalized.contains("park") -> {
                showCar()
                val lat = getSharedPreferences("muer_park", Context.MODE_PRIVATE).getString("lat", null)?.toDoubleOrNull()
                val lon = getSharedPreferences("muer_park", Context.MODE_PRIVATE).getString("lon", null)?.toDoubleOrNull()
                if (lat != null && lon != null) speakCarLocation(lat, lon) else speak("Henüz park yeri kaydetmedin.")
            }
            normalized.contains("radyo") || normalized.contains("radio kurdi") || normalized.contains("denge zelal") || normalized.contains("denge cudi") || normalized.contains("govend") || normalized.contains("duhok") || normalized.contains("axa rojava") -> {
                val stations = MuerCatalog.radiosKurdish(this)
                val requested = stations.firstOrNull { normalizeSpeech(it.name).let { name -> normalized.contains(name) || name.contains(normalized) } }
                val station = requested ?: stations.firstOrNull()
                showRadio(true)
                if (station != null) {
                    playRadio(station)
                    speak("${station.name} radyosunu açıyorum.")
                } else speak("Kürtçe radyo listesi boş.")
            }
            normalized.contains("trt kurdi") || normalized.contains("rudaw") || normalized.contains("kurdistan24") || normalized.contains("diyar tv") -> {
                val channels = MuerCatalog.tv(this)
                val requested = channels.firstOrNull { normalizeSpeech(it.name).let { name -> normalized.contains(name) || name.contains(normalized) } }
                if (requested != null) {
                    playTv(requested)
                    speak("${requested.name} yayınını açıyorum. Bu yayın telefon ekranında oynatılır.")
                } else {
                    showTv()
                    speak("Kürtçe TV listesini açtım.")
                }
            }
            normalized.contains("tv") || normalized.contains("televizyon") -> {
                showTv()
                speak("Kürtçe TV listesini açtım. İzlemek için telefon ekranından bir kanal seç.")
            }
            normalized.contains("nasilsin") -> speak("İyiyim, teşekkür ederim. Sana nasıl yardımcı olayım?")
            else -> speak("Şu an radyo açabilir, bir TV kanalını gösterebilir veya park yerini bulabilirim.")
        }
    }

    private fun normalizeSpeech(value: String): String = value.lowercase(Locale("tr", "TR"))
        .replace('ı', 'i')
        .replace('î', 'i')
        .replace('û', 'u')
        .replace('ê', 'e')
        .replace('ş', 's')
        .replace('ğ', 'g')
        .replace('ü', 'u')
        .replace('ö', 'o')
        .replace('ç', 'c')
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun speak(message: String) {
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "muer_${System.currentTimeMillis()}")
    }

    private fun pageColumn(): LinearLayout {
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(22))
        }
        scroll.addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.removeAllViews()
        content.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return column
    }

    private fun addFeature(parent: LinearLayout, title: String, description: String, action: () -> Unit) {
        val card = rowCard()
        val stack = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(8), dp(12)) }
        stack.addView(label(title, 17, white, true))
        stack.addView(label(description, 12, muted, false))
        card.addView(stack, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(button("Aç", true, action), LinearLayout.LayoutParams(dp(68), dp(46)))
        parent.addView(card)
    }

    private fun rowCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(panel, 16)
        setPadding(dp(8), dp(5), dp(8), dp(5))
        val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.setMargins(0, dp(5), 0, dp(5))
        layoutParams = params
    }

    private fun addText(parent: LinearLayout, text: String, size: Int, color: Int, bold: Boolean = false) {
        val view = label(text, size, color, bold)
        view.setPadding(0, dp(8), 0, dp(8))
        parent.addView(view)
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        includeFontPadding = true
    }

    private fun button(text: String, primary: Boolean, action: () -> Unit): MaterialButton = MaterialButton(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 13f
        cornerRadius = dp(14)
        insetTop = 0
        insetBottom = 0
        backgroundTintList = android.content.res.ColorStateList.valueOf(if (primary) cyan else panel)
        setTextColor(if (primary) Color.rgb(5, 16, 30) else white)
        setOnClickListener { action() }
        minHeight = dp(42)
        minimumHeight = dp(42)
    }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
        setStroke(dp(1), Color.rgb(38, 55, 84))
    }

    private fun releaseTvPlayer() {
        tvPlayerView?.player = null
        tvPlayer?.release()
        tvPlayer = null
        tvPlayerView = null
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isEmpty() || grantResults.none { it == PackageManager.PERMISSION_GRANTED }) {
            toast("İzin verilmedi")
            return
        }
        when (requestCode) {
            501 -> saveParkLocation()
            502 -> startVoiceInput()
        }
    }

    override fun onDestroy() {
        releaseTvPlayer()
        tts?.stop()
        tts?.shutdown()
        controller?.release()
        controller = null
        super.onDestroy()
    }
}
