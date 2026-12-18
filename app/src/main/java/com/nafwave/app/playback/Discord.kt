package com.nafwave.app.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

/** Akun Discord untuk aktivitas profil (cara Metrolist: login lewat WebView, token disimpan di perangkat). */
object Discord {
    private const val EXT = "nafwave_ext"
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(EXT, Context.MODE_PRIVATE)

    fun token(c: Context) = prefs(c).getString("dc_token", "").orEmpty()
    fun user(c: Context) = prefs(c).getString("dc_name", "").orEmpty()
    fun loggedIn(c: Context) = token(c).isNotBlank()

    fun logout(c: Context) = prefs(c).edit().remove("dc_token").remove("dc_name").remove("dc_avatar").apply()

    /** Periksa token ke Discord; mengembalikan nama tampilan atau null. Jalankan di thread latar. */
    fun login(c: Context, rawToken: String): String? {
        val t = rawToken.trim().trim('"')
        if (t.length < 20) return null
        return runCatching {
            val req = Request.Builder().url("https://discord.com/api/v9/users/@me").header("Authorization", t).build()
            Net.client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@use null
                val o = JSONObject(r.body?.string().orEmpty())
                val name = o.optString("global_name").ifBlank { o.optString("username") }
                if (name.isBlank()) null else {
                    prefs(c).edit().putString("dc_token", t).putString("dc_name", name)
                        .putString("dc_avatar", o.optString("avatar")).apply()
                    name
                }
            }
        }.getOrNull()
    }

    // ---------- Gateway & status "Mendengarkan" ----------
    private const val GATEWAY = "wss://gateway.discord.gg/?v=10&encoding=json"
    private val main = Handler(Looper.getMainLooper())
    private var ws: WebSocket? = null
    private var ready = false
    private var seq: Int? = null
    private var beat: Runnable? = null
    private var lastTry = 0L
    private var pending: JSONObject? = null   // aktivitas terakhir yang ingin ditampilkan (null = kosong)
    /** online, idle, dnd, atau invisible; diambil dari Pengaturan > Discord. */
    private var status = "online"
    private fun readStatus(c: Context) { status = prefs(c).getString("discord_status", "online") ?: "online" }

    fun enabled(c: Context) = loggedIn(c) && prefs(c).getBoolean("discord_on", true)
    private fun appId(c: Context) = prefs(c).getString("discord_appid", "").orEmpty().trim()

    private fun send(o: JSONObject) { ws?.send(o.toString()) }

    private fun connect(c: Context) {
        val now = System.currentTimeMillis()
        if (ws != null || now - lastTry < 15_000) return   // jeda 15 detik antar percobaan sambung
        lastTry = now
        val app = c.applicationContext
        ws = Net.client.newWebSocket(Request.Builder().url(GATEWAY).build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val o = runCatching { JSONObject(text) }.getOrNull() ?: return
                if (o.has("s") && !o.isNull("s")) seq = o.optInt("s")
                when (o.optInt("op")) {
                    10 -> {
                        val every = o.getJSONObject("d").optLong("heartbeat_interval", 41_250)
                        startBeat(webSocket, every)
                        identify(app)
                    }
                    1 -> webSocket.send(JSONObject().put("op", 1).put("d", seq ?: JSONObject.NULL).toString())
                    7, 9 -> reset(webSocket)   // diminta sambung ulang / sesi tidak valid
                    0 -> if (o.optString("t") == "READY") { ready = true; pushPresence() }
                }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = reset(webSocket)
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = reset(webSocket)
        })
    }

    private fun startBeat(w: WebSocket, every: Long) {
        beat?.let { main.removeCallbacks(it) }
        val r = object : Runnable {
            override fun run() {
                if (ws !== w) return
                w.send(JSONObject().put("op", 1).put("d", seq ?: JSONObject.NULL).toString())
                main.postDelayed(this, every)
            }
        }
        beat = r
        main.postDelayed(r, (every * 0.5).toLong())
    }

    private fun identify(c: Context) {
        val props = JSONObject().put("os", "Android").put("browser", "Discord Android").put("device", "Android")
        val d = JSONObject().put("token", token(c)).put("capabilities", 65).put("properties", props)
            .put("compress", false)
            .put("presence", JSONObject().put("status", status).put("since", 0).put("activities", JSONArray()).put("afk", true))
        send(JSONObject().put("op", 2).put("d", d))
    }

    private fun reset(w: WebSocket) {
        if (ws !== w) return
        beat?.let { main.removeCallbacks(it) }
        ws = null; ready = false; seq = null
    }

    private fun pushPresence() {
        if (!ready) return
        val act = pending
        val d = JSONObject().put("since", JSONObject.NULL)
            .put("activities", if (act == null) JSONArray() else JSONArray().put(act))
            .put("status", status).put("afk", false)
        send(JSONObject().put("op", 3).put("d", d))
    }

    /** Ubah URL sampul menjadi aset Discord (perlu Application ID). Mengembalikan "mp:..." atau null. */
    private fun externalImage(c: Context, url: String): String? {
        val id = appId(c)
        if (id.isBlank() || !url.startsWith("http")) return null
        return runCatching {
            val body = JSONObject().put("urls", JSONArray().put(url)).toString()
                .toRequestBody("application/json".toMediaType())
            val req = Request.Builder().url("https://discord.com/api/v9/applications/$id/external-assets")
                .header("Authorization", token(c)).post(body).build()
            Net.client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@use null
                JSONArray(r.body?.string().orEmpty()).optJSONObject(0)?.optString("external_asset_path")
                    ?.takeIf { it.isNotBlank() }?.let { "mp:$it" }
            }
        }.getOrNull()
    }

    /** Tampilkan lagu yang sedang diputar. positionMs/durationMs untuk bilah waktu (durasi <= 0: tanpa bilah). */
    fun update(c: Context, item: MediaItem, positionMs: Long, durationMs: Long) {
        if (!enabled(c)) { clear(c); return }
        readStatus(c)
        val title = item.mediaMetadata.title?.toString()?.trim().orEmpty()
        val artist = item.mediaMetadata.artist?.toString()?.removeSuffix(" - Topic")?.trim().orEmpty()
        if (title.isEmpty()) return
        val art = item.mediaMetadata.artworkUri?.toString().orEmpty()
        Thread {
            val img = if (prefs(c).getBoolean("discord_art", true)) externalImage(c, art) else null
            val start = System.currentTimeMillis() - positionMs
            val actName = prefs(c).getString("discord_name", "NafWave").orEmpty().trim().ifBlank { "NafWave" }.take(60)
            val actType = (prefs(c).getString("discord_type", "2") ?: "2").toIntOrNull() ?: 2
            val a = JSONObject().put("type", actType).put("name", actName)
                .put("details", title.take(128))
                .put("state", artist.ifBlank { "NafWave" }.take(128))
            if (prefs(c).getBoolean("discord_time", true)) {
                if (durationMs > 0) a.put("timestamps", JSONObject().put("start", start).put("end", start + durationMs))
                else a.put("timestamps", JSONObject().put("start", start))
            }
            if (img != null) a.put("assets", JSONObject().put("large_image", img).put("large_text", title.take(128)))
            val app = appId(c); if (app.isNotBlank()) a.put("application_id", app)
            // Tombol tautan: hanya untuk lagu YouTube (mediaId berupa tautan tontonan).
            val link = item.mediaId
            if (prefs(c).getBoolean("discord_button", true) && link.startsWith("https://") && link.contains("youtube.com/watch")) {
                a.put("buttons", JSONArray().put("Dengarkan di YouTube"))
                a.put("metadata", JSONObject().put("button_urls", JSONArray().put(link)))
            }
            main.post { pending = a; connect(c); pushPresence() }
        }.start()
    }

    /** Dipanggil berkala saat memutar: sambung ulang bila koneksi putus (mis. pindah jaringan). */
    fun keepAlive(c: Context) {
        if (!enabled(c)) return
        main.post { if (pending != null && (ws == null || !ready)) connect(c) }
    }

    /** Hapus status (jeda, berhenti, atau fitur dimatikan). */
    fun clear(c: Context) {
        main.post {
            pending = null
            pushPresence()
            if (!enabled(c)) { ws?.close(1000, null); ws = null; ready = false }
        }
    }
}
