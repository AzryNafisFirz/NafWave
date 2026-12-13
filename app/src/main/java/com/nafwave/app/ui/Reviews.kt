package com.nafwave.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import kotlinx.coroutines.launch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Comment
import com.nafwave.app.playback.Social

private val Gold = Color(0xFFF5C518)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewsSheet(key: String, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Color(0xF2101522)) {
        Box(Modifier.fillMaxHeight(.9f).padding(horizontal = 16.dp)) { CommentsView(key) }
    }
}

private enum class Sort(val label: String) { New("Terbaru"), Old("Terlama"), Top("Paling membantu") }

private val ratingWords = listOf(
    "", "Buruk sekali", "Buruk", "Kurang", "Biasa", "Lumayan", "Bagus", "Bagus sekali", "Hebat", "Luar biasa", "Mahakarya"
)

/** Skor, sebaran nilai, bintang 1-10, ulasan, balasan, dan "membantu". Kunci: URL lagu, "album:…", "mix:…", "artist:…", atau "pl:id". */
@Composable
fun CommentsView(songId: String) {
    if (listOf("http", "album:", "mix:", "pl:", "artist:").none { songId.startsWith(it) })
        return Text("Ulasan hanya untuk musik online.", color = Muted)
    if (!Social.configured) return Text("Ulasan belum aktif di build ini.", color = Muted)
    if (Social.userId == null) return Text("Menyiapkan akunmu… pastikan internet aktif.", color = Muted)

    // key: berganti lagu berarti semua state dan permintaan lama dibuang.
    key(songId) {
        val playlistId = songId.removePrefix("pl:").toLongOrNull()
        val scope = rememberCoroutineScope()
        val task = remember { Task(scope) }
        var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
        var board by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }
        var authors by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
        var likes by remember { mutableStateOf<Map<Long, Pair<Int, Boolean>>>(emptyMap()) }
        var score by remember { mutableStateOf<Int?>(null) }
        var text by remember { mutableStateOf("") }
        var replyTo by remember { mutableStateOf<Comment?>(null) }
        var sort by remember { mutableStateOf(Sort.New) }
        val open = remember { mutableStateListOf<Long>() }

        suspend fun reload() {
            board = Social.ratingBoard(songId)
            score = if (playlistId != null) Social.myPlaylistRating(playlistId) else Social.myRating(songId)
            comments = Social.comments(songId)
            authors = Social.scoresOf(songId, comments.map { it.userId }.distinct())
            // Belum ada tabel "membantu" di server? Ulasan tetap jalan tanpa tombolnya.
            likes = runCatching { Social.likes(songId) }.getOrDefault(emptyMap())
        }
        LaunchedEffect(Unit) { task.run { reload() } }

        val ids = comments.map { it.id }.toSet()
        val replies = comments.groupBy { it.parentId }
        fun total(c: Comment): Int = replies[c.id].orEmpty().sumOf { 1 + total(it) }
        val roots = comments.filter { it.parentId == null || it.parentId !in ids }.let { r ->
            when (sort) {
                Sort.New -> r.sortedByDescending { it.id }
                Sort.Old -> r.sortedBy { it.id }
                Sort.Top -> r.sortedWith(compareByDescending<Comment> { likes[it.id]?.first ?: 0 }.thenByDescending { it.id })
            }
        }
        val ordered = buildList {
            fun visit(c: Comment, depth: Int) {
                add(c to depth)
                if (c.id in open) replies[c.id].orEmpty().forEach { visit(it, depth + 1) }
            }
            roots.forEach { visit(it, 0) }
        }

        Column(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.weight(1f)) {
                item { Scoreboard(board) }
                item {
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            score?.let { "Nilaimu: $it/10 · ${ratingWords.getOrElse(it) { "" }}" } ?: "Ketuk bintang untuk menilai",
                            Modifier.weight(1f), color = Muted, fontSize = 13.sp
                        )
                        if (score != null) TextButton(enabled = !task.busy, onClick = {
                            score = null
                            task.run { Social.unrate(songId); reload() }
                        }) { Text("Hapus nilai", fontSize = 12.sp) }
                    }
                    Stars(score ?: 0, !task.busy) { value ->
                        score = value
                        task.run {
                            if (playlistId != null) Social.ratePlaylist(playlistId, value) else Social.rate(songId, value)
                            reload()
                        }
                    }
                }
                if (comments.size > 1) item {
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Sort.entries.forEach { FilterChip(sort == it, { sort = it }, { Text(it.label, fontSize = 12.sp) }) }
                    }
                }
                items(ordered, key = { it.first.id }) { (c, depth) ->
                    val (likeCount, liked) = likes[c.id] ?: (0 to false)
                    val count = total(c)
                    Column(
                        Modifier.fillMaxWidth().padding(start = (minOf(depth, 3) * 18).dp, top = 8.dp)
                            .clip(RoundedCornerShape(16.dp)).background(Color.White.copy(.07f))
                            .animateContentSize().padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(Lime), Alignment.Center) {
                                Text(c.name.take(1).uppercase(), color = Ink, fontWeight = FontWeight.Bold)
                            }
                            Text(c.name, Modifier.weight(1f).padding(start = 8.dp), color = Snow, fontWeight = FontWeight.Bold)
                            authors[c.userId]?.let { Text("★ $it/10", color = Gold, fontSize = 13.sp) }
                        }
                        Text(c.body, color = Snow, modifier = Modifier.padding(top = 6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.clip(CircleShape).bounceClick {
                                    // Optimistis: tampilan berubah dulu, server menyusul; gagal = kembali seperti semula.
                                    val before = likes
                                    likes = likes + (c.id to ((likeCount + if (liked) -1 else 1).coerceAtLeast(0) to !liked))
                                    scope.launch {
                                        runCatching { if (liked) Social.unlike(c.id) else Social.like(c.id) }
                                            .onFailure { likes = before }
                                    }
                                }.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(if (liked) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbUpOffAlt, "Membantu",
                                    Modifier.size(18.dp), tint = if (liked) Lime else Muted)
                                if (likeCount > 0) Text(" $likeCount", color = if (liked) Lime else Muted, fontSize = 13.sp)
                            }
                            TextButton(onClick = { replyTo = c }) { Text("Balas") }
                            if (count > 0) TextButton(onClick = { if (c.id in open) open.remove(c.id) else open.add(c.id) }) {
                                Text(if (c.id in open) "Sembunyikan" else "$count balasan")
                            }
                            if (c.userId == Social.userId) TextButton(onClick = {
                                task.run { Social.deleteComment(c.id); reload() }
                            }) { Text("Hapus") }
                        }
                    }
                }
            }
            task.message?.let { Text(it, color = Green) }
            replyTo?.let { TextButton(onClick = { replyTo = null }) { Text("Membalas ${it.name} · batal") } }
            OutlinedTextField(
                text, { text = it.take(500) }, Modifier.fillMaxWidth().padding(bottom = 8.dp),
                label = { Text(if (replyTo != null) "Tulis balasan" else "Tulis ulasan") }, maxLines = 3, shape = RoundedCornerShape(20.dp),
                trailingIcon = {
                    IconButton(enabled = !task.busy && text.isNotBlank(), onClick = {
                        task.run {
                            Social.comment(songId, text.trim(), replyTo?.id)
                            replyTo?.id?.let { if (it !in open) open.add(it) }
                            text = ""
                            replyTo = null
                            reload()
                        }
                    }) { Icon(Icons.Rounded.Send, "Kirim", tint = Lime) }
                }
            )
        }
    }
}

@Composable
private fun Scoreboard(board: Map<Int, Int>) {
    val total = board.values.sum()
    val average = if (total == 0) 0f else board.entries.sumOf { it.key * it.value }.toFloat() / total
    val shown by animateFloatAsState(average, tween(700), label = "average")
    val top = board.values.maxOrNull() ?: 1
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Star, null, Modifier.size(34.dp), tint = Gold)
            Text("%.1f".format(shown), color = Snow, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold)
            Text("$total penilai", color = Muted, fontSize = 12.sp)
        }
        Row(Modifier.weight(1f).padding(start = 18.dp), Arrangement.spacedBy(3.dp), Alignment.Bottom) {
            for (value in 1..10) {
                val height by animateFloatAsState(
                    (board[value] ?: 0).toFloat() / top.coerceAtLeast(1), spring(dampingRatio = .6f), label = "bar"
                )
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height((4 + 66 * height.coerceAtLeast(0f)).dp)
                        .clip(RoundedCornerShape(4.dp)).background(Gold))
                    Text("$value", color = Muted, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun Stars(score: Int, enabled: Boolean, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        for (value in 1..10) {
            val on = value <= score
            val scale by animateFloatAsState(if (on) 1.12f else 1f, spring(dampingRatio = .3f), label = "star")
            Icon(
                if (on) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Nilai $value",
                Modifier.weight(1f).height(34.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                    .clickable(enabled = enabled) { onPick(value) },
                tint = if (on) Gold else Muted
            )
        }
    }
}
