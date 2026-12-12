package com.nafwave.app.playback

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Scrobbling ke ListenBrainz dan Last.fm. Scrobble yang gagal (offline) diantrekan dan dikirim ulang. */
object Scrobbler {
    private const val LB = "https://api.listenbrainz.org/1/"
    private const val LF = "https://ws.audioscrobbler.com/2.0/"
    private val client = OkHttpClient()
    private val lock = Mutex()
    private var prefs: SharedPreferences? = null

    var lbUser by mutableStateOf<String?>(null)
        private set
    var lfUser by mutableStateOf<String?>(null)
        private set

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("scrobble", Context.MODE_PRIVATE)
        lbUser = prefs?.getString("lbUser", null)
        lfUser = prefs?.getString("lfUser", null)
    }

    suspend fun connectListenBrainz(token: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(LB + "validate-token").header("Authorization", "Token $token").build()
        val json = client.newCall(request).execute().use { JSONObject(it.body?.string().orEmpty().ifBlank { "{}" }) }
        if (!json.optBoolean("valid")) throw IOException("Token ListenBrainz tidak valid.")
        prefs?.edit()?.putString("lbToken", token)?.putString("lbUser", json.optString("user_name", "ListenBrainz"))?.apply()
        lbUser = json.optString("user_name", "ListenBrainz")
    }

    fun disconnectListenBrainz() {
        prefs?.edit()?.remove("lbToken")?.remove("lbUser")?.remove("lbQueue")?.apply()
        lbUser = null
    }

    suspend fun connectLastFm(key: String, secret: String, user: String, password: String) = withContext(Dispatchers.IO) {
        val json = lastFm(mapOf("method" to "auth.getMobileSession", "username" to user, "password" to password, "api_key" to key), secret)
        val session = json.optJSONObject("session") ?: throw IOException("Login Last.fm gagal.")
        val name = session.optString("name", user)
        // Kata sandi tidak disimpan; hanya kunci sesi.
        prefs?.edit()?.putString("lfKey", key)?.putString("lfSecret", secret)
            ?.putString("lfSession", session.getString("key"))?.putString("lfUser", name)?.apply()
        lfUser = name
    }

    fun disconnectLastFm() {
        prefs?.edit()?.remove("lfKey")?.remove("lfSecret")?.remove("lfSession")?.remove("lfUser")?.remove("lfQueue")?.apply()
        lfUser = null
    }

    /** Dipanggil setelah lagu diputar 30 detik. Lagu tanpa judul atau artis dilewati. */
    suspend fun scrobble(title: String?, artist: String?, startedAt: Long) {
        val t = title?.trim().orEmpty()
        val a = artist?.trim()?.removeSuffix(" - Topic").orEmpty()
        if (t.isEmpty() || a.isEmpty()) return
        withContext(Dispatchers.IO) {
            lock.withLock {
                val item = JSONObject().put("t", t.take(300)).put("a", a.take(300)).put("ts", startedAt)
                if (prefs?.getString("lbToken", null) != null) enqueue("lbQueue", item)
                if (prefs?.getString("lfSession", null) != null) enqueue("lfQueue", item)
                runCatching { flushListenBrainz() }
                runCatching { flushLastFm() }
            }
        }
    }

    private fun queue(key: String) = JSONArray(prefs?.getString(key, "[]") ?: "[]")

    private fun enqueue(key: String, item: JSONObject) {
        val old = queue(key)
        val start = maxOf(0, old.length() - 199)
        val kept = JSONArray()
        for (i in start until old.length()) kept.put(old.get(i))
        prefs?.edit()?.putString(key, kept.put(item).toString())?.apply()
    }

    private fun drop(key: String, count: Int) {
        val old = queue(key)
        val rest = JSONArray()
        for (i in count until old.length()) rest.put(old.get(i))
        prefs?.edit()?.putString(key, rest.toString())?.apply()
    }

    private fun flushListenBrainz() {
        val token = prefs?.getString("lbToken", null) ?: return
        while (true) {
            val q = queue("lbQueue")
            if (q.length() == 0) return
            val n = minOf(q.length(), 100)
            val payload = JSONArray()
            for (i in 0 until n) {
                val o = q.getJSONObject(i)
                payload.put(JSONObject().put("listened_at", o.getLong("ts")).put("track_metadata",
                    JSONObject().put("artist_name", o.getString("a")).put("track_name", o.getString("t"))))
            }
            val body = JSONObject().put("listen_type", "import").put("payload", payload).toString()
            val request = Request.Builder().url(LB + "submit-listens").header("Authorization", "Token $token")
                .post(body.toRequestBody("application/json".toMediaType())).build()
            client.newCall(request).execute().use {
                when {
                    it.isSuccessful -> drop("lbQueue", n)
                    // 401 token salah, 429 dibatasi, 5xx server: coba lagi nanti. Lainnya: data ditolak, buang.
                    it.code == 401 || it.code == 429 || it.code >= 500 -> return
                    else -> drop("lbQueue", n)
                }
            }
        }
    }

    private fun flushLastFm() {
        val key = prefs?.getString("lfKey", null) ?: return
        val secret = prefs?.getString("lfSecret", null) ?: return
        val session = prefs?.getString("lfSession", null) ?: return
        while (true) {
            val q = queue("lfQueue")
            if (q.length() == 0) return
            val n = minOf(q.length(), 50)
            val params = mutableMapOf("method" to "track.scrobble", "api_key" to key, "sk" to session)
            for (i in 0 until n) {
                val o = q.getJSONObject(i)
                params["artist[$i]"] = o.getString("a")
                params["track[$i]"] = o.getString("t")
                params["timestamp[$i]"] = o.getLong("ts").toString()
            }
            try {
                lastFm(params, secret)
                drop("lfQueue", n)
            } catch (e: LastFmError) {
                // 4 login, 9 sesi, 11/16/29 sementara: simpan antrean. Lainnya: data ditolak, buang.
                if (e.code in listOf(4, 9, 11, 16, 29)) return
                drop("lfQueue", n)
            }
        }
    }

    private class LastFmError(val code: Int, message: String) : IOException(message)

    private fun lastFm(params: Map<String, String>, secret: String): JSONObject {
        val signature = params.toSortedMap().entries.joinToString("") { it.key + it.value } + secret
        val sig = MessageDigest.getInstance("MD5").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
        val form = FormBody.Builder().add("api_sig", sig).add("format", "json")
        params.forEach { (k, v) -> form.add(k, v) }
        client.newCall(Request.Builder().url(LF).post(form.build()).build()).execute().use {
            val json = runCatching { JSONObject(it.body?.string().orEmpty()) }.getOrNull()
            if (json != null && json.has("error")) throw LastFmError(json.getInt("error"), json.optString("message", "Last.fm error"))
            if (!it.isSuccessful || json == null) throw LastFmError(if (it.code >= 500) 16 else 0, "Last.fm error ${it.code}")
            return json
        }
    }
}
