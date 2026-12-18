package com.nafwave.app.playback

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Podcast yang diikuti (tahap 10). Disimpan di perangkat; episode diambil dari daftar putar YouTube. */
object Podcasts {
    private const val EXT = "nafwave_ext"
    private const val KEY = "podcasts_json"
    private var ctx: Context? = null

    var followed by mutableStateOf<List<Album>>(emptyList())
        private set

    fun init(c: Context) {
        if (ctx != null) return
        ctx = c.applicationContext
        val raw = ctx!!.getSharedPreferences(EXT, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        followed = runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Album(o.getString("url"), o.getString("name"), o.optString("artist"), o.optString("image").ifEmpty { null })
            }
        }.getOrDefault(emptyList())
    }

    fun isFollowed(p: Album) = followed.any { it.url == p.url }

    fun toggle(p: Album) {
        followed = if (isFollowed(p)) followed.filterNot { it.url == p.url } else listOf(p) + followed
        val a = JSONArray()
        followed.forEach { a.put(JSONObject().put("url", it.url).put("name", it.name).put("artist", it.artist).put("image", it.image ?: "")) }
        ctx?.getSharedPreferences(EXT, Context.MODE_PRIVATE)?.edit()?.putString(KEY, a.toString())?.apply()
    }
}
