package com.nafwave.app

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import com.nafwave.app.playback.Settings
import com.nafwave.app.playback.Recognizer
import com.nafwave.app.playback.Scrobbler
import com.nafwave.app.playback.Social
import kotlin.math.abs
import com.nafwave.app.playback.Library
import com.nafwave.app.ui.NafWaveApp
import com.nafwave.app.ui.NafWaveTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Library.init(this)
        Settings.init(this)
        Social.init(this)
        Scrobbler.init(this)
        Recognizer.init(this)
        enableEdgeToEdge()
        setContent {
            LaunchedEffect(Settings.refreshRate) { applyRefreshRate(Settings.refreshRate) }
            NafWaveTheme { NafWaveApp() }
        }
    }

    /**
     * Meminta refresh rate ke sistem. Layar tidak bisa melebihi kemampuan panelnya: bila target lebih tinggi
     * dari yang didukung, dipakai Hz tertinggi yang ada. Penghemat baterai bisa menurunkannya.
     */
    @Suppress("DEPRECATION")
    private fun applyRefreshRate(target: Int) {
        val display = windowManager.defaultDisplay
        val current = display.mode
        val modes = display.supportedModes.filter {
            it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
        }
        val mode = when (target) {
            0 -> null
            -1 -> modes.maxByOrNull { it.refreshRate }
            else -> modes.minByOrNull { abs(it.refreshRate - target) }
        }
        val hz = when (target) {
            0 -> 0f
            -1 -> modes.maxOfOrNull { it.refreshRate } ?: 0f
            else -> target.toFloat()
        }
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = mode?.modeId ?: 0
            preferredRefreshRate = hz
        }
        if (Build.VERSION.SDK_INT >= 35) {
            window.decorView.requestedFrameRate = if (target == 0) View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT else hz
        }
    }
}
