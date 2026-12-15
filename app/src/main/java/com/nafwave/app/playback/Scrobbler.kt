package com.nafwave.app.playback

import android.content.Context
import androidx.media3.common.MediaItem
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Scrobbling ke ListenBrainz (cukup token akun, tanpa kunci API). Gagal kirim disimpan dan dicoba lagi. */
object Scrobbler {
    private const val API = "https://api.listenbrainz.org/1"
    private const val EXT = "nafwave_ext"
    private val json = "application/json".toMediaType()

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(EXT, Context.MODE_PRIVATE)
    fun token(c: Context) = prefs(c).getString("lb_token", "").orEmpty()
    fun user(c: Context) = prefs(c).getString("lb_user", "").orEmpty()
    fun loggedIn(c: Context) = token(c).isNotBlank() && user(c).isNotBlank()
    private fun enabled(c: Context) = prefs(c).getBoolean("scrobble_on", true) && loggedIn(c)

    fun logout(c: Context) = prefs(c).edit().remove("lb_token").remove("lb_user").remove("lb_queue").apply()

    /** Periksa token; mengembalikan nama pengguna atau null. Jalankan di thread latar. */
    fun login(c: Context, token: String): String? = runCatching {
        val req = Request.Builder().url("$API/validate-token").header("Authorization", "Token ${token.trim()}").build()
        Net.client.newCall(req).execute().use { r ->
            val o = JSONObject(r.body?.string().orEmpty())
            if (o.optBoolean("valid")) o.optString("user_name").takeIf { it.isNotBlank() } else null
        }
    }.getOrNull()?.also { prefs(c).edit().putString("lb_token", token.trim()).putString("lb_user", it).apply() }

    private fun meta(item: MediaItem): JSONObject? {
        val title = item.mediaMetadata.title?.toString()?.trim().orEmpty()
        val artist = item.mediaMetadata.artist?.toString()?.removeSuffix(" - Topic")?.trim().orEmpty()
        if (title.isEmpty() || artist.isEmpty()) return null
        return JSONObject().put("artist_name", artist).put("track_name", title)
            .put("additional_info", JSONObject().put("media_player", "NafWave").put("submission_client", "NafWave"))
    }

    private fun post(c: Context, type: String, payload: JSONArray): Boolean = runCatching {
        val body = JSONObject().put("listen_type", type).put("payload", payload).toString().toRequestBody(json)
        val req = Request.Builder().url("$API/submit-listens").header("Authorization", "Token ${token(c)}").post(body).build()
        Net.client.newCall(req).execute().use { it.isSuccessful }
    }.getOrDefault(false)

    /** Status "sedang diputar". Tidak diantrekan bila gagal. */
    fun nowPlaying(c: Context, item: MediaItem) {
        if (!enabled(c) || !prefs(c).getBoolean("scrobble_now", true)) return
        val m = meta(item) ?: return
        Thread { post(c, "playing_now", JSONArray().put(JSONObject().put("track_metadata", m))) }.start()
    }

    /** Laporan dengar (scrobble); bila gagal masuk antrean dan dikirim bersama laporan berikutnya. */
    fun scrobble(c: Context, item: MediaItem, startedAtSec: Long) {
        if (!enabled(c)) return
        val m = meta(item) ?: return
        val entry = JSONObject().put("listened_at", startedAtSec).put("track_metadata", m)
        Thread {
            synchronized(this) {
                val queue = runCatching { JSONArray(prefs(c).getString("lb_queue", "[]")) }.getOrDefault(JSONArray())
                queue.put(entry)
                val ok = post(c, if (queue.length() > 1) "import" else "single", queue)
                val keep = if (ok) JSONArray() else JSONArray().also { a ->
                    for (i in maxOf(0, queue.length() - 200) until queue.length()) a.put(queue.get(i))
                }
                prefs(c).edit().putString("lb_queue", keep.toString()).apply()
            }
        }.start()
    }
}
