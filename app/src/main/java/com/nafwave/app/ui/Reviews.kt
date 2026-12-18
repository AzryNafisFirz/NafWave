package com.nafwave.app.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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

internal val Gold = Color(0xFFF5C518)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewsSheet(key: String, onClose: () -> Unit) {
    NafSheet("Ulasan", onClose) {
        Box(Modifier.fillMaxHeight(.85f)) { CommentsView(key) }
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
    if (Social.userId == null) return LoginPrompt()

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
        var editing by remember { mutableStateOf<Comment?>(null) }
        var onlyMine by remember { mutableStateOf(false) }
        var find by remember { mutableStateOf("") }
        val context = androidx.compose.ui.platform.LocalContext.current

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
        // Saat menyaring atau mencari, hasil tampil rata tanpa susunan balasan.
        val visible = if (!onlyMine && find.isBlank()) ordered else comments
            .filter { (!onlyMine || it.userId == Social.userId) && (find.isBlank() || it.body.contains(find, true) || it.name.contains(find, true)) }
            .sortedByDescending { it.id }.map { it to 0 }

        Column(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.weight(1f)) {
                item { Scoreboard(board) }
                item { AspectPanel(songId) }
                item {
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            score?.let { "Nilaimu: $it/10 · ${ratingWords.getOrElse(it) { "" }}" } ?: "Ketuk bintang untuk menilai",
                            Modifier.weight(1f), color = Muted, fontSize = 13.sp
                        )
                        if (score != null) NafMini("Hapus nilai", accent = Coral, enabled = !task.busy) {
                            score = null
                            task.run { Social.unrate(songId); reload() }
                        }
                    }
                    Stars(score ?: 0, !task.busy) { value ->
                        score = value
                        task.run {
                            if (playlistId != null) Social.ratePlaylist(playlistId, value) else Social.rate(songId, value)
                            reload()
                        }
                    }
                }
                if (comments.isEmpty() && !task.busy) item {
                    NafEmptyState("Belum ada ulasan. Jadi yang pertama!", icon = NafIcons.Star)
                }
                if (comments.size > 1) item {
                    Text("${comments.size} ulasan", color = Snow, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
                    GlassField(find, { find = it.take(40) }, "Cari di ulasan", Modifier.padding(vertical = 8.dp))
                    Chip("Ulasanku", Modifier.padding(bottom = 6.dp), on = onlyMine) { onlyMine = !onlyMine }
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Sort.entries.forEach { NafTab(it.label, sort == it, Blue) { sort = it } }
                    }
                }
                items(visible, key = { it.first.id }) { (c, depth) ->
                    val (likeCount, liked) = likes[c.id] ?: (0 to false)
                    val count = total(c)
                    Column(
                        Modifier.fillMaxWidth().padding(start = (minOf(depth, 3) * 18).dp, top = 8.dp)
                            .nafPanel(18.dp, Blue, .45f)
                            .animateContentSize().padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Green, Blue))), Alignment.Center) {
                                Text(c.name.take(1).uppercase(), color = Ink, fontWeight = FontWeight.Bold)
                            }
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text(c.name, color = Snow, fontWeight = FontWeight.Bold)
                                Text(timeAgo(c.at) + if (c.edited) " · diedit" else "", color = Muted, fontSize = 11.sp)
                            }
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
                                Icon(if (liked) NafIcons.ThumbUp else NafIcons.ThumbUpOffAlt, "Membantu",
                                    Modifier.size(18.dp), tint = if (liked) Green else Muted)
                                if (likeCount > 0) Text(" $likeCount", color = if (liked) Green else Muted, fontSize = 13.sp)
                            }
                            NafMini("Balas") { editing = null; replyTo = c }
                            if (count > 0) NafMini(if (c.id in open) "Sembunyikan" else "$count balasan", accent = Blue) {
                                if (c.id in open) open.remove(c.id) else open.add(c.id)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip("Salin") {
                                (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                                    .setPrimaryClip(android.content.ClipData.newPlainText("Ulasan", c.body))
                            }
                            if (c.userId == Social.userId) {
                                Chip("Edit") { replyTo = null; editing = c; text = c.body }
                                Chip("Hapus") { task.run { Social.deleteComment(c.id); reload() } }
                            }
                        }
                    }
                }
            }
            task.message?.let { Text(it, color = Green) }
            replyTo?.let { NafMini("Membalas ${it.name} · batal") { replyTo = null } }
            editing?.let { NafMini("Mengedit ulasan · batal") { editing = null; text = "" } }
            if (replyTo == null && editing == null && text.isEmpty()) Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Lagunya enak banget 🔥", "Liriknya ngena 🥲", "Masuk playlist!", "Vokalnya juara ✨").forEach { q -> Chip(q) { text = q } }
            }
            GlassField(
                text, { text = it.take(500) }, if (replyTo != null) "Tulis balasan" else "Tulis ulasan", Modifier.padding(bottom = 8.dp),
                singleLine = false, maxLines = 3,
                trailing = {
                    IconButton(enabled = !task.busy && text.isNotBlank(), onClick = {
                        task.run {
                            val edit = editing
                            if (edit != null) Social.editComment(edit.id, text.trim()) else Social.comment(songId, text.trim(), replyTo?.id)
                            editing = null
                            replyTo?.id?.let { if (it !in open) open.add(it) }
                            text = ""
                            replyTo = null
                            reload()
                        }
                    }) { Icon(NafIcons.Send, "Kirim", tint = Green) }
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
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).nafPanel(24.dp, Gold, .8f).padding(16.dp), verticalAlignment = Alignment.Bottom) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(NafIcons.Star, null, Modifier.size(34.dp), tint = Gold)
            Text("%.1f".format(shown), color = Snow, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold)
            Text("$total penilai", color = Muted, fontSize = 13.sp)
        }
        Row(Modifier.weight(1f).padding(start = 18.dp), Arrangement.spacedBy(3.dp), Alignment.Bottom) {
            for (value in 1..10) {
                val height by animateFloatAsState(
                    (board[value] ?: 0).toFloat() / top.coerceAtLeast(1), spring(dampingRatio = .6f), label = "bar"
                )
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height((4 + 66 * height.coerceAtLeast(0f)).dp)
                        .clip(RoundedCornerShape(4.dp)).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Gold, Color(0xFFDB7F8F)))))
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
                if (on) NafIcons.Star else NafIcons.StarBorder, "Nilai $value",
                Modifier.weight(1f).height(34.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                    .clickable(enabled = enabled) { onPick(value) },
                tint = if (on) Gold else Muted
            )
        }
    }
}
