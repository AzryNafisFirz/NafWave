package com.nafwave.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Comment
import com.nafwave.app.playback.Social
import kotlinx.coroutines.launch

internal val Gold = Color(0xFFF5C518)
private val CardFill = Color(0xFF121826)
private val FieldFill = Color(0xFF161C29)
private val RaisedFill = Color(0xFF1B2230)
private const val ROOM = 500

/** Permukaan datar gelap dengan garis tipis: dasar semua kartu di sistem ulasan. */
internal fun Modifier.reviewCard(corner: Dp = 22.dp): Modifier {
    val shape = RoundedCornerShape(corner)
    return this.clip(shape).background(CardFill).border(1.dp, Color.White.copy(.08f), shape)
}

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
        var searching by remember { mutableStateOf(false) }
        var confirmDelete by remember { mutableStateOf<Comment?>(null) }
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
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
                item { Summary(board, score) }
                item {
                    MyRating(
                        score, task.busy,
                        onPick = { value ->
                            score = value
                            task.run {
                                if (playlistId != null) Social.ratePlaylist(playlistId, value) else Social.rate(songId, value)
                                reload()
                            }
                        },
                        onClear = {
                            score = null
                            task.run { Social.unrate(songId); reload() }
                        }
                    )
                }
                item { AspectPanel(songId) }
                if (comments.isEmpty() && !task.busy) item {
                    NafEmptyState("Belum ada ulasan. Jadi yang pertama!", icon = NafIcons.Star)
                }
                if (comments.size > 1) item {
                    Column(Modifier.padding(top = 20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${comments.size} ulasan", color = Snow, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                            Box(
                                Modifier.size(38.dp).jelly(19.dp, onClick = { searching = !searching; if (!searching) find = "" })
                                    .clip(CircleShape).background(if (searching) Green.copy(.20f) else Color.White.copy(.08f)),
                                Alignment.Center
                            ) { Icon(NafIcons.Search, "Cari", Modifier.size(19.dp), tint = if (searching) Green else Snow) }
                        }
                        AnimatedVisibility(searching) {
                            GlassField(find, { find = it.take(40) }, "Cari di ulasan", Modifier.padding(top = 10.dp))
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Sort.entries.forEach { NafTab(it.label, sort == it, Blue) { sort = it } }
                            NafTab("Ulasanku", onlyMine, Green) { onlyMine = !onlyMine }
                        }
                    }
                }
                items(visible, key = { it.first.id }) { (c, depth) ->
                    val (likeCount, liked) = likes[c.id] ?: (0 to false)
                    CommentRow(
                        c, depth, likeCount, liked, total(c), c.id in open, authors[c.userId], c.userId == Social.userId,
                        onLike = {
                            // Optimistis: tampilan berubah dulu, server menyusul; gagal = kembali seperti semula.
                            val before = likes
                            likes = likes + (c.id to ((likeCount + if (liked) -1 else 1).coerceAtLeast(0) to !liked))
                            scope.launch {
                                runCatching { if (liked) Social.unlike(c.id) else Social.like(c.id) }
                                    .onFailure { likes = before }
                            }
                        },
                        onReply = { editing = null; replyTo = c },
                        onToggle = { if (c.id in open) open.remove(c.id) else open.add(c.id) },
                        onCopy = {
                            (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                                .setPrimaryClip(android.content.ClipData.newPlainText("Ulasan", c.body))
                        },
                        onEdit = { replyTo = null; editing = c; text = c.body },
                        onDelete = { confirmDelete = c },
                        modifier = Modifier.animateItem()
                    )
                }
            }

            task.message?.let { Text(it, color = Amber, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp)) }

            val banner = editing?.let { "Mengedit ulasan" to it.body } ?: replyTo?.let { "Membalas ${it.name}" to it.body }
            Column(Modifier.fillMaxWidth().animateContentSize()) {
                if (banner != null) Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(16.dp)).background(FieldFill)
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(3.dp).height(30.dp).clip(CircleShape).background(Green))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(banner.first, color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(banner.second.replace('\n', ' '), color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).clickable {
                            if (editing != null) text = ""
                            editing = null; replyTo = null
                        },
                        Alignment.Center
                    ) { Icon(NafIcons.Close, "Batal", Modifier.size(18.dp), tint = Muted) }
                }
                if (replyTo == null && editing == null && text.isEmpty()) Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Lagunya enak banget 🔥", "Liriknya ngena 🥲", "Masuk playlist!", "Vokalnya juara ✨").forEach { q -> Chip(q) { text = q } }
                }
            }
            ReviewComposer(
                text, { text = it.take(ROOM) }, if (replyTo != null) "Tulis balasan" else "Tulis ulasan",
                busy = task.busy,
                onSend = {
                    task.run {
                        val edit = editing
                        if (edit != null) Social.editComment(edit.id, text.trim()) else Social.comment(songId, text.trim(), replyTo?.id)
                        editing = null
                        replyTo?.id?.let { if (it !in open) open.add(it) }
                        text = ""
                        replyTo = null
                        reload()
                    }
                }
            )
        }

        confirmDelete?.let { target ->
            GlassDialog({ confirmDelete = null }) {
                DialogTitle("Hapus ulasan?")
                Text("Ulasan ini akan dihapus permanen.", color = Muted, fontSize = 14.sp)
                DialogActions {
                    GlassButton("Batal", accent = Blue) { confirmDelete = null }
                    GlassButton("Hapus", accent = Coral) {
                        confirmDelete = null
                        task.run { Social.deleteComment(target.id); reload() }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Ringkasan skor
// ---------------------------------------------------------------------------------------------

@Composable
private fun Summary(board: Map<Int, Int>, mine: Int?) {
    val total = board.values.sum()
    val average = if (total == 0) 0f else board.entries.sumOf { it.key * it.value }.toFloat() / total
    val shown by animateFloatAsState(average, tween(700), label = "average")
    val top = (board.values.maxOrNull() ?: 1).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).reviewCard(24.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(92.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (total == 0) "–" else "%.1f".format(shown), color = Snow, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold)
            Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                repeat(5) { i ->
                    Icon(NafIcons.Star, null, Modifier.size(14.dp), tint = if (total > 0 && i < Math.round(shown / 2f)) Gold else Color.White.copy(.18f))
                }
            }
            Text("$total penilai", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
        }
        Row(
            Modifier.weight(1f).height(84.dp).padding(start = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom
        ) {
            for (value in 1..10) {
                val frac by animateFloatAsState(
                    (board[value] ?: 0).toFloat() / top, spring(dampingRatio = .7f, stiffness = Spring.StiffnessLow), label = "bar"
                )
                val isMine = mine == value
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Box(
                        Modifier.fillMaxWidth().height((3 + 56 * frac.coerceIn(0f, 1f)).dp)
                            .clip(RoundedCornerShape(50)).background(if (isMine) Gold else Gold.copy(.34f))
                    )
                    Text("$value", color = if (isMine) Gold else Muted, fontSize = 10.sp, fontWeight = if (isMine) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Nilaimu: ketuk atau geser untuk memilih
// ---------------------------------------------------------------------------------------------

@Composable
private fun MyRating(score: Int?, busy: Boolean, onPick: (Int) -> Unit, onClear: () -> Unit) {
    var preview by remember { mutableIntStateOf(0) }
    val shown = if (preview > 0) preview else score ?: 0
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).reviewCard(22.dp).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Nilaimu", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Crossfade(shown, label = "ratingWord") { v ->
                    if (v == 0) Text("Geser atau ketuk bintang untuk menilai", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                    else Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.Bottom) {
                        Text("$v/10", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        Text(ratingWords.getOrElse(v) { "" }, color = Snow, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp, bottom = 2.dp))
                    }
                }
            }
            if (score != null && preview == 0) NafMini("Hapus nilai", accent = Coral, enabled = !busy, onClick = onClear)
        }
        StarInput(shown, !busy, onPreview = { preview = it }, onPick = onPick)
    }
}

@Composable
private fun StarInput(shown: Int, enabled: Boolean, onPreview: (Int) -> Unit, onPick: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    var width by remember { mutableIntStateOf(1) }
    var last by remember { mutableIntStateOf(0) }
    fun at(x: Float) = ((x / width) * 10).toInt().plus(1).coerceIn(1, 10)
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp)
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPick(at(it.x))
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { last = at(it.x); onPreview(last) },
                    onDragEnd = { val v = last; last = 0; onPreview(0); if (v > 0) onPick(v) },
                    onDragCancel = { last = 0; onPreview(0) },
                    onHorizontalDrag = { change, _ ->
                        val v = at(change.position.x)
                        if (v != last) {
                            last = v
                            onPreview(v)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                )
            }
    ) {
        for (value in 1..10) {
            val on = value <= shown
            val scale by animateFloatAsState(if (on) 1.12f else .94f, spring(dampingRatio = .45f, stiffness = Spring.StiffnessMedium), label = "star")
            val tint by animateColorAsState(if (on) Gold else Color.White.copy(.16f), tween(160), label = "starTint")
            Icon(
                NafIcons.Star, "Nilai $value",
                Modifier.weight(1f).height(32.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                tint = tint
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Satu ulasan atau balasan
// ---------------------------------------------------------------------------------------------

@Composable
private fun CommentRow(
    c: Comment, depth: Int, likeCount: Int, liked: Boolean, replies: Int, expanded: Boolean, score: Int?, mine: Boolean,
    onLike: () -> Unit, onReply: () -> Unit, onToggle: () -> Unit, onCopy: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menu by remember { mutableStateOf(false) }
    val small = depth > 0
    val indent = (minOf(depth, 3) * 16).dp
    Row(
        modifier.fillMaxWidth()
            .drawBehind {
                if (small) drawRoundRect(
                    Color.White.copy(.09f), Offset(indent.toPx(), 14.dp.toPx()),
                    Size(2.dp.toPx(), size.height - 14.dp.toPx()), CornerRadius(1.dp.toPx())
                )
            }
            .padding(start = if (small) indent + 12.dp else indent, top = 14.dp)
    ) {
        Avatar(c.name, if (small) 28.dp else 36.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, color = Snow, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (mine) Text(
                            "Kamu", color = Green, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 6.dp).clip(CircleShape).background(Green.copy(.14f)).padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                        if (score != null) Row(
                            Modifier.padding(start = 6.dp).clip(CircleShape).background(Gold.copy(.14f)).padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(NafIcons.Star, null, Modifier.size(11.dp), tint = Gold)
                            Text("$score", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp))
                        }
                    }
                    Text(timeAgo(c.at) + if (c.edited) " · diedit" else "", color = Muted.copy(.85f), fontSize = 11.sp)
                }
                Box {
                    Box(Modifier.size(32.dp).clip(CircleShape).clickable { menu = true }, Alignment.Center) {
                        Icon(NafIcons.MoreVert, "Opsi", Modifier.size(18.dp), tint = Muted)
                    }
                    NafMenu(
                        menu, { menu = false },
                        buildList {
                            add(NafMenuItem("Salin", NafIcons.Copy) { onCopy() })
                            if (mine) {
                                add(NafMenuItem("Edit", NafIcons.Edit) { onEdit() })
                                add(NafMenuItem("Hapus", NafIcons.Delete, danger = true) { onDelete() })
                            }
                        }
                    )
                }
            }
            Text(c.body, color = Snow, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val pop by animateFloatAsState(if (liked) 1.18f else 1f, spring(dampingRatio = .35f, stiffness = Spring.StiffnessMedium), label = "likePop")
                Row(
                    Modifier.bounceClick(onClick = onLike).clip(CircleShape).padding(end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (liked) NafIcons.ThumbUp else NafIcons.ThumbUpOffAlt, "Membantu",
                        Modifier.size(18.dp).graphicsLayer { scaleX = pop; scaleY = pop }, tint = if (liked) Green else Muted
                    )
                    if (likeCount > 0) Text("$likeCount", color = if (liked) Green else Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 5.dp))
                }
                Text(
                    "Balas", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.bounceClick(onClick = onReply).clip(CircleShape).padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            if (replies > 0) {
                val turn by animateFloatAsState(if (expanded) 180f else 0f, spring(dampingRatio = .8f), label = "chev")
                Row(
                    Modifier.bounceClick(onClick = onToggle).clip(CircleShape).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(22.dp).height(1.5.dp).background(Color.White.copy(.25f)))
                    Text(
                        if (expanded) "Sembunyikan balasan" else "Lihat $replies balasan",
                        color = Blue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp)
                    )
                    Icon(NafIcons.KeyboardArrowDown, null, Modifier.padding(start = 2.dp).size(18.dp).graphicsLayer { rotationZ = turn }, tint = Blue)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Kolom tulis
// ---------------------------------------------------------------------------------------------

@Composable
private fun ReviewComposer(text: String, onText: (String) -> Unit, hint: String, busy: Boolean, onSend: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val edge by animateColorAsState(if (focused) Green.copy(.8f) else Color.White.copy(.10f), label = "reviewEdge")
    val ready = text.isNotBlank() && !busy
    val left = ROOM - text.length
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(FieldFill)
                .border(1.dp, edge, RoundedCornerShape(24.dp)).padding(start = 16.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = text, onValueChange = onText, maxLines = 4,
                textStyle = LocalTextStyle.current.merge(TextStyle(color = Snow, fontSize = 15.sp)),
                cursorBrush = SolidColor(Green),
                modifier = Modifier.weight(1f).padding(vertical = 13.dp).onFocusChanged { focused = it.isFocused },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) Text(hint, color = Muted.copy(.75f), fontSize = 15.sp)
                        inner()
                    }
                }
            )
            if (left <= 80) Text("$left", color = if (left <= 20) Amber else Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
        }
        val fill by animateFloatAsState(if (ready) 1f else 0f, spring(.6f, 500f), label = "reviewSend")
        Box(
            Modifier.size(46.dp).graphicsLayer { scaleX = .92f + .08f * fill; scaleY = .92f + .08f * fill }
                .jelly(23.dp, ready, onClick = onSend).clip(CircleShape)
                .background(if (ready) Brush.linearGradient(listOf(Green, lerp(Green, Blue, .55f))) else Brush.linearGradient(listOf(RaisedFill, RaisedFill)))
                .border(1.dp, Color.White.copy(if (ready) .35f else .08f), CircleShape),
            Alignment.Center
        ) { Icon(NafIcons.Send, "Kirim", Modifier.size(21.dp), tint = if (ready) Ink else Muted.copy(.6f)) }
    }
}
