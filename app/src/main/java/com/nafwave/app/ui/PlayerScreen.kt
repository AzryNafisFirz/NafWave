package com.nafwave.app.ui

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.nafwave.app.playback.Library
import com.nafwave.app.playback.Downloads
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

private enum class Panel { LYRICS, COVER, COMMENTS, VIDEO }

private val Glass = Color.White.copy(alpha = .10f)

@Composable
fun PlayerScreen(item: MediaItem, player: PlayerState, onArtist: (String) -> Unit = {}, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val position = remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var adding by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(0) } // 1 = equalizer, 2 = gaya lirik, 3 = antrean
    var panel by remember { mutableStateOf(Panel.LYRICS) }
    var shuffle by remember { mutableStateOf(player.controller?.shuffleModeEnabled == true) }
    var repeat by remember { mutableIntStateOf(player.controller?.repeatMode ?: Player.REPEAT_MODE_OFF) }

    // Video hanya diminta selama panel video terbuka; keluar dari panel mengembalikan ke audio saja.
    LaunchedEffect(panel) {
        if (panel == Panel.VIDEO) { if (Settings.videoQuality == 0) Settings.updateVideoQuality(360); player.reload() }
        else if (Settings.videoQuality > 0) { Settings.updateVideoQuality(0); player.reload() }
    }

    // Aksen mengikuti rona sampul; berpindah halus saat lagu ganti.
    var seed by remember { mutableStateOf(Lime) }
    LaunchedEffect(item.mediaId) { seed = artAccent(context, item.mediaMetadata.artworkUri) ?: Lime }
    val accent by animateColorAsState(seed, tween(600), label = "accent")
    val big = if (LocalConfiguration.current.screenHeightDp >= 740) 96.dp else 76.dp
    val liked = Library.isFavorite(item)

    LaunchedEffect(item.mediaId, player.playing) {
        while (true) {
            position.longValue = player.controller?.currentPosition ?: 0L
            duration = player.controller?.duration?.coerceAtLeast(0L) ?: 0L
            // Saat diputar ikut tiap frame (60-120 fps); saat jeda cukup sesekali agar hemat baterai.
            if (player.playing) withFrameNanos { } else delay(250)
        }
    }

    CompositionLocalProvider(LocalAccent provides accent) {
        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures {} } // jangan tembus ke layar di bawah
        ) {
            Backdrop(item, accent)
            Column(
                Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Key(Icons.Rounded.KeyboardArrowDown, "Tutup", Modifier.size(46.dp), CircleShape, dark = true, onClick = onClose)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("SEDANG DIPUTAR", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
                        Text("NafWave", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    }
                    if (panel == Panel.COMMENTS) {
                        Key(Icons.Rounded.Forum, "Tutup komentar", Modifier.size(46.dp), CircleShape, active = true) {
                            panel = Panel.LYRICS
                        }
                    } else {
                        MenuKey(
                            Modifier.size(46.dp), CircleShape, dark = true,
                            items = listOf(
                                MenuEntry("Komentar dan rating") { panel = Panel.COMMENTS },
                                MenuEntry(if (liked) "Hapus dari favorit" else "Tambah ke favorit") { Library.toggleFavorite(item) },
                                MenuEntry("Tambah ke playlist") { adding = true }
                            ) + (if (Downloads.canDownload(item)) listOf(
                                if (Downloads.isDownloaded(item)) MenuEntry("Hapus unduhan") { Downloads.remove(item) }
                                else MenuEntry("Unduh untuk offline") { Downloads.download(item) }
                            ) else emptyList())
                        )
                    }
                }
                AnimatedContent(
                    panel, Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        (fadeIn(tween(260)) + scaleIn(initialScale = .92f)) togetherWith fadeOut(tween(160))
                    },
                    contentAlignment = Alignment.Center, label = "panel"
                ) { shown ->
                    Box(Modifier.fillMaxSize(), Alignment.Center) {
                        when (shown) {
                            Panel.LYRICS -> LyricsView(item, duration, { position.longValue }) { player.controller?.seekTo(it) }
                            Panel.COVER -> Cover(item, player.playing)
                            Panel.COMMENTS -> CommentsView(item.mediaId)
                            Panel.VIDEO -> VideoPanel(item, player) { panel = Panel.COVER }
                        }
                    }
                }
                if (panel != Panel.COMMENTS) {
                    Text(item.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow, fontSize = 22.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 10.dp))
                    Text(item.mediaMetadata.artist?.toString() ?: "Artis tidak diketahui", color = Muted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = item.mediaMetadata.artist != null && item.mediaId.startsWith("http")) {
                            onArtist(item.mediaMetadata.artist.toString())
                        })
                    Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(11.dp)) {
                        Key(
                            if (panel == Panel.LYRICS) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                            "Ganti tampilan", Modifier.size(width = 55.dp, height = 50.dp), RoundedCornerShape(16.dp)
                        ) { panel = if (panel == Panel.LYRICS) Panel.COVER else Panel.LYRICS }
                        MenuKey(
                            Modifier.size(width = 55.dp, height = 50.dp), RoundedCornerShape(16.dp),
                            items = listOf(
                                MenuEntry("Gaya lirik") { sheet = 2; panel = Panel.LYRICS },
                                MenuEntry(if (liked) "Hapus dari favorit" else "Tambah ke favorit") { Library.toggleFavorite(item) }
                            )
                        )
                    }
                    SeekBar({ position.longValue }, duration) { player.controller?.seekTo(it) }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        Arrangement.spacedBy(14.dp), Alignment.CenterVertically
                    ) {
                        SideKey(Icons.Rounded.SkipPrevious, "Sebelumnya", big, player::previous)
                        PlayPill(player.playing, big, Modifier.weight(1f), player::toggle)
                        SideKey(Icons.Rounded.SkipNext, "Berikutnya", big, player::next)
                    }
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
                        val cell = Modifier.weight(1f).height(56.dp)
                        val round = RoundedCornerShape(26.dp)
                        Key(Icons.Rounded.QueueMusic, "Tambah ke playlist", cell, round) { adding = true }
                        SleepButton(cell, round)
                        Key(Icons.Rounded.Shuffle, "Acak", cell, round, active = shuffle) {
                            shuffle = !shuffle
                            player.controller?.shuffleModeEnabled = shuffle
                        }
                        Key(Icons.Rounded.Chat, "Lirik", cell, round, active = panel == Panel.LYRICS) {
                            panel = if (panel == Panel.LYRICS) Panel.COVER else Panel.LYRICS
                        }
                        Key(
                            if (repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            "Ulangi", cell, round, active = repeat != Player.REPEAT_MODE_OFF
                        ) {
                            repeat = (repeat + 1) % 3
                            player.controller?.repeatMode = repeat
                        }
                        MenuKey(
                            cell, round,
                            items = listOf(
                                MenuEntry("Antrean") { sheet = 3 },
                                MenuEntry("Mode video") { if (item.mediaId.startsWith("http")) panel = Panel.VIDEO },
                                MenuEntry("Equalizer") { sheet = 1 },
                                MenuEntry("Gaya lirik") { sheet = 2; panel = Panel.LYRICS }
                            )
                        )
                    }
                    if (player.error) Text("Gagal memutar. Cek internet (atau setelan Wi-Fi saja) lalu tekan putar lagi.", color = Muted)
                }
            }
        }
        if (sheet == 1) EqualizerSheet { sheet = 0 }
        if (sheet == 2) LyricStyleSheet { sheet = 0 }
        if (sheet == 3) QueueSheet(player) { sheet = 0 }
        if (adding) AddToPlaylistDialog(item) { adding = false }
    }
}

/**
 * Warna aksen dari sampul: rona rata-rata (berbobot kejenuhan dan kecerahan, jadi piksel gelap/abu-abu
 * hampir tak berpengaruh) dibuat pastel. Null untuk sampul hitam-putih atau bila gagal dimuat.
 */
private suspend fun artAccent(context: Context, art: Any?): Color? = withContext(Dispatchers.Default) {
    if (art == null) return@withContext null
    val request = ImageRequest.Builder(context).data(art).size(32).allowHardware(false).build()
    val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
        ?: return@withContext null
    val hsv = FloatArray(3)
    var x = 0.0
    var y = 0.0
    var weight = 0.0
    for (px in 0 until bitmap.width) for (py in 0 until bitmap.height) {
        android.graphics.Color.colorToHSV(bitmap.getPixel(px, py), hsv)
        val vivid = (hsv[1] * hsv[2]).toDouble()
        val w = vivid * vivid
        val rad = Math.toRadians(hsv[0].toDouble())
        x += cos(rad) * w
        y += sin(rad) * w
        weight += w
    }
    if (weight < .5) return@withContext null
    val hue = ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, .35f, .98f)))
}

/**
 * Sampul dimuat sangat kecil lalu diperbesar, sehingga tampak buram di semua versi Android
 * tanpa biaya blur per frame. Di atasnya gradien bergerak.
 */
@Composable
private fun Backdrop(item: MediaItem, accent: Color) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(Ink)) {
        AsyncImage(
            remember(item.mediaId) {
                ImageRequest.Builder(context).data(item.mediaMetadata.artworkUri).size(24).crossfade(500).build()
            },
            null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.2f; scaleY = 1.2f; alpha = .6f },
            contentScale = ContentScale.Crop, filterQuality = FilterQuality.High
        )
        Box(Modifier.fillMaxSize().livingEdges(background = Color.Transparent, strength = .24f, tint = accent))
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Ink.copy(.2f), Ink.copy(.35f), Ink.copy(.85f)))
        ))
    }
}

@Composable
private fun Cover(item: MediaItem, playing: Boolean) {
    val scale by animateFloatAsState(
        if (playing) 1f else .86f, spring(dampingRatio = .5f, stiffness = 200f), label = "cover"
    )
    Box(
        Modifier.aspectRatio(1f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(32.dp))
            .background(Brush.linearGradient(listOf(Green, Blue))),
        Alignment.Center
    ) {
        Icon(Icons.Rounded.MusicNote, null, Modifier.size(80.dp), tint = Ink)
        AsyncImage(item.mediaMetadata.artworkUri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Skala memantul saat ditekan. */
@Composable
private fun Modifier.press(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) .84f else 1f, spring(dampingRatio = .4f, stiffness = 500f), label = "press"
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

private class MenuEntry(val label: String, val action: () -> Unit)

/** Tombol kaca dengan efek tekan. [dark] = bulat gelap seperti tombol tutup/menu di bilah atas. */
@Composable
private fun Key(
    icon: ImageVector, label: String, modifier: Modifier, shape: Shape,
    active: Boolean = false, dark: Boolean = false, onClick: () -> Unit
) {
    val accent = LocalAccent.current
    val source = remember { MutableInteractionSource() }
    val rest = if (dark) tone(accent, .58f, .10f) else Glass
    val fill by animateColorAsState(if (active) accent else rest, label = "fill")
    val tint by animateColorAsState(if (active) Ink else Snow, label = "tint")
    Box(
        modifier.press(source).clip(shape).background(fill)
            .border(1.dp, Color.White.copy(.14f), shape)
            .clickable(source, null, onClick = onClick),
        Alignment.Center
    ) { Icon(icon, label, Modifier.size(24.dp), tint = tint) }
}

@Composable
private fun MenuKey(modifier: Modifier, shape: Shape, dark: Boolean = false, items: List<MenuEntry>) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Key(Icons.Rounded.MoreVert, "Menu lainnya", Modifier.fillMaxSize(), shape, dark = dark) { open = true }
        DropdownMenu(open, { open = false }) {
            items.forEach { entry ->
                DropdownMenuItem(text = { Text(entry.label) }, onClick = { open = false; entry.action() })
            }
        }
    }
}

/** Tombol sebelumnya/berikutnya: persegi bulat dengan gradien gelap berona aksen. */
@Composable
private fun SideKey(icon: ImageVector, label: String, height: Dp, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(34.dp)
    Box(
        Modifier.width(if (height >= 90.dp) 81.dp else 64.dp).height(height).press(source).clip(shape)
            .background(Brush.verticalGradient(listOf(tone(accent, .47f, .35f), tone(accent, .43f, .16f))))
            .border(1.dp, Color.White.copy(.10f), shape)
            .clickable(source, null, onClick = onClick),
        Alignment.Center
    ) { Icon(icon, label, Modifier.size(34.dp), tint = Snow) }
}

@Composable
private fun PlayPill(playing: Boolean, height: Dp, modifier: Modifier, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val source = remember { MutableInteractionSource() }
    val corner by animateDpAsState(if (playing) 40.dp else 36.dp, label = "corner")
    val shape = RoundedCornerShape(corner)
    Box(
        modifier.height(height).press(source)
            .shadow(18.dp, shape, ambientColor = accent, spotColor = accent)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(tone(accent, .23f, 1f), tone(accent, .35f, .99f))))
            .clickable(source, null, onClick = onClick),
        Alignment.Center
    ) {
        AnimatedContent(playing, label = "play") { on ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(34.dp), tint = Ink)
                Spacer(Modifier.width(10.dp))
                Text(if (on) "Jeda" else "Putar", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SleepButton(modifier: Modifier, shape: Shape) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Key(Icons.Rounded.Bedtime, "Timer tidur", Modifier.fillMaxSize(), shape, active = Settings.sleepMinutes > 0) {
            open = true
        }
        DropdownMenu(open, { open = false }) {
            listOf(0, 15, 30, 45, 60).forEach { minutes ->
                DropdownMenuItem(
                    text = { Text(if (minutes == 0) "Matikan timer" else "$minutes menit") },
                    onClick = { Settings.sleep(minutes); open = false }
                )
            }
        }
    }
}

@Composable
private fun SeekBar(position: () -> Long, duration: Long, onSeek: (Long) -> Unit) {
    val accent = LocalAccent.current
    val trackEmpty = tone(accent, .31f, .26f)
    var drag by remember { mutableStateOf<Float?>(null) }
    val length by rememberUpdatedState(duration)
    val seek by rememberUpdatedState(onSeek)
    val thumb by animateDpAsState(if (drag != null) 13.dp else 9.dp, label = "thumb")
    fun fraction() = drag ?: if (length > 0) (position().toFloat() / length).coerceIn(0f, 1f) else 0f
    val shownSecond by remember {
        derivedStateOf { (drag?.let { (it * length).toLong() } ?: position()) / 1000 }
    }

    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(30.dp)
                .pointerInput(Unit) {
                    detectTapGestures { if (length > 0) seek((it.x / size.width * length).toLong()) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { drag?.let { seek((it * length).toLong()) }; drag = null },
                        onDragCancel = { drag = null }
                    ) { change, _ -> drag = (change.position.x / size.width).coerceIn(0f, 1f) }
                }
        ) {
            val y = center.y
            val x = size.width * fraction()
            drawLine(trackEmpty, Offset(0f, y), Offset(size.width, y), 7.dp.toPx(), StrokeCap.Round)
            drawLine(accent, Offset(0f, y), Offset(x, y), 7.dp.toPx(), StrokeCap.Round)
            drawCircle(accent.copy(.25f), thumb.toPx() * 1.7f, Offset(x, y))
            drawCircle(accent, thumb.toPx(), Offset(x, y))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(time(shownSecond * 1000), color = Muted, fontSize = 12.sp)
            Text(time(duration), color = Muted, fontSize = 12.sp)
        }
    }
}
