package com.nafwave.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
        Modifier.jelly(22.dp, onClick = onClick)
            .glass(22.dp, glow = if (selected) Green else Color.Black, elevation = if (selected) 10.dp else 4.dp, sheen = false)
            .background(fill.copy(alpha = fill.alpha * .9f))
            .animateContentSize().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, label, Modifier.size(18.dp), tint = content)
        if (selected) Text(label, color = content, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
        else Text(label, color = content, modifier = Modifier.padding(start = 4.dp))
    }
}

private val sections = listOf("Favorit", "Riwayat", "Playlist", "Otomatis", "Offline")

@Composable
fun LibraryScreen(player: PlayerState, offline: List<MediaItem>?, granted: Boolean, request: () -> Unit) {
    var section by rememberSaveable { mutableStateOf(sections[0]) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var ytImport by remember { mutableStateOf(false) }
    val playlist = opened?.takeIf { section == "Playlist" && it in Library.playlists }
    BackHandler(enabled = playlist != null) { opened = null }

    Column {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val icons = listOf(NafIcons.Favorite, NafIcons.History, NafIcons.QueueMusic,
                NafIcons.AutoAwesome, NafIcons.Download)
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
                            GlassBackButton({ opened = null })
                            Text(playlist, Modifier.weight(1f), color = Snow, fontSize = 22.sp, fontFamily = Display, maxLines = 1)
                            IconButton(onClick = { Library.deletePlaylist(playlist); opened = null }) {
                                Icon(NafIcons.Delete, "Hapus playlist", tint = Muted)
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
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row {
                                GlassButton("+ Buat playlist") { creating = true }
                                Spacer(Modifier.width(8.dp))
                                GlassButton("Impor", accent = Blue) { importing = true }
                            }
                            GlassButton("Impor dari YouTube Music", accent = Green) { ytImport = true }
                        }
                    }
                    Library.playlists.forEach { (name, list) ->
                        item(key = name) {
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 5.dp).jelly(24.dp) { opened = name }
                                    .glass(24.dp, glow = Violet, elevation = 8.dp, sheen = false).padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                                        .background(Brush.linearGradient(listOf(Violet.copy(.35f), Green.copy(.18f)))).dotPattern(),
                                    Alignment.Center
                                ) { Icon(NafIcons.QueueMusic, null, tint = Green) }
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(name, color = Snow, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text("${list.size} lagu", color = Muted, fontSize = 13.sp)
                                }
                                Icon(NafIcons.ChevronRight, null, tint = Muted)
                            }
                        }
                    }
                }
                section == "Favorit" -> {
                    collectionHeader("Lagu favorit", Library.favorites, player)
                    songList(Library.favorites, player, "Belum ada lagu favorit.")
                }
                section == "Riwayat" -> {
                    collectionHeader("Terakhir diputar", Library.history, player)
                    songList(Library.history, player, "Belum ada riwayat.")
                }
                else -> {
                    downloadsSection(player)
                    item(key = "device-title") { Text("Di perangkat", color = Snow, fontSize = 18.sp, fontFamily = Display, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp)) }
                    when {
                        !granted -> item { GlassButton("Izinkan akses lagu", onClick = request) }
                        offline == null -> item { LoadingDots() }
                        else -> songList(offline, player, "Belum ada lagu di perangkat.")
                    }
                }
            }
        }
    }
    if (creating) NewPlaylistDialog { creating = false }
    if (importing) ImportPlaylistDialog { importing = false }
    if (ytImport) YtMusicImportDialog { ytImport = false }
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
                Icon(NafIcons.Close, "Hapus dari playlist", tint = Muted)
            }
        }
    }
}

@Composable
fun NewPlaylistDialog(onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    GlassDialog(onDone) {
        Text("Playlist baru", color = Snow, fontSize = 20.sp, fontFamily = Display, fontWeight = FontWeight.ExtraBold)
        GlassField(name, { name = it }, "Nama playlist", lite = true)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
            GlassButton("Batal", accent = Muted, onClick = onDone)
            Spacer(Modifier.width(8.dp))
            GlassButton("Buat", enabled = name.isNotBlank()) { Library.createPlaylist(name.trim()); onDone() }
        }
    }
}

@Composable
fun AddToPlaylistDialog(item: MediaItem, onDone: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NewPlaylistDialog { creating = false }
        return
    }
    GlassDialog(onDone) {
        Text("Tambah ke playlist", color = Snow, fontSize = 20.sp, fontFamily = Display, fontWeight = FontWeight.ExtraBold)
        if (Library.playlists.isEmpty()) Text("Belum ada playlist.", color = Muted)
        Library.playlists.keys.forEach { name ->
            Row(
                Modifier.fillMaxWidth().jelly(18.dp) { Library.addTo(name, item); onDone() }
                    .glass(18.dp, glow = Color.Black, elevation = 0.dp, sheen = false).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(NafIcons.QueueMusic, null, Modifier.size(20.dp), tint = Green)
                Text(name, color = Snow, modifier = Modifier.padding(start = 10.dp), maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
            GlassButton("Batal", accent = Muted, onClick = onDone)
            Spacer(Modifier.width(8.dp))
            GlassButton("Playlist baru") { creating = true }
        }
    }
}

/** Kepala daftar ala "Lagu yang Disukai" Spotify: judul besar, jumlah lagu, tombol Putar dan Acak. */
private fun androidx.compose.foundation.lazy.LazyListScope.collectionHeader(title: String, list: List<MediaItem>, player: PlayerState) {
    if (list.isEmpty()) return
    item(key = "header-$title") {
        Column(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp)
                .glass(24.dp, glow = Green, elevation = 8.dp, sheen = false)
                .background(Brush.linearGradient(listOf(Green.copy(.24f), Blue.copy(.10f)))).padding(16.dp)
        ) {
            Text(title, color = Snow, fontSize = 22.sp, fontFamily = Display, fontWeight = FontWeight.ExtraBold)
            Text("${list.size} lagu", color = Muted, fontSize = 13.sp)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton("Putar") { player.play(list, 0) }
                GlassButton("Acak", accent = Blue) { player.play(list.shuffled(), 0) }
            }
        }
    }
}
