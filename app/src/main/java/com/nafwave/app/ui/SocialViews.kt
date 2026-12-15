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

/** Ditampilkan di fitur online bila pengguna belum punya sesi. */
@Composable
fun LoginPrompt() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Daftar atau masuk dulu, ya", color = Snow, fontSize = 20.sp, fontFamily = Display)
        Text("Buat akun atau masuk untuk memakai teman, chat, rating, dan komentar.", color = Muted, fontSize = 14.sp)
        AccountSection()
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
        Social.userId != null -> GlassButton("Keluar dari akun", accent = Coral, onClick = Social::signOut)
        else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassField(email, { email = it }, "Email", lite = true)
            GlassField(password, { password = it }, "Kata sandi", password = true, lite = true)
            GlassField(name, { name = it.take(30) }, "Nama (untuk daftar)", lite = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton("Masuk", enabled = !task.busy) { task.run { Social.signIn(email.trim(), password) } }
                GlassButton("Daftar", accent = Blue, enabled = !task.busy && name.isNotBlank()) {
                    task.run {
                        if (!Social.signUp(email.trim(), password, name.trim())) {
                            task.message = "Cek email untuk konfirmasi, lalu masuk."
                        }
                    }
                }
            }
            task.message?.let { Text(it, color = Muted) }
        }
    }
}

