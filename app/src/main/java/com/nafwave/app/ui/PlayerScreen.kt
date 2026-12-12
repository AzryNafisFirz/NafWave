package com.nafwave.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.nafwave.app.playback.Library
import com.nafwave.app.playback.LyricLine
import com.nafwave.app.playback.Lyrics
import com.nafwave.app.playback.PlayerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

@Composable
fun PlayerScreen(item: MediaItem, player: PlayerState, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var adding by remember { mutableStateOf(false) }
    var showComments by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var shuffle by remember { mutableStateOf(player.controller?.shuffleModeEnabled == true) }
    var repeat by remember { mutableIntStateOf(player.controller?.repeatMode ?: Player.REPEAT_MODE_OFF) }

    LaunchedEffect(item.mediaId) {
        while (true) {
            position = player.controller?.currentPosition ?: 0L
            duration = player.controller?.duration?.coerceAtLeast(0L) ?: 0L
            delay(250)
        }
    }

    Column(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures {} } // jangan tembus ke layar di bawah
            .livingEdges()
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Tutup", tint = Snow) }
            Row {
                IconButton(onClick = { Library.toggleFavorite(item) }) {
                    val liked = Library.isFavorite(item)
                    Icon(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorit",
                        tint = if (liked) Green else Snow)
                }
                IconButton(onClick = { adding = true }) { Icon(Icons.Rounded.PlaylistAdd, "Tambah ke playlist", tint = Snow) }
                IconButton(onClick = { showComments = !showComments; showLyrics = false }) {
                    Icon(Icons.Rounded.Forum, "Komentar dan rating", tint = if (showComments) Green else Snow)
                }
                IconButton(onClick = { showLyrics = !showLyrics; showComments = false }) {
                    Icon(Icons.Rounded.Lyrics, "Lirik", tint = if (showLyrics) Green else Snow)
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            if (showComments) CommentsView(item.mediaId)
            else if (showLyrics) LyricsView(item, duration, position) { player.controller?.seekTo(it) }
            else Box(
                Modifier.aspectRatio(1f).clip(RoundedCornerShape(32.dp))
                    .background(Brush.linearGradient(listOf(Green, Blue))),
                Alignment.Center
            ) {
                Icon(Icons.Rounded.MusicNote, null, Modifier.size(80.dp), tint = Ink)
                AsyncImage(item.mediaMetadata.artworkUri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        if (!showComments) {
            Text(item.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow, fontSize = 22.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 16.dp))
            Text(item.mediaMetadata.artist?.toString() ?: "Artis tidak diketahui", color = Muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Slider(
                value = drag ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                onValueChange = { drag = it },
                onValueChangeFinished = {
                    drag?.let { player.controller?.seekTo((it * duration).toLong()) }
                    drag = null
                },
                enabled = duration > 0
            )
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(time(drag?.let { (it * duration).toLong() } ?: position), color = Muted, fontSize = 12.sp)
                Text(time(duration), color = Muted, fontSize = 12.sp)
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    shuffle = !shuffle
                    player.controller?.shuffleModeEnabled = shuffle
                }) { Icon(Icons.Rounded.Shuffle, "Acak", tint = if (shuffle) Green else Muted) }
                IconButton(onClick = player::previous) { Icon(Icons.Rounded.SkipPrevious, "Sebelumnya", tint = Snow) }
                FilledIconButton(onClick = player::toggle, modifier = Modifier.size(72.dp)) {
                    Icon(if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda", Modifier.size(36.dp))
                }
                IconButton(onClick = player::next) { Icon(Icons.Rounded.SkipNext, "Berikutnya", tint = Snow) }
                IconButton(onClick = {
                    repeat = (repeat + 1) % 3
                    player.controller?.repeatMode = repeat
                }) {
                    Icon(if (repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        "Ulangi", tint = if (repeat == Player.REPEAT_MODE_OFF) Muted else Green)
                }
            }
            if (player.error) Text("Gagal memutar. Cek internet lalu tekan putar lagi.", color = Muted)
        }
    }
    if (adding) AddToPlaylistDialog(item) { adding = false }
}

@Composable
private fun LyricsView(item: MediaItem, duration: Long, position: Long, onSeek: (Long) -> Unit) {
    var lines by remember(item.mediaId) { mutableStateOf<List<LyricLine>?>(null) }
    var failed by remember(item.mediaId) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(item.mediaId, duration > 0, attempt) {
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

    val list = lines
    when {
        failed -> TextButton(onClick = { attempt++ }) { Text("Lirik gagal dimuat. Coba lagi") }
        list == null -> CircularProgressIndicator()
        list.isEmpty() -> Text("Lirik tidak ditemukan.", color = Muted)
        else -> {
            val active = list.indexOfLast { it.timeMs in 0..position }
            val state = rememberLazyListState()
            LaunchedEffect(active) { if (active >= 0) state.animateScrollToItem(active, -250) }
            LazyColumn(Modifier.fillMaxSize(), state) {
                itemsIndexed(list) { i, line ->
                    Text(
                        line.text.ifBlank { "♪" },
                        color = if (i == active || line.timeMs < 0) Snow else Muted,
                        fontSize = if (line.timeMs < 0) 18.sp else 24.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth()
                            .clickable(enabled = line.timeMs >= 0) { onSeek(line.timeMs) }
                            .padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}
