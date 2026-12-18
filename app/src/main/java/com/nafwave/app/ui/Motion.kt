package com.nafwave.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private class Held<T>(var value: T? = null)

/**
 * Layar yang menumpuk di atas aplikasi (profil, artis, chat, playlist). Masuk bergeser dari kanan dengan pegas halus
 * sambil memudar dan sedikit membesar; keluar bergeser pelan. Nilai terakhir ditahan supaya animasi keluar
 * tetap menampilkan layar yang sama, bukan kosong.
 */
@Composable
internal fun <T : Any> OverlayHost(value: T?, content: @Composable (T) -> Unit) {
    val held = remember { Held<T>() }
    if (value != null) held.value = value
    AnimatedVisibility(
        visible = value != null,
        enter = slideInHorizontally(spring(dampingRatio = .88f, stiffness = 380f)) { (it * .22f).toInt() } +
            fadeIn(tween(220)) + scaleIn(spring(dampingRatio = .9f, stiffness = 400f), initialScale = .97f),
        exit = slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { (it * .18f).toInt() } +
            fadeOut(tween(180)) + scaleOut(tween(220, easing = FastOutSlowInEasing), targetScale = .98f)
    ) { held.value?.let { content(it) } }
}

/** Angka yang berhitung naik dari nol saat pertama tampil, dan meluncur ke nilai baru saat berubah. */
@Composable
internal fun rememberCountUp(target: Int, millis: Int = 900): Int {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(target) { anim.animateTo(target.toFloat(), tween(millis, easing = FastOutSlowInEasing)) }
    return anim.value.toInt()
}

/** Batang tipis yang terisi mulus ke [value] (0..1) dengan gradien dari [from] ke [to]. */
@Composable
internal fun FillBar(value: Float, from: Color, to: Color, modifier: Modifier = Modifier, thickness: Dp = 5.dp) {
    val fill = remember { Animatable(0f) }
    LaunchedEffect(value) { fill.animateTo(value.coerceIn(0f, 1f), tween(900, easing = FastOutSlowInEasing)) }
    Box(modifier.fillMaxWidth().height(thickness).clip(CircleShape).background(Color.White.copy(.10f))) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(fill.value.coerceIn(0f, 1f)).clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(from, to)))
        )
    }
}
