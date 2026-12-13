package com.nafwave.app.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.imageLoader
import com.nafwave.app.playback.Downloads
import com.nafwave.app.playback.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pengaturan > Penyimpanan: ukuran unduhan dan cache, serta tombol membersihkannya. */
@Composable
fun StorageSection() {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var downloads by remember { mutableLongStateOf(0L) }
    var cache by remember { mutableLongStateOf(0L) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(refresh, Downloads.items.size) {
        withContext(Dispatchers.IO) {
            downloads = Downloads.sizeBytes()
            cache = context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
    }
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Lagu terunduh", color = Snow)
            Text("${Downloads.items.size} lagu · ${size(downloads)}", color = Muted, fontSize = 13.sp)
        }
        OutlinedButton(enabled = Downloads.items.isNotEmpty(), onClick = { confirm = true }) { Text("Hapus semua") }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Cache gambar dan sementara", color = Snow)
            Text(size(cache), color = Muted, fontSize = 13.sp)
        }
        OutlinedButton(enabled = cache > 0, onClick = {
            context.imageLoader.memoryCache?.clear()
            context.imageLoader.diskCache?.clear()
            context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            refresh++
        }) { Text("Bersihkan") }
    }
    Text("Playlist dan akunmu tidak ikut terhapus.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Hapus semua unduhan?") },
        text = { Text("Lagu tidak lagi bisa diputar offline. Kamu bisa mengunduhnya lagi nanti.") },
        confirmButton = { TextButton({ Downloads.clearAll(); confirm = false; refresh++ }) { Text("Hapus") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Batal") } }
    )
}

/** Pengaturan > Privasi: apa yang dikirim ke akun NafWave. */
@Composable
fun PrivacySection() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Catat riwayat dengar", color = Snow)
            Text("Dipakai untuk streak, badge, recap, dan aktivitas teman.", color = Muted, fontSize = 12.sp)
        }
        Switch(Settings.recordPlays, Settings::updateRecordPlays)
    }
    Text(
        "Dikirim ke akunmu: judul dan artis lagu yang kamu dengar selama 30 detik atau lebih (bila saklar menyala), " +
            "rating, ulasan, dan playlist yang kamu jadikan publik. File audio tidak pernah dikirim. " +
            "Kalau saklar dimatikan, streak dan recap berhenti bertambah. Scrobbling Last.fm diatur terpisah di bagian Scrobbling.",
        color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)
    )
}
