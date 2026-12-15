package com.nafwave.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Gelembung chat kaca yang muncul memantul dari sisi pengirim; milikku berwarna dan bercahaya. */
@Composable
internal fun Bubble(body: String, mine: Boolean) {
    val pop = remember { Animatable(.7f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(.55f, 450f)) }
    Text(
        body, color = if (mine) Ink else Snow,
        modifier = Modifier.widthIn(max = 280.dp)
            .graphicsLayer {
                scaleX = pop.value; scaleY = pop.value
                transformOrigin = TransformOrigin(if (mine) 1f else 0f, 1f)
            }
            .then(
                if (mine) Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp))
                    .background(Brush.linearGradient(listOf(Green, Blue)))
                else Modifier.nafPanel(20.dp, Violet, .6f)
            )
            .padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

/** Kode ruang ditampilkan per kotak, muncul bergantian. */
@Composable
internal fun CodeBoxes(code: String) {
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        code.forEachIndexed { i, c ->
            val drop = remember(code) { Animatable(0f) }
            LaunchedEffect(code) { drop.animateTo(1f, tween(380, delayMillis = i * 90, easing = FastOutSlowInEasing)) }
            Box(
                Modifier.graphicsLayer { alpha = drop.value; translationY = (drop.value - 1f) * 24.dp.toPx() }
                    .size(42.dp, 52.dp).clip(RoundedCornerShape(14.dp)).background(Lime.copy(.14f))
                    .border(1.dp, Lime.copy(.5f), RoundedCornerShape(14.dp)),
                Alignment.Center
            ) { Text("$c", color = Lime, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold) }
        }
    }
}

/** Cincin gradien berputar mengelilingi isi (dipakai di halaman artis). */
@Composable
internal fun SpinningRing(content: @Composable () -> Unit) {
    val angle = rememberInfiniteTransition(label = "ring").animateFloat(
        0f, 360f, infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "a"
    )
    Box(Modifier.size(108.dp), Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = angle.value }
            .border(4.dp, Brush.sweepGradient(listOf(Green, Blue, Violet, Green)), CircleShape))
        content()
    }
}
