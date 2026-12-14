package com.nafwave.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import com.nafwave.app.playback.Library
import com.nafwave.app.playback.Downloads
import com.nafwave.app.playback.PlayerState

@Composable
private fun SectionChip(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val fill by animateColorAsState(if (selected) Green else Color.White.copy(.08f), label = "chip")
    val content by animateColorAsState(if (selected) Ink else Snow, label = "chipText")
    Row(
        Modifier.bounceClick(onClick = onClick).clip(CircleShape).background(fill)
            .animateContentSize().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, label, Modifier.size(18.dp), tint = content)
        if (selected) Text(label, color = content, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
        else Text(label, color = content, modifier = Modifier.padding(start = 6.dp))
    }
}

private val sections = listOf("Favorit", "Riwayat", "Playlist", "Otomatis", "Offline")

@Composable
fun LibraryScreen(player: PlayerState, offline: List<MediaItem>?, granted: Boolean, request: () -> Unit) {
    var section by rememberSaveable { mutableStateOf(sections[0]) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val playlist = opened?.takeIf { section == "Playlist" && it in Library.playlists }
    BackHandler(enabled = playlist != null) { opened = null }

    Column {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val icons = listOf(Icons.Rounded.Favorite, Icons.Rounded.History, Icons.Rounded.QueueMusic,
                Icons.Rounded.AutoAwesome, Icons.Rounded.Download)
            sections.forEachIndexed { i, name ->
                SectionChip(name, icons[i], name == section) { section = name; opened = null }
            }
        }
        if (section == "Otomatis") AutoPlaylistsScreen(player)
        else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 200.dp)) {
            when {
                playlist != null -> {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { opened = null }) { Icon(Icons.Rounded.ArrowBack, "Kembali", tint = Snow) }
                            Text(playlist, Modifier.weight(1f), color = Snow, fontSize = 22.sp, maxLines = 1)
                            IconButton(onClick = { Library.deletePlaylist(playlist); opened = null }) {
                                Icon(Icons.Rounded.Delete, "Hapus playlist", tint = Muted)
                            }
                        }
                    }
                    item(key = "publish") { PublishRow(playlist) }
                    songList(Library.playlists[playlist].orEmpty(), player, "Playlist masih kosong.") {
                        Library.removeFrom(playlist, it)
                    }
                }
                section == "Playlist" -> {
                    item {
                        Row {
                            TextButton(onClick = { creating = true }) { Text("+ Buat playlist") }
                            TextButton(onClick = { importing = true }) { Text("Impor") }
                        }
                    }
                    Library.playlists.forEach { (name, list) ->
                        item(key = name) {
                            Column(Modifier.fillMaxWidth().clickable { opened = name }.padding(vertical = 12.dp)) {
                                Text(name, color = Snow, fontSize = 18.sp, maxLines = 1)
                                Text("${list.size} lagu", color = Muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
                section == "Favorit" -> songList(Library.favorites, player, "Belum ada lagu favorit.")
                section == "Riwayat" -> songList(Library.history, player, "Belum ada riwayat.")
                else -> {
                    downloadsSection(player)
                    item(key = "device-title") { Text("Di perangkat", color = Snow, fontSize = 18.sp, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp)) }
                    when {
                        !granted -> item { Button(onClick = request) { Text("Izinkan akses lagu") } }
                        offline == null -> item { CircularProgressIndicator() }
                        else -> songList(offline, player, "Belum ada lagu di perangkat.")
                    }
                }
            }
        }
    }
    if (creating) NewPlaylistDialog { creating = false }
    if (importing) ImportPlaylistDialog { importing = false }
}

fun androidx.compose.foundation.lazy.LazyListScope.songList(
    list: List<MediaItem>, player: PlayerState, empty: String, onRemove: ((MediaItem) -> Unit)? = null
) {
    if (list.isEmpty()) item { Text(empty, color = Muted, modifier = Modifier.padding(vertical = 16.dp)) }
    else itemsIndexed(list, key = { _, s -> s.mediaId }) { i, song ->
        val context = LocalContext.current
        Row(
            Modifier.swipeSongs(onNext = {}, onPrevious = {
                player.controller?.let {
                    it.addMediaItem(song)
                    Toast.makeText(context, "Masuk antrean", Toast.LENGTH_SHORT).show()
                }
            }),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) { SongRow(song) { player.play(list, i) } }
            if (onRemove != null) IconButton(onClick = { onRemove(song) }) {
                Icon(Icons.Rounded.Close, "Hapus dari playlist", tint = Muted)
            }
        }
    }
}

@Composable
fun NewPlaylistDialog(onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Playlist baru") },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Nama") }) },
        confirmButton = { TextButton(onClick = { Library.createPlaylist(name.trim()); onDone() }) { Text("Buat") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Batal") } }
    )
}

@Composable
fun AddToPlaylistDialog(item: MediaItem, onDone: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NewPlaylistDialog { creating = false }
        return
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Tambah ke playlist") },
        text = {
            LazyColumn {
                Library.playlists.keys.forEach { name ->
                    item(key = name) {
                        Text(name, Modifier.fillMaxWidth().clickable { Library.addTo(name, item); onDone() }.padding(12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { creating = true }) { Text("Playlist baru") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Batal") } }
    )
}
