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

data class Comment(val id: Long, val userId: String, val parentId: Long?, val name: String, val body: String, val at: String = "", val edited: Boolean = false)
data class AspectRow(val userId: String, val scores: List<Int>, val tags: List<String>)

data class Person(val id: String, val name: String)
data class Friendship(val id: Long, val person: Person, val accepted: Boolean, val incoming: Boolean)
data class Message(val id: Long, val mine: Boolean, val body: String, val at: String = "")

data class Stats(val friends: Int, val songs: Int, val plays: Int, val ratings: Int, val streak: Int)

data class Progress(val comments: Int, val topSong: Int, val bestStreak: Int)
data class Ranked(val label: String, val sub: String?, val n: Int)
data class Recap(val plays: Int, val songs: Int, val days: Int, val topSongs: List<Ranked>, val topArtists: List<Ranked>)

data class PlaylistInfo(val id: Long, val name: String, val ownerId: String, val ownerName: String, val count: Int)

data class Group(val id: Long, val name: String, val mine: Boolean, val count: Int, val isPublic: Boolean = false, val desc: String = "")
data class GroupMsg(val id: Long, val mine: Boolean, val sender: String, val body: String, val at: String = "")
data class PublicGroup(val id: Long, val name: String, val desc: String, val members: Int, val joined: Boolean)
data class Room(
    val host: String, val songId: String?, val title: String?, val artist: String?, val art: String?,
    val playing: Boolean, val positionMs: Long, val ageMs: Long
)

private fun JSONObject.str(key: String): String? = if (isNull(key)) null else optString(key).ifBlank { null }

data class RoomSuggestion(val id: Long, val from: String, val songId: String, val title: String?, val artist: String?, val art: String?)

class ApiException(val code: Int, message: String) : IOException(message)

/** Klien kecil untuk Supabase Auth dan REST. */
object Social {
    val configured = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_KEY.isNotBlank()
    private val client = Net.client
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

    /**
     * Akun otomatis (anonim di sisi server, tapi bernama sesuai nama dari personalisasi), jadi pengguna
     * tidak perlu daftar atau memasukkan apa pun. Butuh "Allow anonymous sign-ins" aktif di Supabase.
     */
    suspend fun ensureAccount(name: String) {
        if (!configured || userId != null) return
        val body = JSONObject().put("data", JSONObject().put("display_name", name.take(30)))
        store(JSONObject(call("POST", "auth/v1/signup", body = body.toString(), auth = false)))
    }

    suspend fun signIn(email: String, password: String) {
        val body = JSONObject().put("email", email).put("password", password)
        store(JSONObject(call("POST", "auth/v1/token", mapOf("grant_type" to "password"), body.toString(), auth = false)))
    }

    /** Menukar kode PKCE dari login Google/Discord/Facebook jadi sesi. Mengembalikan nama dari penyedia. */
    suspend fun exchangePkce(code: String, verifier: String): String? {
        val body = JSONObject().put("auth_code", code).put("code_verifier", verifier)
        val session = JSONObject(call("POST", "auth/v1/token", mapOf("grant_type" to "pkce"), body.toString(), auth = false))
        if (!store(session)) throw ApiException(400, "Login gagal diproses server")
        val meta = session.getJSONObject("user").optJSONObject("user_metadata") ?: return null
        return listOf("full_name", "name", "user_name", "preferred_username", "display_name")
            .firstNotNullOfOrNull { meta.str(it) }
    }

    /** Menyamakan nama profil di server dengan nama yang dipilih pengguna. */
    suspend fun updateName(name: String) {
        val id = userId ?: return
        call("PATCH", "rest/v1/profiles", mapOf("id" to "eq.$id"), JSONObject().put("display_name", name).toString())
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

    /** Jumlah pemberi nilai untuk tiap angka 0-10. */
    suspend fun ratingBoard(key: String): Map<Int, Int> {
        val rows = JSONArray(call("POST", "rest/v1/rpc/rating_board", body = JSONObject().put("p_key", key).toString()))
        return (0 until rows.length()).map { rows.getJSONObject(it) }.associate { it.getInt("score") to it.getInt("total") }
    }

    /** Nilai yang diberikan para penulis ulasan. */
    suspend fun scoresOf(key: String, users: Collection<String>): Map<String, Int> {
        if (users.isEmpty()) return emptyMap()
        val playlist = key.startsWith("pl:")
        val rows = JSONArray(
            call(
                "GET", if (playlist) "rest/v1/playlist_ratings" else "rest/v1/ratings", mapOf(
                    "select" to "user_id,score",
                    (if (playlist) "playlist_id" else "song_id") to "eq.${key.removePrefix("pl:")}",
                    "user_id" to "in.(${users.joinToString(",")})"
                )
            )
        )
        return (0 until rows.length()).map { rows.getJSONObject(it) }.associate { it.getString("user_id") to it.getInt("score") }
    }

    suspend fun comments(song: String): List<Comment> {
        // Ambil 200 terbaru, lalu tampilkan dari yang lama.
        val rows = JSONArray(
            call(
                "GET", "rest/v1/comments", mapOf(
                    "select" to "id,user_id,parent_id,body,created_at,edited,profiles!user_id(display_name)",
                    "song_id" to "eq.$song", "order" to "created_at.desc", "limit" to "200"
                )
            )
        )
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            Comment(
                o.getLong("id"), o.getString("user_id"),
                if (o.isNull("parent_id")) null else o.getLong("parent_id"),
                o.getJSONObject("profiles").getString("display_name"), o.getString("body"), o.optString("created_at"), o.optBoolean("edited")
            )
        }.reversed()
    }

    suspend fun comment(song: String, text: String, parent: Long?) {
        val body = JSONObject().put("song_id", song).put("body", text).put("parent_id", parent ?: JSONObject.NULL)
        call("POST", "rest/v1/comments", body = body.toString())
    }

    suspend fun editComment(id: Long, text: String) {
        call("PATCH", "rest/v1/comments", mapOf("id" to "eq.$id"), JSONObject().put("body", text).put("edited", true).toString())
    }

    private val aspectColumns = listOf("vocal", "lyric", "music", "production")

    suspend fun aspects(key: String): List<AspectRow> {
        val rows = JSONArray(call("GET", "rest/v1/rating_aspects", mapOf(
            "select" to "user_id,vocal,lyric,music,production,tags", "song_id" to "eq.$key", "limit" to "500")))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            val t = o.getJSONArray("tags")
            AspectRow(o.getString("user_id"), aspectColumns.map { c -> o.getInt(c) }, (0 until t.length()).map { i -> t.getString(i) })
        }
    }

    suspend fun saveAspects(key: String, scores: List<Int>, tags: List<String>) {
        val body = JSONObject().put("song_id", key).put("tags", JSONArray(tags))
        aspectColumns.forEachIndexed { i, c -> body.put(c, scores[i]) }
        // Hapus lalu tambah: tidak bergantung pada dukungan upsert di pembantu jaringan.
        call("DELETE", "rest/v1/rating_aspects", mapOf("song_id" to "eq.$key", "user_id" to "eq.$userId"))
        call("POST", "rest/v1/rating_aspects", body = body.toString())
    }

    suspend fun deleteComment(id: Long) {
        call("DELETE", "rest/v1/comments", mapOf("id" to "eq.$id"))
    }

    // ---------- Grup ----------

    suspend fun groups(): List<Group> {
        val rows = JSONArray(call("GET", "rest/v1/chat_groups",
            mapOf("select" to "id,name,owner,is_public,description,group_members(count)", "order" to "id.desc", "limit" to "100")))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            Group(o.getLong("id"), o.getString("name"), o.getString("owner") == userId,
                o.optJSONArray("group_members")?.optJSONObject(0)?.optInt("count") ?: 0, o.optBoolean("is_public"), o.optString("description"))
        }
    }

    suspend fun createGroup(name: String, members: Collection<String>, public: Boolean, desc: String) {
        val body = JSONObject().put("p_name", name).put("p_members", JSONArray(members.toList()))
            .put("p_public", public).put("p_desc", desc)
        call("POST", "rest/v1/rpc/create_group_v2", body = body.toString())
    }

    suspend fun publicGroups(query: String): List<PublicGroup> {
        val rows = JSONArray(call("POST", "rest/v1/rpc/public_groups", body = JSONObject().put("p_q", query).toString()))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            PublicGroup(o.getLong("id"), o.getString("name"), o.optString("description"), o.getInt("members"), o.getBoolean("joined"))
        }
    }

    suspend fun joinGroup(id: Long) {
        call("POST", "rest/v1/rpc/join_group", body = JSONObject().put("p_group", id).toString())
    }

    suspend fun deleteMessage(id: Long, group: Boolean) {
        call("DELETE", if (group) "rest/v1/group_messages" else "rest/v1/messages", mapOf("id" to "eq.$id"))
    }

    suspend fun groupMembers(id: Long): List<Person> {
        val rows = JSONArray(call("GET", "rest/v1/group_members",
            mapOf("select" to "user_id,profiles!user_id(display_name)", "group_id" to "eq.$id")))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            Person(o.getString("user_id"), o.optJSONObject("profiles")?.str("display_name") ?: "Pengguna")
        }
    }

    suspend fun addGroupMember(group: Long, user: String) {
        call("POST", "rest/v1/rpc/add_group_member",
            body = JSONObject().put("p_group", group).put("p_user", user).toString())
    }

    suspend fun leaveGroup(id: Long) {
        call("DELETE", "rest/v1/group_members", mapOf("group_id" to "eq.$id", "user_id" to "eq.$userId"))
    }

    /** after = 0: 100 pesan terbaru; selain itu hanya pesan yang lebih baru dari id tersebut. */
    suspend fun groupMessages(id: Long, after: Long): List<GroupMsg> {
        val query = mutableMapOf("select" to "id,sender,body,created_at,profiles!sender(display_name)", "group_id" to "eq.$id", "limit" to "100")
        if (after == 0L) query["order"] = "id.desc" else { query["id"] = "gt.$after"; query["order"] = "id.asc" }
        val rows = JSONArray(call("GET", "rest/v1/group_messages", query))
        val list = (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            GroupMsg(o.getLong("id"), o.getString("sender") == userId,
                o.optJSONObject("profiles")?.str("display_name") ?: "Pengguna", o.getString("body"), o.optString("created_at"))
        }
        return if (after == 0L) list.reversed() else list
    }

    suspend fun sendGroup(id: Long, text: String) {
        call("POST", "rest/v1/group_messages", body = JSONObject().put("group_id", id).put("body", text).toString())
    }

    // ---------- Dengar bersama ----------

    suspend fun createRoom(): String =
        JSONArray(call("POST", "rest/v1/rpc/create_room", body = "{}")).getJSONObject(0).getString("code")

    suspend fun roomUpdate(code: String, item: androidx.media3.common.MediaItem, playing: Boolean, positionMs: Long) {
        val m = item.mediaMetadata
        val body = JSONObject().put("p_code", code).put("p_song_id", item.mediaId)
            .put("p_title", m.title?.toString() ?: "").put("p_artist", m.artist?.toString() ?: "")
            .put("p_art", m.artworkUri?.toString() ?: "").put("p_playing", playing).put("p_pos", positionMs)
        call("POST", "rest/v1/rpc/room_update", body = body.toString())
    }

    suspend fun roomState(code: String): Room? {
        val rows = JSONArray(call("POST", "rest/v1/rpc/room_state", body = JSONObject().put("p_code", code).toString()))
        if (rows.length() == 0) return null
        val o = rows.getJSONObject(0)
        return Room(o.optString("host_name"), o.str("song_id"), o.str("title"), o.str("artist"), o.str("art"),
            o.optBoolean("playing"), o.optLong("position_ms"), o.optLong("age_ms"))
    }

    suspend fun roomClose(code: String) {
        call("POST", "rest/v1/rpc/room_close", body = JSONObject().put("p_code", code).toString())
    }

    suspend fun roomSend(code: String, text: String) {
        call("POST", "rest/v1/rpc/room_chat_send", body = JSONObject().put("p_code", code).put("p_body", text).toString())
    }

    suspend fun roomChat(code: String, after: Long): List<GroupMsg> {
        val rows = JSONArray(call("POST", "rest/v1/rpc/room_chat_get",
            body = JSONObject().put("p_code", code).put("p_after", after).toString()))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            GroupMsg(o.getLong("id"), o.getString("sender") == userId, o.optString("name", "Pengguna"), o.getString("body"))
        }
    }

    // ---------- Saran lagu di Dengar bersama (butuh supabase/tahap51_saran_lagu.sql) ----------

    suspend fun roomSetAuto(code: String, auto: Boolean) {
        call("POST", "rest/v1/rpc/room_set_auto", body = JSONObject().put("p_code", code).put("p_auto", auto).toString())
    }

    /** Mengembalikan "approved" (langsung masuk antrean host) atau "pending" (menunggu host). */
    suspend fun roomSuggest(code: String, item: androidx.media3.common.MediaItem): String {
        val m = item.mediaMetadata
        val body = JSONObject().put("p_code", code).put("p_song_id", item.mediaId)
            .put("p_title", m.title?.toString() ?: "").put("p_artist", m.artist?.toString() ?: "")
            .put("p_art", m.artworkUri?.toString() ?: "")
        return call("POST", "rest/v1/rpc/room_suggest", body = body.toString()).trim().trim('"')
    }

    suspend fun roomSuggestionsPending(code: String): List<RoomSuggestion> {
        val rows = JSONArray(call("POST", "rest/v1/rpc/room_suggestions_pending", body = JSONObject().put("p_code", code).toString()))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            RoomSuggestion(o.getLong("id"), o.optString("name", "Pengguna"), o.getString("song_id"),
                o.str("title"), o.str("artist"), o.str("art"))
        }
    }

    suspend fun roomDecide(id: Long, approve: Boolean) {
        call("POST", "rest/v1/rpc/room_suggestion_decide", body = JSONObject().put("p_id", id).put("p_approve", approve).toString())
    }

    suspend fun roomTakeApproved(code: String): List<RoomSuggestion> {
        val rows = JSONArray(call("POST", "rest/v1/rpc/room_take_approved", body = JSONObject().put("p_code", code).toString()))
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            RoomSuggestion(0, "", o.getString("song_id"), o.str("title"), o.str("artist"), o.str("art"))
        }
    }

    // ---------- Izin masuk ruang (butuh supabase/tahap52_izin_masuk.sql) ----------

    /** Minta masuk ruang. Mengembalikan "approved", "pending" (menunggu host), atau "rejected". */
    suspend fun roomJoin(code: String): String =
        call("POST", "rest/v1/rpc/room_join", body = JSONObject().put("p_code", code).toString()).trim().trim('"')

    suspend fun roomJoinStatus(code: String): String =
        call("POST", "rest/v1/rpc/room_join_status", body = JSONObject().put("p_code", code).toString()).trim().trim('"')

    suspend fun roomSetAutoJoin(code: String, auto: Boolean) {
        call("POST", "rest/v1/rpc/room_set_auto_join", body = JSONObject().put("p_code", code).put("p_auto", auto).toString())
    }

    suspend fun roomJoinPending(code: String): List<Pair<Long, String>> {
        val rows = JSONArray(call("POST", "rest/v1/rpc/room_join_pending", body = JSONObject().put("p_code", code).toString()))
        return (0 until rows.length()).map { rows.getJSONObject(it).let { o -> o.getLong("id") to o.optString("name", "Pengguna") } }
    }

    suspend fun roomJoinDecide(id: Long, approve: Boolean) {
        call("POST", "rest/v1/rpc/room_join_decide", body = JSONObject().put("p_id", id).put("p_approve", approve).toString())
    }

    /** Hapus nilai milik sendiri (lagu/album/mix, atau playlist dengan awalan "pl:"). */
    suspend fun unrate(key: String) {
        if (key.startsWith("pl:")) call("DELETE", "rest/v1/playlist_ratings",
            mapOf("playlist_id" to "eq.${key.removePrefix("pl:")}", "user_id" to "eq.$userId"))
        else call("DELETE", "rest/v1/ratings", mapOf("song_id" to "eq.$key", "user_id" to "eq.$userId"))
    }

    /** Jumlah "membantu" tiap komentar dan apakah saya sudah menekannya. Butuh supabase/tahap14.sql. */
    suspend fun likes(key: String): Map<Long, Pair<Int, Boolean>> {
        val rows = JSONArray(call("POST", "rest/v1/rpc/comment_like_counts", body = JSONObject().put("p_key", key).toString()))
        return (0 until rows.length()).map { rows.getJSONObject(it) }
            .associate { it.getLong("comment_id") to (it.getInt("total") to it.getBoolean("mine")) }
    }

    suspend fun like(commentId: Long) {
        call("POST", "rest/v1/comment_likes", body = JSONObject().put("comment_id", commentId).toString())
    }

    suspend fun unlike(commentId: Long) {
        call("DELETE", "rest/v1/comment_likes", mapOf("comment_id" to "eq.$commentId", "user_id" to "eq.$userId"))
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
                "select" to "id,sender,body,created_at",
                "or" to "(and(sender.eq.$me,receiver.eq.$friend),and(sender.eq.$friend,receiver.eq.$me))",
                "order" to "created_at.desc", "limit" to "100"))
        )
        return (0 until rows.length()).map {
            val o = rows.getJSONObject(it)
            Message(o.getLong("id"), o.getString("sender") == me, o.getString("body"), o.optString("created_at"))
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

    data class Listeners(val total: Int, val monthly: Int) {
        val label get() = "$total pendengar · $monthly bulan ini"
    }

    suspend fun songListeners(songs: List<String>): Map<String, Listeners> {
        val body = JSONObject().put("p_songs", org.json.JSONArray(songs.take(50))).toString()
        val rows = org.json.JSONArray(call("POST", "rest/v1/rpc/song_listeners", body = body))
        return (0 until rows.length()).associate {
            val o = rows.getJSONObject(it)
            o.getString("song_id") to Listeners(o.getInt("total"), o.getInt("monthly"))
        }
    }

    suspend fun artistListeners(name: String): Listeners {
        val body = JSONObject().put("p_artist", name).toString()
        val o = org.json.JSONArray(call("POST", "rest/v1/rpc/artist_listeners", body = body)).getJSONObject(0)
        return Listeners(o.getInt("total"), o.getInt("monthly"))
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
            "select" to "id,name,owner,song_count,profiles!owner(display_name)", "order" to "updated_at.desc", "limit" to "30"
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

    suspend fun popular(days: Int): List<androidx.media3.common.MediaItem> {
        val rows = JSONArray(call("POST", "rest/v1/rpc/popular_songs", body = JSONObject().put("p_days", days).toString()))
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
