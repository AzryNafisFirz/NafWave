package com.nafwave.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Comment
import com.nafwave.app.playback.OAuth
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
        Text("Daftar atau masuk dulu, ya", color = Snow, fontSize = 20.sp)
        Text("Buat akun atau masuk untuk memakai teman, chat, rating, dan komentar.", color = Muted, fontSize = 14.sp)
        AccountSection()
    }
}

/** Dialog global: setelah login "YouTube Music" selesai, langsung sambungkan pustaka YouTube Music. */
@Composable
fun OAuthHost() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { com.nafwave.app.playback.YtMusic.init(ctx) }
    if (OAuth.wantYt && Social.userId != null) {
        YtLoginDialog { OAuth.wantYt = false }
    }
}

private data class Brand(val label: String, val color: Color, val mark: String, val dark: Boolean = false)

@Composable
private fun SocialButton(brand: Brand, enabled: Boolean, onClick: () -> Unit) {
    val fg = if (brand.dark) Color(0xFF1F1F1F) else Color.White
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(18.dp)).background(brand.color)
            .bounceClick(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(fg.copy(alpha = .16f)), Alignment.Center) {
            Text(brand.mark, color = fg, fontWeight = FontWeight.Black, fontSize = 15.sp)
        }
        Spacer(Modifier.width(12.dp))
        Text(brand.label, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
fun AccountSection() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(Taste.name) }
    var ytDialog by remember { mutableStateOf(false) }
    val off = OAuth.busy || task.busy

    when {
        !Social.configured -> Text("Server belum diatur di build ini.", color = Muted)
        Social.userId != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Kamu sudah masuk.", color = Snow, fontWeight = FontWeight.SemiBold)
            if (!com.nafwave.app.playback.YtMusic.loggedIn) {
                Text("Sambungkan YouTube Music agar pustaka dan rekomendasimu ikut.", color = Muted, fontSize = 13.sp)
                GlassButton("Sambungkan YouTube Music", accent = Coral) { ytDialog = true }
            }
            GlassButton("Keluar dari akun", accent = Coral, onClick = Social::signOut)
            OAuth.error?.let { Text(it, color = Coral, fontSize = 13.sp) }
            if (ytDialog) YtLoginDialog { ytDialog = false }
        }
        else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val go = { p: OAuth.Provider, yt: Boolean -> OAuth.start(ctx, p, yt) }
            SocialButton(Brand("Lanjutkan dengan Google", Color.White, "G", dark = true), !off) { go(OAuth.Provider.Google, false) }
            SocialButton(Brand("Lanjutkan dengan Discord", Color(0xFF5865F2), "D"), !off) { go(OAuth.Provider.Discord, false) }
            SocialButton(Brand("Lanjutkan dengan Facebook", Color(0xFF1877F2), "f"), !off) { go(OAuth.Provider.Facebook, false) }
            SocialButton(Brand("Lanjutkan dengan YouTube Music", Color(0xFFE62117), "▶"), !off) { go(OAuth.Provider.Google, true) }
            if (OAuth.busy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Menunggu halaman masuk di browser…", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    GlassMini("Batal", accent = Muted) { OAuth.cancel() }
                }
            }
            OAuth.error?.let { Text(it, color = Coral, fontSize = 13.sp) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassField(email, { email = it }, "Email", lite = true)
                GlassField(password, { password = it }, "Kata sandi", password = true, lite = true)
                GlassField(name, { name = it.take(30) }, "Nama (untuk daftar)", lite = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton("Masuk", enabled = !off) { task.run { Social.signIn(email.trim(), password) } }
                    GlassButton("Daftar", accent = Blue, enabled = !off && name.isNotBlank()) {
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
}

