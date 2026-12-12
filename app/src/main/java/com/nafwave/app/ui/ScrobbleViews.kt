package com.nafwave.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nafwave.app.playback.Scrobbler

@Composable
fun ScrobbleSection() {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var token by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Lagu dikirim setelah diputar 30 detik. Yang gagal dikirim (offline) dicoba lagi otomatis.", color = Muted)

        Text("ListenBrainz", color = Snow)
        val lb = Scrobbler.lbUser
        if (lb != null) {
            Text("Terhubung sebagai $lb", color = Green)
            TextButton(onClick = Scrobbler::disconnectListenBrainz) { Text("Putuskan") }
        } else {
            OutlinedTextField(token, { token = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Token pengguna") })
            Button(enabled = !task.busy && token.isNotBlank(), onClick = {
                task.run { Scrobbler.connectListenBrainz(token); token = "" }
            }) { Text("Hubungkan") }
        }

        Text("Last.fm", color = Snow)
        val lf = Scrobbler.lfUser
        if (lf != null) {
            Text("Terhubung sebagai $lf", color = Green)
            TextButton(onClick = Scrobbler::disconnectLastFm) { Text("Putuskan") }
        } else {
            Text("Butuh API key dan secret dari akun Last.fm API milikmu.", color = Muted)
            OutlinedTextField(key, { key = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("API key") })
            OutlinedTextField(secret, { secret = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Shared secret") }, visualTransformation = PasswordVisualTransformation())
            OutlinedTextField(user, { user = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nama pengguna") })
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Kata sandi (tidak disimpan)") }, visualTransformation = PasswordVisualTransformation())
            Button(enabled = !task.busy && key.isNotBlank() && secret.isNotBlank() && user.isNotBlank() && password.isNotBlank(), onClick = {
                task.run { Scrobbler.connectLastFm(key, secret, user, password); password = "" }
            }) { Text("Hubungkan") }
        }
        task.message?.let { Text(it, color = Green) }
    }
}
