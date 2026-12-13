package com.nafwave.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.Settings

/** Antrean putar: lagu sedang diputar, daftar berikutnya (ketuk untuk loncat, X untuk buang), dan saklar putar otomatis. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(player: PlayerState, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Color(0xF2101522)) {
        Column(Modifier.fillMaxHeight(.85f).padding(horizontal = 16.dp)) {
            Text("Antrean", color = Snow, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Putar otomatis", color = Snow)
                    Text("Tambah lagu serupa saat antrean habis", color = Muted, fontSize = 12.sp)
                }
                Switch(Settings.autoplay, Settings::updateAutoplay)
            }
            val queue = player.queue
            val now = player.queueIndex
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(queue, key = { i, s -> "$i-${s.mediaId}" }) { i, song ->
                    if (i == now) Text("Sedang diputar", color = Green, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    if (i == now + 1) Text("Berikutnya", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SongRow(song) { player.seekTo(i) } }
                        if (i != now) IconButton(onClick = { player.remove(i) }) { Icon(Icons.Rounded.Close, "Buang dari antrean", tint = Muted) }
                    }
                }
            }
        }
    }
}
