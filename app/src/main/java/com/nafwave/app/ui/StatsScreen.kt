package com.nafwave.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.nafwave.app.playback.HomeHidden
import com.nafwave.app.playback.Tr
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nafwave.app.playback.PlayLog
import com.nafwave.app.playback.PlayerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ranges = listOf("1 minggu" to 7, "1 bulan" to 30, "3 bulan" to 90, "Selamanya" to 0)

internal fun formatListen(ms: Long): String {
    val min = ms / 60_000
    return when {
        min < 1 -> "kurang dari 1 mnt"
        min < 60 -> "$min mnt"
        else -> "${min / 60}j ${min % 60}mnt"
    }
}

/** Statistik pemutaran: lagu, artis, dan album teratas per rentang waktu, dihitung dari catatan di perangkat. */
@Composable
fun StatsScreen(player: PlayerState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var entries by remember { mutableStateOf<List<PlayLog.Entry>?>(null) }
    var range by remember { mutableIntStateOf(0) }
    var wrapped by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entries = withContext(Dispatchers.IO) { PlayLog.load(ctx) } }
    val days = ranges[range].second
    val since = if (days == 0) 0L else System.currentTimeMillis() - days * 86_400_000L
    val list = remember(entries, range) { entries.orEmpty().filter { it.at >= since } }
    val songs = remember(entries, range) { PlayLog.top(entries.orEmpty(), since, 30) }
    val artists = remember(entries, range) {
        list.filter { it.artist.isNotBlank() }.groupBy { it.artist }.map { it.key to it.value.size }
            .sortedByDescending { it.second }.take(20)
    }
    val albums = remember(entries, range) {
        list.mapNotNull { e -> e.album?.let { it to e } }.groupBy { it.first }.map { it.key to it.value.size }
            .sortedByDescending { it.second }.take(20)
    }
    val listened = remember(entries, range) { PlayLog.timeSince(ctx, since) }

    if (wrapped) WrappedScreen { wrapped = false }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Ink).statusBarsPadding()) {
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlassBackButton(onClose)
                        Text("Statistik", color = Snow, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                }
                item {
                    Text(
                        "${list.size} pemutaran, ${formatListen(listened)} waktu mendengarkan",
                        color = Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 10.dp)
                    )
                }
                item {
                    NafButton("Acak", primary = true, enabled = songs.isNotEmpty()) {
                        player.play(songs.map { it.first.toItem() }.shuffled(), 0)
                        onClose()
                    }
                }
                item {
                    NafButton("Wrapped ${java.time.LocalDate.now().year}", accent = Violet, modifier = Modifier.padding(top = 8.dp)) { wrapped = true }
                }
                item { Spacer(Modifier.height(10.dp)); WeekBars(remember(entries) { PlayLog.dailyMs(ctx, 7) }) }
                item {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ranges.forEachIndexed { i, r -> NafTab(r.first, i == range) { range = i } }
                    }
                }
                when {
                    entries == null -> item { LoadingDots() }
                    list.isEmpty() -> item {
                        NafHint("Belum ada data untuk rentang ini. Putar beberapa lagu dulu, statistik terisi otomatis.")
                    }
                    else -> {
                        item { NafSection("${songs.size} lagu", Green) }
                        val items = songs.map { it.first.toItem() }
                        itemsIndexed(songs, key = { _, s -> "song:${s.first.id}" }) { i, (_, n) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", color = Muted, fontSize = 13.sp, modifier = Modifier.width(26.dp))
                                Box(Modifier.weight(1f)) { SongRow(items[i]) { player.play(items, i); onClose() } }
                                Text("$n×", color = Green, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                        if (artists.isNotEmpty()) item { NafSection("${artists.size} artis", Blue) }
                        itemsIndexed(artists, key = { _, a -> "artist:${a.first}" }) { i, (name, n) ->
                            NafListRow("${i + 1}. $name", "$n pemutaran", Blue, NafIcons.Person)
                        }
                        if (albums.isNotEmpty()) item { NafSection("${albums.size} album", Violet) }
                        itemsIndexed(albums, key = { _, a -> "album:${a.first}" }) { i, (name, n) ->
                            NafListRow("${i + 1}. $name", "$n pemutaran", Violet, NafIcons.LibraryMusic)
                        }
                    }
                }
            }
        }
    }
}

/** Daftar lagu yang disembunyikan dari Beranda, dengan tombol untuk menampilkannya lagi. */
@Composable
fun HiddenFromHome() {
    val hidden = HomeHidden.items
    NafSection("Disembunyikan dari Beranda", Violet)
    if (hidden.isEmpty()) {
        NafHint("Tidak ada yang disembunyikan. Tahan sebuah lagu di Speed dial untuk menyembunyikannya dari Beranda.")
    }
    hidden.forEach { song ->
        NafListRow(song.mediaMetadata.title?.toString().orEmpty(), song.mediaMetadata.artist?.toString(), Violet, NafIcons.MusicNote) {
            TextButton(onClick = { HomeHidden.show(song.mediaId) }) { Text(Tr.t("Tampilkan")) }
        }
    }
}
