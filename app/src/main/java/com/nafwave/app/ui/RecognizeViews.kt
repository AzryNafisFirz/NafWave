package com.nafwave.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.Recognized
import com.nafwave.app.playback.Recognizer
import com.nafwave.app.playback.YouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun RecognizeDialog(player: PlayerState, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Recognized?>(null) }

    fun start() {
        busy = true
        found = null
        status = "Menyiapkan..."
        scope.launch {
            try {
                found = Recognizer.listen(context, { status = "Mendengarkan... $it" }, { status = "Mencari lagu..." })
                status = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = e.message ?: "Gagal. Cek internet."
            } finally {
                busy = false
            }
        }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) start() else status = "Izin mikrofon dibutuhkan untuk mengenali lagu."
    }
    fun begin() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else ask.launch(Manifest.permission.RECORD_AUDIO)
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDone() },
        title = { Text("Kenali lagu") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!Recognizer.hasToken) Text("Isi token AudD dulu di Setelan > Pengenalan lagu.", color = Muted)
                else if (found == null && status == null) Text("Dekatkan perangkat ke sumber suara, lalu tekan Mulai. Rekaman 10 detik.", color = Muted)
                status?.let { Text(it, color = Green) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                found?.let { Text("${it.artist} – ${it.title}", color = Snow, fontSize = 18.sp) }
            }
        },
        confirmButton = {
            val hit = found
            if (hit != null) TextButton(enabled = !busy, onClick = {
                busy = true
                status = "Mencari di YouTube Music..."
                scope.launch {
                    try {
                        val first = YouTube.search("${hit.artist} ${hit.title}").firstOrNull()
                        if (first != null) { player.play(listOf(first), 0); onDone() }
                        else status = "Tidak ketemu di YouTube Music."
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        status = "Pencarian gagal. Cek internet."
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Putar") }
            else TextButton(enabled = !busy && Recognizer.hasToken, onClick = ::begin) { Text("Mulai") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDone) { Text("Tutup") } }
    )
}

@Composable
fun RecognizeSettings() {
    var token by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Tombol mikrofon di tab Cari memakai layanan AudD (bukan Shazam) dengan token milikmu dari dashboard.audd.io. " +
                "Rekaman 10 detik dikirim ke server AudD, tidak disimpan di perangkat.",
            color = Muted
        )
        if (Recognizer.hasToken) {
            Text("Token tersimpan.", color = Green)
            TextButton(onClick = Recognizer::clearToken) { Text("Hapus token") }
        } else {
            OutlinedTextField(token, { token = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Token AudD" ) }, visualTransformation = PasswordVisualTransformation())
            Button(enabled = token.isNotBlank(), onClick = { Recognizer.saveToken(token); token = "" }) { Text("Simpan") }
        }
    }
}
