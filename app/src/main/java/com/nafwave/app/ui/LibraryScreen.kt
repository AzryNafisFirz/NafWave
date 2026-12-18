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

private val sections = listOf("Favorit", "Riwayat", "Lagu kamu", "Playlist", "Artis", "Podcast", "Otomatis", "Offline")

/** Nama bagian di menu Item koleksi tersembunyi. */
internal val librarySections get() = sections

@Composable
fun LibraryScreen(player: PlayerState, offline: List<MediaItem>?, granted: Boolean, request: () -> Unit) {
    val ctx = LocalContext.current
    val visible = sections.filter { ctx.getSharedPreferences("nafwave_ext", android.content.Context.MODE_PRIVATE).getBoolean("lib_show_$it", true) }
        .ifEmpty { sections }
    var sectionSel by rememberSaveable { mutableStateOf(sections[0]) }
    val section = if (sectionSel in visible) sectionSel else visible.first()
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var ytImport by remember { mutableStateOf(false) }
    var artistOpen by rememberSaveable { mutableStateOf<String?>(null) }
    var sort by rememberSaveable { mutableStateOf("Terbaru") }
    var grid by rememberSaveable { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val artists = remember(Library.favorites, Library.history, Library.playlists) {
        (Library.favorites + Library.history + Library.playlists.values.flatten()).distinctBy { it.mediaId }
            .filter { !it.mediaMetadata.artist.isNullOrBlank() }
            .groupBy { it.mediaMetadata.artist.toString().removeSuffix(" - Topic") }
            .toList().sortedByDescending { it.second.size }
    }
    val allSongs = remember(Library.favorites, Library.history, Library.playlists) {
        (Library.favorites + Library.playlists.values.flatten() + Library.history).distinctBy { it.mediaId }
    }
    val playlist = opened?.takeIf { section == "Playlist" && it in Library.playlists }
    BackHandler(enabled = playlist != null || artistOpen != null) { if (artistOpen != null) artistOpen = null else opened = null }

    Column {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val icons = mapOf("Favorit" to NafIcons.Favorite, "Riwayat" to NafIcons.History, "Lagu kamu" to NafIcons.MusicNote,
                "Playlist" to NafIcons.QueueMusic, "Artis" to NafIcons.Person, "Podcast" to NafIcons.Equalizer, "Otomatis" to NafIcons.AutoAwesome, "Offline" to NafIcons.Download)
            visible.forEach { name ->
                SectionChip(name, icons.getValue(name), name == section) { sectionSel = name; opened = null; artistOpen = null; query = "" }
            }
        }
        if (section == "Otomatis") AutoPlaylistsScreen(player)
        else if (section == "Podcast") PodcastScreen(player)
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
                    item(key = "plcontrols") {
                        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassField(query, { query = it }, "Cari playlist", lite = true)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Terbaru", "Nama", "Jumlah lagu").forEach { o -> NafTab(o, sort == o) { sort = o } }
                                NafTab(if (grid) "Daftar" else "Petak", false) { grid = !grid }
                            }
                        }
                    }
                    val shown = Library.playlists.entries.toList().let { all ->
                        val vis = all.filter { it.key !in Library.hiddenPlaylists }
                        val f = if (query.isBlank()) vis else vis.filter { it.key.contains(query, ignoreCase = true) }
                        when (sort) {
                            "Nama" -> f.sortedBy { it.key.lowercase() }
                            "Jumlah lagu" -> f.sortedByDescending { it.value.size }
                            else -> f.reversed()
                        }.sortedByDescending { it.key in Library.pinned }
                    }
                    if (grid) {
                        itemsIndexed(shown.chunked(2), key = { _, row -> "row:" + row.first().key }) { _, row ->
                            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { e ->
                                    Box(
                                        Modifier.weight(1f).aspectRatio(1f).jelly(22.dp) { opened = e.key }
                                            .nafPanel(22.dp, Violet, .5f).padding(12.dp),
                                        Alignment.BottomStart
                                    ) {
                                        Column {
                                            Text(e.key, color = Snow, fontWeight = FontWeight.Bold, maxLines = 2)
                                            Text("${e.value.size} lagu", color = Muted, fontSize = 13.sp)
                                        }
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    } else {
                        shown.forEach { (name, list) ->
                            item(key = name) {
                                NafListRow(name, "${list.size} lagu" + if (name in Library.pinned) " · disematkan" else "", Violet, NafIcons.QueueMusic, onClick = { opened = name }) {
                                    IconButton(onClick = { Library.togglePin(name) }) {
                                        Icon(NafIcons.Star, if (name in Library.pinned) "Lepas sematan" else "Sematkan", tint = if (name in Library.pinned) Amber else Muted)
                                    }
                                    Icon(NafIcons.ChevronRight, null, tint = Muted)
                                }
                            }
                        }
                    }
                }
                section == "Artis" -> {
                    val sel = artistOpen
                    if (sel != null) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GlassBackButton({ artistOpen = null })
                                Text(sel, Modifier.weight(1f), color = Snow, fontSize = 22.sp, maxLines = 1)
                            }
                        }
                        songList(artists.firstOrNull { it.first == sel }?.second.orEmpty(), player, "Belum ada lagu dari artis ini.")
                    } else if (artists.isEmpty()) {
                        item { NafHint("Belum ada artis. Tambahkan lagu ke favorit atau putar beberapa lagu dulu.") }
                    } else {
                        itemsIndexed(artists, key = { _, a -> "artist:" + a.first }) { _, a ->
                            NafListRow(a.first, "${a.second.size} lagu", Blue, NafIcons.Person, onClick = { artistOpen = a.first }) {
                                Icon(NafIcons.ChevronRight, null, tint = Muted)
                            }
                        }
                    }
                }
                section == "Lagu kamu" -> {
                    item(key = "songs-search") { GlassField(query, { query = it }, "Cari di lagu kamu", lite = true) }
                    val f = if (query.isBlank()) allSongs else allSongs.filter {
                        it.mediaMetadata.title?.toString().orEmpty().contains(query, true) ||
                            it.mediaMetadata.artist?.toString().orEmpty().contains(query, true)
                    }
                    collectionHeader("Lagu kamu", f, player)
                    songList(f, player, "Belum ada lagu. Tambahkan favorit atau putar beberapa lagu dulu.")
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
    if (list.isEmpty()) item { if (empty.startsWith("Memuat")) NafSkeletonRows() else NafEmptyState(empty) }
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
