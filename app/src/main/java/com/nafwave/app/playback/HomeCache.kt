package com.nafwave.app.playback

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.json.JSONArray
import org.json.JSONObject

/** Cache rak beranda di perangkat: beranda langsung terisi saat aplikasi dibuka, lalu diperbarui diam-diam. */
object HomeCache {
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) prefs = context.applicationContext.getSharedPreferences("home_cache", Context.MODE_PRIVATE)
    }

    fun save(key: String, songs: List<MediaItem>, fromUsers: Boolean) {
        val arr = JSONArray()
        songs.take(30).forEach {
            arr.put(JSONObject().put("i", it.mediaId).put("t", it.mediaMetadata.title?.toString() ?: "")
                .put("a", it.mediaMetadata.artist?.toString() ?: "").put("g", it.mediaMetadata.artworkUri?.toString() ?: ""))
        }
        prefs?.edit()?.putString(key, JSONObject().put("u", fromUsers).put("s", arr).toString())?.apply()
    }

    fun load(key: String): Pair<List<MediaItem>, Boolean>? = runCatching {
        val root = JSONObject(prefs?.getString(key, null) ?: return null)
        val arr = root.getJSONArray("s")
        val songs = (0 until arr.length()).map { arr.getJSONObject(it) }.map {
            MediaItem.Builder().setMediaId(it.getString("i")).setUri(it.getString("i"))
                .setMediaMetadata(
                    MediaMetadata.Builder().setTitle(it.optString("t")).setArtist(it.optString("a"))
                        .setArtworkUri(it.optString("g").takeIf { g -> g.isNotBlank() }?.let(Uri::parse)).build()
                ).build()
        }
        if (songs.isEmpty()) null else songs to root.optBoolean("u")
    }.getOrNull()
}
