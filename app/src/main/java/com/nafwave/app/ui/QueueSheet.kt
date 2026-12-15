package com.nafwave.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.Settings

/**
 * "Selanjutnya": lagu yang sedang diputar, lalu urutan lagu yang akan diputar otomatis.
 * Ketuk baris untuk meloncat ke lagu itu, ikon X untuk membuangnya dari urutan.
 */
@Composable
fun QueueSheet(player: PlayerState, onClose: () -> Unit) {
    val queue = player.queue
    val now = player.queueIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
    val upcoming = if (queue.isEmpty()) emptyList() else (now + 1 until queue.size).toList()
    val played = (0 until now).toList().asReversed()
    val subtitle = when {
        queue.isEmpty() -> "Belum ada lagu yang diputar"
        upcoming.isEmpty() -> "Ini lagu terakhir di daftar"
        else -> "${upcoming.size} lagu akan diputar setelah ini"
    }

    NafSheet("Selanjutnya", onClose, subtitle) {
        LazyColumn(Modifier.heightIn(max = 560.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (queue.isNotEmpty()) item(key = "now") { NowCard(queue[now]) }
            item(key = "auto") { AutoplayRow() }
            item(key = "h-next") { Label("Berikutnya", if (upcoming.isEmpty()) null else "${upcoming.size} lagu") }
            if (upcoming.isEmpty()) item(key = "empty") {
                Text(
                    "Belum ada lagu setelah ini. Putar otomatis akan menambah lagu serupa saat daftar habis.",
                    color = Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            items(upcoming, key = { "u$it-${queue[it].mediaId}" }) { i ->
                QueueRow(i - now, queue[i], false, { player.seekTo(i) }) { player.remove(i) }
            }
            if (played.isNotEmpty()) {
                item(key = "h-played") { Label("Sudah diputar", null) }
                items(played, key = { "p$it-${queue[it].mediaId}" }) { i ->
                    QueueRow(null, queue[i], true, { player.seekTo(i) }) { player.remove(i) }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String, trailing: String?) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(4.dp, 18.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Green, Blue))))
        Text(text, color = Snow, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 10.dp))
        if (trailing != null) Text(trailing, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun NowCard(song: MediaItem) {
    Row(
        Modifier.fillMaxWidth().nafPanel(26.dp, Green, 1f).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtImage(
            song.mediaMetadata.artworkUri, null,
            Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)), ContentScale.Crop
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulseDot(Green, 4.dp)
                Text("Sedang diputar", color = Green, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 2.dp))
            }
            Text(
                song.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow, fontSize = 17.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                song.mediaMetadata.artist?.toString() ?: "Artis tidak diketahui", color = Muted, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AutoplayRow() {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(.06f)).border(1.dp, Color.White.copy(.10f), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NafBadge(NafIcons.AutoAwesome, Green, Blue, 36.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Putar otomatis", color = Snow, fontWeight = FontWeight.SemiBold)
            Text("Tambah lagu serupa saat daftar habis", color = Muted, fontSize = 13.sp)
        }
        GlassSwitch(Settings.autoplay, Settings::updateAutoplay)
    }
}

@Composable
private fun QueueRow(number: Int?, song: MediaItem, dim: Boolean, onPlay: () -> Unit, onRemove: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp)
            .graphicsLayer { alpha = if (dim) .55f else 1f }
            .clip(shape).background(Color.White.copy(.05f)).clickable(onClick = onPlay)
            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (number != null) Text("$number", color = Green, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(26.dp))
        ArtImage(song.mediaMetadata.artworkUri, null, Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)), ContentScale.Crop)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                song.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                song.mediaMetadata.artist?.toString() ?: "Artis tidak diketahui", color = Muted, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onRemove),
            Alignment.Center
        ) { Icon(NafIcons.Close, "Buang dari daftar", Modifier.size(18.dp), tint = Muted) }
    }
}
