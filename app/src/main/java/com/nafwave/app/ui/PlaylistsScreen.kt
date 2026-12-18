package com.nafwave.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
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

/** Baris daftar playlist publik bergaya kaca; dipakai di tab Teman dan di profil. */
@Composable
fun PublicPlaylistRows(list: List<PlaylistInfo>, onOpen: (PlaylistInfo) -> Unit) {
    list.forEach { p ->
        NafListRow(p.name, "${p.ownerName} · ${p.count} lagu", Violet, NafIcons.QueueMusic, onClick = { onOpen(p) }) {
            Icon(NafIcons.ChevronRight, null, tint = Muted)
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
            NafButton(if (published == true) "Perbarui publik" else "Jadikan publik", enabled = !task.busy && published != null) {
                task.run {
                    val n = Social.publishPlaylist(name, Library.playlists[name].orEmpty())
                    published = true
                    note = "Terbit dengan $n lagu YouTube Music."
                }
            }
            if (published == true) NafButton("Batalkan", accent = Coral, enabled = !task.busy) {
                task.run { Social.unpublishPlaylist(name); published = false; note = "Tidak lagi publik." }
            }
        }
        (task.message ?: note)?.let { Text(it, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
    }
}

@Composable
fun PublicPlaylistScreen(info: PlaylistInfo, player: PlayerState, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    val mine = info.ownerId == Social.userId
    var songs by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(info.id) {
        task.run {
            songs = Social.playlistSongs(info.id)
        }
    }

    Column(
        Modifier.fillMaxSize().livingEdges().driftingDots().pointerInput(Unit) { detectTapGestures {} }
            .statusBarsPadding().padding(horizontal = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassBackButton(onClose)
            Column(Modifier.weight(1f)) {
                Text(info.name, color = Green, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("oleh ${info.ownerName}", color = Muted, fontSize = 13.sp)
            }
        }
        task.message?.let { Text(it, color = Green) }
        var reviews by remember { mutableStateOf(false) }
        NafButton("★ Nilai dan ulasan", accent = Amber) { reviews = true }
        if (reviews) ReviewsSheet("pl:${info.id}") { reviews = false }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NafButton("Putar", enabled = songs.isNotEmpty()) { player.play(songs, 0) }
            NafButton(if (saved) "Tersimpan" else "Simpan ke Koleksi", accent = Blue, enabled = songs.isNotEmpty() && !saved) {
                var name = info.name
                var i = 2
                while (name in Library.playlists) name = "${info.name} ($i)".also { i++ }
                Library.createPlaylist(name)
                songs.forEach { Library.addTo(name, it) }
                saved = true
            }
        }
        DownloadAllButton(songs, Modifier.padding(top = 4.dp))
        LazyColumn(contentPadding = PaddingValues(bottom = 200.dp)) {
            songList(songs, player, if (task.busy) "Memuat..." else "Playlist kosong.")
        }
    }
}

private val autoKinds = listOf(
    Triple("top_month", "Paling sering bulan ini", "30 hari terakhir"),
    Triple("recent", "Baru diputar", "Dari yang terbaru"),
    Triple("top_all", "Favorit sepanjang masa", "Paling sering diputar"),
    Triple("cached", "Tercache", "Lagu yang tersimpan di cache perangkat")
)

@Composable
fun AutoPlaylistsScreen(player: PlayerState) {
    if (!Social.configured) return Text("Server belum diatur di build ini.", color = Muted, modifier = Modifier.padding(16.dp))
    if (Social.userId == null) return Column(Modifier.padding(16.dp)) { LoginPrompt() }

    val cacheCtx = androidx.compose.ui.platform.LocalContext.current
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
            songs = if (k == "cached") {
                // Tahap 5: "Tercache" (setara Metrolist), dihitung lokal dari cache lagu dan riwayat putar.
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val keys = com.nafwave.app.playback.SongCache.entries(cacheCtx).map { it.first }.toSet()
                    (Library.history + Library.favorites).distinctBy { it.mediaId }.filter { item ->
                        val id = android.net.Uri.parse(item.mediaId).getQueryParameter("v") ?: item.mediaId
                        keys.any { it == "nw:$id" || it.startsWith("nw:$id:") }
                    }
                }
            } else Social.autoPlaylist(k)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Gagal memuat. Cek internet."
        }
    }

    val current = autoKinds.firstOrNull { it.first == kind }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 200.dp)) {
        if (current == null) {
            item { NafHint("Dibuat otomatis dari lagu yang kamu dengar.") }
            autoKinds.forEach { (key, title, desc) ->
                item(key = key) {
                    val tone = when (key) { "top_month" -> Green; "recent" -> Blue; else -> Coral }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp).jelly(26.dp) { kind = key }
                            .nafPanel(26.dp, tone, 1f).padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(title, color = Snow, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            Text(desc, color = Muted, fontSize = 13.sp)
                        }
                        Icon(NafIcons.ChevronRight, null, tint = tone)
                    }
                }
            }
        } else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassBackButton({ kind = null })
                    Text(current.second, Modifier.weight(1f), color = Snow, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                val list = songs.orEmpty()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NafButton("Putar", primary = true, enabled = list.isNotEmpty()) { player.play(list, 0) }
                    NafButton(if (saved) "Tersimpan" else "Simpan ke Koleksi", accent = Blue, enabled = list.isNotEmpty() && !saved) {
                        var name = current.second
                        var i = 2
                        while (name in Library.playlists) name = "${current.second} ($i)".also { i++ }
                        Library.createPlaylist(name)
                        list.forEach { Library.addTo(name, it) }
                        saved = true
                    }
                }
                DownloadAllButton(list, Modifier.padding(top = 4.dp))
                error?.let { Text(it, color = Green) }
            }
            songList(songs.orEmpty(), player, if (songs == null && error == null) "Memuat..." else if (kind == "cached") "Belum ada lagu di cache. Putar lagu lewat streaming dulu." else "Belum ada lagu. Dengarkan lagu YouTube Music dulu (30 detik per lagu).")
        }
    }
}
