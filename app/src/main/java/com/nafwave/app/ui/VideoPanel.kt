package com.nafwave.app.ui

import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.Settings
import com.nafwave.app.playback.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Mode video: gambar tampil di panel, kualitas dipilih dari yang benar-benar tersedia untuk lagu itu. */
@Composable
fun VideoPanel(item: MediaItem, player: PlayerState, onAudioOnly: () -> Unit) {
    var heights by remember(item.mediaId) { mutableStateOf<List<Int>?>(null) }
    LaunchedEffect(item.mediaId) {
        heights = withContext(Dispatchers.IO) { YouTube.videoHeights(item.mediaId) }
    }
    DisposableEffect(Unit) { PipState.videoActive = true; onDispose { PipState.videoActive = false } }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
            AndroidView(
                factory = { ctx -> SurfaceView(ctx).also { player.attachVideo(it) } },
                onRelease = { player.attachVideo(null) },
                modifier = Modifier.fillMaxSize()
            )
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NafTab("Audio saja", false, Blue) { onAudioOnly() }
            heights.orEmpty().forEach { h ->
                NafTab("${h}p", Settings.videoQuality == h, Green) {
                    if (Settings.videoQuality != h) { Settings.updateVideoQuality(h); player.reload() }
                }
            }
        }
        when {
            heights == null -> Text("Memeriksa kualitas…", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            heights!!.isEmpty() -> Text("Video tidak tersedia untuk lagu ini.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            else -> Text("Kualitas tertinggi mengikuti yang disediakan YouTube Music untuk lagu ini.", color = Muted,
                fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
