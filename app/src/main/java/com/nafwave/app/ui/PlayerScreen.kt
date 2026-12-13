package com.nafwave.app.ui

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nafwave.app.playback.Library
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.Settings
import kotlinx.coroutines.delay

private fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

private enum class Panel { LYRICS, COVER, COMMENTS }

private val Glass = Color.White.copy(alpha = .10f)

@Composable
fun PlayerScreen(item: MediaItem, player: PlayerState, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val position = remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var adding by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(0) } // 1 = equalizer, 2 = gaya lirik
    var panel by remember { mutableStateOf(Panel.LYRICS) }
    var shuffle by remember { mutableStateOf(player.controller?.shuffleModeEnabled == true) }
    var repeat by remember { mutableIntStateOf(player.controller?.repeatMode ?: Player.REPEAT_MODE_OFF) }

    LaunchedEffect(item.mediaId, player.playing) {
        while (true) {
            position.longValue = player.controller?.currentPosition ?: 0L
            duration = player.controller?.duration?.coerceAtLeast(0L) ?: 0L
            // Saat diputar ikut tiap frame (60-120 fps); saat jeda cukup sesekali agar hemat baterai.
            if (player.playing) withFrameNanos { } else delay(250)
        }
    }

    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures {} } // jangan tembus ke layar di bawah
    ) {
        Backdrop(item)
        Column(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Bouncy(Icons.Rounded.KeyboardArrowDown, "Tutup", onClick = onClose)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("SEDANG DIPUTAR", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
                    Text("NafWave", color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
                Bouncy(
                    Icons.Rounded.Forum, "Komentar dan rating", active = panel == Panel.COMMENTS,
                    onClick = { panel = if (panel == Panel.COMMENTS) Panel.LYRICS else Panel.COMMENTS }
                )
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
                    }
                }
            }
            if (panel != Panel.COMMENTS) {
                Text(item.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow, fontSize = 22.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp))
                Text(item.mediaMetadata.artist?.toString() ?: "Artis tidak diketahui", color = Muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
                    val liked = Library.isFavorite(item)
                    Bouncy(
                        if (panel == Panel.LYRICS) Icons.Rounded.Album else Icons.Rounded.Lyrics, "Ganti tampilan",
                        onClick = { panel = if (panel == Panel.LYRICS) Panel.COVER else Panel.LYRICS }
                    )
                    Bouncy(
                        if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorit",
                        active = liked, onClick = { Library.toggleFavorite(item) }
                    )
                    Bouncy(Icons.Rounded.GraphicEq, "Equalizer", active = Settings.eqEnabled, onClick = { sheet = 1 })
                    Bouncy(Icons.Rounded.AutoAwesome, "Gaya lirik", onClick = { sheet = 2; panel = Panel.LYRICS })
                }
                SeekBar({ position.longValue }, duration) { player.controller?.seekTo(it) }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    Arrangement.spacedBy(10.dp), Alignment.CenterVertically
                ) {
                    Bouncy(Icons.Rounded.SkipPrevious, "Sebelumnya", size = 72.dp, onClick = player::previous)
                    PlayPill(player.playing, Modifier.weight(1f), player::toggle)
                    Bouncy(Icons.Rounded.SkipNext, "Berikutnya", size = 72.dp, onClick = player::next)
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.SpaceBetween) {
                    Bouncy(Icons.Rounded.PlaylistAdd, "Tambah ke playlist", onClick = { adding = true })
                    SleepButton()
                    Bouncy(Icons.Rounded.Shuffle, "Acak", active = shuffle, onClick = {
                        shuffle = !shuffle
                        player.controller?.shuffleModeEnabled = shuffle
                    })
                    Bouncy(Icons.Rounded.Chat, "Lirik", active = panel == Panel.LYRICS,
                        onClick = { panel = if (panel == Panel.LYRICS) Panel.COVER else Panel.LYRICS })
                    Bouncy(
                        if (repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        "Ulangi", active = repeat != Player.REPEAT_MODE_OFF,
                        onClick = {
                            repeat = (repeat + 1) % 3
                            player.controller?.repeatMode = repeat
                        }
                    )
                }
                if (player.error) Text("Gagal memutar. Cek internet lalu tekan putar lagi.", color = Muted)
            }
        }
    }
    if (sheet == 1) EqualizerSheet { sheet = 0 }
    if (sheet == 2) LyricStyleSheet { sheet = 0 }
    if (adding) AddToPlaylistDialog(item) { adding = false }
}

/**
 * Sampul dimuat sangat kecil lalu diperbesar, sehingga tampak buram di semua versi Android
 * tanpa biaya blur per frame. Di atasnya gradien bergerak.
 */
@Composable
private fun Backdrop(item: MediaItem) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(Ink)) {
        AsyncImage(
            remember(item.mediaId) {
                ImageRequest.Builder(context).data(item.mediaMetadata.artworkUri).size(24).crossfade(500).build()
            },
            null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.2f; scaleY = 1.2f; alpha = .6f },
            contentScale = ContentScale.Crop, filterQuality = FilterQuality.High
        )
        Box(Modifier.fillMaxSize().livingEdges(background = Color.Transparent, strength = .24f))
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

@Composable
private fun Bouncy(
    icon: ImageVector, label: String, size: Dp = 46.dp, active: Boolean = false, onClick: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (active) Lime else Glass, label = "fill")
    val tint by animateColorAsState(if (active) Ink else Snow, label = "tint")
    val shape = if (size > 60.dp) CircleShape else RoundedCornerShape(16.dp)
    Box(
        Modifier.size(size).press(source).clip(shape).background(fill)
            .border(1.dp, Color.White.copy(.14f), shape)
            .clickable(source, null, onClick = onClick),
        Alignment.Center
    ) { Icon(icon, label, Modifier.size(if (size > 60.dp) 32.dp else 22.dp), tint = tint) }
}

@Composable
private fun PlayPill(playing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val corner by animateDpAsState(if (playing) 36.dp else 24.dp, label = "corner")
    Box(
        modifier.height(72.dp).press(source).clip(RoundedCornerShape(corner)).background(Lime)
            .clickable(source, null, onClick = onClick),
        Alignment.Center
    ) {
        AnimatedContent(playing, label = "play") { on ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(30.dp), tint = Ink)
                Spacer(Modifier.width(8.dp))
                Text(if (on) "Jeda" else "Putar", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SleepButton() {
    var open by remember { mutableStateOf(false) }
    Box {
        Bouncy(Icons.Rounded.Bedtime, "Timer tidur", active = Settings.sleepMinutes > 0, onClick = { open = true })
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
            drawLine(Color.White.copy(.2f), Offset(0f, y), Offset(size.width, y), 5.dp.toPx(), StrokeCap.Round)
            drawLine(Lime, Offset(0f, y), Offset(x, y), 5.dp.toPx(), StrokeCap.Round)
            drawCircle(Lime.copy(.25f), thumb.toPx() * 1.7f, Offset(x, y))
            drawCircle(Lime, thumb.toPx(), Offset(x, y))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(time(shownSecond * 1000), color = Muted, fontSize = 12.sp)
            Text(time(duration), color = Muted, fontSize = 12.sp)
        }
    }
}
