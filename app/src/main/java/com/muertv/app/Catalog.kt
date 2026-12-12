package com.muertv.app

import android.content.Context
import android.net.Uri

/** A single M3U entry. The source URL is supplied by the playlist publisher. */
data class StreamEntry(
    val name: String,
    val url: String,
    val group: String = "",
    val logo: String? = null
) {
    val id: String get() = name.lowercase().replace(Regex("[^a-z0-9]+"), "_") + "_" + url.hashCode().toUInt().toString(16)
}

object M3uParser {
    fun parse(text: String): List<StreamEntry> {
        val result = mutableListOf<StreamEntry>()
        var name = ""
        var group = ""
        var logo: String? = null
        text.removePrefix("\uFEFF").lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    name = line.substringAfterLast(',').trim().ifBlank { "İsimsiz yayın" }
                    group = Regex("group-title=\"([^\"]*)\"", RegexOption.IGNORE_CASE)
                        .find(line)?.groupValues?.getOrNull(1).orEmpty()
                    logo = Regex("(?:tvg-logo|logo)=\"([^\"]*)\"", RegexOption.IGNORE_CASE)
                        .find(line)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                }
                line.isNotBlank() && !line.startsWith("#") -> {
                    if (name.isNotBlank() && (line.startsWith("http://") || line.startsWith("https://"))) {
                        result.add(StreamEntry(name, line, group, logo))
                    }
                    name = ""
                    group = ""
                    logo = null
                }
            }
        }
        return result.distinctBy { it.url }
    }
}

object MuerCatalog {
    private const val PREFS = "muer_tv_lists"
    const val KEY_RADIO_KURDISH = "radio_kurdish_m3u"
    const val KEY_RADIO_TURKISH = "radio_turkish_m3u"
    const val KEY_RADIO_ALL = "radio_all_m3u"
    const val KEY_TV = "tv_kurdish_m3u"
    const val KEY_TV_TURKISH = "tv_turkish_m3u"
    const val KEY_TV_FOREIGN = "tv_foreign_m3u"
    const val KEY_MOVIES = "movies_m3u"

    private fun readAsset(context: Context, file: String): String =
        context.assets.open(file).bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun importedOrAsset(context: Context, key: String, file: String): String {
        val imported = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null)
        return imported?.takeIf { it.contains("#EXTINF", ignoreCase = true) } ?: readAsset(context, file)
    }

    fun radiosKurdish(context: Context): List<StreamEntry> =
        M3uParser.parse(importedOrAsset(context, KEY_RADIO_KURDISH, "kurtce-radyolar.m3u"))

    fun radiosTurkish(context: Context): List<StreamEntry> =
        M3uParser.parse(importedOrAsset(context, KEY_RADIO_TURKISH, "radyolar-turkiye.m3u"))

    fun radiosAll(context: Context): List<StreamEntry> =
        (radiosTurkish(context) + radiosKurdish(context)).distinctBy { it.url }

    fun tvKurdish(context: Context): List<StreamEntry> =
        M3uParser.parse(importedOrAsset(context, KEY_TV, "kurtce-tv.m3u"))

    fun tvTurkish(context: Context): List<StreamEntry> =
        M3uParser.parse(importedOrAsset(context, KEY_TV_TURKISH, "tv-turkiye.m3u"))

    fun tvForeign(context: Context): List<StreamEntry> =
        M3uParser.parse(importedOrAsset(context, KEY_TV_FOREIGN, "tv-yabanci.m3u"))

    fun movies(context: Context): List<StreamEntry> =
        M3uParser.parse(importedOrAsset(context, KEY_MOVIES, "film-kanallari.m3u"))

    /** Kept as a compatibility alias for the Kurdish TV list. */
    fun tv(context: Context): List<StreamEntry> = tvKurdish(context)

    fun saveImported(context: Context, key: String, contents: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(key, contents).apply()
    }

    fun isDirectMedia(url: String): Boolean {
        val value = url.lowercase()
        return listOf(".m3u8", ".mpd", ".mp4", ".m4v", ".ts", ".mp3", ".aac", ".ogg", ".opus", ".flac")
            .any { value.contains(it) } || value.contains("/stream") || value.endsWith("/;")
    }

    fun mediaUri(url: String): Uri = Uri.parse(url)
}
