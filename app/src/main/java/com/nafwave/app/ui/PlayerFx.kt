package com.nafwave.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import coil.compose.AsyncImage
import com.nafwave.app.playback.Library
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Geser kiri/kanan untuk ganti lagu; isinya ikut bergeser lalu memantul kembali. */
fun Modifier.swipeSongs(onNext: () -> Unit, onPrevious: () -> Unit): Modifier = composed {
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val next by rememberUpdatedState(onNext)
    val previous by rememberUpdatedState(onPrevious)
    this
        .pointerInput(Unit) {
            val limit = 72.dp.toPx()
            fun back() { scope.launch { x.animateTo(0f, spring(.55f, 350f)) } }
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (x.value < -limit) next() else if (x.value > limit) previous()
                    back()
                },
                onDragCancel = { back() }
            ) { change, amount ->
                change.consume()
                scope.launch { x.snapTo(x.value + amount) }
            }
        }
        .graphicsLayer { translationX = x.value; rotationZ = x.value / 90f }
}

/**
 * Piringan berputar dengan cincin batang di sekelilingnya (hiasan, bukan analisis audio).
 * Geser untuk ganti lagu, ketuk dua kali untuk menyukai, ketuk sekali untuk putar/jeda.
 */
@Composable
internal fun VinylStage(item: MediaItem, playing: Boolean, onToggle: () -> Unit, onNext: () -> Unit, onPrevious: () -> Unit) {
    val accent = LocalAccent.current
    var angle by remember(item.mediaId) { mutableFloatStateOf(0f) }
    var wave by remember { mutableFloatStateOf(0f) }
    val energy = remember { Animatable(0f) }
    val heart = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val song by rememberUpdatedState(item)
    val toggle by rememberUpdatedState(onToggle)

    LaunchedEffect(playing) { energy.animateTo(if (playing) 1f else 0f, tween(500)) }
    LaunchedEffect(playing, item.mediaId) {
        var last = withFrameNanos { it }
        while (playing) withFrameNanos {
            val dt = (it - last) / 1_000_000_000f
            last = it
            angle = (angle + dt * 24f) % 360f
            wave += dt * 6f
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.weight(1f, fill = false).aspectRatio(1f, matchHeightConstraintsFirst = false)
                .swipeSongs(onNext, onPrevious)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { toggle() },
                        onDoubleTap = {
                            if (!Library.isFavorite(song)) Library.toggleFavorite(song)
                            scope.launch { heart.snapTo(0f); heart.animateTo(1f, tween(800)) }
                        }
                    )
                },
            Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val bars = 72
                val inner = size.minDimension * .42f
                for (i in 0 until bars) {
                    val a = i * 6.2831855f / bars
                    val beat = abs(sin(a * 5f + wave) * cos(a * 3f - wave * .7f))
                    val length = size.minDimension * (.012f + .065f * beat * energy.value)
                    val dir = Offset(cos(a), sin(a))
                    drawLine(accent.copy(alpha = .35f + .65f * beat), center + dir * inner,
                        center + dir * (inner + length), 3.dp.toPx(), StrokeCap.Round)
                }
            }
            Box(
                Modifier.fillMaxSize(.8f).graphicsLayer { rotationZ = angle }.clip(CircleShape).background(Ink),
                Alignment.Center
            ) {
                Icon(Icons.Rounded.MusicNote, null, Modifier.size(80.dp), tint = accent)
                AsyncImage(item.mediaMetadata.artworkUri, null, Modifier.fillMaxSize().padding(10.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop)
                Box(Modifier.size(34.dp).clip(CircleShape).background(Ink), Alignment.Center) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                }
            }
            Icon(
                Icons.Rounded.Favorite, null,
                Modifier.size(130.dp).graphicsLayer {
                    val p = heart.value
                    alpha = if (p == 0f || p == 1f) 0f else 1f - p * p
                    scaleX = .4f + p; scaleY = .4f + p
                    translationY = -p * 80.dp.toPx()
                },
                tint = accent
            )
        }
        Text("Geser untuk ganti lagu · ketuk dua kali untuk suka", color = Muted, fontSize = 11.sp,
            modifier = Modifier.padding(top = 10.dp))
    }
}
