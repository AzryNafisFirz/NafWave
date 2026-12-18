package com.nafwave.app.playback

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import org.json.JSONArray

/**
 * Daftar blokir (tahap 2, v1.2.0): lagu dan artis yang tidak boleh muncul di Beranda, pencarian,
 * antrean, dan putar otomatis. Disimpan di perangkat.
 */
object Blocklist {
    private const val EXT = "nafwave_ext"
    private const val SONGS = "blocked_songs_json"
    private const val ARTISTS = "blocked_artists_json"
    private var ctx: Context? = null

    var songs by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    var artists by mutableStateOf<List<String>>(emptyList())
        private set

    fun init(c: Context) {
        if (ctx != null) return
        ctx = c.applicationContext
        val p = ctx!!.getSharedPreferences(EXT, Context.MODE_PRIVATE)
        songs = runCatching { Library.decode(JSONArray(p.getString(SONGS, "[]") ?: "[]")) }.getOrDefault(emptyList())
        artists = runCatching {
            val a = JSONArray(p.getString(ARTISTS, "[]") ?: "[]")
            (0 until a.length()).map { a.getString(it) }
        }.getOrDefault(emptyList())
    }

    private fun norm(s: String) = s.trim().lowercase()

    /** Satu lagu bisa punya beberapa artis ("A, B & C"); cocok bila salah satunya diblokir. */
    private fun artistNames(raw: String?): List<String> =
        raw.orEmpty().split(",", "&", " feat. ", " ft. ", " x ").map(::norm).filter { it.isNotEmpty() }

    fun isArtistBlocked(name: String?): Boolean {
        if (artists.isEmpty()) return false
        val blocked = artists.map(::norm).toSet()
        return norm(name.orEmpty()) in blocked || artistNames(name).any { it in blocked }
    }

    fun isBlocked(item: MediaItem): Boolean {
        if (songs.isEmpty() && artists.isEmpty()) return false
        return songs.any { it.mediaId == item.mediaId } || isArtistBlocked(item.mediaMetadata.artist?.toString())
    }

    fun filter(list: List<MediaItem>): List<MediaItem> =
        if (songs.isEmpty() && artists.isEmpty()) list else list.filterNot(::isBlocked)

    fun blockSong(item: MediaItem) {
        if (songs.any { it.mediaId == item.mediaId }) return
        songs = listOf(item) + songs
        save()
    }

    fun unblockSong(id: String) {
        songs = songs.filter { it.mediaId != id }
        save()
    }

    fun blockArtist(name: String) {
        val n = name.trim()
        if (n.isEmpty() || artists.any { norm(it) == norm(n) }) return
        artists = listOf(n) + artists
        save()
    }

    fun unblockArtist(name: String) {
        artists = artists.filter { norm(it) != norm(name) }
        save()
    }

    private fun save() {
        ctx?.getSharedPreferences(EXT, Context.MODE_PRIVATE)?.edit()
            ?.putString(SONGS, Library.encode(songs).toString())
            ?.putString(ARTISTS, JSONArray(artists).toString())
            ?.apply()
    }
}
