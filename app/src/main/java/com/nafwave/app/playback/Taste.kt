package com.nafwave.app.playback

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Hasil personalisasi pertama kali, tersimpan di perangkat. */
object Taste {
    private var prefs: SharedPreferences? = null

    var done by mutableStateOf(false)
        private set
    var name by mutableStateOf("")
        private set
    var genres by mutableStateOf<Set<String>>(emptySet())
        private set
    var artists by mutableStateOf<Set<String>>(emptySet())
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("taste", Context.MODE_PRIVATE)
        prefs = p
        done = p.getBoolean("done", false)
        name = p.getString("name", "").orEmpty()
        genres = p.getStringSet("genres", emptySet())!!.toSet()
        artists = p.getStringSet("artists", emptySet())!!.toSet()
    }

    fun save(newName: String, newGenres: Set<String>, newArtists: Set<String>) {
        name = newName
        genres = newGenres
        artists = newArtists
        done = true
        prefs?.edit()?.putBoolean("done", true)?.putString("name", newName)
            ?.putStringSet("genres", newGenres)?.putStringSet("artists", newArtists)?.apply()
    }
}
