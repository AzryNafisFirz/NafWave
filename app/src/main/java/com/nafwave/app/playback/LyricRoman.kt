package com.nafwave.app.playback

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Romanisasi lirik (Tahap 3): huruf non-Latin ditampilkan dalam huruf Latin di bawah barisnya.
 * Memakai ICU bawaan Android (API 24+), jadi tanpa internet dan tanpa pustaka tambahan.
 * Catatan: kanji dibaca sebagai pinyin (bukan bacaan Jepang); kana, Hangul, Kiril, Yunani, dan Arab dibaca wajar.
 */
object LyricRoman {
    var enabled by mutableStateOf(false); private set
    private var prefs: SharedPreferences? = null
    private val cache = HashMap<String, List<String>>()

    fun init(c: Context) {
        if (prefs != null) return
        val p = c.applicationContext.getSharedPreferences("lyric_roman", Context.MODE_PRIVATE)
        prefs = p
        enabled = p.getBoolean("on", false)
    }

    fun updateEnabled(v: Boolean) { enabled = v; prefs?.edit()?.putBoolean("on", v)?.apply() }

    private fun needs(text: String) = text.any { it.code > 0x024F && it.isLetter() }

    /** Sejajar dengan [lines]; string kosong untuk baris yang sudah berhuruf Latin. Kosong semua bila tak ada yang perlu. */
    fun romanize(songId: String, lines: List<LyricLine>): List<String> {
        synchronized(cache) { cache[songId]?.let { return it } }
        val out = try {
            val t = android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII")
            lines.map { l -> if (needs(l.text)) t.transliterate(l.text.replace('\n', ' ')).trim() else "" }
        } catch (_: Exception) { lines.map { "" } }
        synchronized(cache) { if (cache.size > 40) cache.clear(); cache[songId] = out }
        return out
    }
}
