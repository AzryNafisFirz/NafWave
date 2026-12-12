package com.nafwave.app.playback

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.Equalizer
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Setelan, equalizer, dan timer tidur. Service dan UI berjalan di proses yang sama. */
object Settings {
    private var prefs: SharedPreferences? = null

    /** 0 = otomatis, -1 = tertinggi, selain itu target Hz. */
    var refreshRate by mutableIntStateOf(0)
        private set
    var livingEdges by mutableStateOf(true)
        private set
    var fpsMeter by mutableStateOf(false)
        private set

    var equalizer by mutableStateOf<Equalizer?>(null)
        private set
    var eqEnabled by mutableStateOf(false)
        private set
    var bandLevels by mutableStateOf<List<Int>>(emptyList())
        private set

    var sleepMinutes by mutableIntStateOf(0)
        private set
    private val handler = Handler(Looper.getMainLooper())
    private var sleepTask: Runnable? = null
    var pausePlayer: () -> Unit = {}

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = p
        refreshRate = p.getInt("refresh", 0)
        livingEdges = p.getBoolean("edges", true)
        fpsMeter = p.getBoolean("fpsMeter", false)
        eqEnabled = p.getBoolean("eq", false)
    }

    fun updateRefreshRate(value: Int) {
        refreshRate = value
        prefs?.edit()?.putInt("refresh", value)?.apply()
    }

    fun updateFpsMeter(value: Boolean) {
        fpsMeter = value
        prefs?.edit()?.putBoolean("fpsMeter", value)?.apply()
    }

    fun updateLivingEdges(value: Boolean) {
        livingEdges = value
        prefs?.edit()?.putBoolean("edges", value)?.apply()
    }

    fun attachEqualizer(sessionId: Int) {
        // Sebagian perangkat tidak menyediakan efek audio.
        val eq = runCatching { Equalizer(0, sessionId) }.getOrNull() ?: return
        val saved = prefs?.getString("bands", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
        if (saved?.size == eq.numberOfBands.toInt()) {
            saved.forEachIndexed { i, level -> eq.setBandLevel(i.toShort(), level.toShort()) }
        }
        bandLevels = (0 until eq.numberOfBands).map { eq.getBandLevel(it.toShort()).toInt() }
        eq.enabled = eqEnabled
        equalizer = eq
    }

    fun releaseEqualizer() {
        equalizer?.release()
        equalizer = null
    }

    fun enableEqualizer(value: Boolean) {
        eqEnabled = value
        equalizer?.enabled = value
        prefs?.edit()?.putBoolean("eq", value)?.apply()
    }

    fun setBand(index: Int, level: Int) {
        equalizer?.setBandLevel(index.toShort(), level.toShort()) ?: return
        bandLevels = bandLevels.toMutableList().also { it[index] = level }
        prefs?.edit()?.putString("bands", bandLevels.joinToString(","))?.apply()
    }

    fun sleep(minutes: Int) {
        sleepTask?.let(handler::removeCallbacks)
        sleepTask = null
        sleepMinutes = minutes
        if (minutes > 0) {
            // postDelayed memakai uptime; selama musik diputar wake lock menjaga CPU tetap bangun.
            sleepTask = Runnable { pausePlayer(); sleepMinutes = 0 }
                .also { handler.postDelayed(it, minutes * 60_000L) }
        }
    }
}
