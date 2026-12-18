package com.nafwave.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import com.nafwave.app.playback.LyricLine
import com.nafwave.app.playback.Lyrics
import com.nafwave.app.playback.LyricTranslate
import com.nafwave.app.playback.Settings
import kotlinx.coroutines.CancellationException

/** [position] berupa lambda supaya perubahan tiap frame hanya menggambar ulang baris aktif. */
@Composable
fun LyricsView(item: MediaItem, duration: Long, position: () -> Long, onSeek: (Long) -> Unit) {
    var lines by remember(item.mediaId) { mutableStateOf<List<LyricLine>?>(null) }
    var failed by remember(item.mediaId) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(item.mediaId, duration > 0, attempt) {
        // Lirik yang ikut terunduh dipakai lebih dulu (jalan tanpa internet).
        com.nafwave.app.playback.Downloads.lyrics(item.mediaId)?.let { lines = it; return@LaunchedEffect }
        if (duration <= 0) return@LaunchedEffect
        failed = false
        try {
            lines = Lyrics.load(
                item.mediaMetadata.title?.toString().orEmpty(),
                item.mediaMetadata.artist?.toString().orEmpty(),
                duration
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }

    var trans by remember(item.mediaId) { mutableStateOf<List<String>?>(null) }
    var trBusy by remember(item.mediaId) { mutableStateOf(false) }
    var trNone by remember(item.mediaId) { mutableStateOf(false) }
    LaunchedEffect(item.mediaId, lines, LyricTranslate.enabled, LyricTranslate.target) {
        trans = null; trNone = false
        val l = lines
        if (!LyricTranslate.enabled || l.isNullOrEmpty()) return@LaunchedEffect
        trBusy = true
        trans = LyricTranslate.translate(item.mediaId, l, LyricTranslate.target)
        trNone = trans == null
        trBusy = false
    }

    val romanCtx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { com.nafwave.app.playback.LyricRoman.init(romanCtx) }
    val roman by produceState<List<String>?>(null, item.mediaId, lines, com.nafwave.app.playback.LyricRoman.enabled) {
        val l = lines
        value = if (!com.nafwave.app.playback.LyricRoman.enabled || l.isNullOrEmpty()) null
            else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { com.nafwave.app.playback.LyricRoman.romanize(item.mediaId, l) }
    }

    val list = lines
    when {
        failed -> TextButton(onClick = { attempt++ }) { Text("Lirik gagal dimuat. Coba lagi") }
        list == null -> CircularProgressIndicator(color = LocalAccent.current)
        list.isEmpty() -> Text("Lirik tidak ditemukan.", color = Muted)
        else -> Box(Modifier.fillMaxSize()) {
            SyncedLyrics(list, trans, roman, position, onSeek)
            Row(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (LyricTranslate.enabled && trBusy) CircularProgressIndicator(Modifier.size(16.dp).padding(end = 4.dp), strokeWidth = 2.dp, color = LocalAccent.current)
                NafTab("Romanisasi", com.nafwave.app.playback.LyricRoman.enabled, LocalAccent.current) {
                    com.nafwave.app.playback.LyricRoman.updateEnabled(!com.nafwave.app.playback.LyricRoman.enabled)
                }
                Spacer(Modifier.width(6.dp))
                NafTab(
                    if (LyricTranslate.enabled && trNone && !trBusy) "Terjemahan: tidak perlu/gagal" else "Terjemahan",
                    LyricTranslate.enabled, LocalAccent.current
                ) { LyricTranslate.updateEnabled(!LyricTranslate.enabled) }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(list: List<LyricLine>, trans: List<String>?, roman: List<String>?, position: () -> Long, onSeek: (Long) -> Unit) {
    val active by remember(list) {
        derivedStateOf { val now = position() + Settings.lyricOffset; list.indexOfLast { it.timeMs in 0..now } }
    }
    val lp = rememberLyricPrefs()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val state = rememberLazyListState()
        LaunchedEffect(active) { if (active >= 0 && lp.follow) state.animateScrollToItem(active) }
        LazyColumn(
            Modifier.fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Transparent, .2f to Color.Black,
                            .8f to Color.Black, 1f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                },
            state,
            contentPadding = PaddingValues(vertical = maxHeight * .38f)
        ) {
            itemsIndexed(list) { i, line ->
                val on = i == active
                val synced = line.timeMs >= 0
                val style = Settings.lyricStyle
                // Spotify datar tanpa zoom; Apple Music membesar lebih lentur.
                val rest = when (style) { SPOTIFY -> 1f; APPLE -> .82f; else -> .86f }
                val scale by animateFloatAsState(
                    if (on || !synced) 1f else rest, spring(dampingRatio = .65f, stiffness = 260f), label = "scale"
                )
                val dim = if (!lp.dim) 1f else if (style == SPOTIFY) .45f else if (style == APPLE && kotlin.math.abs(i - active) > 1) .22f else .38f
                val alpha by animateFloatAsState(if (on || !synced) 1f else dim, label = "alpha")
                // Apple Music dan Fokus Kabut mengaburkan baris yang jauh dari baris aktif (hanya efek GPU, ringan).
                val blurTarget = if (!lp.blur || !synced || on || active < 0 || (style != APPLE && style != FOG && style != FILL && style != MIX)) 0f
                    else (kotlin.math.abs(i - active).coerceAtMost(4) * (if (style == FOG) 2.6f else 1.3f))
                val blur by animateFloatAsState(blurTarget, spring(stiffness = 200f), label = "blur")
                val end = list.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 5000)
                Column(Modifier.fillMaxWidth()
                        .graphicsLayer {
                            scaleX = scale; scaleY = scale; this.alpha = alpha
                            if (blur > .3f) {
                                val px = blur.dp.toPx()
                                renderEffect = androidx.compose.ui.graphics.BlurEffect(px, px, TileMode.Decal)
                            }
                            transformOrigin = TransformOrigin(lp.origin, .5f)
                        }
                        .clickable(remember { MutableInteractionSource() }, null, enabled = synced) { onSeek(line.timeMs) }
                        .padding(vertical = 16.dp)) {
                    LyricText(
                    text = line.text.ifBlank { "♪" },
                    active = on && synced,
                    index = i,
                    progress = {
                        // LRCLIB hanya memberi waktu per baris; waktu per kata diperkirakan dari panjang teks.
                        val sung = minOf(end - line.timeMs, line.text.length * 90L + 600L).coerceAtLeast(1L)
                        ((position() + Settings.lyricOffset - line.timeMs).toFloat() / sung).coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth()
                    )
                    val ro = roman?.getOrNull(i).orEmpty()
                    if (ro.isNotBlank()) Text(
                        ro, Modifier.fillMaxWidth().padding(top = 4.dp), color = LocalAccent.current.copy(alpha = .85f),
                        fontSize = (Settings.lyricSize * .58f).sp, lineHeight = (Settings.lyricSize * .75f).sp,
                        textAlign = lp.align
                    )
                    val tr = trans?.getOrNull(i).orEmpty()
                    if (tr.isNotBlank()) Text(
                        tr, Modifier.fillMaxWidth().padding(top = 4.dp), color = Muted,
                        fontSize = (Settings.lyricSize * .58f).sp, lineHeight = (Settings.lyricSize * .75f).sp,
                        textAlign = lp.align
                    )
                    if (lp.dots && on && synced) {
                        val sungEnd = line.timeMs + minOf(end - line.timeMs, line.text.length * 90L + 600L).coerceAtLeast(1L)
                        val gap = end - sungEnd
                        if (gap > 4000) PauseDots({ ((position() + Settings.lyricOffset - sungEnd).toFloat() / gap).coerceIn(-1f, 1f) })
                    }
                }
            }
        }
    }
}

private const val FILL = 0
private const val APPLE = 1
private const val SPOTIFY = 2
private const val POP = 3
private const val WAVE = 4
private const val TYPE = 5
private const val NEON = 6
private const val AURORA = 7
private const val CHAR = 8
private const val FIRE = 9
private const val GLITCH = 10
private const val FOG = 11
private const val SLIDE = 12
private const val FLIP = 13
private const val STAMP = 14
private const val DROP = 15
private const val BLURIN = 16
private const val SWING = 17
private const val SHIMMER = 18
private const val RAINBOW = 19
private const val BREATH = 20
private const val SHAKE = 21
private const val KARAOKE = 22
private const val MIX = 23
private const val ZOOM = 24
private const val ELASTIC = 25
private const val ROLL = 26
private const val SIDES = 27
private const val BALLOON = 28
private const val HEARTBEAT = 29

/** Gaya yang animasinya per kata: tiap kata masuk bergantian mengikuti nyanyian. */
private val WORD_KINDS = setOf(SLIDE, FLIP, STAMP, DROP, BLURIN, SWING, ZOOM, ELASTIC, ROLL, SIDES, BALLOON, HEARTBEAT)

/** "Campur": tiap baris memakai gaya berbeda dari kumpulan ini, jadi lirik selalu berganti nuansa. */
private val MIX_POOL = listOf(POP, SLIDE, FLIP, STAMP, SHIMMER, DROP, BLURIN, RAINBOW, SWING, BREATH, NEON, AURORA, KARAOKE, FIRE, WAVE, ZOOM, ELASTIC, ROLL, SIDES, BALLOON, HEARTBEAT)

private val SPECTRUM = listOf(
    Color(0xFFFF5A5A), Color(0xFFFFB84D), Color(0xFFFFF04D), Color(0xFF5CF2A6),
    Color(0xFF4DD8FF), Color(0xFF8B5CFF), Color(0xFFD683AE), Color(0xFFFF5A5A)
)

/** Mencuat melewati titik akhir lalu kembali (easeOutBack). */
private fun backOut(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

val lyricStyleNames = listOf(
    "Isi Kata", "Apple Music", "Spotify", "Lompat Kata", "Gelombang", "Mesin Ketik", "Neon", "Aurora NafWave",
    "Huruf Muncul", "Api", "Glitch", "Fokus Kabut",
    "Geser Masuk", "Putar Kata", "Cap", "Jatuh", "Fokus Masuk", "Ayun", "Kilau", "Pelangi", "Napas", "Getar", "Karaoke",
    "Campur (acak)", "Zoom", "Elastis", "Gelinding", "Dua Arah", "Balon", "Detak"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LyricText(text: String, active: Boolean, index: Int, progress: () -> Float, modifier: Modifier) {
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    val accent = LocalAccent.current
    val lp = rememberLyricPrefs()
    val left = lp.align == TextAlign.Start
    val kind = if (Settings.lyricStyle == MIX) MIX_POOL[index % MIX_POOL.size] else Settings.lyricStyle
    val size = Settings.lyricSize
    val style = MaterialTheme.typography.headlineSmall.copy(
        fontWeight = if (kind == APPLE) FontWeight.ExtraBold else FontWeight.Bold,
        textAlign = lp.align,
        fontSize = size.sp, lineHeight = (size * 1.3f).sp
    )
    val words = remember(text) { text.split(" ") }
    Box(modifier) {
        when {
            !active || kind == SPOTIFY || !Settings.wordLyrics -> Text(text, Modifier.fillMaxWidth(), color = Snow, style = style)

            kind == POP || kind == WAVE -> FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = when (lp.align) { TextAlign.Start -> Arrangement.Start; TextAlign.End -> Arrangement.End; else -> Arrangement.Center }
            ) {
                words.forEachIndexed { i, word ->
                    Text(
                        if (i == words.lastIndex) word else "$word ",
                        color = accent, style = style,
                        modifier = Modifier.graphicsLayer {
                            val at = progress() * words.size - i
                            val lit = at.coerceIn(0f, 1f)
                            alpha = .35f + .65f * lit
                            if (kind == POP) {
                                val bump = kotlin.math.sin(lit * 3.1416f)
                                scaleX = 1f + .22f * bump
                                scaleY = scaleX
                                translationY = -8.dp.toPx() * bump
                            } else if (at > -1f && at < 2f) {
                                translationY = -9.dp.toPx() * kotlin.math.sin((at + 1f) / 3f * 3.1416f)
                            }
                        }
                    )
                }
            }

            kind in WORD_KINDS -> FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = when (lp.align) { TextAlign.Start -> Arrangement.Start; TextAlign.End -> Arrangement.End; else -> Arrangement.Center }
            ) {
                words.forEachIndexed { i, word ->
                    Text(
                        if (i == words.lastIndex) word else "$word ",
                        color = accent, style = style,
                        modifier = Modifier.graphicsLayer {
                            val t = (progress() * words.size - i).coerceIn(0f, 1f)
                            val e = 1f - (1f - t) * (1f - t)
                            when (kind) {
                                ZOOM -> { val sc = .2f + .8f * e; scaleX = sc; scaleY = sc; alpha = .15f + .85f * e }
                                ELASTIC -> { scaleX = 1f + (1f - backOut(t)) * .6f; scaleY = .4f + .6f * backOut(t); alpha = .2f + .8f * e }
                                ROLL -> { rotationZ = (1f - e) * -180f; translationX = (1f - e) * -24.dp.toPx(); alpha = .15f + .85f * e }
                                SIDES -> { translationX = (1f - e) * (if (i % 2 == 0) -48 else 48).dp.toPx(); alpha = .1f + .9f * e }
                                BALLOON -> { translationY = (1f - backOut(t)) * 34.dp.toPx(); rotationZ = kotlin.math.sin(t * 6.28f) * 6f; alpha = .15f + .85f * e }
                                HEARTBEAT -> { val sc = 1f + .28f * kotlin.math.abs(kotlin.math.sin(t * 6.28f)); scaleX = sc; scaleY = sc; alpha = .3f + .7f * e }
                                SLIDE -> { alpha = .15f + .85f * e; translationY = (1f - e) * 18.dp.toPx() }
                                FLIP -> {
                                    alpha = .2f + .8f * e; rotationX = (1f - e) * 85f
                                    cameraDistance = 14f * density; transformOrigin = TransformOrigin(.5f, 1f)
                                }
                                STAMP -> {
                                    val sc = 1f + (1f - backOut(t)) * 1.1f
                                    scaleX = sc; scaleY = sc; alpha = .15f + .85f * e
                                }
                                DROP -> { translationY = -(1f - backOut(t)) * 30.dp.toPx(); alpha = .15f + .85f * e }
                                BLURIN -> {
                                    alpha = .25f + .75f * e
                                    val b = (1f - e) * 10.dp.toPx()
                                    if (b > .5f) renderEffect = BlurEffect(b, b, TileMode.Decal)
                                }
                                SWING -> {
                                    transformOrigin = TransformOrigin(.5f, 0f)
                                    rotationZ = (1f - e) * 25f * (if (i % 2 == 0) 1f else -1f); alpha = .25f + .75f * e
                                }
                            }
                        }
                    )
                }
            }

            kind == SHIMMER -> Text(
                text,
                Modifier.fillMaxWidth()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val w = this.size.width
                        val x = progress() * w * 1.7f - w * .35f
                        drawRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(.95f), Color.Transparent),
                                start = Offset(x, 0f), end = Offset(x + w * .3f, this.size.height)
                            ),
                            blendMode = BlendMode.SrcAtop
                        )
                    },
                color = accent.copy(alpha = .75f), style = style
            )

            kind == RAINBOW -> Text(
                text,
                Modifier.fillMaxWidth()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val shift = progress() * this.size.width * 3f
                        drawRect(
                            Brush.horizontalGradient(SPECTRUM, startX = shift, endX = shift + this.size.width * 1.2f, tileMode = TileMode.Mirror),
                            blendMode = BlendMode.SrcIn
                        )
                    },
                color = Color.White, style = style
            )

            kind == BREATH -> Text(
                text,
                Modifier.fillMaxWidth().graphicsLayer {
                    val s = 1f + .035f * kotlin.math.sin(progress() * 18f)
                    scaleX = s; scaleY = s
                },
                color = Color.White, style = style.copy(shadow = Shadow(accent, blurRadius = 36f))
            )

            kind == SHAKE -> Text(
                text,
                Modifier.fillMaxWidth().graphicsLayer {
                    val p = progress()
                    translationX = kotlin.math.sin(p * 90f) * 1.8.dp.toPx()
                    translationY = kotlin.math.cos(p * 70f) * 1.2.dp.toPx()
                    rotationZ = kotlin.math.sin(p * 55f) * .8f
                },
                color = Color.White, style = style.copy(shadow = Shadow(accent, blurRadius = 14f))
            )

            kind == KARAOKE -> Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth()) {
                    Text(
                        text, Modifier.fillMaxWidth(), color = Snow.copy(alpha = .35f),
                        style = style, onTextLayout = { layout = it }
                    )
                    Text(
                        text, Modifier.fillMaxWidth().drawWithContent { layout?.let { fill(it, progress()) } },
                        color = tone(accent, .24f, 1f), style = style
                    )
                }
                Box(
                    Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(CircleShape)
                        .background(Snow.copy(alpha = .12f))
                        .drawBehind {
                            val w = this.size.width * progress()
                            drawRoundRect(
                                Brush.horizontalGradient(listOf(Green, accent)),
                                size = Size(w, this.size.height), cornerRadius = CornerRadius(this.size.height / 2)
                            )
                            drawCircle(Color.White, this.size.height * .9f, Offset(w, this.size.height / 2))
                        }
                )
            }

            kind == TYPE -> {
                val shown by remember(text) { derivedStateOf { (progress() * text.length).toInt() } }
                Text(
                    buildAnnotatedString {
                        append(text.take(shown))
                        withStyle(SpanStyle(color = Color.Transparent)) { append(text.drop(shown)) }
                    },
                    Modifier.fillMaxWidth(), color = accent, style = style
                )
            }

            kind == NEON -> Text(
                text,
                Modifier.fillMaxWidth().graphicsLayer {
                    val pulse = 1f + .025f * kotlin.math.sin(progress() * 25f)
                    scaleX = pulse; scaleY = pulse
                },
                color = Color.White,
                style = style.copy(shadow = Shadow(accent, blurRadius = 32f))
            )

            kind == AURORA -> Text(
                text,
                Modifier.fillMaxWidth()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val shift = progress() * this.size.width * 2f
                        drawRect(
                            Brush.linearGradient(
                                listOf(Green, Blue, Color(0xFFD58CFF), accent, Green),
                                start = Offset(shift, 0f), end = Offset(shift + this.size.width, this.size.height),
                                tileMode = TileMode.Mirror
                            ),
                            blendMode = BlendMode.SrcIn
                        )
                    },
                color = Color.White, style = style
            )

            kind == CHAR -> {
                val shown by remember(text) { derivedStateOf { (progress() * (text.length + 4)).toInt() } }
                Text(
                    buildAnnotatedString {
                        text.forEachIndexed { i, c ->
                            val a = ((shown - i + 1) / 5f).coerceIn(0f, 1f)
                            withStyle(SpanStyle(color = accent.copy(alpha = a))) { append(c) }
                        }
                    },
                    Modifier.fillMaxWidth(), style = style
                )
            }

            kind == FIRE -> Text(
                text,
                Modifier.fillMaxWidth()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        translationY = -2.dp.toPx() * kotlin.math.sin(progress() * 40f)
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            Brush.verticalGradient(listOf(Color(0xFFFFE259), Color(0xFFFF8A00), Color(0xFFFF2D2D))),
                            blendMode = BlendMode.SrcIn
                        )
                    },
                color = Color.White, style = style
            )

            kind == GLITCH -> Box(Modifier.fillMaxWidth()) {
                val jitter: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Float = {
                    if (kotlin.math.sin(progress() * 70f) > .8f) 6.dp.toPx() else 1.5.dp.toPx()
                }
                Text(text, Modifier.fillMaxWidth().graphicsLayer { translationX = -jitter() },
                    color = Color(0xFFFF2E63).copy(alpha = .75f), style = style)
                Text(text, Modifier.fillMaxWidth().graphicsLayer { translationX = jitter() },
                    color = Color(0xFF08F7FE).copy(alpha = .75f), style = style)
                Text(text, Modifier.fillMaxWidth(), color = Color.White, style = style)
            }

            else -> {
                Text(
                    text, Modifier.fillMaxWidth(), color = Snow.copy(alpha = .35f),
                    style = style, onTextLayout = { layout = it }
                )
                Text(
                    text, Modifier.fillMaxWidth().drawWithContent { layout?.let { fill(it, progress()) } },
                    color = tone(accent, .24f, 1f), style = style
                )
            }
        }
    }
}

/** Mengisi teks dari kiri ke kanan, baris demi baris, dengan tepi yang lembut. */
private fun ContentDrawScope.fill(layout: TextLayoutResult, progress: Float) {
    val length = layout.layoutInput.text.length
    if (length == 0) return
    val exact = progress * length
    val offset = exact.toInt().coerceAtMost(length - 1)
    val current = layout.getLineForOffset(offset)
    if (current > 0) clipRect(bottom = layout.getLineTop(current)) { this@fill.drawContent() }

    val box = layout.getBoundingBox(offset)
    val x = box.left + box.width * (exact - offset).coerceIn(0f, 1f)
    val top = layout.getLineTop(current)
    val bottom = layout.getLineBottom(current)
    val edge = 18.dp.toPx()
    val area = Rect(0f, top, size.width, bottom)
    drawIntoCanvas { canvas ->
        canvas.saveLayer(area, Paint())
        clipRect(top = top, bottom = bottom) { this@fill.drawContent() }
        val soft = if (progress >= 1f) size.width else x
        drawRect(
            Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = soft, endX = soft + edge),
            topLeft = area.topLeft, size = area.size, blendMode = BlendMode.DstIn
        )
        canvas.restore()
    }
}


/** Tiga titik yang terisi selama jeda instrumen. [frac] < 0 berarti belum masuk jeda (tidak digambar). */
@Composable
private fun PauseDots(frac: () -> Float) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val f = frac()
        if (f < 0f) return@Canvas
        val r = 5.dp.toPx()
        val gap = 22.dp.toPx()
        val cx = size.width / 2f
        for (k in 0..2) {
            val fill = (f * 3f - k).coerceIn(0f, 1f)
            drawCircle(Color.White.copy(alpha = .25f + .75f * fill), r * (.8f + .35f * fill), androidx.compose.ui.geometry.Offset(cx + (k - 1) * gap, size.height / 2f))
        }
    }
}
