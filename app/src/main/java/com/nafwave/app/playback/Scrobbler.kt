package com.nafwave.app.playback

import android.content.Context
import androidx.media3.common.MediaItem
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Scrobbling ke ListenBrainz dan Sonosphere (API sama, cukup token akun tanpa kunci API), Last.fm, dan teal.fm.
 * Gagal kirim disimpan dan dicoba lagi.
 */
object Scrobbler {
    private const val LB_API = "https://api.listenbrainz.org/1"
    private const val SOS_API = "https://sonosphere.fm/1"
    private const val EXT = "nafwave_ext"
    private val json = "application/json".toMediaType()

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(EXT, Context.MODE_PRIVATE)
    /** Awalan kunci tersimpan untuk layanan yang kompatibel ListenBrainz: "lb" atau "sos" (Sonosphere). */
    private fun lbp(c: Context) = if (service(c) == "sonosphere") "sos" else "lb"
    private fun api(c: Context) = if (service(c) == "sonosphere") SOS_API else LB_API
    fun token(c: Context) = prefs(c).getString("${lbp(c)}_token", "").orEmpty()
    fun user(c: Context) = prefs(c).getString("${lbp(c)}_user", "").orEmpty()
    /** Layanan aktif: "lb" (ListenBrainz), "lastfm", "sonosphere", atau "teal". */
    fun service(c: Context) = prefs(c).getString("scrobble_service", "lb") ?: "lb"
    fun loggedIn(c: Context) = token(c).isNotBlank() && user(c).isNotBlank()
    private fun enabled(c: Context) = prefs(c).getBoolean("scrobble_on", true) && loggedIn(c)

    fun logout(c: Context) { val p = lbp(c); prefs(c).edit().remove("${p}_token").remove("${p}_user").remove("${p}_queue").apply() }

    /** Periksa token; mengembalikan nama pengguna atau null. Jalankan di thread latar. */
    fun login(c: Context, token: String): String? = runCatching {
        val req = Request.Builder().url("${api(c)}/validate-token").header("Authorization", "Token ${token.trim()}").build()
        Net.client.newCall(req).execute().use { r ->
            val o = JSONObject(r.body?.string().orEmpty())
            if (o.optBoolean("valid")) o.optString("user_name").takeIf { it.isNotBlank() } else null
        }
    }.getOrNull()?.also { prefs(c).edit().putString("${lbp(c)}_token", token.trim()).putString("${lbp(c)}_user", it).apply() }

    private fun meta(item: MediaItem): JSONObject? {
        val title = item.mediaMetadata.title?.toString()?.trim().orEmpty()
        val artist = item.mediaMetadata.artist?.toString()?.removeSuffix(" - Topic")?.trim().orEmpty()
        if (title.isEmpty() || artist.isEmpty()) return null
        return JSONObject().put("artist_name", artist).put("track_name", title)
            .put("additional_info", JSONObject().put("media_player", "NafWave").put("submission_client", "NafWave"))
    }

    private fun post(c: Context, type: String, payload: JSONArray): Boolean = runCatching {
        val body = JSONObject().put("listen_type", type).put("payload", payload).toString().toRequestBody(json)
        val req = Request.Builder().url("${api(c)}/submit-listens").header("Authorization", "Token ${token(c)}").post(body).build()
        Net.client.newCall(req).execute().use { it.isSuccessful }
    }.getOrDefault(false)

    /** Status "sedang diputar". Tidak diantrekan bila gagal. */
    fun nowPlaying(c: Context, item: MediaItem) {
        if (service(c) == "lastfm") { LastFm.nowPlaying(c, item); return }
        if (service(c) == "teal") return // teal.fm: hanya laporan dengar, belum ada status sedang diputar
        if (!enabled(c) || !prefs(c).getBoolean("scrobble_now", true)) return
        val m = meta(item) ?: return
        Thread { post(c, "playing_now", JSONArray().put(JSONObject().put("track_metadata", m))) }.start()
    }

    /** Laporan dengar (scrobble); bila gagal masuk antrean dan dikirim bersama laporan berikutnya. */
    fun scrobble(c: Context, item: MediaItem, startedAtSec: Long) {
        if (service(c) == "lastfm") { LastFm.scrobble(c, item, startedAtSec); return }
        if (service(c) == "teal") { TealFm.scrobble(c, item, startedAtSec); return }
        if (!enabled(c)) return
        val m = meta(item) ?: return
        val entry = JSONObject().put("listened_at", startedAtSec).put("track_metadata", m)
        Thread {
            synchronized(this) {
                val qk = "${lbp(c)}_queue"
                val queue = runCatching { JSONArray(prefs(c).getString(qk, "[]")) }.getOrDefault(JSONArray())
                queue.put(entry)
                val ok = post(c, if (queue.length() > 1) "import" else "single", queue)
                val keep = if (ok) JSONArray() else JSONArray().also { a ->
                    for (i in maxOf(0, queue.length() - 200) until queue.length()) a.put(queue.get(i))
                }
                prefs(c).edit().putString(qk, keep.toString()).apply()
            }
        }.start()
    }
}


/** Scrobbling ke Last.fm. Butuh API key dan secret milik pengguna (gratis di last.fm/api/account/create); kata sandi tidak disimpan. */
object LastFm {
    private const val API = "https://ws.audioscrobbler.com/2.0/"
    private const val EXT = "nafwave_ext"
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(EXT, Context.MODE_PRIVATE)
    fun user(c: Context) = prefs(c).getString("lf_user", "").orEmpty()
    fun loggedIn(c: Context) = prefs(c).getString("lf_session", "").orEmpty().isNotBlank()
    fun saveKeys(c: Context, key: String, secret: String) = prefs(c).edit().putString("lf_key", key.trim()).putString("lf_secret", secret.trim()).apply()
    fun key(c: Context) = prefs(c).getString("lf_key", "").orEmpty()
    fun secret(c: Context) = prefs(c).getString("lf_secret", "").orEmpty()
    fun logout(c: Context) = prefs(c).edit().remove("lf_session").remove("lf_user").remove("lf_queue").apply()

    private fun md5(s: String) = java.security.MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun call(c: Context, params: Map<String, String>, signed: Boolean = true): JSONObject? = runCatching {
        val all = params.toMutableMap().apply { put("api_key", key(c)) }
        if (signed) all["api_sig"] = md5(all.toSortedMap().entries.joinToString("") { it.key + it.value } + secret(c))
        all["format"] = "json"
        val form = FormBody.Builder(Charsets.UTF_8).apply { all.forEach { (k, v) -> add(k, v) } }.build()
        Net.client.newCall(Request.Builder().url(API).post(form).build()).execute().use { JSONObject(it.body?.string().orEmpty()) }
    }.getOrNull()

    /** Masuk dengan nama pengguna dan kata sandi (auth.getMobileSession). Jalankan di thread latar. */
    fun login(c: Context, username: String, password: String): String? {
        val o = call(c, mapOf("method" to "auth.getMobileSession", "username" to username.trim(), "password" to password)) ?: return null
        val sess = o.optJSONObject("session") ?: return null
        val sk = sess.optString("key"); val name = sess.optString("name")
        if (sk.isBlank()) return null
        prefs(c).edit().putString("lf_session", sk).putString("lf_user", name).apply()
        return name
    }

    private fun parts(item: MediaItem): Pair<String, String>? {
        val title = item.mediaMetadata.title?.toString()?.trim().orEmpty()
        val artist = item.mediaMetadata.artist?.toString()?.removeSuffix(" - Topic")?.trim().orEmpty()
        return if (title.isEmpty() || artist.isEmpty()) null else artist to title
    }

    private fun enabled(c: Context) = prefs(c).getBoolean("scrobble_on", true) && loggedIn(c) && key(c).isNotBlank()

    fun nowPlaying(c: Context, item: MediaItem) {
        if (!enabled(c) || !prefs(c).getBoolean("scrobble_now", true)) return
        val (artist, title) = parts(item) ?: return
        val sk = prefs(c).getString("lf_session", "").orEmpty()
        Thread { call(c, mapOf("method" to "track.updateNowPlaying", "artist" to artist, "track" to title, "sk" to sk)) }.start()
    }

    /** Gagal kirim disimpan (maks 200) dan dikirim bersama laporan berikutnya, 50 lagu per permintaan. */
    fun scrobble(c: Context, item: MediaItem, startedAtSec: Long) {
        if (!enabled(c)) return
        val (artist, title) = parts(item) ?: return
        val entry = JSONObject().put("a", artist).put("t", title).put("ts", startedAtSec)
        Thread {
            synchronized(this) {
                val queue = runCatching { JSONArray(prefs(c).getString("lf_queue", "[]")) }.getOrDefault(JSONArray())
                queue.put(entry)
                val sk = prefs(c).getString("lf_session", "").orEmpty()
                val sent = minOf(queue.length(), 50)
                val p = mutableMapOf("method" to "track.scrobble", "sk" to sk)
                for (i in 0 until sent) {
                    val e = queue.getJSONObject(i)
                    p["artist[$i]"] = e.getString("a"); p["track[$i]"] = e.getString("t"); p["timestamp[$i]"] = e.getLong("ts").toString()
                }
                val ok = call(c, p)?.has("scrobbles") == true
                val keep = JSONArray()
                for (i in (if (ok) sent else 0) until queue.length()) keep.put(queue.get(i))
                val trimmed = JSONArray().also { a -> for (i in maxOf(0, keep.length() - 200) until keep.length()) a.put(keep.get(i)) }
                prefs(c).edit().putString("lf_queue", trimmed.toString()).apply()
            }
        }.start()
    }
}


/**
 * Scrobbling ke teal.fm (AT Protocol). Masuk dengan handle dan app password Bluesky/atproto (bukan kata sandi utama);
 * kata sandi tidak disimpan, hanya token sesi. Setiap dengar ditulis sebagai record fm.teal.alpha.feed.play di repo pengguna.
 * Server data pribadi (PDS) bawaan: bsky.social; isi alamat lain bila akunmu ada di PDS lain.
 */
object TealFm {
    private const val EXT = "nafwave_ext"
    private const val PLAY = "fm.teal.alpha.feed.play"
    private val json = "application/json".toMediaType()
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(EXT, Context.MODE_PRIVATE)
    fun user(c: Context) = prefs(c).getString("teal_user", "").orEmpty()
    fun loggedIn(c: Context) = prefs(c).getString("teal_access_token", "").orEmpty().isNotBlank() && user(c).isNotBlank()
    private fun pds(c: Context) = prefs(c).getString("teal_pds", "https://bsky.social").orEmpty().trimEnd('/')
    fun logout(c: Context) = prefs(c).edit().remove("teal_access_token").remove("teal_refresh_token").remove("teal_did")
        .remove("teal_user").remove("teal_queue").apply()

    private fun normalizePds(raw: String): String {
        val t = raw.trim().ifBlank { "bsky.social" }
        return (if (t.startsWith("http")) t else "https://$t").trimEnd('/')
    }

    private fun post(url: String, body: JSONObject, bearer: String? = null): Pair<Int, JSONObject?> = runCatching {
        val b = Request.Builder().url(url).post(body.toString().toRequestBody(json))
        if (bearer != null) b.header("Authorization", "Bearer $bearer")
        Net.client.newCall(b.build()).execute().use { r ->
            r.code to runCatching { JSONObject(r.body?.string().orEmpty()) }.getOrNull()
        }
    }.getOrDefault(0 to null)

    private fun saveSession(c: Context, o: JSONObject) {
        prefs(c).edit().putString("teal_access_token", o.optString("accessJwt")).putString("teal_refresh_token", o.optString("refreshJwt"))
            .putString("teal_did", o.optString("did")).putString("teal_user", o.optString("handle").ifBlank { o.optString("did") }).apply()
    }

    /** Masuk dengan handle/email dan app password. Mengembalikan handle atau null. Jalankan di thread latar. */
    fun login(c: Context, identifier: String, appPassword: String, pdsHost: String): String? {
        val host = normalizePds(pdsHost)
        val (code, o) = post("$host/xrpc/com.atproto.server.createSession",
            JSONObject().put("identifier", identifier.trim().removePrefix("@")).put("password", appPassword.trim()))
        if (code != 200 || o == null || o.optString("accessJwt").isBlank()) return null
        prefs(c).edit().putString("teal_pds", host).apply()
        saveSession(c, o)
        return user(c)
    }

    private fun refresh(c: Context): Boolean {
        val rt = prefs(c).getString("teal_refresh_token", "").orEmpty()
        if (rt.isBlank()) return false
        val (code, o) = post("${pds(c)}/xrpc/com.atproto.server.refreshSession", JSONObject(), rt)
        if (code != 200 || o == null || o.optString("accessJwt").isBlank()) return false
        saveSession(c, o)
        return true
    }

    private fun iso(sec: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
            .format(java.util.Date(sec * 1000))

    private fun record(e: JSONObject): JSONObject {
        val r = JSONObject().put("\$type", PLAY).put("trackName", e.getString("t"))
            .put("artists", JSONArray().put(JSONObject().put("artistName", e.getString("a"))))
            .put("playedTime", iso(e.getLong("ts"))).put("submissionClientAgent", "NafWave/1.0")
        e.optString("u").takeIf { it.startsWith("http") }?.let { r.put("originUrl", it).put("musicServiceBaseDomain", "youtube.com") }
        return r
    }

    private fun create(c: Context, e: JSONObject): Boolean {
        fun send(): Int {
            val body = JSONObject().put("repo", prefs(c).getString("teal_did", "")).put("collection", PLAY).put("record", record(e))
            return post("${pds(c)}/xrpc/com.atproto.repo.createRecord", body, prefs(c).getString("teal_access_token", "")).first
        }
        var code = send()
        if ((code == 400 || code == 401) && refresh(c)) code = send()
        return code == 200
    }

    /** Gagal kirim disimpan (maks 200) dan dicoba lagi bersama laporan berikutnya. */
    fun scrobble(c: Context, item: MediaItem, startedAtSec: Long) {
        if (!prefs(c).getBoolean("scrobble_on", true) || !loggedIn(c)) return
        val title = item.mediaMetadata.title?.toString()?.trim().orEmpty()
        val artist = item.mediaMetadata.artist?.toString()?.removeSuffix(" - Topic")?.trim().orEmpty()
        if (title.isEmpty() || artist.isEmpty()) return
        val entry = JSONObject().put("a", artist).put("t", title).put("ts", startedAtSec).put("u", item.mediaId)
        Thread {
            synchronized(this) {
                val queue = runCatching { JSONArray(prefs(c).getString("teal_queue", "[]")) }.getOrDefault(JSONArray())
                queue.put(entry)
                val keep = JSONArray()
                var blocked = false
                for (i in 0 until queue.length()) {
                    val e = queue.getJSONObject(i)
                    if (blocked || !create(c, e)) { blocked = true; keep.put(e) }
                }
                val trimmed = JSONArray().also { a -> for (i in maxOf(0, keep.length() - 200) until keep.length()) a.put(keep.get(i)) }
                prefs(c).edit().putString("teal_queue", trimmed.toString()).apply()
            }
        }.start()
    }
}
