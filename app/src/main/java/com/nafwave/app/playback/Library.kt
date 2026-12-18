package com.nafwave.app.playback

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.json.JSONArray
import org.json.JSONObject

/** Favorit, riwayat, dan playlist. Disimpan lokal; hanya diakses dari main thread. */
object Library {
    private var prefs: SharedPreferences? = null

    var favorites by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    var history by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    var playlists by mutableStateOf<Map<String, List<MediaItem>>>(emptyMap())
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)
        prefs = p
        favorites = decode(JSONArray(p.getString("favorites", "[]")))
        history = decode(JSONArray(p.getString("history", "[]")))
        val o = JSONObject(p.getString("playlists", "{}")!!)
        playlists = o.keys().asSequence().associateWith { decode(o.getJSONArray(it)) }
    }

    fun isFavorite(item: MediaItem) = favorites.any { it.mediaId == item.mediaId }

    fun toggleFavorite(item: MediaItem) {
        favorites = if (isFavorite(item)) favorites.filter { it.mediaId != item.mediaId } else listOf(item) + favorites
        save("favorites", encode(favorites).toString())
    }

    fun addHistory(item: MediaItem) {
        history = (listOf(item) + history.filter { it.mediaId != item.mediaId }).take(100)
        save("history", encode(history).toString())
    }

    fun createPlaylist(name: String) {
        if (name.isNotBlank() && name !in playlists) savePlaylists(playlists + (name to emptyList()))
    }

    /** Ganti isi satu playlist sekaligus (impor besar: satu kali simpan, bukan per lagu). */
    fun setPlaylist(name: String, items: List<MediaItem>) = savePlaylists(playlists + (name to items))

    fun addFavorites(items: List<MediaItem>) {
        val have = favorites.map { it.mediaId }.toSet()
        favorites = favorites + items.filter { it.mediaId !in have }
        save("favorites", encode(favorites).toString())
    }

    fun deletePlaylist(name: String) = savePlaylists(playlists - name)

    /** Playlist yang terakhir dipakai untuk menambah lagu (dipakai tombol tambah cepat di Android Auto). */
    val lastPlaylist: String get() = prefs?.getString("last_playlist", "") ?: ""

    fun addTo(name: String, item: MediaItem) {
        save("last_playlist", name)
        val songs = playlists[name].orEmpty()
        if (songs.none { it.mediaId == item.mediaId }) savePlaylists(playlists + (name to songs + item))
    }

    fun removeFrom(name: String, item: MediaItem) {
        val songs = playlists[name] ?: return
        savePlaylists(playlists + (name to songs.filter { it.mediaId != item.mediaId }))
    }

    private fun savePlaylists(value: Map<String, List<MediaItem>>) {
        playlists = value
        val o = JSONObject()
        value.forEach { (name, songs) -> o.put(name, encode(songs)) }
        save("playlists", o.toString())
    }

    private fun save(key: String, value: String) {
        prefs?.edit()?.putString(key, value)?.apply()
    }

    fun encode(items: List<MediaItem>) = JSONArray().also { array ->
        items.forEach {
            array.put(
                JSONObject()
                    .put("id", it.mediaId)
                    .put("title", it.mediaMetadata.title?.toString())
                    .put("artist", it.mediaMetadata.artist?.toString())
                    .put("art", it.mediaMetadata.artworkUri?.toString())
            )
        }
    }

    fun decode(array: JSONArray) = (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        fun text(key: String) = if (o.isNull(key)) null else o.getString(key)
        MediaItem.Builder()
            .setMediaId(o.getString("id"))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(text("title"))
                    .setArtist(text("artist"))
                    .setArtworkUri(text("art")?.let(Uri::parse))
                    .build()
            )
            .build()
    }
}
