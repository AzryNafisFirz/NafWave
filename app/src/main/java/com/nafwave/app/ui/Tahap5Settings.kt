package com.nafwave.app.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import coil.imageLoader
import com.nafwave.app.playback.Library
import com.nafwave.app.playback.SongCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Tahap 5: cache lagu/gambar dengan batas ukuran, dan item koleksi tersembunyi. */
@Composable
fun Tahap5Page(id: String): Boolean {
    when (id) {
        "cache" -> CachePage()
        "libvis" -> HiddenCollectionPage()
        else -> return false
    }
    return true
}

@Composable
private fun SizeChoice(key: String, title: String, hint: String, options: List<Pair<String, String>>, default: String) {
    val p = rememberTextPref(key, default)
    SettingsCard {
        Text(title, color = Snow, fontWeight = FontWeight.SemiBold)
        Text(hint, color = Muted, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, l) -> NafTab(l, p.value == v, Green) { p.value = v } }
        }
    }
}

private fun mbLabel(mb: String) = when (mb) { "0" -> "Tanpa batas"; "1024" -> "1 GB"; "2048" -> "2 GB"; "4096" -> "4 GB"; "8192" -> "8 GB"; else -> "$mb MB" }

@Composable
private fun CachePage() {
    val ctx = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var songBytes by remember { mutableLongStateOf(0L) }
    var imgBytes by remember { mutableLongStateOf(0L) }
    var entries by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    var showList by remember { mutableStateOf(false) }
    LaunchedEffect(refresh) {
        withContext(Dispatchers.IO) {
            runCatching {
                songBytes = SongCache.usedBytes(ctx)
                entries = SongCache.entries(ctx)
            }
            imgBytes = ctx.cacheDir.resolve("image_cache").walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
    }
    fun size(b: Long) = Formatter.formatShortFileSize(ctx, b)
    val songLimit = rememberTextPref("song_cache_mb", "1024").value
    val imgLimit = rememberTextPref("img_cache_mb", "512").value

    val save = rememberBoolPref("cache_songs", true)
    Row(toggleRow()) { ToggleBody("Simpan lagu yang diputar", "Lagu yang sudah diputar lewat streaming disimpan sementara, jadi putar ulang tanpa kuota. Berlaku langsung.", save.value) { save.value = it } }
    SizeChoice("song_cache_mb", "Batas cache lagu", "Lagu paling lama tidak dipakai dihapus saat penuh. Berlaku setelah NafWave ditutup lalu dibuka lagi.",
        listOf("256", "512", "1024", "2048", "4096", "8192", "0").map { it to mbLabel(it) }, "1024")
    SizeChoice("img_cache_mb", "Batas cache gambar", "Foto artis, album, dan lagu. Berlaku setelah NafWave dibuka ulang.",
        listOf("100", "200", "512", "1024", "2048").map { it to mbLabel(it) }, "512")
    SettingsCard(glow = Sky) {
        Text("Terpakai", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("Cache lagu: ${size(songBytes)} dari ${mbLabel(songLimit)}", color = Muted, fontSize = 13.sp)
        Text("Cache gambar: ${size(imgBytes)} dari ${mbLabel(imgLimit)}", color = Muted, fontSize = 13.sp)
        Text("Lokasi cache lagu: ${SongCache.dir(ctx).absolutePath}", color = Muted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton("Hapus cache lagu", enabled = entries.isNotEmpty(), accent = Coral) {
                SongCache.clear(ctx); entries = emptyList(); refresh++
            }
            GlassButton("Hapus cache gambar", enabled = imgBytes > 0, accent = Coral) {
                ctx.imageLoader.memoryCache?.clear(); ctx.imageLoader.diskCache?.clear(); refresh++
            }
        }
    }
    GlassButton(if (showList) "Sembunyikan lagu tersimpan" else "Lihat lagu tersimpan (${entries.size})") { showList = !showList }
    if (showList) {
        val known = remember(Library.favorites, Library.history, Library.playlists) {
            (Library.favorites + Library.history + Library.playlists.values.flatten()).distinctBy { it.mediaId }
        }
        if (entries.isEmpty()) NafHint("Belum ada lagu tersimpan. Putar lagu lewat streaming dulu.")
        entries.forEach { (key, bytes) ->
            val vid = key.removePrefix("nw:").substringBefore(":")
            val song = known.firstOrNull { it.mediaId.contains(vid) }
            val title = song?.mediaMetadata?.title?.toString() ?: vid
            val sub = (song?.mediaMetadata?.artist?.toString()?.plus(" · ") ?: "") + size(bytes) + if (":v" in key) " · video" else ""
            NafListRow(title, sub, Sky, NafIcons.MusicNote) {
                IconButton(onClick = { SongCache.remove(ctx, key); refresh++ }) { Icon(NafIcons.Delete, "Hapus dari cache", tint = Muted) }
            }
        }
        Text("Animasi artwork (sampul bergerak) belum ada di NafWave, jadi belum ada cache untuknya.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun HiddenCollectionPage() {
    SettingsCard(glow = Violet) {
        Text("Bagian Pustaka yang tampil", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("Matikan bagian yang tidak kamu pakai. Isinya tidak dihapus, hanya disembunyikan dari baris tombol di Koleksi.", color = Muted, fontSize = 13.sp)
    }
    librarySections.forEach { name ->
        val p = rememberBoolPref("lib_show_$name", true)
        Row(toggleRow()) { ToggleBody(name, null, p.value) { p.value = it } }
    }
    SettingsCard(glow = Violet) {
        Text("Playlist", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("Playlist yang disembunyikan tidak muncul di daftar Playlist, tapi tetap bisa dipakai saat menambah lagu.", color = Muted, fontSize = 13.sp)
        if (Library.playlists.isEmpty()) Text("Belum ada playlist.", color = Muted, fontSize = 13.sp)
    }
    Library.playlists.keys.toList().forEach { name ->
        Row(toggleRow()) {
            ToggleBody(name, if (name in Library.pinned) "Disematkan" else null, name !in Library.hiddenPlaylists) { Library.toggleHidden(name) }
        }
    }
}
