package com.nafwave.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

private val avatarColors = listOf(Green to Blue, Blue to Violet, Violet to Color(0xFFFF6FB5), Color(0xFFFFB45C) to Color(0xFFFF6F7D))

/** Avatar huruf depan; warnanya tetap untuk nama yang sama. */
@Composable
internal fun Avatar(name: String, size: Dp) {
    val (a, b) = avatarColors[Math.floorMod(name.hashCode(), avatarColors.size)]
    Box(Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(a, b))), Alignment.Center) {
        Text(name.take(1).uppercase(), color = Ink, fontSize = (size.value * .42f).sp, fontWeight = FontWeight.Black)
    }
}

/** Kartu kaca berwarna dengan dot, ikon besar yang melayang, dan pantulan jeli saat ditekan. */
@Composable
internal fun ActionTile(title: String, sub: String, icon: ImageVector, from: Color, to: Color, modifier: Modifier, onClick: () -> Unit) {
    val t by rememberInfiniteTransition(label = "tile").animateFloat(
        0f, 6.2831855f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "tileT"
    )
    Box(
        modifier.jelly(26.dp, onClick = onClick).glass(26.dp, glow = from, elevation = 12.dp)
            .background(Brush.linearGradient(listOf(from.copy(.82f), to.copy(.82f)))).dotPattern()
    ) {
        Icon(
            icon, null,
            Modifier.align(Alignment.TopEnd).offset(12.dp, (-8).dp).size(84.dp)
                .graphicsLayer { rotationZ = 14f + 5f * sin(t); translationY = 4.dp.toPx() * sin(t * 1.3f) },
            tint = Color.White.copy(.38f)
        )
        Column(Modifier.padding(16.dp)) {
            Icon(icon, null, Modifier.size(32.dp), tint = Ink)
            Text(title, color = Ink, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp))
            Text(sub, color = Ink.copy(.7f), fontSize = 12.sp)
        }
    }
}

/** Api streak yang berdenyut, bercahaya, dan tujuh titik menuju satu minggu penuh. */
@Composable
internal fun StreakCard(days: Int) {
    val pulse = rememberInfiniteTransition(label = "fire").animateFloat(
        .9f, 1.12f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse"
    )
    val filled = if (days == 0) 0 else (days - 1) % 7 + 1
    val fire = Color(0xFFFFB45C)
    Column(
        Modifier.fillMaxWidth().glass(28.dp, glow = Color(0xFFFF6F7D), elevation = 14.dp)
            .background(Brush.linearGradient(listOf(fire.copy(.82f), Color(0xFFFF6F7D).copy(.82f)))).dotPattern().padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp), Alignment.Center) {
                Box(Modifier.size(56.dp).graphicsLayer { scaleX = pulse.value * 1.15f; scaleY = pulse.value * 1.15f }
                    .clip(CircleShape).background(Color.White.copy(.22f)))
                Icon(Icons.Rounded.LocalFireDepartment, null,
                    Modifier.size(46.dp).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }, tint = Ink)
            }
            Column(Modifier.padding(start = 10.dp)) {
                Text("$days hari", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Black)
                Text("Streak mendengar", color = Ink.copy(.7f), fontSize = 13.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(7) { Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(Ink.copy(if (it < filled) .85f else .18f))) }
        }
    }
}

/** Angka yang berhitung naik saat muncul, di dalam kartu kaca bertepi berwarna. */
@Composable
internal fun CountStat(value: Int, label: String, icon: ImageVector, tint: Color, modifier: Modifier) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(value) { shown.animateTo(value.toFloat(), tween(900, easing = FastOutSlowInEasing)) }
    Column(
        modifier.jelly(22.dp) {}.glass(22.dp, glow = tint, elevation = 10.dp, sheen = false)
            .background(tint.copy(.12f)).dotPattern().padding(16.dp)
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Text("${shown.value.toInt()}", color = tint, fontSize = 28.sp, fontWeight = FontWeight.Black)
        Text(label, color = Muted, fontSize = 13.sp)
    }
}

/** Badge dengan medali dan batang kemajuan yang terisi saat muncul. */
@Composable
internal fun BadgeRow(name: String, desc: String, value: Int, target: Int) {
    val done = value >= target
    val progress = remember { Animatable(0f) }
    LaunchedEffect(value) { progress.animateTo((value.toFloat() / target).coerceIn(0f, 1f), tween(900)) }
    Row(
        Modifier.fillMaxWidth()
            .glass(20.dp, glow = if (done) Green else Color.Black, elevation = if (done) 8.dp else 0.dp, sheen = false)
            .background(if (done) Green.copy(.10f) else Color.Transparent).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(if (done) Green else Snow.copy(.1f)), Alignment.Center) {
            Icon(if (done) Icons.Rounded.EmojiEvents else Icons.Rounded.Lock, null, tint = if (done) Ink else Muted)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(name, color = if (done) Green else Snow, fontWeight = FontWeight.Bold)
            Text(if (done) desc else "$desc · $value/$target", color = Muted, fontSize = 12.sp)
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(Snow.copy(.1f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value).background(Brush.horizontalGradient(listOf(Green, Blue))))
            }
        }
    }
}
