package com.nafwave.app.playback

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class YtPlaylist(val id: String, val title: String, val subtitle: String)

/**
 * Akun YouTube Music: login lewat halaman resmi Google (WebView), lalu pustaka dibaca dengan cookie sesi.
 * Cookie hanya disimpan di HP ini. Memakai endpoint internal YouTube Music, jadi bisa berubah sewaktu-waktu.
 */
object YtMusic {
    const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 13; SM-A135F) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    const val LOGIN_URL = "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true" +
        "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"
    private const val ORIGIN = "https://music.youtube.com"
    private const val VERSION = "1.20250101.01.00"
    private val json = "application/json".toMediaType()
    private val client = Net.client.newBuilder().readTimeout(30, TimeUnit.SECONDS).build()
    private var prefs: SharedPreferences? = null

    var cookie by mutableStateOf("")
        private set
    val loggedIn get() = sapisid() != null

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("ytmusic", Context.MODE_PRIVATE)
        prefs = p
        cookie = p.getString("cookie", "").orEmpty()
    }

    /** Simpan cookie dari WebView bila memuat SAPISID (tanda sudah login). */
    fun accept(context: Context, raw: String): Boolean {
        init(context)
        if (!raw.split(";").any { it.trim().startsWith("SAPISID=") || it.trim().startsWith("__Secure-3PAPISID=") }) return false
        cookie = raw
        prefs?.edit()?.putString("cookie", raw)?.apply()
        return true
    }

    fun logout() {
        cookie = ""
        prefs?.edit()?.remove("cookie")?.apply()
        runCatching { android.webkit.CookieManager.getInstance().removeAllCookies(null) }
    }

    private fun sapisid(): String? {
        val parts = cookie.split(";").map { it.trim() }
        return (parts.firstOrNull { it.startsWith("SAPISID=") } ?: parts.firstOrNull { it.startsWith("__Secure-3PAPISID=") })
            ?.substringAfter('=')?.takeIf { it.isNotBlank() }
    }

    private fun sha1(text: String) = MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun base() = JSONObject().put("context", JSONObject().put("client", JSONObject()
        .put("clientName", "WEB_REMIX").put("clientVersion", VERSION).put("hl", ContentPrefs.hl).put("gl", ContentPrefs.gl)))

    private fun post(body: JSONObject): JSONObject {
        val id = sapisid() ?: throw IOException("Belum masuk ke YouTube Music.")
        val ts = System.currentTimeMillis() / 1000
        val request = Request.Builder().url("$ORIGIN/youtubei/v1/browse?prettyPrint=false")
            .header("Cookie", cookie)
            .header("Authorization", "SAPISIDHASH ${ts}_${sha1("$ts $id $ORIGIN")}")
            .header("X-Goog-AuthUser", "0").header("Origin", ORIGIN).header("X-Origin", ORIGIN).header("Referer", "$ORIGIN/")
            .header("User-Agent", BROWSER_UA).header("X-Youtube-Client-Name", "67").header("X-Youtube-Client-Version", VERSION)
            .post(body.toString().toRequestBody(json)).build()
        client.newCall(request).execute().use {
            if (it.code == 401 || it.code == 403) throw IOException("Sesi YouTube Music habis. Masuk lagi.")
            if (!it.isSuccessful) throw IOException("YouTube Music menolak permintaan (${it.code}).")
            return JSONObject(it.body?.string().orEmpty())
        }
    }

    private fun walk(node: Any?, key: String, found: (JSONObject) -> Unit) {
        when (node) {
            is JSONObject -> node.keys().forEach { k ->
                val v = node.opt(k)
                if (k == key && v is JSONObject) found(v) else walk(v, key, found)
            }
            is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), key, found)
        }
    }

    private fun nextToken(page: JSONObject): String? {
        var token: String? = null
        walk(page, "continuationCommand") { if (token == null) token = it.optString("token").takeIf { t -> t.isNotBlank() } }
        if (token == null) walk(page, "nextContinuationData") { if (token == null) token = it.optString("continuation").takeIf { t -> t.isNotBlank() } }
        return token
    }

    private fun pages(browseId: String, limit: Int, each: (JSONObject) -> Unit) {
        var page = post(base().put("browseId", browseId))
        var n = 0
        while (true) {
            each(page)
            val token = nextToken(page) ?: break
            if (++n >= limit) break
            page = post(base().put("continuation", token))
        }
    }

    private fun JSONObject.firstRun(key: String) = optJSONObject(key)?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()

    private fun JSONObject.allRuns(key: String) = optJSONObject(key)?.optJSONArray("runs")
        ?.let { runs -> (0 until runs.length()).joinToString("") { runs.getJSONObject(it).optString("text") } }.orEmpty()

    /** Lagu yang disukai ditaruh pertama, lalu playlist di pustaka akun. */
    suspend fun playlists(): List<YtPlaylist> = withContext(Dispatchers.IO) {
        val out = LinkedHashMap<String, YtPlaylist>()
        out["VLLM"] = YtPlaylist("VLLM", "Lagu yang disukai", "Favorit akun YouTube Music")
        pages("FEmusic_liked_playlists", 5) { page ->
            walk(page, "musicTwoRowItemRenderer") { o ->
                val id = o.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                val title = o.firstRun("title")
                if (id.startsWith("VL") && title.isNotBlank()) out.putIfAbsent(id, YtPlaylist(id, title, o.allRuns("subtitle")))
            }
            walk(page, "musicResponsiveListItemRenderer") { o ->
                val id = o.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                val title = o.optJSONArray("flexColumns")?.optJSONObject(0)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.firstRun("text").orEmpty()
                if (id.startsWith("VL") && title.isNotBlank()) out.putIfAbsent(id, YtPlaylist(id, title, ""))
            }
        }
        out.values.toList()
    }

    private fun toMedia(o: JSONObject): MediaItem? {
        val videoId = o.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
        if (videoId.isBlank()) return null
        val cols = o.optJSONArray("flexColumns") ?: return null
        fun col(i: Int) = cols.optJSONObject(i)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
        val title = col(0)?.firstRun("text").orEmpty().ifBlank { return null }
        val runs = col(1)?.optJSONObject("text")?.optJSONArray("runs")
        val artists = runs?.let { r ->
            (0 until r.length()).map { r.getJSONObject(it) }.filter {
                it.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty().startsWith("UC")
            }.map { it.optString("text") }
        }.orEmpty()
        val artist = artists.joinToString(", ").ifBlank { runs?.optJSONObject(0)?.optString("text").orEmpty() }
        val thumbs = o.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val art = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() }
        val url = "https://www.youtube.com/watch?v=$videoId"
        return MediaItem.Builder().setMediaId(url).setUri(url).setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setArtist(artist.ifBlank { null }).setArtworkUri(art?.let(Uri::parse)).build()
        ).build()
    }

    /** Semua lagu satu playlist (hingga sekitar 4.000), [onCount] dipanggil tiap halaman. */
    suspend fun songs(playlistId: String, onCount: (Int) -> Unit): List<MediaItem> = withContext(Dispatchers.IO) {
        val out = LinkedHashMap<String, MediaItem>()
        pages(playlistId, 40) { page ->
            walk(page, "musicResponsiveListItemRenderer") { o -> toMedia(o)?.let { out.putIfAbsent(it.mediaId, it) } }
            onCount(out.size)
        }
        out.values.toList()
    }
}
