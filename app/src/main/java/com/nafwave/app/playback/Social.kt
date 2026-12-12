package com.nafwave.app.playback

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nafwave.app.BuildConfig
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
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

/** Klien kecil untuk Supabase Auth dan REST. */
object Social {
    val configured = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_KEY.isNotBlank()
    private val client = OkHttpClient()
    private var prefs: SharedPreferences? = null

    var userId by mutableStateOf<String?>(null)
        private set

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("account", Context.MODE_PRIVATE)
        userId = prefs?.getString("user", null)
    }

    /** Mengembalikan false bila server meminta konfirmasi email dulu. */
    suspend fun signUp(email: String, password: String, name: String): Boolean {
        val body = JSONObject().put("email", email).put("password", password)
            .put("data", JSONObject().put("display_name", name))
        return store(JSONObject(call("POST", "auth/v1/signup", body = body.toString(), auth = false)))
    }

    suspend fun signIn(email: String, password: String) {
        val body = JSONObject().put("email", email).put("password", password)
        store(JSONObject(call("POST", "auth/v1/token", mapOf("grant_type" to "password"), body.toString(), auth = false)))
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

    suspend fun rating(song: String): Pair<Double, Int> {
        val body = JSONObject().put("p_song", song).toString()
        val row = JSONArray(call("POST", "rest/v1/rpc/song_rating", body = body)).getJSONObject(0)
        return row.getDouble("average") to row.getInt("total")
    }

    suspend fun myRating(song: String): Int? {
        val rows = JSONArray(
            call("GET", "rest/v1/ratings", mapOf("select" to "score", "song_id" to "eq.$song", "user_id" to "eq.$userId"))
        )
        return if (rows.length() == 0) null else rows.getJSONObject(0).getInt("score")
    }

    suspend fun rate(song: String, score: Int) {
        call(
            "POST", "rest/v1/ratings", mapOf("on_conflict" to "user_id,song_id"),
            JSONObject().put("song_id", song).put("score", score).toString(), prefer = "resolution=merge-duplicates"
        )
    }

    suspend fun comments(song: String): List<Comment> {
        // Ambil 200 terbaru, lalu tampilkan dari yang lama.
        val rows = JSONArray(
            call(
                "GET", "rest/v1/comments", mapOf(
                    "select" to "id,user_id,parent_id,body,profiles(display_name)",
                    "song_id" to "eq.$song", "order" to "created_at.desc", "limit" to "200"
                )
            )
        )
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            Comment(
                o.getLong("id"), o.getString("user_id"),
                if (o.isNull("parent_id")) null else o.getLong("parent_id"),
                o.getJSONObject("profiles").getString("display_name"), o.getString("body")
            )
        }.reversed()
    }

    suspend fun comment(song: String, text: String, parent: Long?) {
        val body = JSONObject().put("song_id", song).put("body", text).put("parent_id", parent ?: JSONObject.NULL)
        call("POST", "rest/v1/comments", body = body.toString())
    }

    suspend fun deleteComment(id: Long) {
        call("DELETE", "rest/v1/comments", mapOf("id" to "eq.$id"))
    }

    suspend fun searchUsers(query: String): List<Person> {
        val q = query.filter { it.isLetterOrDigit() || it == ' ' || it == '_' || it == '.' }.trim()
        if (q.isEmpty()) return emptyList()
        val rows = JSONArray(
            call("GET", "rest/v1/profiles", mapOf(
                "select" to "id,display_name", "display_name" to "ilike.*$q*",
                "id" to "neq.$userId", "limit" to "20"))
        )
        return (0 until rows.length()).map { Person(rows.getJSONObject(it).getString("id"), rows.getJSONObject(it).getString("display_name")) }
    }

    suspend fun friendships(): List<Friendship> {
        val rows = JSONArray(
            call("GET", "rest/v1/friendships", mapOf(
                "select" to "id,requester,addressee,status,req:profiles!friendships_requester_fkey(display_name),adr:profiles!friendships_addressee_fkey(display_name)",
                "order" to "created_at.desc", "limit" to "200"))
        )
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            val incoming = o.getString("addressee") == userId
            val other = if (incoming) Person(o.getString("requester"), o.getJSONObject("req").getString("display_name"))
                else Person(o.getString("addressee"), o.getJSONObject("adr").getString("display_name"))
            Friendship(o.getLong("id"), other, o.getString("status") == "accepted", incoming)
        }
    }

    suspend fun addFriend(id: String) {
        call("POST", "rest/v1/friendships", body = JSONObject().put("addressee", id).toString())
    }

    suspend fun acceptFriend(id: Long) {
        call("PATCH", "rest/v1/friendships", mapOf("id" to "eq.$id"), JSONObject().put("status", "accepted").toString())
    }

    suspend fun removeFriend(id: Long) {
        call("DELETE", "rest/v1/friendships", mapOf("id" to "eq.$id"))
    }

    suspend fun messages(friend: String): List<Message> {
        val me = userId
        val rows = JSONArray(
            call("GET", "rest/v1/messages", mapOf(
                "select" to "id,sender,body",
                "or" to "(and(sender.eq.$me,receiver.eq.$friend),and(sender.eq.$friend,receiver.eq.$me))",
                "order" to "created_at.desc", "limit" to "100"))
        )
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            Message(o.getLong("id"), o.getString("sender") == me, o.getString("body"))
        }.reversed()
    }

    suspend fun send(friend: String, text: String) {
        call("POST", "rest/v1/messages", body = JSONObject().put("receiver", friend).put("body", text).toString())
    }

    suspend fun recordPlay(song: String, title: String?, artist: String?) {
        val body = JSONObject().put("song_id", song.take(300))
        title?.let { body.put("title", it.take(200)) }
        artist?.let { body.put("artist", it.take(200)) }
        call("POST", "rest/v1/plays", body = body.toString())
    }

    private fun tz() = java.util.TimeZone.getDefault().id

    suspend fun progress(user: String): Progress {
        val body = JSONObject().put("p_user", user).put("p_tz", tz()).toString()
        val o = JSONArray(call("POST", "rest/v1/rpc/profile_progress", body = body)).getJSONObject(0)
        return Progress(o.getInt("comments"), o.getInt("top_song"), o.getInt("best_streak"))
    }

    suspend fun recap(from: String, to: String): Recap {
        val body = JSONObject().put("p_from", from).put("p_to", to).put("p_tz", tz()).toString()
        val t = JSONArray(call("POST", "rest/v1/rpc/recap_total", body = body)).getJSONObject(0)
        val songs = JSONArray(call("POST", "rest/v1/rpc/recap_songs", body = body))
        val artists = JSONArray(call("POST", "rest/v1/rpc/recap_artists", body = body))
        return Recap(
            t.getInt("plays"), t.getInt("songs"), t.getInt("days"),
            (0 until songs.length()).map {
                val o = songs.getJSONObject(it)
                Ranked(o.optString("title").takeIf { s -> s.isNotBlank() && s != "null" } ?: "Lagu tanpa judul",
                    o.optString("artist").takeIf { s -> s.isNotBlank() && s != "null" }, o.getInt("n"))
            },
            (0 until artists.length()).map { Ranked(artists.getJSONObject(it).getString("artist"), null, artists.getJSONObject(it).getInt("n")) }
        )
    }

    suspend fun stats(user: String): Stats {
        val body = JSONObject().put("p_user", user).put("p_tz", java.util.TimeZone.getDefault().id).toString()
        val o = JSONArray(call("POST", "rest/v1/rpc/profile_stats", body = body)).getJSONObject(0)
        return Stats(o.getInt("friends"), o.getInt("songs"), o.getInt("plays"), o.getInt("ratings"), o.getInt("streak"))
    }

    /** Menerbitkan salinan playlist. Hanya lagu YouTube Music yang ikut; mengembalikan jumlah lagu terbit. */
    suspend fun publishPlaylist(name: String, songs: List<androidx.media3.common.MediaItem>): Int {
        val online = songs.filter { it.mediaId.startsWith("http") }
        if (online.isEmpty()) throw ApiException(400, "Playlist harus berisi lagu YouTube Music.")
        val body = JSONObject().put("name", name).put("songs", Library.encode(online))
        call("POST", "rest/v1/shared_playlists", mapOf("on_conflict" to "owner,name"), body.toString(), prefer = "resolution=merge-duplicates")
        return online.size
    }

    suspend fun unpublishPlaylist(name: String) {
        call("DELETE", "rest/v1/shared_playlists", mapOf("owner" to "eq.$userId", "name" to "eq.$name"))
    }

    suspend fun myPublished(): Set<String> {
        val rows = JSONArray(call("GET", "rest/v1/shared_playlists", mapOf("select" to "name", "owner" to "eq.$userId")))
        return (0 until rows.length()).map { rows.getJSONObject(it).getString("name") }.toSet()
    }

    suspend fun publicPlaylists(owner: String? = null): List<PlaylistInfo> {
        val query = mutableMapOf(
            "select" to "id,name,owner,song_count,profiles(display_name)", "order" to "updated_at.desc", "limit" to "30"
        )
        if (owner != null) query["owner"] = "eq.$owner"
        val rows = JSONArray(call("GET", "rest/v1/shared_playlists", query))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            PlaylistInfo(o.getLong("id"), o.getString("name"), o.getString("owner"),
                o.getJSONObject("profiles").getString("display_name"), o.getInt("song_count"))
        }
    }

    suspend fun playlistSongs(id: Long): List<androidx.media3.common.MediaItem> {
        val rows = JSONArray(call("GET", "rest/v1/shared_playlists", mapOf("select" to "songs", "id" to "eq.$id")))
        return if (rows.length() == 0) emptyList() else Library.decode(rows.getJSONObject(0).getJSONArray("songs"))
    }

    suspend fun playlistRating(id: Long): Pair<Double, Int> {
        val body = JSONObject().put("p_playlist", id).toString()
        val row = JSONArray(call("POST", "rest/v1/rpc/playlist_rating", body = body)).getJSONObject(0)
        return row.getDouble("average") to row.getInt("total")
    }

    suspend fun myPlaylistRating(id: Long): Int? {
        val rows = JSONArray(call("GET", "rest/v1/playlist_ratings",
            mapOf("select" to "score", "playlist_id" to "eq.$id", "user_id" to "eq.$userId")))
        return if (rows.length() == 0) null else rows.getJSONObject(0).getInt("score")
    }

    suspend fun ratePlaylist(id: Long, score: Int) {
        call("POST", "rest/v1/playlist_ratings", mapOf("on_conflict" to "user_id,playlist_id"),
            JSONObject().put("playlist_id", id).put("score", score).toString(), prefer = "resolution=merge-duplicates")
    }

    /** kind: top_month, top_all, atau recent. Hanya lagu YouTube Music. */
    suspend fun autoPlaylist(kind: String): List<androidx.media3.common.MediaItem> {
        val rows = JSONArray(call("POST", "rest/v1/rpc/auto_playlist", body = JSONObject().put("p_kind", kind).toString()))
        val items = JSONArray()
        for (i in 0 until rows.length()) {
            val o = rows.getJSONObject(i)
            items.put(JSONObject().put("id", o.getString("song_id")).put("title", o.opt("title")).put("artist", o.opt("artist")))
        }
        return Library.decode(items)
    }

    private suspend fun call(
        method: String, path: String, query: Map<String, String> = emptyMap(),
        body: String? = null, auth: Boolean = true, prefer: String? = null
    ): String = withContext(Dispatchers.IO) {
        try {
            send(method, path, query, body, auth, prefer)
        } catch (e: ApiException) {
            if (!auth || e.code != 401) throw e
            refresh()
            send(method, path, query, body, auth, prefer)
        }
    }

    @Synchronized
    private fun refresh() {
        val token = prefs?.getString("refresh", null) ?: throw ApiException(401, "Silakan masuk lagi")
        val body = JSONObject().put("refresh_token", token).toString()
        val session = JSONObject(send("POST", "auth/v1/token", mapOf("grant_type" to "refresh_token"), body, false, null))
        prefs?.edit()
            ?.putString("access", session.getString("access_token"))
            ?.putString("refresh", session.getString("refresh_token"))?.apply()
    }

    private fun send(
        method: String, path: String, query: Map<String, String>, body: String?, auth: Boolean, prefer: String?
    ): String {
        val url = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/$path".toHttpUrl().newBuilder()
        query.forEach { (k, v) -> url.addQueryParameter(k, v) }
        val request = Request.Builder().url(url.build())
            .method(method, body?.toRequestBody("application/json".toMediaType()))
            .header("apikey", BuildConfig.SUPABASE_KEY)
        if (auth) request.header("Authorization", "Bearer ${prefs?.getString("access", "")}")
        if (prefer != null) request.header("Prefer", prefer)
        client.newCall(request.build()).execute().use {
            val text = it.body?.string().orEmpty()
            if (!it.isSuccessful) {
                val error = runCatching { JSONObject(text) }.getOrNull()
                val message = error?.optString("msg").orEmpty()
                    .ifBlank { error?.optString("error_description").orEmpty() }
                    .ifBlank { error?.optString("message").orEmpty() }
                    .ifBlank { "Server error ${it.code}" }
                throw ApiException(it.code, message)
            }
            return text
        }
    }
}
