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
    NafTab(label, selected, Green, icon, onClick)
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
                            Text(playlist, Modifier.weight(1f), color = Snow, fontSize = 22.sp, maxLines = 1)
                            IconButton(onClick = { Library.deletePlaylist(playlist); opened = null }) {
                                Icon(NafIcons.Delete, "Hapus playlist", tint = Muted)
                            }
                        }
                    }
                    item(key = "publish") { PublishRow(playlist) }
                    item(key = "download-all") { DownloadAllButton(Library.playlists[playlist].orEmpty(), Modifier.padding(vertical = 4.dp)) }
                    songList(Library.playlists[playlist].orEmpty(), player, "Playlist masih kosong.") {
                        Library.removeFrom(playlist, it)
                    }
                }
                section == "Playlist" -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row {
                                NafButton("Buat playlist", primary = true) { creating = true }
                                Spacer(Modifier.width(8.dp))
                                NafButton("Impor", accent = Blue) { importing = true }
                            }
                            NafButton("Impor dari YouTube Music", accent = Green) { ytImport = true }
                        }
                    }
                    Library.playlists.forEach { (name, list) ->
                        item(key = name) {
                            NafListRow(name, "${list.size} lagu", Violet, NafIcons.QueueMusic, onClick = { opened = name }) {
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
                    item(key = "device-title") { NafSection("Di perangkat", Blue) }
                    when {
                        !granted -> item { NafButton("Izinkan akses lagu", onClick = request) }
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
    if (list.isEmpty()) item { NafHint(empty) }
    else itemsIndexed(list, key = { _, s -> s.mediaId }) { i, song ->
        val context = LocalContext.current
        Row(
            Modifier.swipeSongs(onNext = {}, onPrevious = {
                player.controller?.let {
                    it.addMediaItem(song)
                    Toast.makeText(context, com.nafwave.app.playback.Tr.t("Masuk antrean"), Toast.LENGTH_SHORT).show()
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
        DialogTitle("Playlist baru")
        GlassField(name, { name = it }, "Nama playlist", lite = true)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
            NafButton("Batal", accent = Muted, onClick = onDone)
            Spacer(Modifier.width(8.dp))
            NafButton("Buat", enabled = name.isNotBlank()) { Library.createPlaylist(name.trim()); onDone() }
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
    NafSheet("Tambah ke playlist", onDone, item.mediaMetadata.title?.toString()) {
        Row(
            Modifier.fillMaxWidth().jelly(22.dp) { creating = true }
                .nafPanel(22.dp, Green).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NafBadge(NafIcons.Add, Green, Blue, 42.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Playlist baru", color = Snow, fontWeight = FontWeight.Bold)
                Text(
                    if (Library.playlists.isEmpty()) "Kamu belum punya playlist. Buat yang pertama." else "Buat lalu simpan lagu ini ke sana",
                    color = Muted, fontSize = 13.sp
                )
            }
            Icon(NafIcons.ChevronRight, null, tint = Muted)
        }
        Column(Modifier.padding(top = 8.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Library.playlists.forEach { (name, list) ->
                Row(
                    Modifier.fillMaxWidth().nafPanel(20.dp, Violet, .5f)
                        .clickable { Library.addTo(name, item); onDone() }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NafBadge(NafIcons.QueueMusic, Violet, Blue, 42.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(name, color = Snow, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("${list.size} lagu", color = Muted, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** Kepala daftar ala "Lagu yang Disukai" Spotify: judul besar, jumlah lagu, tombol Putar dan Acak. */
private fun androidx.compose.foundation.lazy.LazyListScope.collectionHeader(title: String, list: List<MediaItem>, player: PlayerState) {
    if (list.isEmpty()) return
    item(key = "header-$title") {
        Column(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp)
                .nafPanel(26.dp, Green, 1f).padding(18.dp)
        ) {
            WaveMark(Modifier.padding(bottom = 8.dp), width = 38.dp)
            Text(title, color = Snow, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text("${list.size} lagu", color = Muted, fontSize = 13.sp)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NafButton("Putar", primary = true) { player.play(list, 0) }
                NafButton("Acak", accent = Blue) { player.play(list.shuffled(), 0) }
            }
            DownloadAllButton(list, Modifier.padding(top = 8.dp))
        }
    }
}
