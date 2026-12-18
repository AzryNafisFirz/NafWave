package com.nafwave.app.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import coil.imageLoader
import coil.request.ImageRequest
import com.nafwave.app.playback.Tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Color as ComposeColor

/** Tahap 5: poster lagu lengkap (setara Auvalys): gaya siap pakai, latar, susunan beberapa sampul, cahaya, film, teks, stiker, pilihan lagu. */
private enum class PosterFormat(val label: String, val w: Int, val h: Int) {
    STORY("9:16 Story", 1080, 1920), SQUARE("1:1 Persegi", 1080, 1080), PORTRAIT("4:5 Potret", 1080, 1350)
}

private enum class PBg(val label: String) {
    COVER("Sampul"), GRADIENT("Gradien"), NIGHT("Malam"), PLAIN("Polos"), RAIN("Hujan"), CITY("Kota"), CONCERT("Konser"), ROOM("Kamar")
}

private enum class PLayout(val label: String) { SINGLE("Tunggal"), GRID("Kisi"), SHELF("Rak"), MAIN("Utama"), RING("Lingkar") }

private data class PSpec(
    val bg: PBg = PBg.COVER, val layout: PLayout = PLayout.SINGLE, val glow: Int = 30, val film: Int = 0,
    val center: Boolean = false, val textScale: Float = 1f, val showArtist: Boolean = true, val showAlbum: Boolean = true,
    val caption: String = "", val sticker: String = "", val mark: Boolean = true
)

private val presets: List<Pair<String, PSpec>> = listOf(
    "Konser" to PSpec(PBg.CONCERT, PLayout.MAIN, glow = 70, film = 20, center = true),
    "Kamar" to PSpec(PBg.ROOM, PLayout.SINGLE, glow = 20, film = 45, caption = "Sedang diputar"),
    "Hujan" to PSpec(PBg.RAIN, PLayout.SINGLE, glow = 35, film = 30, center = true),
    "Kota" to PSpec(PBg.CITY, PLayout.SHELF, glow = 25, film = 15),
    "Film" to PSpec(PBg.NIGHT, PLayout.GRID, glow = 15, film = 70, sticker = "\uD83C\uDFA7"),
    "Bersih" to PSpec(PBg.PLAIN, PLayout.SINGLE, glow = 0, film = 0, mark = true)
)

private val captions = listOf("" to "Tanpa", "Sedang diputar" to "Sedang diputar", "Lagu hari ini" to "Lagu hari ini", "On repeat" to "On repeat", "Favorit sepanjang masa" to "Favorit")
private val stickers = listOf("" to "Tanpa", "\u2764\uFE0F" to "\u2764\uFE0F", "\u2B50" to "\u2B50", "\uD83D\uDD25" to "\uD83D\uDD25", "\uD83C\uDFA7" to "\uD83C\uDFA7", "\uD83C\uDF19" to "\uD83C\uDF19", "\uD83C\uDFB5" to "\uD83C\uDFB5")

private fun randomSpec(): PSpec {
    val r = java.util.Random()
    return PSpec(
        bg = PBg.values()[r.nextInt(PBg.values().size)], layout = PLayout.values()[r.nextInt(PLayout.values().size)],
        glow = r.nextInt(80), film = r.nextInt(70), center = r.nextBoolean(),
        caption = captions[r.nextInt(captions.size)].first, sticker = stickers[r.nextInt(stickers.size)].first
    )
}

@Composable
fun PosterSheet(item: MediaItem, accent: ComposeColor, extra: List<MediaItem> = emptyList(), onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var format by remember { mutableStateOf(PosterFormat.STORY) }
    var spec by remember { mutableStateOf(PSpec()) }
    var tab by remember { mutableIntStateOf(0) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pool = remember(item.mediaId, extra) { extra.filter { it.mediaId != item.mediaId }.distinctBy { it.mediaId }.take(12) }
    var picked by remember(item.mediaId) { mutableStateOf(pool.take(8)) }

    val title = item.mediaMetadata.title?.toString() ?: "Tanpa judul"
    val artist = item.mediaMetadata.artist?.toString() ?: ""
    val album = item.mediaMetadata.albumTitle?.toString() ?: ""

    // Sampul dimuat per pilihan lagu; poster digambar ulang tiap pengaturan berubah.
    var covers by remember { mutableStateOf<List<Bitmap?>>(emptyList()) }
    LaunchedEffect(item.mediaId, picked) {
        covers = withContext(Dispatchers.IO) {
            listOf(loadCover(context, item.mediaMetadata.artworkUri, 1080)) + picked.map { loadCover(context, it.mediaMetadata.artworkUri, 540) }
        }
    }
    LaunchedEffect(covers, format, spec, accent) {
        if (covers.isEmpty()) return@LaunchedEffect
        bitmap = withContext(Dispatchers.Default) {
            drawPoster(format.w, format.h, spec, covers, title, artist, album, accent.toArgb2())
        }
    }

    val tabs = listOf("Gaya siap", "Latar", "Susun", "Cahaya", "Film", "Teks", "Stiker", "Lagu", "Ukuran")

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Ink).systemBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(Tr.t("Poster lagu"), color = Snow, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                NafTab(Tr.t("Acak"), false, accent) { spec = randomSpec() }
                Spacer(Modifier.width(8.dp))
                NafTab(Tr.t("Tutup"), false, accent) { onClose() }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp), Alignment.Center) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bmp.asImageBitmap(), null,
                        Modifier.fillMaxHeight().aspectRatio(format.w.toFloat() / format.h).clip(RoundedCornerShape(18.dp)),
                        contentScale = ContentScale.Fit
                    )
                } else Text(Tr.t("Menyiapkan poster..."), color = Muted)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), Arrangement.spacedBy(8.dp)) {
                tabs.forEachIndexed { i, n -> NafTab(Tr.t(n), tab == i, accent) { tab = i } }
            }
            Column(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when (tab) {
                    0 -> Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        presets.forEach { (n, s) -> NafTab(Tr.t(n), false, accent) { spec = s } }
                    }
                    1 -> Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        PBg.values().forEach { b -> NafTab(Tr.t(b.label), spec.bg == b, accent) { spec = spec.copy(bg = b) } }
                    }
                    2 -> Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        PLayout.values().forEach { l -> NafTab(Tr.t(l.label), spec.layout == l, accent) { spec = spec.copy(layout = l) } }
                    }
                    3 -> {
                        Text(Tr.t("Cahaya di belakang sampul") + ": ${spec.glow}%", color = Muted, fontSize = 12.sp)
                        GlassSlider(spec.glow.toFloat(), { spec = spec.copy(glow = it.toInt()) }, 0f..100f, accent = accent)
                    }
                    4 -> {
                        Text(Tr.t("Butiran film dan vinyet") + ": ${spec.film}%", color = Muted, fontSize = 12.sp)
                        GlassSlider(spec.film.toFloat(), { spec = spec.copy(film = it.toInt()) }, 0f..100f, accent = accent)
                    }
                    5 -> {
                        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                            NafTab(Tr.t("Rata kiri"), !spec.center, accent) { spec = spec.copy(center = false) }
                            NafTab(Tr.t("Rata tengah"), spec.center, accent) { spec = spec.copy(center = true) }
                            NafTab(Tr.t("Artis"), spec.showArtist, accent) { spec = spec.copy(showArtist = !spec.showArtist) }
                            NafTab(Tr.t("Album"), spec.showAlbum, accent) { spec = spec.copy(showAlbum = !spec.showAlbum) }
                            NafTab(Tr.t("Tanda NafWave"), spec.mark, accent) { spec = spec.copy(mark = !spec.mark) }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                            captions.forEach { (v, n) -> NafTab(Tr.t(n), spec.caption == v, accent) { spec = spec.copy(caption = v) } }
                        }
                        Text(Tr.t("Ukuran teks") + ": ${(spec.textScale * 100).toInt()}%", color = Muted, fontSize = 12.sp)
                        GlassSlider(spec.textScale, { spec = spec.copy(textScale = it) }, .7f..1.4f, accent = accent)
                    }
                    6 -> Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        stickers.forEach { (v, n) -> NafTab(if (v.isEmpty()) Tr.t(n) else n, spec.sticker == v, accent) { spec = spec.copy(sticker = v) } }
                    }
                    7 -> {
                        if (pool.isEmpty()) Text(Tr.t("Putar beberapa lagu dulu; sampul antrean dipakai di susunan Kisi, Rak, Utama, dan Lingkar."), color = Muted, fontSize = 12.sp)
                        else Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                            pool.forEach { s ->
                                val on = picked.any { it.mediaId == s.mediaId }
                                NafTab(s.mediaMetadata.title?.toString()?.take(18) ?: "?", on, accent) {
                                    picked = if (on) picked.filter { it.mediaId != s.mediaId } else (picked + s).take(8)
                                }
                            }
                        }
                    }
                    else -> Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        PosterFormat.values().forEach { f -> NafTab(f.label, format == f, accent) { format = f } }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
                GlassButton(Tr.t("Simpan"), Modifier.weight(1f), enabled = bitmap != null && !busy, accent = accent) {
                    val b = bitmap ?: return@GlassButton
                    busy = true
                    scope.launch {
                        val uri = withContext(Dispatchers.IO) { savePoster(context, b, title) }
                        busy = false
                        Toast.makeText(context, if (uri != null) Tr.t("Poster disimpan di Galeri") else Tr.t("Gagal menyimpan poster"), Toast.LENGTH_SHORT).show()
                    }
                }
                GlassButton(Tr.t("Bagikan"), Modifier.weight(1f), enabled = bitmap != null && !busy, accent = accent) {
                    val b = bitmap ?: return@GlassButton
                    busy = true
                    scope.launch {
                        val uri = withContext(Dispatchers.IO) { savePoster(context, b, title) }
                        busy = false
                        if (uri == null) {
                            Toast.makeText(context, Tr.t("Gagal menyimpan poster"), Toast.LENGTH_SHORT).show()
                        } else {
                            val send = Intent(Intent.ACTION_SEND).setType("image/png")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }
            }
        }
    }
}

private fun ComposeColor.toArgb2(): Int = android.graphics.Color.argb(
    (alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt()
)

private suspend fun loadCover(context: Context, art: Any?, px: Int): Bitmap? {
    if (art == null) return null
    val request = ImageRequest.Builder(context).data(art).size(px).allowHardware(false).build()
    return (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
}

private fun drawCover(c: Canvas, cover: Bitmap?, box: RectF, radius: Float, fill: Paint, shadow: Int) {
    fill.setShadowLayer(box.width() * .06f, 0f, box.width() * .03f, shadow)
    fill.color = 0xFF1B1E27.toInt()
    c.drawRoundRect(box, radius, radius, fill)
    fill.clearShadowLayer()
    if (cover != null) {
        val clip = Path().apply { addRoundRect(box, radius, radius, Path.Direction.CW) }
        c.save(); c.clipPath(clip)
        val s = maxOf(box.width() / cover.width, box.height() / cover.height)
        val cw = cover.width * s
        val ch = cover.height * s
        c.drawBitmap(cover, null, RectF(box.centerX() - cw / 2, box.centerY() - ch / 2, box.centerX() + cw / 2, box.centerY() + ch / 2), fill)
        c.restore()
    }
}

private fun drawBackground(c: Canvas, w: Int, h: Int, bg: PBg, cover: Bitmap?, accent: Int, fill: Paint) {
    val dark = 0xFF07090F.toInt()
    val wf = w.toFloat(); val hf = h.toFloat()
    val rnd = java.util.Random(7)
    when (bg) {
        PBg.COVER -> {
            c.drawColor(dark)
            if (cover != null) {
                val tiny = Bitmap.createScaledBitmap(cover, 24, 24, true)
                val side = maxOf(w, h)
                c.drawBitmap(tiny, null, RectF((w - side) / 2f, (h - side) / 2f, (w + side) / 2f, (h + side) / 2f), fill)
            }
            fill.shader = LinearGradient(0f, 0f, 0f, hf, intArrayOf(0x33000000, 0x66000000, 0xE6000000.toInt()), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, wf, hf, fill); fill.shader = null
        }
        PBg.GRADIENT -> {
            fill.shader = LinearGradient(0f, 0f, wf, hf, intArrayOf(withAlpha(accent, 255), blend(accent, dark, .55f), dark), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, wf, hf, fill); fill.shader = null
        }
        PBg.NIGHT -> {
            c.drawColor(dark)
            fill.color = withAlpha(accent, 46); c.drawCircle(wf * .85f, hf * .12f, wf * .6f, fill)
            fill.color = withAlpha(accent, 28); c.drawCircle(wf * .1f, hf * .9f, wf * .55f, fill)
        }
        PBg.PLAIN -> c.drawColor(0xFFF5F2EA.toInt())
        PBg.RAIN -> {
            fill.shader = LinearGradient(0f, 0f, 0f, hf, intArrayOf(0xFF0B1220.toInt(), 0xFF16243A.toInt(), 0xFF0A0F18.toInt()), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, wf, hf, fill); fill.shader = null
            fill.strokeWidth = wf * .0025f
            repeat(140) {
                val x = rnd.nextFloat() * wf; val y = rnd.nextFloat() * hf; val len = hf * (.02f + rnd.nextFloat() * .04f)
                fill.color = withAlpha(0xFFBFD6F5.toInt(), 30 + rnd.nextInt(60))
                c.drawLine(x, y, x - len * .25f, y + len, fill)
            }
            fill.strokeWidth = 0f
        }
        PBg.CITY -> {
            fill.shader = LinearGradient(0f, 0f, 0f, hf, intArrayOf(0xFF1B1030.toInt(), blend(accent, 0xFF1B1030.toInt(), .7f), 0xFFE9A45E.toInt()), floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, wf, hf, fill); fill.shader = null
            var x = 0f
            while (x < wf) {
                val bw = wf * (.05f + rnd.nextFloat() * .07f); val bh = hf * (.12f + rnd.nextFloat() * .2f)
                fill.color = 0xFF0A0B12.toInt()
                c.drawRect(x, hf - bh, x + bw, hf, fill)
                fill.color = withAlpha(0xFFFFD27A.toInt(), 150)
                var wy = hf - bh + bw * .2f
                while (wy < hf - bw * .3f) {
                    var wx = x + bw * .15f
                    while (wx < x + bw - bw * .2f) { if (rnd.nextInt(3) > 0) c.drawRect(wx, wy, wx + bw * .08f, wy + bw * .12f, fill); wx += bw * .22f }
                    wy += bw * .3f
                }
                x += bw + wf * .004f
            }
        }
        PBg.CONCERT -> {
            c.drawColor(0xFF050509.toInt())
            val cols = intArrayOf(accent, 0xFF7FC4E0.toInt(), 0xFFDB7F8F.toInt(), 0xFFE0B070.toInt())
            for (i in 0 until 7) {
                val bx = wf * (i + .5f) / 7f
                val path = Path().apply { moveTo(bx, 0f); lineTo(bx - wf * .35f + wf * .1f * (i % 3), hf * .8f); lineTo(bx + wf * .3f - wf * .08f * (i % 2), hf * .8f); close() }
                fill.shader = LinearGradient(bx, 0f, bx, hf * .8f, withAlpha(cols[i % cols.size], 90), 0x00000000, Shader.TileMode.CLAMP)
                c.drawPath(path, fill)
            }
            fill.shader = null
        }
        PBg.ROOM -> {
            fill.shader = LinearGradient(0f, 0f, 0f, hf, intArrayOf(0xFF2A1F2D.toInt(), 0xFF3B2A2A.toInt(), 0xFF140E10.toInt()), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, wf, hf, fill); fill.shader = null
            fill.color = withAlpha(0xFFFFC97A.toInt(), 60)
            c.drawRoundRect(RectF(wf * .62f, hf * .05f, wf * .93f, hf * .3f), wf * .02f, wf * .02f, fill)
            fill.color = withAlpha(0xFFFFE2B0.toInt(), 28)
            val beam = Path().apply { moveTo(wf * .62f, hf * .3f); lineTo(wf * .93f, hf * .3f); lineTo(wf * .6f, hf); lineTo(wf * .1f, hf); close() }
            c.drawPath(beam, fill)
            fill.color = 0xFF0C0809.toInt(); c.drawRect(0f, hf * .93f, wf, hf, fill)
        }
    }
}

/** Menggambar poster langsung ke bitmap, jadi hasil simpan sama persis dengan pratinjau. covers[0] = lagu utama. */
private fun drawPoster(
    w: Int, h: Int, spec: PSpec, covers: List<Bitmap?>, title: String, artist: String, album: String, accent: Int
): Bitmap {
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    val main = covers.firstOrNull()
    drawBackground(c, w, h, spec.bg, main, accent, fill)

    val onLight = spec.bg == PBg.PLAIN
    val textColor = if (onLight) 0xFF14161C.toInt() else 0xFFFFFFFF.toInt()
    val subColor = if (onLight) 0xFF565B66.toInt() else 0xCCFFFFFF.toInt()
    val shadow = if (onLight) 0x33000000 else 0x99000000.toInt()

    val pad = w * .09f
    val tall = h > w * 1.4f
    val side = if (tall) w - pad * 2 else minOf(h * .5f, w - pad * 2)
    val left = (w - side) / 2f
    val top = if (tall) h * .17f else pad
    val box = RectF(left, top, left + side, top + side)

    // Cahaya berwarna aksen di belakang sampul
    if (spec.glow > 0) {
        fill.shader = RadialGradient(box.centerX(), box.centerY(), side * .95f, intArrayOf(withAlpha(accent, (spec.glow * 2.2f).toInt().coerceAtMost(255)), 0x00000000), null, Shader.TileMode.CLAMP)
        c.drawCircle(box.centerX(), box.centerY(), side * .95f, fill); fill.shader = null
    }

    val others = covers.drop(1).filterNotNull()
    fun pick(i: Int): Bitmap? = if (others.isEmpty()) main else others[i % others.size]
    val g = side * .03f
    when {
        spec.layout == PLayout.SINGLE || others.isEmpty() -> drawCover(c, main, box, side * .06f, fill, shadow)
        spec.layout == PLayout.GRID -> {
            val cell = (side - 2 * g) / 3f
            var k = 0
            for (i in 0 until 9) {
                val r = i / 3; val col = i % 3
                val rect = RectF(box.left + col * (cell + g), box.top + r * (cell + g), box.left + col * (cell + g) + cell, box.top + r * (cell + g) + cell)
                drawCover(c, if (i == 4) main else pick(k++), rect, cell * .1f, fill, shadow)
            }
        }
        spec.layout == PLayout.SHELF -> {
            val cell = (side - 2 * g) / 3f
            var k = 0
            for (r in 0 until 2) {
                val y = box.top + r * (cell + side * .17f) + side * .02f
                for (col in 0 until 3) {
                    val rect = RectF(box.left + col * (cell + g), y, box.left + col * (cell + g) + cell, y + cell)
                    drawCover(c, if (r == 0 && col == 1) main else pick(k++), rect, cell * .08f, fill, shadow)
                }
                fill.color = withAlpha(accent, 170)
                c.drawRoundRect(RectF(box.left, y + cell + side * .012f, box.right, y + cell + side * .03f), side * .01f, side * .01f, fill)
            }
        }
        spec.layout == PLayout.MAIN -> {
            val cell = (side - 3 * g) / 4f
            val m = side - cell - g * 2
            drawCover(c, main, RectF(box.centerX() - m / 2, box.top, box.centerX() + m / 2, box.top + m), side * .05f, fill, shadow)
            for (i in 0 until 4) {
                val x = box.left + i * (cell + g)
                drawCover(c, pick(i), RectF(x, box.bottom - cell, x + cell, box.bottom), cell * .12f, fill, shadow)
            }
        }
        else -> { // RING
            val n = minOf(6, maxOf(others.size, 4))
            val s = side * .26f
            val rad = side * .36f
            for (i in 0 until n) {
                val a = Math.toRadians(-90.0 + 360.0 * i / n)
                val cx = box.centerX() + (rad * Math.cos(a)).toFloat(); val cy = box.centerY() + (rad * Math.sin(a)).toFloat()
                drawCover(c, pick(i), RectF(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2), s * .14f, fill, shadow)
            }
            val m = side * .44f
            drawCover(c, main, RectF(box.centerX() - m / 2, box.centerY() - m / 2, box.centerX() + m / 2, box.centerY() + m / 2), m * .08f, fill, shadow)
        }
    }

    // Teks
    val ts = spec.textScale
    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor; textSize = w * .075f * ts; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = subColor; textSize = w * .042f * ts }
    val textWidth = (w - pad * 2).toInt()
    val align = if (spec.center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL
    var y = box.bottom + w * .09f
    val titleLayout = layout(title, titlePaint, textWidth, 3, align)
    c.save(); c.translate(pad, y); titleLayout.draw(c); c.restore()
    y += titleLayout.height + w * .02f
    if (spec.showArtist && artist.isNotBlank()) {
        val l = layout(artist, artistPaint, textWidth, 2, align)
        c.save(); c.translate(pad, y); l.draw(c); c.restore()
        y += l.height + w * .012f
    }
    if (spec.showAlbum && album.isNotBlank()) {
        val albumPaint = TextPaint(artistPaint).apply { alpha = 150; textSize = w * .033f * ts }
        val l = layout(album, albumPaint, textWidth, 1, align)
        c.save(); c.translate(pad, y); l.draw(c); c.restore()
        y += l.height + w * .012f
    }
    if (spec.caption.isNotBlank()) {
        val capPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (onLight) 0xFF14161C.toInt() else accent; textSize = w * .036f * ts; letterSpacing = .08f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        }
        val l = layout(spec.caption, capPaint, textWidth, 1, align)
        c.save(); c.translate(pad, y + w * .01f); l.draw(c); c.restore()
    }

    // Stiker emoji di sudut sampul
    if (spec.sticker.isNotBlank()) {
        val sp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = w * .14f }
        c.save(); c.rotate(-12f, box.right, box.top)
        c.drawText(spec.sticker, box.right - w * .09f, box.top + w * .03f, sp)
        c.restore()
    }

    // Tanda NafWave
    if (spec.mark) {
        val markPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (onLight) 0xFF14161C.toInt() else accent
            textSize = w * .034f; letterSpacing = .2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText("NAFWAVE", pad, h - pad * .9f, markPaint)
    }

    // Film: vinyet dan butiran
    if (spec.film > 0) {
        fill.shader = RadialGradient(w / 2f, h / 2f, maxOf(w, h) * .75f, intArrayOf(0x00000000, withAlpha(0xFF000000.toInt(), spec.film * 2)), floatArrayOf(.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), fill); fill.shader = null
        val rnd = java.util.Random(11)
        repeat(spec.film * 60) {
            fill.color = if (rnd.nextBoolean()) withAlpha(0xFFFFFFFF.toInt(), 16 + rnd.nextInt(24)) else withAlpha(0xFF000000.toInt(), 16 + rnd.nextInt(24))
            val r = 1f + rnd.nextFloat() * 1.6f
            c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, r, fill)
        }
    }
    return out
}

private fun layout(text: String, paint: TextPaint, width: Int, maxLines: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
    StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setMaxLines(maxLines).setEllipsize(android.text.TextUtils.TruncateAt.END)
        .setAlignment(align).build()

private fun withAlpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

private fun blend(a: Int, b: Int, t: Float): Int {
    fun mix(x: Int, y: Int) = (x + (y - x) * t).toInt()
    return android.graphics.Color.rgb(
        mix(android.graphics.Color.red(a), android.graphics.Color.red(b)),
        mix(android.graphics.Color.green(a), android.graphics.Color.green(b)),
        mix(android.graphics.Color.blue(a), android.graphics.Color.blue(b))
    )
}

/** Menyimpan ke Galeri (Pictures/NafWave). Android 10 ke atas tanpa izin tambahan. */
private fun savePoster(context: Context, bmp: Bitmap, title: String): Uri? = try {
    val name = "NafWave_" + title.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_').take(32) + "_" + System.currentTimeMillis() + ".png"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/NafWave")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
    if (uri != null) {
        resolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (Build.VERSION.SDK_INT >= 29) {
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        }
    }
    uri
} catch (_: Exception) { null }
