package com.nafwave.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.media3.common.MediaItem
import com.nafwave.app.playback.AudioOption
import com.nafwave.app.playback.Downloads
import com.nafwave.app.playback.Settings
import com.nafwave.app.playback.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pilih resolusi audio sebelum mengunduh; pilihan nyata diambil dari stream yang tersedia untuk lagu ini. */
@Composable
fun DownloadQualityDialog(item: MediaItem, onDismiss: () -> Unit) {
    var options by remember { mutableStateOf<List<AudioOption>?>(null) }
    var asDefault by remember { mutableStateOf(false) }
    LaunchedEffect(item.mediaId) {
        val r = withContext(Dispatchers.IO) { runCatching { YouTube.audioOptions(item.mediaId) } }
        options = r.getOrNull().orEmpty()
    }
    fun choose(kbps: Int, top: Boolean) {
        if (asDefault) Settings.updateDownloadQuality(if (top) 0 else kbps)
        Downloads.download(item, kbps)
        onDismiss()
    }
    GlassDialog(onDismiss) {
        Text("Resolusi audio unduhan", color = Snow, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            "${item.mediaMetadata.title ?: "Tanpa judul"} · ${item.mediaMetadata.artist ?: ""}",
            color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        val list = options
        when {
            list == null -> LoadingDots()
            list.isEmpty() -> {
                Text("Pilihan resolusi tidak bisa dimuat. Unduh dengan resolusi default?", color = Snow)
                GlassButton("Unduh dengan default") { Downloads.download(item); onDismiss() }
            }
            else -> list.forEachIndexed { i, o ->
                val tag = when {
                    i == 0 -> "Tertinggi"
                    i == list.lastIndex -> "Hemat kuota"
                    else -> ""
                }
                GlassCard(
                    Modifier.fillMaxWidth(), corner = 20.dp, glow = if (i == 0) Green else androidx.compose.ui.graphics.Color.Black,
                    onClick = { choose(o.kbps, i == 0) }, padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(38.dp).clip(CircleShape)
                                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Green, Blue))),
                            Alignment.Center
                        ) { Icon(Icons.Rounded.GraphicEq, null, Modifier.size(22.dp), tint = Ink) }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("${o.kbps} kbps", color = Snow, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(o.codec, color = Muted, fontSize = 12.sp)
                        }
                        if (tag.isNotEmpty()) Text(tag, color = if (i == 0) Green else Amber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Jadikan default", color = Snow, modifier = Modifier.weight(1f))
            GlassSwitch(asDefault, { asDefault = it })
        }
        GlassButton("Batal", Modifier.align(Alignment.End), accent = Muted, onClick = onDismiss)
    }
}

@Composable
internal fun LoadingDots() {
    val t = rememberInfiniteTransition(label = "dl")
    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.Center, Alignment.CenterVertically) {
        repeat(3) { i ->
            val s by t.animateFloat(
                .5f, 1f, infiniteRepeatable(tween(560, delayMillis = i * 140, easing = LinearEasing), RepeatMode.Reverse), label = "d$i"
            )
            Box(
                Modifier.padding(horizontal = 5.dp).size(12.dp).graphicsLayer { scaleX = s; scaleY = s; alpha = s }
                    .clip(CircleShape).background(Green)
            )
        }
    }
}
