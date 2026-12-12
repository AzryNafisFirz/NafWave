package com.nafwave.app.playback

import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** timeMs = -1 berarti lirik tidak tersinkron. */
data class LyricLine(val timeMs: Long, val text: String)

object Lyrics {
    private val client = OkHttpClient()
    private val stamp = Regex("""\[(\d+):(\d+(?:\.\d+)?)]""")
    private val noise = Regex("""\s*[(\[][^)\]]*(official|video|audio|lyric|visualizer)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)

    suspend fun load(title: String, artist: String, durationMs: Long): List<LyricLine> = withContext(Dispatchers.IO) {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title.replace(noise, "").trim())
            .addQueryParameter("artist_name", artist.removeSuffix(" - Topic").takeUnless { it == "<unknown>" }.orEmpty())
            .build()
        val request = Request.Builder().url(url).header("User-Agent", "NafWave/0.3").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("LRCLIB ${response.code}")
            val array = JSONArray(response.body!!.string())
            val seconds = durationMs / 1000.0
            // Versi dengan durasi berbeda jauh akan membuat lirik meleset, jadi dibuang.
            val matches = (0 until array.length()).map { array.getJSONObject(it) }
                .filter { seconds <= 0 || abs(it.optDouble("duration") - seconds) <= 7 }
            val synced = matches.firstNotNullOfOrNull { it.textOrNull("syncedLyrics") }
            if (synced != null) parse(synced)
            else matches.firstNotNullOfOrNull { it.textOrNull("plainLyrics") }
                ?.lines()?.map { LyricLine(-1, it) }.orEmpty()
        }
    }

    private fun JSONObject.textOrNull(key: String) =
        if (isNull(key)) null else optString(key).ifBlank { null }

    private fun parse(lrc: String): List<LyricLine> = lrc.lines().mapNotNull { line ->
        val match = stamp.find(line) ?: return@mapNotNull null
        val (min, sec) = match.destructured
        LyricLine(min.toLong() * 60_000 + (sec.toDouble() * 1000).toLong(), line.substring(match.range.last + 1).trim())
    }
}
