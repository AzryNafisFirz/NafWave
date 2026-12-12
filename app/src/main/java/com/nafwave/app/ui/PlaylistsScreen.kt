package com.nafwave.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import com.nafwave.app.playback.Library
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.PlaylistInfo
import com.nafwave.app.playback.Social
import kotlin.math.roundToInt

/** Baris daftar playlist publik; dipakai di tab Teman dan di profil. */
@Composable
fun PublicPlaylistRows(list: List<PlaylistInfo>, onOpen: (PlaylistInfo) -> Unit) {
    list.forEach { p ->
        Column(Modifier.fillMaxWidth().clickable { onOpen(p) }.padding(vertical = 8.dp)) {
            Text(p.name, color = Snow, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${p.ownerName} · ${p.count} lagu", color = Muted, fontSize = 12.sp)
        }
    }
}

/** Tombol terbitkan / batalkan di layar playlist milik sendiri. */
@Composable
fun PublishRow(name: String) {
    if (!Social.configured || Social.userId == null) return
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var published by remember(name) { mutableStateOf<Boolean?>(null) }
    var note by remember(name) { mutableStateOf<String?>(null) }
    LaunchedEffect(name) { task.run { published = name in Social.myPublished() } }

    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !task.busy && published != null, onClick = {
                task.run {
                    val n = Social.publishPlaylist(name, Library.playlists[name].orEmpty())
                    published = true
                    note = "Terbit dengan $n lagu YouTube Music."
                }
            }) { Text(if (published == true) "Perbarui publik" else "Jadikan publik") }
            if (published == true) OutlinedButton(enabled = !task.busy, onClick = {
                task.run { Social.unpublishPlaylist(name); published = false; note = "Tidak lagi publik." }
            }) { Text("Batalkan") }
        }
        (task.message ?: note)?.let { Text(it, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
    }
}

@Composable
fun PublicPlaylistScreen(info: PlaylistInfo, player: PlayerState, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    val mine = info.ownerId == Social.userId
    var songs by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var summary by remember { mutableStateOf<Pair<Double, Int>?>(null) }
    var score by remember { mutableStateOf<Int?>(null) }
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(info.id) {
        task.run {
            songs = Social.playlistSongs(info.id)
            summary = Social.playlistRating(info.id)
            score = Social.myPlaylistRating(info.id)
        }
    }

    Column(
        Modifier.fillMaxSize().background(Ink).pointerInput(Unit) { detectTapGestures {} }
            .statusBarsPadding().padding(horizontal = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.ArrowBack, "Kembali", tint = Snow) }
            Column(Modifier.weight(1f)) {
                Text(info.name, color = Green, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("oleh ${info.ownerName}", color = Muted, fontSize = 13.sp)
            }
        }
        task.message?.let { Text(it, color = Green) }
        summary?.let { (avg, total) -> Text("Rating $avg/10 dari $total pengguna", color = Snow) }
        if (mine) Text("Kamu tidak bisa menilai playlistmu sendiri.", color = Muted, fontSize = 13.sp)
        else {
            Text(score?.let { "Ratingmu: $it" } ?: "Geser untuk memberi rating", color = Muted, fontSize = 13.sp)
            Slider(
                value = (score ?: 0).toFloat(), valueRange = 0f..10f, steps = 9, enabled = !task.busy,
                onValueChange = { score = it.roundToInt() },
                onValueChangeFinished = {
                    score?.let { s -> task.run { Social.ratePlaylist(info.id, s); summary = Social.playlistRating(info.id) } }
                }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = songs.isNotEmpty(), onClick = { player.play(songs, 0) }) { Text("Putar") }
            OutlinedButton(enabled = songs.isNotEmpty() && !saved, onClick = {
                var name = info.name
                var i = 2
                while (name in Library.playlists) name = "${info.name} ($i)".also { i++ }
                Library.createPlaylist(name)
                songs.forEach { Library.addTo(name, it) }
                saved = true
            }) { Text(if (saved) "Tersimpan" else "Simpan ke Koleksi") }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 200.dp)) {
            songList(songs, player, if (task.busy) "Memuat..." else "Playlist kosong.")
        }
    }
}

private val autoKinds = listOf(
    Triple("top_month", "Paling sering bulan ini", "30 hari terakhir"),
    Triple("recent", "Baru diputar", "Dari yang terbaru"),
    Triple("top_all", "Favorit sepanjang masa", "Paling sering diputar")
)

@Composable
fun AutoPlaylistsScreen(player: PlayerState) {
    if (!Social.configured) return Text("Alamat server belum diisi (Setelan).", color = Muted, modifier = Modifier.padding(16.dp))
    if (Social.userId == null) return Text("Masuk dulu lewat tab Setelan.", color = Muted, modifier = Modifier.padding(16.dp))

    var kind by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var songs by remember { mutableStateOf<List<MediaItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember(kind) { mutableStateOf(false) }
    BackHandler(enabled = kind != null) { kind = null }

    LaunchedEffect(kind) {
        val k = kind ?: return@LaunchedEffect
        songs = null
        error = null
        try {
            songs = Social.autoPlaylist(k)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Gagal memuat. Cek internet."
        }
    }

    val current = autoKinds.firstOrNull { it.first == kind }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 200.dp)) {
        if (current == null) {
            item { Text("Dibuat otomatis dari lagu yang kamu dengar.", color = Muted, modifier = Modifier.padding(vertical = 8.dp)) }
            autoKinds.forEach { (key, title, desc) ->
                item(key = key) {
                    Column(Modifier.fillMaxWidth().clickable { kind = key }.padding(vertical = 12.dp)) {
                        Text(title, color = Snow, fontSize = 18.sp)
                        Text(desc, color = Muted, fontSize = 13.sp)
                    }
                }
            }
        } else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { kind = null }) { Icon(Icons.Rounded.ArrowBack, "Kembali", tint = Snow) }
                    Text(current.second, Modifier.weight(1f), color = Snow, fontSize = 22.sp, maxLines = 1)
                }
                val list = songs.orEmpty()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = list.isNotEmpty(), onClick = { player.play(list, 0) }) { Text("Putar") }
                    OutlinedButton(enabled = list.isNotEmpty() && !saved, onClick = {
                        var name = current.second
                        var i = 2
                        while (name in Library.playlists) name = "${current.second} ($i)".also { i++ }
                        Library.createPlaylist(name)
                        list.forEach { Library.addTo(name, it) }
                        saved = true
                    }) { Text(if (saved) "Tersimpan" else "Simpan ke Koleksi") }
                }
                error?.let { Text(it, color = Green) }
            }
            songList(songs.orEmpty(), player, if (songs == null && error == null) "Memuat..." else "Belum ada lagu. Dengarkan lagu YouTube Music dulu (30 detik per lagu).")
        }
    }
}
