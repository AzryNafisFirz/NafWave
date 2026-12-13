package com.nafwave.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Comment
import com.nafwave.app.playback.Social
import com.nafwave.app.playback.Taste
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Menjalankan aksi jaringan dan menyimpan pesan errornya. */
internal class Task(private val scope: kotlinx.coroutines.CoroutineScope) {
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.message ?: "Gagal. Cek internet."
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun AccountSection() {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(Taste.name) }

    when {
        !Social.configured -> Text("Server belum diatur di build ini.", color = Muted)
        Social.userId != null -> TextButton(onClick = Social::signOut) { Text("Keluar dari akun") }
        else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Email") })
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Kata sandi") }, visualTransformation = PasswordVisualTransformation())
            OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Nama (untuk daftar)") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !task.busy, onClick = { task.run { Social.signIn(email.trim(), password) } }) { Text("Masuk") }
                OutlinedButton(enabled = !task.busy && name.isNotBlank(), onClick = {
                    task.run {
                        if (!Social.signUp(email.trim(), password, name.trim())) {
                            task.message = "Cek email untuk konfirmasi, lalu masuk."
                        }
                    }
                }) { Text("Daftar") }
            }
            task.message?.let { Text(it, color = Muted) }
        }
    }
}

