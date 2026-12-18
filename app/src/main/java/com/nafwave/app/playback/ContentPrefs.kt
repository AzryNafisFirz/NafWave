package com.nafwave.app.playback

import android.content.Context

/** Bahasa dan negara konten (Pengaturan > Konten). Dipakai YouTube Music dan pencarian. */
object ContentPrefs {
    private const val FILE = "nafwave_ext"
    @Volatile var hl: String = "id"
        private set
    @Volatile var gl: String = "ID"
        private set

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        hl = p.getString("content_hl", "id") ?: "id"
        gl = p.getString("content_gl", "ID") ?: "ID"
    }

    fun set(context: Context, language: String, country: String) {
        hl = language; gl = country
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString("content_hl", language).putString("content_gl", country).apply()
    }
}
