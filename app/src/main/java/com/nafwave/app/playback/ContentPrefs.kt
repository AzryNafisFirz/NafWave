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
        Net.loadProxy(p)
        hideShort = p.getBoolean("hide_short", false)
        shortSec = p.getInt("short_sec", 60)
        hideExplicit = p.getBoolean("hide_explicit", false)
        onlyExplicit = p.getBoolean("only_explicit", false)
    }

    /** Filter hasil YouTube (Pengaturan > Konten). Hasil baru memakai filter ini langsung. */
    @Volatile var hideShort: Boolean = false
        private set
    @Volatile var shortSec: Int = 60
        private set
    @Volatile var hideExplicit: Boolean = false
        private set

    /** Mode hanya eksplisit: hanya lagu yang judulnya bertanda (Explicit) yang tampil. */
    @Volatile var onlyExplicit: Boolean = false
        private set

    fun setFilters(context: Context, short: Boolean, seconds: Int, explicit: Boolean, only: Boolean = onlyExplicit) {
        hideShort = short; shortSec = seconds; hideExplicit = explicit
        // Dua mode ini saling bertentangan; "hanya eksplisit" mengalah bila "sembunyikan eksplisit" menyala.
        onlyExplicit = only && !explicit
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean("hide_short", short).putInt("short_sec", seconds).putBoolean("hide_explicit", explicit)
            .putBoolean("only_explicit", onlyExplicit).apply()
    }

    private val explicitTag = Regex("[(\\[]\\s*explicit\\s*[)\\]]", RegexOption.IGNORE_CASE)

    /** durationSec < 0 berarti tidak diketahui (tidak disembunyikan). Eksplisit dikenali dari tanda (Explicit) di judul. */
    fun hides(title: String?, durationSec: Long): Boolean =
        (hideShort && durationSec in 0 until shortSec.toLong()) ||
            (hideExplicit && title != null && explicitTag.containsMatchIn(title)) ||
            (onlyExplicit && !(title != null && explicitTag.containsMatchIn(title)))

    fun set(context: Context, language: String, country: String) {
        hl = language; gl = country
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString("content_hl", language).putString("content_gl", country).apply()
    }
}
