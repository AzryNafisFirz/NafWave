package com.nafwave.app.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toIntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.withFrameNanos
import com.nafwave.app.playback.Settings
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

val Amber = Color(0xFFE9B44C)
val Coral = Color(0xFFD9778A)
val Sky = Color(0xFF86B8CF)

// ---------------------------------------------------------------------------------------------
// Mesin liquid glass
// ---------------------------------------------------------------------------------------------

/**
 * Dua lapisan tangkapan: [scene] = seluruh layar (latar + isi) untuk kaca yang melayang di atas isi
 * (bilah navigasi, mini player); [backdrop] = hanya gradien latar untuk kaca di dalam isi yang bisa digulir.
 * [phase] berputar 0..1 tiap beberapa detik dan menggerakkan kilau; hanya dibaca saat menggambar.
 */
@Stable
class GlassEnv(val scene: GraphicsLayer, val backdrop: GraphicsLayer) {
    var phase by mutableFloatStateOf(0f)
}

val LocalGlass = staticCompositionLocalOf<GlassEnv?> { null }

@Composable
fun rememberGlassEnv(): GlassEnv {
    val scene = rememberGraphicsLayer()
    val backdrop = rememberGraphicsLayer()
    val env = remember { GlassEnv(scene, backdrop) }
    val animate = !Settings.saver
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var last = 0L
        while (true) withFrameNanos {
            // Kilau lambat cukup 30 fps.
            if (it - last >= 32_000_000L) {
                last = it
                env.phase = (it % 9_000_000_000L) / 9_000_000_000f
            }
        }
    }
    return env
}

/** Merekam isi modifier ini ke [layer] lalu menggambarnya seperti biasa. */
fun Modifier.captureTo(layer: GraphicsLayer): Modifier = drawWithContent {
    layer.record(this, layoutDirection, size.toIntSize()) { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

private const val AGSL = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float bevel;
uniform float refr;
uniform float disp;
uniform float sat;
uniform float light;
uniform float gain;

float sdRR(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}

half4 main(float2 fc) {
    float2 hs = size * 0.5;
    float2 p = fc - hs;
    float d = sdRR(p, hs, radius);
    float2 g = float2(
        sdRR(p + float2(1.0, 0.0), hs, radius) - sdRR(p - float2(1.0, 0.0), hs, radius),
        sdRR(p + float2(0.0, 1.0), hs, radius) - sdRR(p - float2(0.0, 1.0), hs, radius));
    g = g / max(length(g), 0.0001);

    float depth = clamp(-d / bevel, 0.0, 1.0);
    float edge = 1.0 - depth;
    float bend = edge * edge * refr;
    float2 uv = fc - g * bend;
    float2 sh = g * bend * disp;
    float2 lo = float2(0.5);
    float2 hi = size - float2(0.5);

    half3 col = half3(
        content.eval(clamp(uv - sh, lo, hi)).r,
        content.eval(clamp(uv, lo, hi)).g,
        content.eval(clamp(uv + sh, lo, hi)).b);

    half lum = dot(col, half3(0.299, 0.587, 0.114));
    col = mix(half3(lum), col, half(sat)) * half(gain);
    float lift = edge * edge * 0.07;
    col += half3(lift);

    float2 L = normalize(float2(-0.55, -0.83));
    float facing = dot(g, L);
    float line = 1.0 - smoothstep(0.0, 1.8, abs(d + 0.9));
    float spec = pow(max(facing, 0.0), 2.0) * line;
    float back = pow(max(-facing, 0.0), 3.0) * line * 0.35;
    float band = (1.0 - smoothstep(0.0, bevel * 0.9, -d)) * max(facing, 0.0) * 0.16;
    float shine = (spec + back + band) * light;
    col += half3(shine);

    return half4(clamp(col, half3(0.0), half3(1.0)), 1.0);
}
"""

/** Efek bias lensa (refraksi), dispersi warna, dan sorot tepi di GPU. Hanya Android 13+. */
@RequiresApi(33)
private class AgslGlass {
    private var key = 0

    fun configure(
        layer: GraphicsLayer, w: Float, h: Float, radius: Float, bevel: Float,
        refr: Float, disp: Float, sat: Float, light: Float, blur: Float, gain: Float
    ) {
        val k = listOf(w, h, radius, bevel, refr, disp, sat, light, blur, gain).hashCode()
        if (k == key) return
        key = k
        // RuntimeShader baru tiap perubahan: efek lama bisa masih dipakai render thread.
        val shader = RuntimeShader(AGSL)
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("bevel", bevel)
        shader.setFloatUniform("refr", refr)
        shader.setFloatUniform("disp", disp)
        shader.setFloatUniform("sat", sat)
        shader.setFloatUniform("light", light)
        shader.setFloatUniform("gain", gain)
        val lens = RenderEffect.createRuntimeShaderEffect(shader, "content")
        val effect = if (blur > .5f) {
            RenderEffect.createChainEffect(lens, RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP))
        } else lens
        layer.renderEffect = effect.asComposeRenderEffect()
        layer.clip = true
    }
}

/**
 * Bayangan lembut berwarna, hanya di luar bentuk. Memakai blur asli (bukan tumpukan persegi), jadi
 * tidak ada garis kotak bertingkat. Di bawah Android 9 blur tidak didukung GPU, jadi dilewati.
 */
private fun Modifier.softShadow(corner: Dp, color: Color, spread: Dp, dy: Dp, alpha: Float): Modifier = drawWithCache {
    val r = corner.toPx()
    val hole = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.copy(alpha = (alpha * 1.6f).coerceAtMost(1f)).toArgb()
        maskFilter = android.graphics.BlurMaskFilter(spread.toPx().coerceAtLeast(1f), android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    onDrawBehind {
        if (Build.VERSION.SDK_INT >= 28) clipPath(hole, ClipOp.Difference) {
            drawIntoCanvas { it.nativeCanvas.drawRoundRect(0f, dy.toPx(), size.width, size.height + dy.toPx(), r, r, paint) }
        }
    }
}

/**
 * Liquid glass. Android 13+ (mode tidak hemat): isi belakang direkam, diburamkan, lalu dibiaskan seperti
 * lensa tebal di tepi (refraksi + dispersi warna + sorot cahaya) lewat shader AGSL. Android lebih lama:
 * blur Haze + sorot. Mode hemat: kaca ringan tanpa blur.
 *
 * [floating] = kaca di atas isi (menangkap seluruh layar); bila false, hanya menangkap gradien latar sehingga
 * aman dipakai di dalam daftar yang digulir. [glow] memberi cahaya berwarna di bawah dan di dasar kaca.
 */
@Composable
fun Modifier.glass(
    corner: Dp = 24.dp,
    floating: Boolean = false,
    tint: Color = Color.White,
    tintAlpha: Float = .06f,
    glow: Color = Color.Black,
    elevation: Dp = 14.dp,
    sheen: Boolean = true,
    refraction: Float = 1f,
    haze: HazeState? = null,
    lite: Boolean = false,
    blur: Dp = 10.dp
): Modifier {
    // Hanya elemen yang melayang (bilah navigasi, mini player) yang tetap kaca cair. Kartu di dalam isi
    // menjadi permukaan tonal dengan garis tipis; sudut lebih rapat, tanpa halo atau kilau berjalan.
    // Warna [glow] kini hanya menandai keadaan aktif lewat garis tepi beraksen.
    if (floating) return glassCore(corner, true, tint, tintAlpha, Color.Black, elevation, false, refraction, haze, lite, blur)
    val shape = RoundedCornerShape(minOf(corner, 18.dp))
    return this.clip(shape).background(if (lite) Pane2 else Pane)
        .border(1.dp, if (glow != Color.Black) glow.copy(alpha = .6f) else Edge, shape)
}

@Composable
private fun Modifier.glassCore(
    corner: Dp = 24.dp,
    floating: Boolean = false,
    tint: Color = Color.White,
    tintAlpha: Float = .06f,
    glow: Color = Color.Black,
    elevation: Dp = 14.dp,
    sheen: Boolean = true,
    refraction: Float = 1f,
    haze: HazeState? = null,
    lite: Boolean = false,
    blur: Dp = 10.dp
): Modifier {
    val env = LocalGlass.current
    val saver = Settings.saver
    val real = Build.VERSION.SDK_INT >= 33 && env != null && !saver && !lite && floating
    val shape = RoundedCornerShape(corner)
    val layer = rememberGraphicsLayer()
    val fx = remember(real) { if (real) AgslGlass() else null }
    var pos by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current

    var m = this
    if (elevation > 0.dp && !saver) {
        val shadowColor = if (glow == Color.Black) Color.Black else glow
        m = m.softShadow(corner, shadowColor, elevation * 1.1f, elevation / 2.2f, if (glow == Color.Black) .34f else .14f)
    }
    m = m.onGloballyPositioned { pos = it.positionInRoot() }.clip(shape)
    if (!real && !saver && !lite && floating && haze != null) {
        m = m.hazeEffect(haze, HazeStyle(backgroundColor = Ink.copy(alpha = .38f), blurRadius = 20.dp, tint = HazeTint(Color.White.copy(alpha = .10f))))
    }
    val rimStroke = with(density) { 1.2.dp.toPx() }
    return m.drawWithContent {
        val w = size.width
        val h = size.height
        val r = corner.toPx()
        if (real && env != null && fx != null && Build.VERSION.SDK_INT >= 33 && w > 2f && h > 2f) {
            val k = refraction
            fx.configure(
                layer, w, h, r, minOf(minOf(w, h) * .5f, 26.dp.toPx()),
                34.dp.toPx() * k, .7f, 1.8f, .8f, blur.toPx(), 1.22f
            )
            val source = env.scene
            val p = pos
            layer.record(this, layoutDirection, size.toIntSize()) {
                clipRect { translate(-p.x, -p.y) { drawLayer(source) } }
            }
            drawLayer(layer)
        } else if (saver || lite || (floating && haze == null) || !floating || env == null) {
            // Kaca ringan: tanpa blur, tetap berlapis dan berkilau.
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(.17f), Color.White.copy(.07f))))
            if (lite) drawRect(Ink.copy(alpha = .22f)) else if (floating) drawRect(Ink.copy(alpha = .12f))
        }
        drawRect(tint.copy(alpha = tintAlpha))
        drawRect(Brush.verticalGradient(0f to Color.White.copy(.10f), .38f to Color.Transparent))
        if (!floating) drawRect(Brush.verticalGradient(.55f to Color.Transparent, 1f to Color.Black.copy(.12f)))
        if (glow != Color.Black) {
            drawRect(
                Brush.radialGradient(
                    listOf(glow.copy(alpha = .10f), Color.Transparent),
                    Offset(w * .5f, h * 1.15f), maxOf(w, h) * .75f
                )
            )
        }
        if (sheen && !saver && env != null) {
            val bx = (env.phase * 2.4f - .7f) * w
            drawRect(
                Brush.linearGradient(
                    0f to Color.Transparent, .5f to Color.White.copy(.11f), 1f to Color.Transparent,
                    start = Offset(bx - w * .22f, 0f), end = Offset(bx + w * .22f, h * .55f)
                )
            )
        }
        drawRoundRect(
            Brush.linearGradient(
                listOf(Color.White.copy(.36f), Color.White.copy(.06f), Color.White.copy(0f), Color.White.copy(.16f)),
                Offset.Zero, Offset(w, h)
            ),
            Offset(rimStroke / 2, rimStroke / 2), Size(w - rimStroke, h - rimStroke),
            CornerRadius(r - rimStroke / 2), style = Stroke(rimStroke)
        )
        drawContent()
    }
}

// ---------------------------------------------------------------------------------------------
// Interaksi
// ---------------------------------------------------------------------------------------------

/**
 * Ketuk dengan sifat cairan: menggepeng lalu memantul seperti jeli, plus cahaya yang menyebar dari titik sentuh.
 * Letakkan SEBELUM [glass] di rantai modifier supaya kacanya ikut menggepeng.
 */
@Composable
fun Modifier.jelly(corner: Dp = 20.dp, enabled: Boolean = true, onClick: () -> Unit): Modifier {
    var down by remember { mutableStateOf(false) }
    var touch by remember { mutableStateOf(Offset.Zero) }
    val press by animateFloatAsState(if (down) 1f else 0f, spring(.36f, 520f), label = "jelly")
    val light by animateFloatAsState(if (down) 1f else 0f, tween(if (down) 90 else 460), label = "jellyLight")
    val cb by rememberUpdatedState(onClick)
    return this
        .graphicsLayer { scaleX = 1f - .045f * press; scaleY = 1f - .08f * press }
        .drawWithContent {
            drawContent()
            if (light > .01f) {
                drawRoundRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = .30f * light), Color.Transparent), touch, size.minDimension * 1.1f
                    ),
                    cornerRadius = CornerRadius(corner.toPx())
                )
            }
        }
        .pointerInput(enabled) {
            if (enabled) detectTapGestures(
                onPress = { o -> touch = o; down = true; tryAwaitRelease(); down = false },
                onTap = { cb() }
            )
        }
        .semantics(mergeDescendants = true) { role = Role.Button; this.onClick { cb(); true } }
}

// ---------------------------------------------------------------------------------------------
// Hiasan: dot dan titik berdenyut
// ---------------------------------------------------------------------------------------------

/** Pola titik halus yang memudar menjauhi pojok kanan atas. */
@Suppress("UNUSED_PARAMETER")
fun Modifier.dotPattern(color: Color = Color.White, spacing: Dp = 14.dp, radius: Dp = 1.3.dp): Modifier = this

@Composable
fun PulseDot(color: Color = Green, size: Dp = 8.dp) {
    val t by rememberInfiniteTransition(label = "dot").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1700, easing = LinearEasing)), label = "dotT"
    )
    Canvas(Modifier.size(size * 3)) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        drawCircle(color.copy(alpha = .38f * (1f - t)), size.toPx() / 2 * (1f + t * 2.2f), c)
        drawCircle(color, size.toPx() / 2, c)
    }
}

// ---------------------------------------------------------------------------------------------
// Komponen
// ---------------------------------------------------------------------------------------------

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp,
    glow: Color = Color.Black,
    floating: Boolean = false,
    dots: Boolean = false,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val base = if (onClick != null) modifier.jelly(corner, onClick = onClick) else modifier
    Column(
        base.glass(corner, floating, glow = glow).then(if (dots) Modifier.dotPattern() else Modifier).padding(padding),
        content = content
    )
}

@Composable
fun GlassButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, accent: Color = Green, onClick: () -> Unit) {
    Box(
        modifier.jelly(22.dp, enabled, onClick).glass(22.dp, glow = if (enabled) accent else Color.Black, elevation = if (enabled) 10.dp else 0.dp, sheen = enabled)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        Alignment.Center
    ) {
        Text(text, color = if (enabled) accent else Muted.copy(.85f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
fun GlassChip(label: String, selected: Boolean, accent: Color = Green, onClick: () -> Unit) {
    val fill by animateColorAsState(if (selected) accent else Color.Transparent, tween(280), label = "chipFill")
    val text by animateColorAsState(if (selected) Ink else Snow, tween(280), label = "chipText")
    Box(
        Modifier.jelly(20.dp, onClick = onClick)
            .glass(20.dp, glow = if (selected) accent else Color.Black, elevation = if (selected) 10.dp else 4.dp, sheen = false)
            .background(fill.copy(alpha = fill.alpha * .92f))
            .padding(horizontal = 16.dp, vertical = 9.dp),
        Alignment.Center
    ) { Text(label, color = text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
}

/** Saklar cair: gagang memanjang saat bergerak, lalu memantul ke posisinya. */
@Composable
fun GlassSwitch(checked: Boolean, onChange: (Boolean) -> Unit, accent: Color = Green) {
    val pos by animateFloatAsState(if (checked) 1f else 0f, spring(.52f, 360f), label = "swPos")
    val stretch = 4f * pos.coerceIn(0f, 1f) * (1f - pos.coerceIn(0f, 1f))
    val thumbW = 28.dp + 12.dp * stretch
    val track = lerp(Color.White.copy(.13f), accent.copy(.62f), pos.coerceIn(0f, 1f))
    Box(
        Modifier.size(58.dp, 34.dp).jelly(17.dp) { onChange(!checked) }
            .clip(CircleShape).background(track)
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(.5f), Color.White.copy(.06f))), CircleShape)
            .padding(3.dp)
    ) {
        Box(
            Modifier.offset(x = (52.dp - thumbW) * pos).width(thumbW).height(28.dp)
                .softShadow(14.dp, if (checked) accent else Color.Black, 8.dp, 2.dp, .5f)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White, Color.White.copy(.78f))))
                .border(.8.dp, Color.White.copy(.9f), CircleShape),
            Alignment.Center
        ) { Box(Modifier.size(7.dp).clip(CircleShape).background(lerp(Muted.copy(.5f), accent, pos.coerceIn(0f, 1f)))) }
    }
}

/** Pilihan segmen dengan gelembung cair yang meluncur dan melar mengikuti pilihan. */
@Composable
fun GlassSegmented(
    options: List<String>, selected: Int, accents: List<Color>, modifier: Modifier = Modifier, onSelect: (Int) -> Unit
) {
    val accent by animateColorAsState(accents[selected.coerceIn(0, accents.lastIndex)], tween(450), label = "segAccent")
    BoxWithConstraints(modifier.glass(28.dp, elevation = 8.dp, sheen = false).padding(4.dp)) {
        val itemW = maxWidth / options.size
        val x by animateDpAsState(itemW * selected, spring(.58f, 300f), label = "segX")
        Box(
            Modifier.offset(x = x).width(itemW).height(48.dp)
                .softShadow(24.dp, accent, 12.dp, 4.dp, .55f)
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(accent, lerp(accent, Color.White, .35f))))
                .border(1.dp, Color.White.copy(.55f), RoundedCornerShape(24.dp))
        )
        Row {
            options.forEachIndexed { i, label ->
                val c by animateColorAsState(if (i == selected) Ink else Snow, tween(250), label = "segText")
                Box(Modifier.weight(1f).height(48.dp).jelly(24.dp) { onSelect(i) }, Alignment.Center) {
                    Text(label, color = c, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
fun GlassDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // Jendela dialog punya koordinat sendiri, jadi kaca memakai versi ringan di sini.
        CompositionLocalProvider(LocalGlass provides null) {
            val enter = remember { Animatable(0f) }
            LaunchedEffect(Unit) { enter.animateTo(1f, spring(.6f, 300f)) }
            Column(
                Modifier.padding(24.dp).fillMaxWidth()
                    .graphicsLayer {
                        val s = .88f + .12f * enter.value
                        scaleX = s; scaleY = s; alpha = enter.value.coerceIn(0f, 1f)
                    }
                    .background(Ink.copy(alpha = .72f), RoundedCornerShape(32.dp))
                    .glass(32.dp, elevation = 0.dp, sheen = false)
                    .dotPattern()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    }
}
