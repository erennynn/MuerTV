package com.muertv.app

import android.Manifest
import android.app.Activity
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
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
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
import android.graphics.Paint
import android.graphics.BitmapFactory
import android.provider.Settings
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
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.android.material.button.MaterialButton
import com.google.common.util.concurrent.ListenableFuture
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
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
    private var currentRadioLogo: String? = null
    private var radioCatalogMode: String = "all"
    private val navButtons = mutableListOf<MaterialButton>()
    private var activeNavIndex: Int = -1
    private var radioKurdishMode = true
    private var importTarget = MuerCatalog.KEY_RADIO_KURDISH
    private var tts: TextToSpeech? = null
    private var lastSavedLat: Double? = null
    private var lastSavedLon: Double? = null
    private var assistantAwaitingCommand = false
    private var listenAfterSpeech = false
    private var pendingUpdateFile: File? = null
    private var updatePromptShown = false
    private var activeTvTarget = MuerCatalog.KEY_TV
    private val updateHandler = Handler(Looper.getMainLooper())
    private val updatePoller = object : Runnable {
        override fun run() {
            checkForUpdates(false)
            updateHandler.postDelayed(this, 10 * 60 * 1000L)
        }
    }

    private val openM3u = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            if (raw.isNullOrBlank() || M3uParser.parse(raw).isEmpty()) {
                toast("Bu dosyada geçerli M3U yayını bulamadım")
            } else {
                MuerCatalog.saveImported(this, importTarget, raw)
                toast("Liste içe aktarıldı")
                refreshContent(importTarget)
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
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("tr", "TR")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onError(utteranceId: String?) {
                        listenAfterSpeech = false
                    }
                    override fun onDone(utteranceId: String?) {
                        if (listenAfterSpeech) {
                            listenAfterSpeech = false
                            runOnUiThread { Handler(Looper.getMainLooper()).postDelayed({ startVoiceInput() }, 250) }
                        }
                    }
                })
            }
        }
        buildShell()
        connectMediaController()
        showHome()
        Handler(Looper.getMainLooper()).postDelayed({ checkForUpdates(false) }, 2500)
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
        heading.addView(label("Radyo • TV • Film • Araç modu", 12, muted, false))
        header.addView(heading, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val support = ImageView(this).apply {
            setImageResource(R.drawable.ic_support)
            imageTintList = android.content.res.ColorStateList.valueOf(cyan)
            contentDescription = "Destek"
            background = rounded(panel, 14)
            setPadding(dp(11), dp(11), dp(11), dp(11))
            isClickable = true
            isFocusable = true
            setOnClickListener { showSupportDialog() }
        }
        header.addView(support, LinearLayout.LayoutParams(dp(46), dp(46)).apply { setMargins(0, 0, dp(6), 0) })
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
        listOf("📻 Radyo", "📺 TV", "🎬 Filmler", "📍 Arabam", "⚙ Ayarlar").forEachIndexed { i, title ->
            val item = button(title, false) {
                setActiveNavigation(i)
                when (i) {
                    0 -> showRadioCatalog("all")
                    1 -> showTvCategories()
                    2 -> showMovies()
                    3 -> showCar()
                    else -> showSettings()
                }
            }
            navButtons.add(item)
            nav.addView(item, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
        }
        setActiveNavigation(-1)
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
        setActiveNavigation(-1)
        val column = pageColumn()
        addText(column, "Muer TV'ye hoş geldin", 22, white, true)
        addText(column, "Ne izlemek veya dinlemek istersin?", 14, muted)

        val categories = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        categories.addView(categoryTile("📻", "Radyo", "Türkiye • Kürtçe") { showRadioCatalog("all") },
            LinearLayout.LayoutParams(0, dp(142), 1f).apply { setMargins(0, 0, dp(5), 0) })
        categories.addView(categoryTile("📺", "TV", "Türkiye • Kürtçe • Dünya") { showTvCategories() },
            LinearLayout.LayoutParams(0, dp(142), 1f).apply { setMargins(dp(5), 0, dp(5), 0) })
        categories.addView(categoryTile("🎬", "Filmler", "Film kanalları") { showMovies() },
            LinearLayout.LayoutParams(0, dp(142), 1f).apply { setMargins(dp(5), 0, 0, 0) })
        column.addView(categories)

        addText(column, "Hızlı erişim", 17, cyan, true)
        addFeature(column, "📍  Arabam nerede?", "Park ettiğin yeri kaydet ve haritada aç") { showCar() }
        addFeature(column, "🎙  Sesli asistan", "Hey veya Muer diyerek komut ver") { showAssistant() }
        addText(column, "Araç modu", 16, cyan, true)
        addText(column, "Android Auto'da radyo ve sesli medya kullanılır. TV ve film videoları sürüş sırasında araç ekranında açılmaz.", 12, muted)
    }

    private fun categoryTile(icon: String, title: String, subtitle: String, action: () -> Unit): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(12), dp(6), dp(10))
            background = rounded(panel, 18)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
        tile.addView(label(icon, 31, white, true).apply { gravity = Gravity.CENTER })
        tile.addView(label(title, 14, white, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(7), 0, 0) })
        tile.addView(label(subtitle, 10, muted, false).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
        return tile
    }

    private fun setActiveNavigation(index: Int) {
        activeNavIndex = index
        navButtons.forEachIndexed { i, item ->
            val selected = i == index
            item.backgroundTintList = android.content.res.ColorStateList.valueOf(if (selected) cyan else panel)
            item.setTextColor(if (selected) Color.rgb(5, 16, 30) else white)
            item.alpha = if (selected) 1f else 0.82f
        }
    }

    private fun showRadio(kurdishOnly: Boolean) = showRadioCatalog(if (kurdishOnly) "kurdish" else "turkey")

    private fun showAllRadio() = showRadioCatalog("all")

    private fun showRadioCatalog(mode: String) {
        releaseTvPlayer()
        radioCatalogMode = mode
        radioKurdishMode = mode == "kurdish"
        setActiveNavigation(0)
        val column = pageColumn()
        val title = when (mode) { "all" -> "📻 Tüm Radyolar"; "kurdish" -> "🟣 Kürtçe Radyo"; else -> "🔵 Türkiye Radyoları" }
        addText(column, title, 22, white, true)
        addText(column, "Araçta Android Auto üzerinden de dinleyebilirsin.", 13, muted)
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.addView(button("Tümü", mode == "all") { showAllRadio() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(0, 0, dp(4), 0) })
        tabs.addView(button("Kürtçe", mode == "kurdish") { showRadio(true) }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        tabs.addView(button("Türkiye", mode == "turkey") { showRadio(false) }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(4), 0, 0, 0) })
        column.addView(tabs)
        val targetKey = if (mode == "kurdish") MuerCatalog.KEY_RADIO_KURDISH else MuerCatalog.KEY_RADIO_TURKISH
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("Yenile", false) { showRadioCatalog(mode) }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(0, 0, dp(5), 0) })
        actions.addView(button("M3U içe aktar", false) {
            importTarget = targetKey
            openM3u.launch(arrayOf("*/*"))
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(5), 0, 0, 0) })
        column.addView(actions)
        column.addView(button("İnternetten M3U bağlantısı ile güncelle", false) { showM3uUrlDialog(targetKey) })
        val stations = when (mode) {
            "all" -> MuerCatalog.radiosAll(this)
            "kurdish" -> MuerCatalog.radiosKurdish(this)
            else -> MuerCatalog.radiosTurkish(this)
        }
        addText(column, "${stations.size} istasyon", 13, cyan, true)
        addNowPlaying(column)
        val search = searchField("🔎  Radyo adı veya kategori ara")
        column.addView(search)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(list)
        fun render(query: String) {
            list.removeAllViews()
            val normalizedQuery = normalizeSpeech(query)
            val filtered = stations.filter { normalizeSpeech(it.name).contains(normalizedQuery) || normalizeSpeech(it.group).contains(normalizedQuery) }
            if (filtered.isEmpty()) addText(list, "Eşleşen radyo bulunamadı.", 14, muted)
            filtered.forEach { station ->
                val row = rowCard()
                val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(8), dp(10)) }
                info.addView(label(station.name, 15, white, true))
                info.addView(label(station.group.ifBlank { if (mode == "kurdish") "Kürtçe radyo" else "Türkiye radyosu" }, 11, muted, false))
                row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(button("▶", true) { playRadio(station) }, LinearLayout.LayoutParams(dp(62), dp(46)))
                list.addView(row)
            }
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        render("")
    }

    private fun addNowPlaying(column: LinearLayout) {
        val row = rowCard()
        val artwork = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = rounded(Color.rgb(8, 13, 27), 12)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        loadChannelLogo(artwork, currentRadioLogo)
        row.addView(artwork, LinearLayout.LayoutParams(dp(58), dp(58)))
        val text = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), 0, dp(8)) }
        text.addView(label("Şimdi çalıyor", 11, cyan, true))
        text.addView(label(currentRadioName, 14, white, true))
        text.addView(label("Radyo oynatıcısı", 10, muted, false))
        row.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(button("Duraklat", false) { controller?.pause() }, LinearLayout.LayoutParams(dp(96), dp(44)))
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
                        .setArtworkUri(Uri.parse(station.logo?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                            ?: "android.resource://$packageName/${R.drawable.muertv_default_logo}"))
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .build()
                )
                .build()
            mediaController.setMediaItem(item)
            mediaController.prepare()
            mediaController.play()
            currentRadioName = station.name
            currentRadioLogo = station.logo
            toast("Açılıyor: ${station.name}")
            showRadioCatalog(radioCatalogMode)
        } catch (error: Exception) {
            toast("Yayın açılamadı: ${error.localizedMessage ?: "bağlantı hatası"}")
        }
    }

    private fun showTv() = showTvCatalog("🟣 Kürtçe TV", MuerCatalog.tvKurdish(this), MuerCatalog.KEY_TV, "Kürtçe TV")

    private fun showTvCategories() {
        releaseTvPlayer()
        setActiveNavigation(1)
        val column = pageColumn()
        addText(column, "TV kategorileri", 22, white, true)
        addText(column, "Bir yayın grubu seç.", 13, muted)
        addFeature(column, "🟣 Kürtçe TV", "Kürtçe yayınlar ve resmî canlı yayın sayfaları") { showTv() }
        addFeature(column, "🇹🇷 Türkiye TV", "Ulusal, haber, spor, müzik ve diğer kanallar") { showTurkishTv() }
        addFeature(column, "🌍 Yabancı TV", "Yurt dışı yayın grupları") { showForeignTv() }
    }

    private fun showTurkishTv() = showTvCatalog("🔵 Türkiye TV", MuerCatalog.tvTurkish(this), MuerCatalog.KEY_TV_TURKISH, "Türkiye TV")

    private fun showForeignTv() = showTvCatalog("🌍 Yabancı TV", MuerCatalog.tvForeign(this), MuerCatalog.KEY_TV_FOREIGN, "Yabancı TV")

    private fun showMovies() = showTvCatalog("🎬 Film Kanalları", MuerCatalog.movies(this), MuerCatalog.KEY_MOVIES, "Film")

    private fun showTvCatalog(title: String, channels: List<StreamEntry>, targetKey: String, description: String) {
        activeTvTarget = targetKey
        setActiveNavigation(if (targetKey == MuerCatalog.KEY_MOVIES) 2 else 1)
        releaseTvPlayer()
        val column = pageColumn()
        addText(column, title, 22, white, true)
        addText(column, "${channels.size} yayın kaydı. Yayınların çalışması kanal sağlayıcısına bağlıdır.", 13, muted)
        val tabsScroll = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun tab(text: String, selected: Boolean, action: () -> Unit) {
            tabs.addView(button(text, selected, action), LinearLayout.LayoutParams(dp(116), dp(44)).apply { setMargins(0, 0, dp(6), 0) })
        }
        tab("🟣 Kürtçe", targetKey == MuerCatalog.KEY_TV) { showTv() }
        tab("🔵 Türkiye", targetKey == MuerCatalog.KEY_TV_TURKISH) { showTurkishTv() }
        tab("🌍 Yabancı", targetKey == MuerCatalog.KEY_TV_FOREIGN) { showForeignTv() }
        tab("🎬 Filmler", targetKey == MuerCatalog.KEY_MOVIES) { showMovies() }
        tabsScroll.addView(tabs)
        column.addView(tabsScroll)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("Listeyi yenile", false) { refreshContent(targetKey) }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(0, 0, dp(5), 0) })
        actions.addView(button("M3U içe aktar", false) {
            importTarget = targetKey
            openM3u.launch(arrayOf("*/*"))
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(5), 0, 0, 0) })
        column.addView(actions)
        column.addView(button("İnternetten M3U bağlantısı ile güncelle", false) { showM3uUrlDialog(targetKey) })
        val search = searchField("🔎  Kanal adı veya kategori ara")
        column.addView(search)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(list)
        fun render(query: String) {
            list.removeAllViews()
            val normalizedQuery = normalizeSpeech(query)
            val filtered = channels.filter { normalizeSpeech(it.name).contains(normalizedQuery) || normalizeSpeech(it.group).contains(normalizedQuery) }
            if (filtered.isEmpty()) {
                addText(list, "Eşleşen kanal bulunamadı.", 14, muted)
                return
            }
            if (query.isBlank() && (targetKey == MuerCatalog.KEY_TV_TURKISH || targetKey == MuerCatalog.KEY_TV_FOREIGN)) {
                filtered.groupBy { it.group.ifBlank { "Diğer" } }.forEach { (group, grouped) ->
                    addText(list, "${tvGroupIcon(group)}  $group", 16, cyan, true)
                    grouped.forEach { channel -> addChannelRow(list, channel, description) }
                }
            } else {
                filtered.forEach { channel -> addChannelRow(list, channel, description) }
            }
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        render("")
    }

    private fun addChannelRow(parent: LinearLayout, channel: StreamEntry, description: String) {
        val row = rowCard()
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(8), dp(10)) }
        info.addView(label(channel.name, 15, white, true))
        info.addView(label(channel.group.ifBlank { description }, 11, muted, false))
        row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(button("Aç", true) { playTv(channel) }, LinearLayout.LayoutParams(dp(70), dp(46)))
        parent.addView(row)
    }

    private fun tvGroupIcon(group: String): String {
        val g = normalizeSpeech(group)
        return when {
            g.contains("haber") -> "📰"
            g.contains("spor") -> "⚽"
            g.contains("muzik") -> "🎵"
            g.contains("cocuk") -> "🧸"
            g.contains("belgesel") -> "🌿"
            g.contains("dini") -> "🕌"
            g.contains("yurt disi") -> "🌍"
            g.contains("film") -> "🎬"
            else -> "📺"
        }
    }

    private fun refreshContent(targetKey: String) {
        when (targetKey) {
            MuerCatalog.KEY_RADIO_KURDISH -> showRadio(true)
            MuerCatalog.KEY_RADIO_TURKISH -> showRadio(false)
            MuerCatalog.KEY_TV -> showTv()
            MuerCatalog.KEY_TV_TURKISH -> showTurkishTv()
            MuerCatalog.KEY_TV_FOREIGN -> showForeignTv()
            MuerCatalog.KEY_MOVIES -> showMovies()
            else -> showHome()
        }
    }

    private fun playTv(channel: StreamEntry) {
        val direct = MuerCatalog.isDirectMedia(channel.url)
        if (!direct) {
            showTvWebPage(channel)
            return
        }
        releaseTvPlayer()
        val column = pageColumn()
        val playerHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val channelLogo = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_INSIDE; background = rounded(panel, 12); setPadding(dp(4), dp(4), dp(4), dp(4)) }
        loadChannelLogo(channelLogo, channel.logo)
        playerHeader.addView(channelLogo, LinearLayout.LayoutParams(dp(66), dp(66)))
        val channelTitle = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        channelTitle.addView(label(channel.name, 20, white, true))
        channelTitle.addView(label(channel.group.ifBlank { "Muer TV oynatıcı" }, 12, muted, false))
        playerHeader.addView(channelTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(playerHeader)
        addText(column, "TV ve film videoları telefon ekranında oynatılır. Android Auto'da video oynatma desteklenmez.", 12, muted)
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
        column.addView(button("⛶  Tam ekran yap", true) {
            tvPlayer?.pause()
            val intent = Intent(this, TvPlayerActivity::class.java)
                .putExtra(TvPlayerActivity.EXTRA_URL, channel.url)
                .putExtra(TvPlayerActivity.EXTRA_TITLE, channel.name)
                .putExtra(TvPlayerActivity.EXTRA_LOGO, channel.logo)
            startActivity(intent)
        })
        column.addView(button("TV listesine dön", false) { refreshContent(activeTvTarget) })
    }

    private fun showTvWebPage(channel: StreamEntry) {
        releaseTvPlayer()
        val column = pageColumn()
        val webHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val channelLogo = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_INSIDE; background = rounded(panel, 12); setPadding(dp(4), dp(4), dp(4), dp(4)) }
        loadChannelLogo(channelLogo, channel.logo)
        webHeader.addView(channelLogo, LinearLayout.LayoutParams(dp(62), dp(62)))
        webHeader.addView(label(channel.name, 20, white, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(12), 0, 0, 0) })
        column.addView(webHeader)
        addText(column, "Resmî canlı yayın sayfası", 12, muted)
        column.addView(button("Tam ekran için tarayıcıda aç", true) {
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
        column.addView(button("TV listesine dön", false) { refreshContent(activeTvTarget) })
    }

    private fun loadChannelLogo(view: ImageView, logoUrl: String?) {
        view.setImageResource(R.drawable.muertv_default_logo)
        val url = logoUrl?.trim().orEmpty()
        if (!url.startsWith("https://") && !url.startsWith("http://")) return
        view.tag = url
        Thread {
            try {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 5000
                connection.readTimeout = 7000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", "MuerTV-Android")
                val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                connection.disconnect()
                if (bitmap != null) runOnUiThread {
                    if (view.tag == url && !isFinishing) view.setImageBitmap(bitmap)
                }
            } catch (_: Exception) { /* Muer TV logo remains as the fallback. */ }
        }.start()
    }

    private fun showM3uUrlDialog(targetKey: String) {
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
                            refreshContent(targetKey)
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
        setActiveNavigation(3)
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
        addText(column, "Mikrofona dokunup ‘Hey’ veya ‘Muer’ de; istersen doğrudan komutunu da söyle. ‘Hey’ veya ‘Muer’ tek başına söylenince ‘Sizi dinliyorum Efendim’ diye cevap verir.", 14, muted)
        column.addView(button("🎙  Hey / Muer", true) { startVoiceInput() })
        addText(column, "Örnek komutlar", 17, cyan, true)
        listOf(
            "Hey, Türkiye radyolarını aç",
            "Hey, Kürtçe radyo aç",
            "TRT Kurdî aç",
            "TRT 1 aç",
            "Film kanallarını aç",
            "Arabam nerede?",
            "Radyoyu durdur",
            "Ayarları aç"
        ).forEach { addText(column, "•  $it", 14, white) }
        addText(column, "Gizlilik: Mikrofon, düğmeye bastığında açılır. Uygulama kapalıyken sürekli arka planda dinleme yapılmaz.", 12, muted)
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
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Hey, Muer veya doğrudan komutunu söyle")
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
        val normalizedRaw = normalizeSpeech(raw)
        val hasWakeWord = Regex("\\b(hey|muer)\\b").containsMatchIn(normalizedRaw)
        val command = normalizedRaw.replace(Regex("\\b(hey|muer)\\b"), " ").replace(Regex("\\s+"), " ").trim()
        // A bare Hey/Muer is the wake phrase; any other phrase spoken after tapping the mic is a direct command.
        if (hasWakeWord && command.isBlank()) {
            assistantAwaitingCommand = true
            speakAndListen("Sizi dinliyorum Efendim")
            return
        }
        assistantAwaitingCommand = false
        val isStopCommand = command.contains("durdur") || command.contains("duraklat") || command.contains("kapat")
        val requestedRadio = if (isStopCommand) null else MuerCatalog.radiosAll(this).firstOrNull { station ->
            val name = normalizeSpeech(station.name)
            name.isNotBlank() && command.contains(name)
        }
        when {
            requestedRadio != null -> {
                val isKurdish = MuerCatalog.radiosKurdish(this).any { it.id == requestedRadio.id }
                showRadio(isKurdish)
                playRadio(requestedRadio)
                speak("${requestedRadio.name} radyosunu açıyorum.")
            }
            command.contains("durdur") || command.contains("duraklat") || command.contains("kapat") -> {
                controller?.pause()
                tvPlayer?.pause()
                speak("Yayını duraklattım.")
            }
            command.contains("arabam") || command.contains("araba nerede") || command.contains("park") -> {
                showCar()
                val prefs = getSharedPreferences("muer_park", Context.MODE_PRIVATE)
                val lat = prefs.getString("lat", null)?.toDoubleOrNull()
                val lon = prefs.getString("lon", null)?.toDoubleOrNull()
                if (lat != null && lon != null) speakCarLocation(lat, lon) else speak("Henüz park yeri kaydetmedin.")
            }
            command.contains("ayar") || command.contains("katkida bulunan") -> {
                showSettings()
                speak("Ayarları açtım.")
            }
            command.contains("film") || command.contains("sinema") || command.contains("dizi") -> {
                showMovies()
                speak("Film kanallarını açtım.")
            }
            command.contains("turkiye tv") || command.contains("turk tv") || command.contains("trt 1") || command.contains("kanal d") || command.contains("atv") -> {
                val channels = MuerCatalog.tvTurkish(this)
                val requested = channels.firstOrNull { channel ->
                    val name = normalizeSpeech(channel.name)
                    command.contains(name) || name.contains(command)
                }
                if (requested != null) {
                    playTv(requested)
                    speak("${requested.name} kanalını açıyorum.")
                } else {
                    showTurkishTv()
                    speak("Türkiye TV listesini açtım.")
                }
            }
            command.contains("yabanci tv") || command.contains("foreign tv") -> {
                showForeignTv()
                speak("Yabancı TV listesini açtım.")
            }
            command.contains("trt kurdi") || command.contains("rudaw") || command.contains("kurdistan24") || command.contains("diyar tv") || command.contains("kurtce tv") -> {
                val channels = MuerCatalog.tvKurdish(this)
                val requested = channels.firstOrNull { channel ->
                    val name = normalizeSpeech(channel.name)
                    command.contains(name) || name.contains(command)
                }
                if (requested != null) {
                    playTv(requested)
                    speak("${requested.name} yayınını açıyorum.")
                } else {
                    showTv()
                    speak("Kürtçe TV listesini açtım.")
                }
            }
            command.contains("tum radyo") || command.contains("butun radyo") -> {
                showAllRadio()
                speak("Tüm radyo listelerini açtım.")
            }
            command.contains("turkiye radyo") || command.contains("turkce radyo") -> {
                showRadio(false)
                speak("Türkiye radyolarını açtım.")
            }
            command.contains("radyo") || command.contains("radio kurdi") || command.contains("denge zelal") || command.contains("denge cudi") || command.contains("govend") || command.contains("duhok") || command.contains("axa rojava") -> {
                val allStations = MuerCatalog.radiosAll(this)
                val requested = allStations.firstOrNull { station ->
                    val name = normalizeSpeech(station.name)
                    command.contains(name) || name.contains(command)
                }
                val station = requested ?: if (command.contains("turkiye") || command.contains("turkce")) {
                    MuerCatalog.radiosTurkish(this).firstOrNull()
                } else MuerCatalog.radiosKurdish(this).firstOrNull()
                showRadio(station?.let { MuerCatalog.radiosKurdish(this).any { it.id == station.id } } ?: true)
                if (station != null) {
                    playRadio(station)
                    speak("${station.name} radyosunu açıyorum.")
                } else speak("Radyo listesi boş.")
            }
            command.contains("tv") || command.contains("televizyon") -> {
                showTurkishTv()
                speak("Türkiye TV listesini açtım.")
            }
            command.contains("nasilsin") -> speak("İyiyim, teşekkür ederim. Sana nasıl yardımcı olayım?")
            else -> speak("Şu an radyo, TV, film kanalları, ayarlar veya park yerin konusunda yardımcı olabilirim.")
        }
    }

    private fun speakAndListen(message: String) {
        listenAfterSpeech = true
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "muer_listen_${System.currentTimeMillis()}")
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
        listenAfterSpeech = false
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "muer_${System.currentTimeMillis()}")
    }

    private fun showSupportDialog() {
        val email = TextView(this).apply {
            text = "nanek9225@gmail.com"
            textSize = 17f
            setTextColor(cyan)
            paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
            setPadding(dp(24), dp(18), dp(24), dp(18))
            setOnClickListener {
                val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:nanek9225@gmail.com?subject=Muer%20TV%20Destek"))
                val gmail = mail.setPackage("com.google.android.gm")
                try {
                    if (gmail.resolveActivity(packageManager) != null) startActivity(gmail)
                    else startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:nanek9225@gmail.com?subject=Muer%20TV%20Destek")))
                } catch (_: Exception) { toast("E-posta uygulaması bulunamadı") }
            }
        }
        AlertDialog.Builder(this)
            .setTitle("Destek")
            .setView(email)
            .setPositiveButton("Kapat", null)
            .show()
    }

    private fun showSettings() {
        releaseTvPlayer()
        setActiveNavigation(4)
        val column = pageColumn()
        addText(column, "Ayarlar", 22, white, true)
        addText(column, "Uygulama bilgileri ve güncellemeler", 13, muted)
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: "2.0.0"
        addText(column, "Muer TV sürümü: $version", 15, cyan, true)
        column.addView(button("Yeni sürüm var mı?", true) { checkForUpdates(true) })
        column.addView(button("Katkıda bulunanlar", false) { showContributors() })
        addText(column, "Yeni sürüm bulunduğunda burada ve uygulama açılışında bildirim gösterilir.", 12, muted)
    }

    private fun showContributors() {
        releaseTvPlayer()
        val column = pageColumn()
        addText(column, "Katkıda bulunanlar", 22, white, true)
        addText(column, "Muer TV'yi hazırlayanlar", 13, muted)
        val stage = FrameLayout(this).apply {
            background = rounded(panel, 18)
            clipChildren = true
            clipToPadding = true
        }
        val names = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        names.addView(label("Kenan Nuyan", 22, cyan, true).apply { gravity = Gravity.CENTER })
        names.addView(label("Eren Nuyan", 22, white, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0) })
        names.addView(label("MUER TV", 12, purple, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0) })
        stage.addView(names, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        column.addView(stage, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(250)).apply { setMargins(0, dp(12), 0, dp(12)) })
        ObjectAnimator.ofFloat(names, View.TRANSLATION_Y, -dp(70).toFloat(), dp(145).toFloat()).apply {
            duration = 3200L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = LinearInterpolator()
            start()
        }
        column.addView(button("Ayarlara dön", false) { showSettings() })
    }

    private fun checkForUpdates(showNoUpdateMessage: Boolean) {
        val updatePrefs = getSharedPreferences("muer_updates", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastCheck = updatePrefs.getLong("last_check", 0L)
        if (!showNoUpdateMessage && now - lastCheck < 5 * 60 * 1000L) return
        updatePrefs.edit().putLong("last_check", now).apply()
        if (UpdateConfig.GITHUB_OWNER.isBlank() || UpdateConfig.GITHUB_REPO.isBlank()) {
            if (showNoUpdateMessage) toast("Bu APK GitHub Actions deposundan üretilmemiş; otomatik güncelleme adresi bulunamadı.")
            return
        }
        Thread {
            var connection: HttpURLConnection? = null
            try {
                val endpoint = "https://api.github.com/repos/${UpdateConfig.GITHUB_OWNER}/${UpdateConfig.GITHUB_REPO}/releases/latest"
                connection = URL(endpoint).openConnection() as HttpURLConnection
                connection.connectTimeout = 10_000
                connection.readTimeout = 12_000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", "MuerTV-Android")
                if (connection.responseCode !in 200..299) throw IllegalStateException("GitHub Releases bulunamadı")
                val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val latestTag = json.optString("tag_name", "")
                val assets = json.optJSONArray("assets") ?: throw IllegalStateException("APK dosyası bulunamadı")
                var apkUrl: String? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.equals(UpdateConfig.APK_ASSET_NAME, true) || name.endsWith(".apk", true)) {
                        apkUrl = asset.optString("browser_download_url").takeIf { it.startsWith("https://") }
                        if (name.equals(UpdateConfig.APK_ASSET_NAME, true)) break
                    }
                }
                val current = packageManager.getPackageInfo(packageName, 0).versionName ?: "2.0.0"
                val availableUrl = apkUrl ?: throw IllegalStateException("Release içine MuerTV.apk eklenmemiş")
                if (compareVersions(latestTag, current) > 0) {
                    runOnUiThread {
                        if (updatePromptShown || isFinishing) return@runOnUiThread
                        updatePromptShown = true
                        AlertDialog.Builder(this)
                            .setTitle("Yeni versiyon var")
                            .setMessage("Muer TV'nin $latestTag sürümü hazır. Güncellemek ister misin?")
                            .setPositiveButton("Güncelle") { _, _ -> downloadUpdate(availableUrl) }
                            .show()
                    }
                } else if (showNoUpdateMessage) {
                    runOnUiThread { toast("Muer TV güncel.") }
                }
            } catch (error: Exception) {
                if (showNoUpdateMessage) runOnUiThread { toast("Güncelleme kontrol edilemedi: ${error.message ?: "bağlantı hatası"}") }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    private fun compareVersions(remoteTag: String, currentVersion: String): Int {
        fun parts(value: String) = value.trim().removePrefix("v").removePrefix("V")
            .split('.', '-', '+').take(3).map { it.toIntOrNull() ?: 0 }
        val a = parts(remoteTag)
        val b = parts(currentVersion)
        for (i in 0..2) {
            val difference = (a.getOrNull(i) ?: 0).compareTo(b.getOrNull(i) ?: 0)
            if (difference != 0) return difference
        }
        return 0
    }

    private fun downloadUpdate(downloadUrl: String) {
        toast("Yeni sürüm indiriliyor...")
        Thread {
            try {
                val connection = URL(downloadUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", "MuerTV-Android")
                if (connection.responseCode !in 200..299) throw IllegalStateException("APK indirilemedi")
                val updateDir = File(cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(updateDir, "MuerTV-update.apk")
                connection.inputStream.use { input -> FileOutputStream(apkFile).use { output -> input.copyTo(output) } }
                connection.disconnect()
                runOnUiThread { installUpdate(apkFile) }
            } catch (error: Exception) {
                runOnUiThread { toast("Güncelleme indirilemedi: ${error.message ?: "hata"}") }
            }
        }.start()
    }

    private fun installUpdate(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            pendingUpdateFile = apkFile
            toast("Güncellemek için bu uygulamaya bilinmeyen uygulama yükleme izni ver.")
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(installIntent)
        } catch (error: Exception) {
            toast("Kurulum açılamadı: ${error.message ?: "hata"}")
        }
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

    private fun searchField(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        setHintTextColor(muted)
        setTextColor(white)
        textSize = 14f
        setSingleLine(true)
        setPadding(dp(14), dp(8), dp(14), dp(8))
        background = rounded(panel, 14)
        inputType = InputType.TYPE_CLASS_TEXT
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

    override fun onResume() {
        super.onResume()
        checkForUpdates(false)
        updateHandler.removeCallbacks(updatePoller)
        updateHandler.postDelayed(updatePoller, 10 * 60 * 1000L)
        val file = pendingUpdateFile
        if (file != null && file.exists() && (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls())) {
            pendingUpdateFile = null
            installUpdate(file)
        }
    }

    override fun onPause() {
        updateHandler.removeCallbacks(updatePoller)
        super.onPause()
    }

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
        updateHandler.removeCallbacks(updatePoller)
        releaseTvPlayer()
        tts?.stop()
        tts?.shutdown()
        controller?.release()
        controller = null
        super.onDestroy()
    }
}
