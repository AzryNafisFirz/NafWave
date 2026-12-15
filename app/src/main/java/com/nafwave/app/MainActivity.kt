package com.nafwave.app

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import com.nafwave.app.playback.Settings
import com.nafwave.app.playback.Social
import com.nafwave.app.playback.Taste
import com.nafwave.app.ui.Onboarding
import kotlin.math.abs
import com.nafwave.app.playback.Library
import com.nafwave.app.playback.Downloads
import com.nafwave.app.ui.NafWaveApp
import com.nafwave.app.ui.NafWaveTheme
import com.nafwave.app.ui.AmbientClockHost

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.nafwave.app.playback.CrashLog.install(this)
        if (savedInstanceState == null) com.nafwave.app.ui.Launch.from(intent)
        Library.init(this)
        Downloads.init(this)
        com.nafwave.app.playback.HomeCache.init(this)
        Settings.init(this)
        Social.init(this)
        Taste.init(this)
        com.nafwave.app.playback.LyricTranslate.init(this)
        com.nafwave.app.playback.Updater.schedule(this)
        enableEdgeToEdge()
        // Minta refresh rate tertinggi sejak jendela dibuat, sebelum UI pertama digambar.
        applyRefreshRate(effectiveHz())
        setContent {
            LaunchedEffect(Settings.refreshRate, Settings.saver) { applyRefreshRate(effectiveHz()) }
            LaunchedEffect(Social.userId, Taste.name, Taste.done) {
                if (!Taste.done || Taste.name.isBlank()) return@LaunchedEffect
                // Samakan nama profil di server; coba lagi bila internet belum siap.
                repeat(4) {
                    val ok = runCatching {
                        if (Social.userId != null) Social.updateName(Taste.name)
                    }.isSuccess
                    if (ok) return@LaunchedEffect
                    kotlinx.coroutines.delay(8_000)
                }
            }
            AmbientClockHost()
            NafWaveTheme { if (Taste.done) NafWaveApp() else Onboarding() }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.nafwave.app.ui.Launch.from(intent)
    }

    /** Mode video + sedang diputar: tombol Home otomatis mengubah jendela menjadi PiP. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        enterPipIfVideo()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        com.nafwave.app.ui.PipState.inPip = isInPictureInPictureMode
    }

    private fun enterPipIfVideo() {
        if (Build.VERSION.SDK_INT < 26 || !com.nafwave.app.ui.PipState.videoActive) return
        val params = android.app.PictureInPictureParams.Builder()
            .setAspectRatio(android.util.Rational(16, 9))
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }

    override fun onPause() {
        super.onPause()
        com.nafwave.app.playback.Updater.foreground = false
    }

    override fun onResume() {
        super.onResume()
        com.nafwave.app.playback.Updater.foreground = true
        applyRefreshRate(effectiveHz())
    }

    /** Mode hemat membatasi layar ke 60 Hz; mode tidak hemat mengikuti pilihan pengguna. */
    private fun effectiveHz() = if (Settings.saver) 60 else Settings.refreshRate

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
