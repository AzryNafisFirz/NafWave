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
    var name by remember { mutableStateOf("") }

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

@Composable
fun CommentsView(songId: String) {
    if (!songId.startsWith("http")) return Text("Komentar hanya untuk lagu YouTube Music.", color = Muted)
    if (!Social.configured) return Text("Server belum diatur di build ini.", color = Muted)
    if (Social.userId == null) return Text("Masuk dulu lewat tab Setelan.", color = Muted)

    // key: lagu berganti berarti semua state dan permintaan lama dibuang.
    key(songId) {
        val scope = rememberCoroutineScope()
        val task = remember { Task(scope) }
        var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
        var summary by remember { mutableStateOf<Pair<Double, Int>?>(null) }
        var score by remember { mutableStateOf<Int?>(null) }
        var text by remember { mutableStateOf("") }
        var replyTo by remember { mutableStateOf<Comment?>(null) }

        suspend fun reload() {
            summary = Social.rating(songId)
            score = Social.myRating(songId)
            comments = Social.comments(songId)
        }
        LaunchedEffect(Unit) { task.run { reload() } }

        val ids = comments.map { it.id }.toSet()
        val replies = comments.groupBy { it.parentId }
        val ordered = buildList {
            fun visit(c: Comment, depth: Int) {
                add(c to depth)
                replies[c.id].orEmpty().forEach { visit(it, depth + 1) }
            }
            comments.filter { it.parentId == null || it.parentId !in ids }.forEach { visit(it, 0) }
        }

        Column(Modifier.fillMaxSize()) {
            summary?.let { (average, total) -> Text("Rating $average/10 dari $total pengguna", color = Snow) }
            Text(score?.let { "Ratingmu: $it" } ?: "Geser untuk memberi rating", color = Muted, fontSize = 13.sp)
            Slider(
                value = (score ?: 0).toFloat(), valueRange = 0f..10f, steps = 9, enabled = !task.busy,
                onValueChange = { score = it.roundToInt() },
                onValueChangeFinished = { score?.let { s -> task.run { Social.rate(songId, s); reload() } } }
            )
            task.message?.let { Text(it, color = Green) }
            LazyColumn(Modifier.weight(1f)) {
                items(ordered, key = { it.first.id }) { (c, depth) ->
                    Column(Modifier.padding(start = (minOf(depth, 3) * 16).dp, top = 8.dp)) {
                        Text(c.name, color = Green, fontSize = 13.sp)
                        Text(c.body, color = Snow)
                        Row {
                            TextButton(onClick = { replyTo = c }) { Text("Balas") }
                            if (c.userId == Social.userId) TextButton(onClick = {
                                task.run { Social.deleteComment(c.id); reload() }
                            }) { Text("Hapus") }
                        }
                    }
                }
            }
            replyTo?.let { TextButton(onClick = { replyTo = null }) { Text("Membalas ${it.name} · batal") } }
            OutlinedTextField(
                text, { text = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("Komentar") }, maxLines = 3,
                trailingIcon = {
                    TextButton(enabled = !task.busy && text.isNotBlank(), onClick = {
                        task.run {
                            Social.comment(songId, text.trim(), replyTo?.id)
                            text = ""
                            replyTo = null
                            reload()
                        }
                    }) { Text("Kirim") }
                }
            )
        }
    }
}
