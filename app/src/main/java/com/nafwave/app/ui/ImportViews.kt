package com.nafwave.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Importer
import com.nafwave.app.playback.Library
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ImportPlaylistDialog(onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }
    var file by remember { mutableStateOf<ByteArray?>(null) }
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = runCatching {
                file = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }?.takeIf { it.size <= 32_000_000 } ?: error("Berkas kosong atau terlalu besar (maks 32 MB).")
                null
            }.getOrElse { it.message ?: "Berkas tidak bisa dibaca." }
        }
    }

    fun start() {
        busy = true
        status = "Membaca playlist..."
        scope.launch {
            try {
                val custom = name.trim()
                val lists = file?.let { Importer.readFile(it, custom.ifBlank { "Playlist impor" }) }
                    ?: listOf(Importer.read(input, custom.ifBlank { "Playlist impor" }))
                var okCount = 0
                var songs = 0
                var notes = ""
                for ((n, imported) in lists.withIndex()) {
                    val total = imported.tracks.size
                    val label = if (lists.size > 1) "(${n + 1}/${lists.size}) " else ""
                    status = "${label}Mencocokkan 0/$total lagu..."
                    val found = Importer.match(imported.tracks) { status = "${label}Mencocokkan $it/$total lagu..." }
                    if (found.isEmpty()) continue
                    val base = (if (lists.size == 1) custom.ifBlank { imported.name } else imported.name).take(50)
                    var target = base
                    var i = 2
                    while (target in Library.playlists) target = "$base ($i)".also { i++ }
                    Library.createPlaylist(target)
                    found.forEach { Library.addTo(target, it) }
                    okCount++; songs += found.size
                    if (imported.truncated) notes = " Sebagian playlist dibatasi pada lagu pertama."
                }
                if (okCount == 0) {
                    status = "Tidak ada lagu yang cocok di YouTube Music."
                } else {
                    status = "Selesai: $songs lagu masuk ke $okCount playlist." + notes
                    finished = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = e.message ?: "Gagal. Cek internet."
            } finally {
                busy = false
            }
        }
    }

    NafAlert(
        onDismiss = { if (!busy) onDone() },
        title = "Impor playlist",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!finished) {
                    Text(
                        "Tempel link playlist publik YouTube, YouTube Music, Deezer, Spotify, atau Apple Music. Untuk Tidal dan Amazon Music, " +
                            "tempel daftar lagu: satu baris \"Artis - Judul\" (atau CSV Exportify).",
                        color = Muted, fontSize = 13.sp
                    )
                    if (file == null) GlassField(input, { input = it }, "Link atau daftar lagu", singleLine = false, maxLines = 6, lite = true, enabled = !busy)
                    Text("Atau pilih berkas: data pribadi Spotify (.zip, Playlist1.json, YourLibrary.json) atau CSV Exportify. Tanpa login, tanpa batas pengguna.", color = Muted, fontSize = 12.sp)
                    if (file == null) GlassMini("Pilih berkas", enabled = !busy) { picker.launch(arrayOf("*/*")) }
                    else GlassMini("Berkas dipilih. Ganti / hapus", accent = Muted, enabled = !busy) { file = null }
                    GlassField(name, { name = it.take(50) }, "Nama playlist (opsional)", lite = true, enabled = !busy)
                }
                status?.let { Text(it, color = Green) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirm = {
            if (finished) NafMini("Selesai") { onDone() }
            else NafMini("Impor", enabled = !busy && (input.isNotBlank() || file != null)) { start() }
        },
        dismiss = { if (!busy && !finished) NafMini("Batal", accent = Muted) { onDone() } }
    )
}
