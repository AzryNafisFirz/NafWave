package com.nafwave.app.ui

import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import com.nafwave.app.playback.PlayerState

/** Status Gambar dalam gambar (PiP): aktif hanya saat panel video terbuka. */
object PipState {
    /** Panel video sedang tampil di pemutar. */
    var videoActive by mutableStateOf(false)
    /** Jendela sedang berbentuk PiP. */
    var inPip by mutableStateOf(false)
}

/** Isi jendela PiP: hanya gambar video, tanpa UI lain. */
@Composable
fun PipVideo(player: PlayerState) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx -> SurfaceView(ctx).also { player.attachVideo(it) } },
            onRelease = { player.attachVideo(null) },
            modifier = Modifier.fillMaxSize()
        )
    }
}
