package com.nafwave.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.material3.Text as Raw // isi pesan tidak boleh ikut diterjemahkan

internal data class ChatItem(val id: Long, val mine: Boolean, val sender: String?, val body: String, val at: String)

private const val REPLY = "↩ "
private val emojis = listOf("❤️", "🔥", "😂", "👍", "😭", "🎵", "✨", "🙏")
private val nameColors = listOf(Color(0xFF8FE3FF), Color(0xFFFFB4A2), Color(0xFFD0B8FF), Color(0xFFFFE08A), Color(0xFF9CF0C0))

private fun date(at: String): Date? = runCatching {
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(at.take(19))
}.getOrNull()
private fun format(at: String, pattern: String) = date(at)?.let { SimpleDateFormat(pattern, Locale("id")).format(it) }.orEmpty()

private val urlRegex = Regex("https?://\\S+")
private fun plain(m: ChatItem) = if (m.body.startsWith(REPLY) && '\n' in m.body) m.body.substringAfter('\n') else m.body

/** Pesan yang hanya berisi 1-3 emoji tampil besar tanpa gelembung. */
private fun jumbo(b: String): Boolean {
    val t = b.trim()
    return t.isNotEmpty() && t.codePointCount(0, t.length) <= 3 && t.all { !it.isLetterOrDigit() && !it.isWhitespace() }
}

private fun dayLabel(at: String): String {
    val key = format(at, "yyyyMMdd")
    val f = SimpleDateFormat("yyyyMMdd", Locale.US)
    return when (key) {
        f.format(Date()) -> "Hari ini"
        f.format(Date(System.currentTimeMillis() - 86_400_000L)) -> "Kemarin"
        else -> format(at, "EEEE, d MMMM")
    }
}

/** Avatar bulat berisi inisial pengirim (obrolan grup dan ruang dengar). */
@Composable
private fun SenderAvatar(name: String) {
    val c = nameColors[(name.hashCode() and 0x7fffffff) % nameColors.size]
    Box(
        Modifier.padding(end = 6.dp, top = 2.dp).size(26.dp).clip(CircleShape).background(c.copy(.22f)).border(1.dp, c.copy(.6f), CircleShape),
        Alignment.Center
    ) { Raw(name.trim().take(1).uppercase(), color = c, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
}

/** Utas chat bersama untuk chat pribadi, grup, dan ruang dengar. */
@Composable
internal fun ChatThread(
    modifier: Modifier, items: List<ChatItem>, failed: Boolean, error: String?, busy: Boolean, limit: Int,
    onSend: (String, () -> Unit) -> Unit, onDelete: ((Long) -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    var text by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Long?>(null) }
    var reply by remember { mutableStateOf<String?>(null) }
    var unread by remember { mutableIntStateOf(0) }
    var stick by remember { mutableStateOf(true) }          // true selama pembaca ada di dasar utas
    var seen by remember { mutableIntStateOf(0) }
    val room = (limit - 100).coerceAtLeast(1)

    // Ingat apakah pembaca sedang di dasar: menggulir ke atas melepas, kembali ke dasar menempel lagi.
    LaunchedEffect(state) {
        snapshotFlow { state.canScrollForward }.collect { fwd ->
            if (!fwd) { stick = true; unread = 0 } else if (state.isScrollInProgress) stick = false
        }
    }
    // Pesan baru: ikut turun hanya bila menempel di dasar atau pesan itu milikku; selain itu hitung sebagai belum dibaca.
    LaunchedEffect(items.lastOrNull()?.id) {
        val last = items.lastOrNull() ?: return@LaunchedEffect
        val firstLoad = seen == 0
        val added = items.size - seen
        seen = items.size
        when {
            firstLoad -> state.scrollToItem(items.lastIndex)
            last.mine || stick -> state.animateScrollToItem(items.lastIndex)
            added > 0 -> unread += added
        }
    }

    fun submit(body: String, done: () -> Unit) {
        val quote = reply?.let { "$REPLY$it\n" }.orEmpty()
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSend((quote + body).take(limit)) { reply = null; done() }
    }

    Column(modifier) {
        if (failed) Text("Gagal memuat pesan. Mencoba lagi...", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (items.isEmpty() && !failed) NafEmptyState("Belum ada pesan. Sapa duluan 👋", Modifier.align(Alignment.Center), icon = NafIcons.Chat)
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), state = state, contentPadding = PaddingValues(bottom = 10.dp)) {
                itemsIndexed(items, key = { _, m -> m.id }) { i, m ->
                    val prev = items.getOrNull(i - 1)
                    val next = items.getOrNull(i + 1)
                    val day = dayLabel(m.at)
                    val newDay = m.at.isNotEmpty() && (prev == null || dayLabel(prev.at) != day)
                    val head = newDay || prev == null || prev.mine != m.mine || prev.sender != m.sender
                    val tail = next == null || next.mine != m.mine || next.sender != m.sender || dayLabel(next.at) != day
                    val quoted = if (m.body.startsWith(REPLY) && '\n' in m.body) m.body.substringBefore('\n').removePrefix(REPLY) else null
                    val body = plain(m)
                    val link = urlRegex.find(body)?.value
                    val big = jumbo(body)
                    val fg = if (m.mine) Ink else Snow
                    val isSel = selected == m.id
                    Column(
                        Modifier.fillMaxWidth().padding(top = if (head) 10.dp else 3.dp),
                        horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start
                    ) {
                        if (newDay) Text(day, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally)
                            .padding(vertical = 8.dp).clip(CircleShape).background(Color.White.copy(.08f)).padding(horizontal = 12.dp, vertical = 4.dp))
                        Row(verticalAlignment = Alignment.Top) {
                            if (!m.mine && m.sender != null) { if (head) SenderAvatar(m.sender) else Spacer(Modifier.width(32.dp)) }
                            Column(horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
                                if (head && !m.mine && m.sender != null) Raw(m.sender, color = nameColors[(m.sender.hashCode() and 0x7fffffff) % nameColors.size],
                                    fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, bottom = 2.dp))
                                val corner = if (head) 20.dp else 8.dp
                                val shape = RoundedCornerShape(if (m.mine) 20.dp else corner, if (m.mine) corner else 20.dp, if (tail && m.mine) 6.dp else 20.dp, if (tail && !m.mine) 6.dp else 20.dp)
                                val tap = Modifier.pointerInput(m.id) {
                                    detectTapGestures(
                                        onLongPress = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); selected = m.id },
                                        onTap = { selected = if (selected == m.id) null else m.id }
                                    )
                                }
                                if (big) {
                                    Column(Modifier.then(tap).padding(horizontal = 6.dp), horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
                                        Raw(body.trim(), fontSize = 40.sp)
                                        if (tail) Raw(format(m.at, "HH:mm"), color = Muted, fontSize = 10.sp)
                                    }
                                } else Column(
                                    Modifier.widthIn(max = 290.dp).clip(shape)
                                        .background(if (m.mine) Brush.verticalGradient(listOf(Lime, lerp(Lime, Green, .28f))) else Brush.verticalGradient(listOf(Color.White.copy(.13f), Color.White.copy(.08f))))
                                        .then(if (isSel) Modifier.border(1.5.dp, Green.copy(.85f), shape) else Modifier)
                                        .then(tap).padding(horizontal = 13.dp, vertical = 8.dp)
                                ) {
                                    if (quoted != null) Row(
                                        Modifier.padding(bottom = 5.dp).clip(RoundedCornerShape(8.dp)).background(fg.copy(.10f))
                                            .pointerInput(quoted) {
                                                detectTapGestures {
                                                    val snip = quoted.substringAfter(": ", quoted)
                                                    val at = items.indexOfFirst { o -> o.id != m.id && plain(o).replace('\n', ' ').startsWith(snip) }
                                                    if (at >= 0) scope.launch { state.animateScrollToItem(at) }
                                                }
                                            }
                                    ) {
                                        Box(Modifier.width(3.dp).height(30.dp).background(if (m.mine) Ink.copy(.55f) else Green))
                                        Raw(quoted, color = fg.copy(.8f), fontSize = 12.sp, maxLines = 2, modifier = Modifier.padding(8.dp, 4.dp))
                                    }
                                    Raw(body, color = fg, fontSize = 15.sp)
                                    Raw(format(m.at, "HH:mm"), color = fg.copy(.6f), fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
                                }
                                AnimatedVisibility(isSel, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Chip("Balas") { reply = "${if (m.mine) "Kamu" else m.sender ?: "Teman"}: ${body.replace('\n', ' ').take(60)}"; selected = null }
                                        Chip("Salin") {
                                            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                                                .setPrimaryClip(ClipData.newPlainText("Pesan", body))
                                            android.widget.Toast.makeText(context, com.nafwave.app.playback.Tr.t("Pesan disalin"), android.widget.Toast.LENGTH_SHORT).show()
                                            selected = null
                                        }
                                        Chip("Bagikan") {
                                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            selected = null
                                        }
                                        if (link != null) Chip("Buka tautan") {
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                            selected = null
                                        }
                                        if (m.mine && onDelete != null) Chip("Hapus") { onDelete(m.id); selected = null }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(state.canScrollForward, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                Chip(if (unread > 0) "↓ $unread pesan baru" else "↓ Terbaru", on = unread > 0) {
                    scope.launch { state.animateScrollToItem(items.lastIndex.coerceAtLeast(0)) }
                }
            }
        }
        error?.let { Text(it, color = Green, modifier = Modifier.padding(horizontal = 16.dp)) }
        AnimatedVisibility(reply != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(.07f)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(3.dp).height(34.dp).background(Green))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("Membalas", color = Green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Raw(reply.orEmpty(), color = Muted, fontSize = 12.sp, maxLines = 1)
                }
                Chip("✕", Modifier.padding(end = 6.dp)) { reply = null }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            emojis.forEach { e -> Chip(e) { if (!busy) submit(e) {} } }
        }
        GlassField(
            text, { text = it.take(room) }, "Tulis pesan", Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
            singleLine = false, maxLines = 4,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (room - text.length <= 60) Raw("${room - text.length}", color = if (room - text.length <= 15) Amber else Muted, fontSize = 11.sp, modifier = Modifier.padding(end = 6.dp))
                    NafButton("Kirim", Modifier.padding(end = 6.dp), primary = text.isNotBlank(), enabled = !busy && text.isNotBlank()) { submit(text.trim()) { text = "" } }
                }
            }
        )
    }
}

@Composable
internal fun Chip(label: String, modifier: Modifier = Modifier, on: Boolean = false, onClick: () -> Unit) {
    Text(label, color = if (on) Ink else Snow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = modifier.bounceClick(onClick = onClick).clip(CircleShape)
            .background(if (on) Lime else Color(0xE6222833)).padding(horizontal = 14.dp, vertical = 7.dp))
}
