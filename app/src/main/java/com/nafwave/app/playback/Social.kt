package com.nafwave.app.playback

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nafwave.app.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class Comment(val id: Long, val userId: String, val parentId: Long?, val name: String, val body: String)

data class Person(val id: String, val name: String)
data class Friendship(val id: Long, val person: Person, val accepted: Boolean, val incoming: Boolean)
data class Message(val id: Long, val mine: Boolean, val body: String)

data class Stats(val friends: Int, val songs: Int, val plays: Int, val ratings: Int, val streak: Int)

data class Progress(val comments: Int, val topSong: Int, val bestStreak: Int)
data class Ranked(val label: String, val sub: String?, val n: Int)
data class Recap(val plays: Int, val songs: Int, val days: Int, val topSongs: List<Ranked>, val topArtists: List<Ranked>)

data class PlaylistInfo(val id: Long, val name: String, val ownerId: String, val ownerName: String, val count: Int)

class ApiException(val code: Int, message: String) : IOException(message)

/** Klien kecil untuk server NafWave (lihat repo nafwave-server). */
object Social {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS).build()
    private var prefs: SharedPreferences? = null
    private var serverPrefs: SharedPreferences? = null

    /** Alamat server: isian pengguna (Setelan), atau bawaan build bila belum diisi. */
    var serverUrl by mutableStateOf(BuildConfig.SERVER_URL)
        private set

    val configured: Boolean get() = serverUrl.isNotBlank()

    var userId by mutableStateOf<String?>(null)
        private set

    fun init(context: Context) {
        val app = context.applicationContext
        prefs = app.getSharedPreferences("account", Context.MODE_PRIVATE)
        serverPrefs = app.getSharedPreferences("server", Context.MODE_PRIVATE)
        serverUrl = serverPrefs?.getString("url", null) ?: BuildConfig.SERVER_URL
        userId = prefs?.getString("user", null)
    }

    /** Menyimpan alamat server; mengembalikan false bila alamatnya tidak valid. Kosong = hapus. */
    fun setServer(raw: String): Boolean {
        var text = raw.trim().trimEnd('/')
        if (text.isEmpty()) {
            serverPrefs?.edit()?.remove("url")?.apply()
            serverUrl = BuildConfig.SERVER_URL
            return true
        }
        if (!text.startsWith("http://") && !text.startsWith("https://")) text = "https://$text"
        val url = text.toHttpUrlOrNull() ?: return false
        text = url.toString().trimEnd('/')
        serverPrefs?.edit()?.putString("url", text)?.apply()
        serverUrl = text
        return true
    }

    suspend fun signUp(email: String, password: String, name: String): Boolean {
        val body = JSONObject().put("email", email).put("password", password).put("name", name)
        return store(JSONObject(call("POST", "auth/signup", body = body, auth = false)))
    }

    suspend fun signIn(email: String, password: String) {
        val body = JSONObject().put("email", email).put("password", password)
        store(JSONObject(call("POST", "auth/login", body = body, auth = false)))
    }

    fun signOut() {
        prefs?.edit()?.clear()?.apply()
        userId = null
    }

    private suspend fun store(session: JSONObject): Boolean {
        if (!session.has("access_token")) return false
        val id = session.getJSONObject("user").getString("id")
        prefs?.edit()
            ?.putString("access", session.getString("access_token"))
            ?.putString("refresh", session.getString("refresh_token"))
            ?.putString("user", id)?.apply()
        withContext(Dispatchers.Main) { userId = id }
        return true
    }

    private fun obj(text: String) = JSONObject(text)
    private fun arr(text: String) = JSONArray(text)

    suspend fun rating(song: String): Pair<Double, Int> {
        val o = obj(call("GET", "rating", mapOf("song" to song)))
        return o.getDouble("average") to o.getInt("total")
    }

    suspend fun myRating(song: String): Int? {
        val o = obj(call("GET", "my-rating", mapOf("song" to song)))
        return if (o.isNull("score")) null else o.getInt("score")
    }

    suspend fun rate(song: String, score: Int) {
        call("PUT", "rating", body = JSONObject().put("song", song).put("score", score))
    }

    suspend fun comments(song: String): List<Comment> {
        val rows = arr(call("GET", "comments", mapOf("song" to song)))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            Comment(
                o.getLong("id"), o.getString("user_id"),
                if (o.isNull("parent_id")) null else o.getLong("parent_id"),
                o.getString("name"), o.getString("body")
            )
        }
    }

    suspend fun comment(song: String, text: String, parent: Long?) {
        val body = JSONObject().put("song", song).put("body", text).put("parent_id", parent ?: JSONObject.NULL)
        call("POST", "comments", body = body)
    }

    suspend fun deleteComment(id: Long) {
        call("DELETE", "comments/$id")
    }

    suspend fun searchUsers(query: String): List<Person> {
        val q = query.filter { it.isLetterOrDigit() || it == ' ' || it == '_' || it == '.' }.trim()
        if (q.isEmpty()) return emptyList()
        val rows = arr(call("GET", "users", mapOf("q" to q)))
        return (0 until rows.length()).map { Person(rows.getJSONObject(it).getString("id"), rows.getJSONObject(it).getString("name")) }
    }

    suspend fun friendships(): List<Friendship> {
        val rows = arr(call("GET", "friendships"))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            val other = o.getJSONObject("other")
            Friendship(o.getLong("id"), Person(other.getString("id"), other.getString("name")),
                o.getBoolean("accepted"), o.getBoolean("incoming"))
        }
    }

    suspend fun addFriend(id: String) {
        call("POST", "friendships", body = JSONObject().put("addressee", id))
    }

    suspend fun acceptFriend(id: Long) {
        call("POST", "friendships/$id/accept")
    }

    suspend fun removeFriend(id: Long) {
        call("DELETE", "friendships/$id")
    }

    suspend fun messages(friend: String): List<Message> {
        val rows = arr(call("GET", "messages", mapOf("friend" to friend)))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            Message(o.getLong("id"), o.getBoolean("mine"), o.getString("body"))
        }
    }

    suspend fun send(friend: String, text: String) {
        call("POST", "messages", body = JSONObject().put("receiver", friend).put("body", text))
    }

    suspend fun recordPlay(song: String, title: String?, artist: String?) {
        val body = JSONObject().put("song", song.take(300))
        title?.let { body.put("title", it.take(200)) }
        artist?.let { body.put("artist", it.take(200)) }
        call("POST", "plays", body = body)
    }

    private fun tz() = java.util.TimeZone.getDefault().id

    suspend fun progress(user: String): Progress {
        val o = obj(call("GET", "progress", mapOf("user" to user, "tz" to tz())))
        return Progress(o.getInt("comments"), o.getInt("top_song"), o.getInt("best_streak"))
    }

    suspend fun recap(from: String, to: String): Recap {
        val o = obj(call("GET", "recap", mapOf("from" to from, "to" to to, "tz" to tz())))
        val songs = o.getJSONArray("top_songs")
        val artists = o.getJSONArray("top_artists")
        return Recap(
            o.getInt("plays"), o.getInt("songs"), o.getInt("days"),
            (0 until songs.length()).map {
                val s = songs.getJSONObject(it)
                Ranked(
                    if (s.isNull("title")) "Lagu tanpa judul" else s.getString("title"),
                    if (s.isNull("artist")) null else s.getString("artist"), s.getInt("n")
                )
            },
            (0 until artists.length()).map { Ranked(artists.getJSONObject(it).getString("artist"), null, artists.getJSONObject(it).getInt("n")) }
        )
    }

    suspend fun stats(user: String): Stats {
        val o = obj(call("GET", "stats", mapOf("user" to user, "tz" to tz())))
        return Stats(o.getInt("friends"), o.getInt("songs"), o.getInt("plays"), o.getInt("ratings"), o.getInt("streak"))
    }

    /** Menerbitkan salinan playlist. Hanya lagu YouTube Music yang ikut; mengembalikan jumlah lagu terbit. */
    suspend fun publishPlaylist(name: String, songs: List<androidx.media3.common.MediaItem>): Int {
        val online = songs.filter { it.mediaId.startsWith("http") }
        if (online.isEmpty()) throw ApiException(400, "Playlist harus berisi lagu YouTube Music.")
        call("PUT", "playlists", body = JSONObject().put("name", name).put("songs", Library.encode(online)))
        return online.size
    }

    suspend fun unpublishPlaylist(name: String) {
        call("DELETE", "playlists", mapOf("name" to name))
    }

    suspend fun myPublished(): Set<String> {
        val rows = arr(call("GET", "playlists/mine"))
        return (0 until rows.length()).map { rows.getString(it) }.toSet()
    }

    suspend fun publicPlaylists(owner: String? = null): List<PlaylistInfo> {
        val query = if (owner != null) mapOf("owner" to owner) else emptyMap()
        val rows = arr(call("GET", "playlists", query))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            PlaylistInfo(o.getLong("id"), o.getString("name"), o.getString("owner"), o.getString("owner_name"), o.getInt("count"))
        }
    }

    suspend fun playlistSongs(id: Long): List<androidx.media3.common.MediaItem> =
        Library.decode(arr(call("GET", "playlists/$id/songs")))

    suspend fun playlistRating(id: Long): Pair<Double, Int> {
        val o = obj(call("GET", "playlists/$id/rating"))
        return o.getDouble("average") to o.getInt("total")
    }

    suspend fun myPlaylistRating(id: Long): Int? {
        val o = obj(call("GET", "playlists/$id/my-rating"))
        return if (o.isNull("score")) null else o.getInt("score")
    }

    suspend fun ratePlaylist(id: Long, score: Int) {
        call("PUT", "playlists/$id/rating", body = JSONObject().put("score", score))
    }

    /** kind: top_month, top_all, atau recent. Hanya lagu YouTube Music. */
    suspend fun autoPlaylist(kind: String): List<androidx.media3.common.MediaItem> {
        val rows = arr(call("GET", "auto-playlist", mapOf("kind" to kind)))
        val items = JSONArray()
        for (i in 0 until rows.length()) {
            val o = rows.getJSONObject(i)
            items.put(JSONObject().put("id", o.getString("song_id")).put("title", o.opt("title")).put("artist", o.opt("artist")))
        }
        return Library.decode(items)
    }

    private suspend fun call(
        method: String, path: String, query: Map<String, String> = emptyMap(),
        body: JSONObject? = null, auth: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        try {
            send(method, path, query, body, auth)
        } catch (e: ApiException) {
            if (!auth || e.code != 401) throw e
            refresh()
            send(method, path, query, body, auth)
        }
    }

    @Synchronized
    private fun refresh() {
        val token = prefs?.getString("refresh", null) ?: throw ApiException(401, "Silakan masuk lagi")
        val body = JSONObject().put("refresh_token", token)
        val session = JSONObject(send("POST", "auth/refresh", emptyMap(), body, false))
        prefs?.edit()
            ?.putString("access", session.getString("access_token"))
            ?.putString("refresh", session.getString("refresh_token"))?.apply()
    }

    private fun send(method: String, path: String, query: Map<String, String>, body: JSONObject?, auth: Boolean): String {
        if (!configured) throw ApiException(0, "Alamat server belum diisi.")
        val url = try {
            "${serverUrl.trimEnd('/')}/$path".toHttpUrl().newBuilder()
        } catch (e: IllegalArgumentException) {
            throw ApiException(0, "Alamat server tidak valid.")
        }
        query.forEach { (k, v) -> url.addQueryParameter(k, v) }
        val needsBody = method == "POST" || method == "PUT" || method == "PATCH"
        val payload = (body?.toString() ?: if (needsBody) "{}" else null)?.toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url(url.build()).method(method, payload)
        if (auth) request.header("Authorization", "Bearer ${prefs?.getString("access", "")}")
        try {
            client.newCall(request.build()).execute().use {
                val text = it.body?.string().orEmpty()
                if (!it.isSuccessful) {
                    val message = runCatching { JSONObject(text).optString("error") }.getOrNull().orEmpty()
                        .ifBlank { "Server error ${it.code}" }
                    throw ApiException(it.code, message)
                }
                return text
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            throw IOException("Tidak bisa terhubung ke server. Cek alamat server dan internet.", e)
        }
    }
}
