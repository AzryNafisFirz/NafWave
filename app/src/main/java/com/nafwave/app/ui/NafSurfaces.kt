package com.nafwave.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.PI
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Bahasa visual NafWave: kaca gelap berona, garis gelombang hijau-biru, sudut besar, tepi bercahaya.
// Semua komponen di sini tidak bergantung pada mesin kaca (LocalGlass), jadi aman dipakai di dalam
// popup, sheet, dan dialog yang punya jendela sendiri.
// ---------------------------------------------------------------------------------------------

/**
 * Panel NafWave: dasar gelap berona [accent], cahaya lembut di pojok kiri atas, dan tepi bergradien.
 * [strength] 0..1 mengatur seberapa kuat rona aksennya.
 */
fun Modifier.nafPanel(corner: Dp = 24.dp, accent: Color = Green, strength: Float = 1f, opaque: Boolean = false): Modifier {
    val shape = RoundedCornerShape(corner)
    val top = tone(accent, .50f, .13f + .17f * strength)
    val bottom = Color(0xFF080C14)
    val a = if (opaque) 1f else .86f
    return this
        .clip(shape)
        .background(Brush.linearGradient(listOf(top.copy(alpha = a), bottom.copy(alpha = a)), Offset.Zero, Offset(900f, 1400f)))
        .drawBehind {
            val r = size.maxDimension * .9f
            drawCircle(
                Brush.radialGradient(listOf(accent.copy(alpha = .16f * strength), Color.Transparent), Offset(0f, 0f), r),
                r, Offset(0f, 0f)
            )
        }
        .border(
            1.dp,
            Brush.linearGradient(listOf(Color.White.copy(.30f), accent.copy(.14f * strength + .04f), Color.White.copy(.05f)), Offset.Zero, Offset(600f, 900f)),
            shape
        )
}

/** Garis gelombang kecil khas NafWave (hijau ke biru). Dipakai sebagai pegangan sheet dan hiasan judul. */
@Composable
fun WaveMark(modifier: Modifier = Modifier, width: Dp = 46.dp, from: Color = Green, to: Color = Blue) {
    Canvas(modifier.size(width, 12.dp)) {
        val path = Path()
        val mid = size.height / 2
        val amp = size.height * .30f
        val steps = 48
        path.moveTo(0f, mid)
        for (i in 1..steps) {
            val f = i.toFloat() / steps
            path.lineTo(size.width * f, mid + amp * sin(f * 2.0 * PI * 2.5).toFloat())
        }
        drawPath(
            path, Brush.horizontalGradient(listOf(from, to)),
            style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/** Ikon bulat bergradien dengan glifnya gelap; dipakai sebagai penanda judul bagian dan baris menu. */
@Composable
fun NafBadge(icon: ImageVector, from: Color = Green, to: Color = Blue, size: Dp = 38.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * .36f))
            .background(Brush.linearGradient(listOf(from, to))),
        Alignment.Center
    ) { Icon(icon, null, Modifier.size(size * .55f), tint = Ink) }
}

// ---------------------------------------------------------------------------------------------
// Menu popup
// ---------------------------------------------------------------------------------------------

class NafMenuItem(
    val label: String,
    val icon: ImageVector,
    val danger: Boolean = false,
    val checked: Boolean = false,
    val action: () -> Unit
)

private class AnchoredBelowOrAbove(private val above: Boolean, private val gapPx: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize
    ): IntOffset {
        val x = (anchorBounds.right - popupContentSize.width)
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val raw = if (above) anchorBounds.top - popupContentSize.height - gapPx else anchorBounds.bottom + gapPx
        val y = raw.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
        return IntOffset(x, y)
    }
}

/** Menu kaca gelap: baris berikon, muncul membesar dari tombolnya. Pasang di dalam Box tombol pemicunya. */
@Composable
fun NafMenu(open: Boolean, onDismiss: () -> Unit, items: List<NafMenuItem>, above: Boolean = false) {
    if (!open) return
    val accent = LocalAccent.current.let { if (it == Lime) Green else it }
    val gap = with(LocalDensity.current) { 10.dp.roundToPx() }
    Popup(AnchoredBelowOrAbove(above, gap), onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        val enter = remember { Animatable(0f) }
        LaunchedEffect(Unit) { enter.animateTo(1f, spring(.7f, 420f)) }
        Column(
            Modifier.padding(6.dp).width(244.dp)
                .graphicsLayer {
                    val s = .84f + .16f * enter.value
                    scaleX = s; scaleY = s
                    alpha = enter.value.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(1f, if (above) 1f else 0f)
                }
                .nafPanel(26.dp, accent, opaque = true)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items.forEach { item ->
                val tint = if (item.danger) Coral else accent
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .clickable { onDismiss(); item.action() }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = .18f)), Alignment.Center) {
                        Icon(item.icon, null, Modifier.size(20.dp), tint = tint)
                    }
                    Text(
                        item.label, Modifier.weight(1f).padding(start = 12.dp),
                        color = if (item.danger) Coral else Snow, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (item.checked) Icon(NafIcons.Check, null, Modifier.size(20.dp), tint = accent)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sheet bawah
// ---------------------------------------------------------------------------------------------

/**
 * Sheet bawah bergaya NafWave: latar gelap berona aksen, pegangan gelombang, judul besar, dan tombol tutup bulat.
 * [dim] = false membiarkan layar di belakang tetap terlihat (dipakai untuk pratinjau gaya lirik).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NafSheet(
    title: String,
    onClose: () -> Unit,
    subtitle: String? = null,
    dim: Boolean = true,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val accent = LocalAccent.current.let { if (it == Lime) Green else it }
    val top = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
    ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        scrimColor = if (dim) Color.Black.copy(alpha = .55f) else Color.Transparent,
        shape = top,
        dragHandle = null
    ) {
        CompositionLocalProvider(LocalGlass provides null) {
            Column(
                Modifier.fillMaxWidth()
                    .clip(top)
                    .background(Brush.verticalGradient(listOf(tone(accent, .46f, .24f), Color(0xFF0A0E16), Ink)))
                    .drawBehind {
                        val r = size.width * .9f
                        val c = Offset(size.width * .85f, 0f)
                        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = .20f), Color.Transparent), c, r), r, c)
                    }
                    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(.32f), Color.Transparent)), top)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
            ) {
                Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), Alignment.Center) { WaveMark() }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, color = Snow, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitle != null) Text(subtitle, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    if (trailing != null) trailing()
                    Box(
                        Modifier.padding(start = 8.dp).size(40.dp).jelly(20.dp, onClick = onClose)
                            .clip(CircleShape).background(Color.White.copy(.10f))
                            .border(1.dp, Color.White.copy(.16f), CircleShape),
                        Alignment.Center
                    ) { Icon(NafIcons.Close, "Tutup", Modifier.size(20.dp), tint = Snow) }
                }
                content()
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Dialog
// ---------------------------------------------------------------------------------------------

@Composable
fun DialogTitle(text: String) {
    Text(text, color = Snow, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
}

/** Baris tombol di dasar dialog, rata kanan. */
@Composable
fun DialogActions(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = content)
}
