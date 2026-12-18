package com.nafwave.app.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/** Tahap 29: tema warna, font, ukuran teks, dan tampilan pemutar (Pengaturan > Tampilan). Semua berlaku langsung. */
object ThemePrefs {
    private const val FILE = "nafwave_ext"

    class Palette(val id: String, val name: String, val a: Color, val b: Color)

    val palettes = listOf(
        Palette("default", "Hijau laut", Color(0xFF52D9A0), Color(0xFF4BB6C9)),
        Palette("samudra", "Samudra", Color(0xFF5AA9FF), Color(0xFF4BD6E8)),
        Palette("senja", "Senja", Color(0xFFFF9E6B), Color(0xFFE5739A)),
        Palette("sakura", "Sakura", Color(0xFFF58FB5), Color(0xFFB58CF0)),
        Palette("ungu", "Ungu", Color(0xFFB08CFF), Color(0xFF6FA4FF)),
        Palette("hutan", "Hutan", Color(0xFF7CD66B), Color(0xFF3FB58A))
    )

    val fonts = listOf(
        "default" to "Bawaan", "sans" to "Sans", "serif" to "Serif", "mono" to "Monospace", "cursive" to "Tulisan tangan"
    )

    val scales = listOf(0.9f to "Kecil", 1f to "Normal", 1.1f to "Besar", 1.25f to "Sangat besar")

    var palette by mutableStateOf("default"); private set
    var amoled by mutableStateOf(false); private set
    var font by mutableStateOf("default"); private set
    var fontScale by mutableStateOf(1f); private set
    var playerAccentCover by mutableStateOf(true); private set
    var playerBackdrop by mutableStateOf(true); private set
    var playerDots by mutableStateOf(true); private set
    /** Mode ambient: latar sampul besar yang bergerak pelan. */
    var ambient by mutableStateOf(false); private set
    /** "glass" (Kaca) atau "solid" (Polos). */
    var keyStyle by mutableStateOf("glass"); private set
    /** "wave" (Gelombang), "standard" (Standar), atau "thin" (Tipis). */
    var sliderStyle by mutableStateOf("wave"); private set
    var multilineTitle by mutableStateOf(false); private set
    /** Tab pembuka: Home, Search, Library, atau Friends. */
    var startTab by mutableStateOf("Home"); private set
    /** 40..160 (%); makin tinggi makin pendek geseran ganti lagu. */
    var swipeSens by mutableStateOf(100); private set
    /** Kepadatan tampilan dalam persen (100 = asli). */
    var density by mutableStateOf(100); private set
    var landscapeScale by mutableStateOf(true); private set

    val primary: Color get() = (palettes.firstOrNull { it.id == palette } ?: palettes[0]).a
    val secondary: Color get() = (palettes.firstOrNull { it.id == palette } ?: palettes[0]).b
    val ink: Color get() = if (amoled) Color.Black else Color(0xFF07090F)

    val family: FontFamily? get() = when (font) {
        "sans" -> FontFamily.SansSerif
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        "cursive" -> FontFamily.Cursive
        else -> null
    }

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun init(c: Context) {
        val s = p(c)
        palette = s.getString("theme_palette", "default") ?: "default"
        amoled = s.getBoolean("theme_amoled", false)
        font = s.getString("theme_font", "default") ?: "default"
        fontScale = s.getFloat("theme_font_scale", 1f)
        playerAccentCover = s.getBoolean("player_accent_cover", true)
        playerBackdrop = s.getBoolean("player_backdrop", true)
        playerDots = s.getBoolean("player_dots", true)
        ambient = s.getBoolean("player_ambient", false)
        keyStyle = s.getString("player_key_style", "glass") ?: "glass"
        sliderStyle = s.getString("player_slider_style", "wave") ?: "wave"
        multilineTitle = s.getBoolean("multiline_title", false)
        startTab = s.getString("start_tab", "Home") ?: "Home"
        swipeSens = s.getInt("swipe_sens", 100)
        density = s.getInt("ui_density", 100)
        landscapeScale = s.getBoolean("landscape_scale", true)
    }

    fun setPalette(c: Context, v: String) { palette = v; p(c).edit().putString("theme_palette", v).apply() }
    fun setAmoled(c: Context, v: Boolean) { amoled = v; p(c).edit().putBoolean("theme_amoled", v).apply() }
    fun setFont(c: Context, v: String) { font = v; p(c).edit().putString("theme_font", v).apply() }
    fun setFontScale(c: Context, v: Float) { fontScale = v; p(c).edit().putFloat("theme_font_scale", v).apply() }
    fun setPlayerAccentCover(c: Context, v: Boolean) { playerAccentCover = v; p(c).edit().putBoolean("player_accent_cover", v).apply() }
    fun setPlayerBackdrop(c: Context, v: Boolean) { playerBackdrop = v; p(c).edit().putBoolean("player_backdrop", v).apply() }
    fun setPlayerDots(c: Context, v: Boolean) { playerDots = v; p(c).edit().putBoolean("player_dots", v).apply() }
    fun setAmbient(c: Context, v: Boolean) { ambient = v; p(c).edit().putBoolean("player_ambient", v).apply() }
    fun setKeyStyle(c: Context, v: String) { keyStyle = v; p(c).edit().putString("player_key_style", v).apply() }
    fun setSliderStyle(c: Context, v: String) { sliderStyle = v; p(c).edit().putString("player_slider_style", v).apply() }
    fun setMultilineTitle(c: Context, v: Boolean) { multilineTitle = v; p(c).edit().putBoolean("multiline_title", v).apply() }
    fun setStartTab(c: Context, v: String) { startTab = v; p(c).edit().putString("start_tab", v).apply() }
    fun setSwipeSens(c: Context, v: Int) { swipeSens = v; p(c).edit().putInt("swipe_sens", v).apply() }
    fun setDensity(c: Context, v: Int) { density = v; p(c).edit().putInt("ui_density", v).apply() }
    fun setLandscapeScale(c: Context, v: Boolean) { landscapeScale = v; p(c).edit().putBoolean("landscape_scale", v).apply() }
    fun reset(c: Context) {
        setPalette(c, "default"); setAmoled(c, false); setFont(c, "default"); setFontScale(c, 1f)
        setPlayerAccentCover(c, true); setPlayerBackdrop(c, true); setPlayerDots(c, true)
        setAmbient(c, false); setKeyStyle(c, "glass"); setSliderStyle(c, "wave"); setMultilineTitle(c, false)
        setStartTab(c, "Home"); setSwipeSens(c, 100); setDensity(c, 100); setLandscapeScale(c, true)
    }
}
