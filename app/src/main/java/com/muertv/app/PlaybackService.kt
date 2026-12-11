package com.muertv.app

import android.app.PendingIntent
import android.content.Intent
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
        ): ListenableFuture<LibraryResult<MediaItem>> {
            return Futures.immediateFuture(LibraryResult.ofItem(folder("root", "Muer TV"), params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val items = when (parentId) {
                "root" -> listOf(
                    folder("kurdish", "Kürtçe Radyolar"),
                    folder("turkey", "Türkiye Radyoları")
                )
                "kurdish" -> MuerCatalog.radiosKurdish(this@PlaybackService).map { stationItem(it) }
                "turkey" -> MuerCatalog.radiosTurkish(this@PlaybackService).map { stationItem(it) }
                else -> emptyList()
            }
            val start = (page * pageSize).coerceIn(0, items.size)
            val end = (start + pageSize).coerceIn(start, items.size)
            return Futures.immediateFuture(
                LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(start, end)), params)
            )
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            val matches = MuerCatalog.radiosAll(this@PlaybackService)
                .filter { it.name.contains(query, ignoreCase = true) }
                .map { stationItem(it) }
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
                "root" -> folder("root", "Muer TV")
                "kurdish" -> folder("kurdish", "Kürtçe Radyolar")
                "turkey" -> folder("turkey", "Türkiye Radyoları")
                else -> MuerCatalog.radiosAll(this@PlaybackService)
                    .firstOrNull { it.id == mediaId }
                    ?.let { stationItem(it) }
            }
            val result = if (item != null) {
                LibraryResult.ofItem(item, null)
            } else {
                LibraryResult.ofError<MediaItem>(LibraryResult.RESULT_ERROR_BAD_VALUE)
            }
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
            return Futures.immediateFuture(
                LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(start, end)), params)
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this).build()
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

    private fun folder(id: String, title: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build()
            )
            .build()

    private fun stationItem(entry: StreamEntry): MediaItem =
        MediaItem.Builder()
            .setMediaId(entry.id)
            .setUri(entry.url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(entry.name)
                    .setArtist("Muer TV • Radyo")
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()
}
