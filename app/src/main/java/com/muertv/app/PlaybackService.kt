package com.muertv.app

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

@UnstableApi
class PlaybackService : MediaLibraryService() {
    private var librarySession: MediaLibrarySession? = null
    private lateinit var player: ExoPlayer
    private val searchResults = mutableMapOf<String, List<MediaItem>>()

    private val callback = object : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(folder("root", "Muer TV • Radyo"), params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val all = MuerCatalog.radiosAll(this@PlaybackService)
            val items = when (parentId) {
                "root" -> listOf(
                    folder("all_radios", "📻 Tüm Radyolar"),
                    folder("turkey_radios", "🇹🇷 Türkiye Radyoları"),
                    folder("kurdish_radios", "🟣 Kürtçe Radyolar")
                )
                "all_radios" -> all.map { stationItem(it) }
                "turkey_radios" -> MuerCatalog.radiosTurkish(this@PlaybackService).map { stationItem(it) }
                "kurdish_radios" -> MuerCatalog.radiosKurdish(this@PlaybackService).map { stationItem(it) }
                else -> emptyList()
            }
            val start = (page * pageSize).coerceIn(0, items.size)
            val end = (start + pageSize).coerceIn(start, items.size)
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(start, end)), params))
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            val normalized = normalizeQuery(query)
            val allStations = MuerCatalog.radiosAll(this@PlaybackService)
            val namedMatches = allStations.filter { normalizeQuery(it.name).contains(normalized) && normalized.length >= 2 }
            val categoryStations = when {
                normalized.contains("turkiye") || normalized.contains("turkce") || normalized == "turk" ->
                    MuerCatalog.radiosTurkish(this@PlaybackService)
                normalized.contains("kurtce") || normalized.contains("kurdi") || normalized.contains("kurdish") ->
                    MuerCatalog.radiosKurdish(this@PlaybackService)
                else -> null
            }
            val matches = when {
                normalized.isBlank() || normalized == "radyo" || normalized == "radyolar" || normalized == "tum radyolar" -> allStations
                namedMatches.isNotEmpty() -> namedMatches
                categoryStations != null -> categoryStations
                else -> allStations.filter { normalizeQuery(it.name).contains(normalized) || normalizeQuery(it.group).contains(normalized) }
            }.map { stationItem(it) }
            searchResults["${browser.packageName}:$query"] = matches
            session.notifySearchResultChanged(browser, query, matches.size, params)
            return Futures.immediateFuture(LibraryResult.ofVoid(params))
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val item = when (mediaId) {
                "root" -> folder("root", "Muer TV • Radyo")
                "all_radios" -> folder("all_radios", "📻 Tüm Radyolar")
                "turkey_radios" -> folder("turkey_radios", "🇹🇷 Türkiye Radyoları")
                "kurdish_radios" -> folder("kurdish_radios", "🟣 Kürtçe Radyolar")
                else -> MuerCatalog.radiosAll(this@PlaybackService).firstOrNull { it.id == mediaId }?.let { stationItem(it) }
            }
            val result = if (item != null) LibraryResult.ofItem(item, null)
                else LibraryResult.ofError<MediaItem>(LibraryResult.RESULT_ERROR_BAD_VALUE)
            return Futures.immediateFuture(result)
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val items = searchResults["${browser.packageName}:$query"].orEmpty()
            val start = (page * pageSize).coerceIn(0, items.size)
            val end = (start + pageSize).coerceIn(start, items.size)
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(start, end)), params))
        }
    }

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this)
            .setHandleAudioBecomingNoisy(true)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        val launchIntent = Intent(this, MainActivity::class.java)
        val sessionActivity = PendingIntent.getActivity(
            this, 0, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        librarySession = MediaLibrarySession.Builder(this, player, callback)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = librarySession

    override fun onDestroy() {
        player.release()
        librarySession?.release()
        librarySession = null
        super.onDestroy()
    }


    private fun normalizeQuery(value: String): String = value.lowercase(java.util.Locale("tr", "TR"))
        .replace('ı', 'i').replace('î', 'i').replace('û', 'u').replace('ê', 'e')
        .replace('ş', 's').replace('ğ', 'g').replace('ü', 'u').replace('ö', 'o').replace('ç', 'c')
        .replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun folder(id: String, title: String): MediaItem =
        MediaItem.Builder().setMediaId(id).setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false).build()
        ).build()

    private fun stationItem(entry: StreamEntry): MediaItem =
        MediaItem.Builder().setMediaId(entry.id).setUri(entry.url).setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(entry.name)
                .setArtist(if (MuerCatalog.radiosKurdish(this).any { it.id == entry.id }) "Kürtçe Radyo" else "Türkiye Radyosu")
                .setArtworkUri(Uri.parse(entry.logo?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                    ?: "android.resource://$packageName/${R.drawable.muertv_default_logo}"))
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .build()
        ).build()
}
