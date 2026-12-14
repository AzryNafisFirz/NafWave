package com.nafwave.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Settings
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------------------------
// Tahap 27: kaca di semua halaman, gerak yang lebih hidup
// ---------------------------------------------------------------------------------------------

/** Muncul berurutan: naik, memudar masuk, dan membesar dengan pegas. Pakai di kolom biasa (bukan daftar lazy). */
@Composable
fun Modifier.stagger(index: Int, key: Any = Unit): Modifier {
    val a = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        delay(index.coerceAtMost(9) * 55L)
        a.animateTo(1f, spring(.72f, 280f))
    }
    return graphicsLayer {
        val v = a.value
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - v) * 34.dp.toPx()
        val s = .94f + .06f * v
        scaleX = s
        scaleY = s
    }
}

/**
 * Titik-titik halus yang melayang pelan di latar. Ikut dibiaskan oleh kaca di atasnya, jadi terlihat
 * seperti cairan bergerak di bawah kaca. Mode hemat: dimatikan.
 */
@Composable
fun Modifier.driftingDots(color: Color = Color.White, count: Int = 18): Modifier {
    if (Settings.saver) return this
    val t by rememberInfiniteTransition(label = "drift").animateFloat(
        0f, 6.2831855f, infiniteRepeatable(tween(18000, easing = LinearEasing)), label = "driftT"
    )
    return drawBehind {
        for (i in 0 until count) {
            val sx = (i * 0.6180339f) % 1f
            val sy = (i * 0.381966f + .13f) % 1f
            val x = size.width * (sx + .035f * sin(t + i))
            val y = size.height * (sy + .035f * cos(t * 1.3f + i * 2f))
            val pulse = .5f + .5f * sin(t * 2f + i)
            drawCircle(color.copy(alpha = .05f + .08f * pulse), (1.5f + (i % 3)).dp.toPx(), Offset(x, y))
        }
    }
}

/** Kolom isian bergaya kaca: tepinya menyala saat dipilih. [lite] dipakai bila sudah berada di dalam kartu kaca. */
@Composable
fun GlassField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    accent: Color = Green,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    lite: Boolean = false,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val glow by animateColorAsState(if (focused) accent else Color.Black, tween(300), label = "fieldGlow")
    Row(
        modifier.fillMaxWidth()
            .glass(26.dp, glow = glow, elevation = if (focused) 12.dp else 6.dp, sheen = false, lite = lite)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
            placeholder = { Text(label, color = Muted) },
            singleLine = singleLine,
            maxLines = maxLines,
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = Snow, unfocusedTextColor = Snow, cursorColor = accent
            )
        )
        if (trailing != null) trailing()
    }
}

/** Tombol kecil bergaya kaca untuk aksi di dalam baris (menggantikan teks polos). */
@Composable
fun GlassMini(text: String, modifier: Modifier = Modifier, accent: Color = Green, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.padding(horizontal = 2.dp).jelly(16.dp, enabled, onClick)
            .glass(16.dp, glow = if (enabled) accent else Color.Black, elevation = if (enabled) 6.dp else 0.dp, sheen = false, lite = true)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        Alignment.Center
    ) {
        Text(text, color = if (enabled) accent else Muted.copy(.6f), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

/** Tombol kembali bulat bergaya kaca. */
@Composable
fun GlassBackButton(onClick: () -> Unit, accent: Color = Green) {
    Box(
        Modifier.padding(end = 8.dp).size(44.dp).jelly(22.dp, onClick = onClick)
            .glass(22.dp, glow = accent, elevation = 8.dp, sheen = false),
        Alignment.Center
    ) { Icon(Icons.Rounded.ArrowBack, "Kembali", tint = Snow) }
}

/** Bilah judul layar penuh: tombol kembali kaca, judul, dan aksi di kanan. */
@Composable
fun GlassTopBar(title: String, onBack: (() -> Unit)?, accent: Color = Green, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) GlassBackButton(onBack, accent)
        Text(
            title, color = accent, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
        )
        trailing()
    }
}

/** Kartu keterangan kosong ("Belum ada ...") bergaya kaca dengan dot. */
@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth().padding(vertical = 6.dp), corner = 22.dp, dots = true, padding = PaddingValues(16.dp)) {
        Text(text, color = Muted, fontSize = 14.sp)
    }
}

/** Judul bagian: batang gradien dan titik berdenyut. */
@Composable
fun GlassSectionTitle(text: String, accent: Color = Green, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(4.dp, 22.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(accent, Blue))))
        Text(text, color = Snow, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        PulseDot(accent, 4.dp)
    }
}

/**
 * Penggeser kaca: jalur dan gagang cair. Gagang membesar saat disentuh dan bercahaya. Bisa diketuk atau diseret.
 */
@Composable
fun GlassSlider(
    value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier, enabled: Boolean = true, accent: Color = Green
) {
    var dragging by remember { mutableStateOf(false) }
    val frac = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    val thumb by animateFloatAsState(if (dragging) 1.3f else 1f, spring(.45f, 520f), label = "sliderThumb")
    val cb by rememberUpdatedState(onChange)
    Box(
        modifier.fillMaxWidth().height(40.dp)
            .pointerInput(enabled, range) {
                if (!enabled) return@pointerInput
                val pad = 16.dp.toPx()
                fun set(x: Float) {
                    val f = ((x - pad) / (size.width - pad * 2)).coerceIn(0f, 1f)
                    cb(range.start + f * (range.endInclusive - range.start))
                }
                detectTapGestures(onPress = { dragging = true; set(it.x); tryAwaitRelease(); dragging = false })
            }
            .pointerInput(enabled, range) {
                if (!enabled) return@pointerInput
                val pad = 16.dp.toPx()
                fun set(x: Float) {
                    val f = ((x - pad) / (size.width - pad * 2)).coerceIn(0f, 1f)
                    cb(range.start + f * (range.endInclusive - range.start))
                }
                detectDragGestures(
                    onDragStart = { dragging = true; set(it.x) },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false }
                ) { change, _ -> change.consume(); set(change.position.x) }
            }
            .drawBehind {
                val pad = 16.dp.toPx()
                val h = 10.dp.toPx()
                val cy = size.height / 2
                val live = if (enabled) 1f else .35f
                drawRoundRect(Color.White.copy(.14f), Offset(pad, cy - h / 2), Size(size.width - pad * 2, h), CornerRadius(h / 2))
                val fx = pad + (size.width - pad * 2) * frac
                if (fx > pad) {
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(accent.copy(.9f * live), lerp(accent, Color.White, .45f).copy(live))),
                        Offset(pad, cy - h / 2), Size(fx - pad, h), CornerRadius(h / 2)
                    )
                }
                val r = 12.dp.toPx() * thumb
                if (enabled) drawCircle(accent.copy(.30f), r * 1.9f, Offset(fx, cy))
                drawCircle(Color.Black.copy(.25f), r + 1.5.dp.toPx(), Offset(fx, cy + 2.dp.toPx()))
                drawCircle(Color.White.copy(live), r, Offset(fx, cy))
                drawCircle(accent.copy(live), r * .38f, Offset(fx, cy))
            }
    )
}
