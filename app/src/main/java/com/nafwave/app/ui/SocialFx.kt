package com.nafwave.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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

private val avatarColors = listOf(Green to Blue, Blue to Violet, Violet to Color(0xFFD683AE), Color(0xFFE0B070) to Color(0xFFDB7F8F))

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
        modifier.jelly(26.dp, onClick = onClick).nafPanel(26.dp, from, 1f)
    ) {
        Icon(
            icon, null,
            Modifier.align(Alignment.TopEnd).offset(12.dp, (-8).dp).size(84.dp)
                .graphicsLayer { rotationZ = 14f + 5f * sin(t); translationY = 4.dp.toPx() * sin(t * 1.3f) },
            tint = from.copy(.38f)
        )
        Column(Modifier.padding(16.dp)) {
            Icon(icon, null, Modifier.size(32.dp), tint = from)
            Text(title, color = Snow, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp))
            Text(sub, color = Muted, fontSize = 13.sp)
        }
    }
}

/** Api streak yang menyala, bercahaya, dan tujuh titik yang terisi berurutan menuju satu minggu penuh. */
@Composable
internal fun StreakCard(days: Int) {
    val filled = if (days == 0) 0 else (days - 1) % 7 + 1
    val fire = Color(0xFFE0B070)
    Column(
        Modifier.fillMaxWidth().reviewCard(24.dp)
            .background(Brush.verticalGradient(listOf(fire.copy(.16f), Color.Transparent))).padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StreakFlame(days, rememberBoolPref("streak_anim", true).value, 60.dp)
            Column(Modifier.padding(start = 14.dp)) {
                Text("${rememberCountUp(days)} hari", color = Snow, fontSize = 30.sp, fontWeight = FontWeight.Black)
                Text("Streak mendengar", color = Muted, fontSize = 13.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(7) { DayDot(it < filled, it, Modifier.weight(1f)) }
        }
    }
}

/** Satu titik hari: terisi dari kiri ke kanan dengan jeda bertahap, sehingga seminggu terlihat menyala berurutan. */
@Composable
private fun DayDot(on: Boolean, index: Int, modifier: Modifier) {
    val fill = remember { Animatable(0f) }
    LaunchedEffect(on) {
        kotlinx.coroutines.delay(index * 70L)
        fill.animateTo(if (on) 1f else 0f, tween(380, easing = FastOutSlowInEasing))
    }
    Box(modifier.height(8.dp).clip(CircleShape).background(Snow.copy(.12f))) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(fill.value.coerceIn(0f, 1f))
                .background(Brush.horizontalGradient(listOf(Color(0xFFE0B070), Color(0xFFDB7F8F))))
        )
    }
}

/** Angka yang berhitung naik saat muncul, di dalam kartu kaca bertepi berwarna. */
@Composable
internal fun CountStat(value: Int, label: String, icon: ImageVector, tint: Color, modifier: Modifier) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(value) { shown.animateTo(value.toFloat(), tween(900, easing = FastOutSlowInEasing)) }
    Column(
        modifier.jelly(22.dp) {}.nafPanel(22.dp, tint, .9f).padding(16.dp)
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
    val accent = if (done) Color(0xFFE0B070) else Blue
    Row(Modifier.fillMaxWidth().reviewCard(20.dp).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(if (done) .22f else .12f)), Alignment.Center) {
            Icon(if (done) NafIcons.EmojiEvents else NafIcons.Lock, null, Modifier.size(22.dp), tint = if (done) accent else Muted)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = Snow, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f, false))
                if (done) Text(
                    "Selesai", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp).clip(CircleShape).background(accent.copy(.16f)).padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Text(desc, color = Muted, fontSize = 13.sp)
            if (!done) {
                FillBar(value.toFloat() / target, Blue, Violet, Modifier.padding(top = 8.dp), 4.dp)
                Text("$value/$target", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
