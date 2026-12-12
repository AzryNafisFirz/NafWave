package com.nafwave.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Importer
import com.nafwave.app.playback.Library
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun ImportPlaylistDialog(onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }

    fun start() {
        busy = true
        status = "Membaca playlist..."
        scope.launch {
            try {
                val imported = Importer.read(input, name.trim().ifBlank { "Playlist impor" })
                val total = imported.tracks.size
                status = "Mencocokkan 0/$total lagu..."
                val found = Importer.match(imported.tracks) { status = "Mencocokkan $it/$total lagu..." }
                if (found.isEmpty()) {
                    status = "Tidak ada lagu yang cocok di YouTube Music."
                } else {
                    val base = name.trim().ifBlank { imported.name }.take(50)
                    var target = base
                    var i = 2
                    while (target in Library.playlists) target = "$base ($i)".also { i++ }
                    Library.createPlaylist(target)
                    found.forEach { Library.addTo(target, it) }
                    status = "Selesai: ${found.size} dari $total lagu masuk ke \"$target\"." +
                        if (imported.truncated) " Hanya $total lagu pertama yang dibaca." else ""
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

    AlertDialog(
        onDismissRequest = { if (!busy) onDone() },
        title = { Text("Impor playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!finished) {
                    Text(
                        "Tempel link playlist publik Deezer atau Spotify. Untuk Apple Music, Tidal, dan Amazon Music, " +
                            "tempel daftar lagu: satu baris \"Artis - Judul\" (atau CSV Exportify).",
                        color = Muted, fontSize = 13.sp
                    )
                    OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), enabled = !busy,
                        label = { Text("Link atau daftar lagu") }, maxLines = 6)
                    OutlinedTextField(name, { name = it.take(50) }, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                        label = { Text("Nama playlist (opsional)") })
                }
                status?.let { Text(it, color = Green) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            if (finished) TextButton(onClick = onDone) { Text("Selesai") }
            else TextButton(enabled = !busy && input.isNotBlank(), onClick = ::start) { Text("Impor") }
        },
        dismissButton = { if (!busy && !finished) TextButton(onClick = onDone) { Text("Batal") } }
    )
}
