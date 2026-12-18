package com.nafwave.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt
import androidx.compose.material3.Text as Raw // isi pesan tidak boleh ikut diterjemahkan

internal data class ChatItem(val id: Long, val mine: Boolean, val sender: String?, val body: String, val at: String)

private const val REPLY = "↩ "
private val reactions = listOf("❤️", "🔥", "😂", "👍", "😭", "🎵", "✨", "🙏")
private val pickerEmojis = reactions + listOf("😍", "😎", "🤝", "💯", "🎧", "🥹", "😅", "🎶")
private val nameColors = listOf(Color(0xFF8FE3FF), Color(0xFFFFB4A2), Color(0xFFD0B8FF), Color(0xFFFFE08A), Color(0xFF9CF0C0))
private val Danger = Color(0xFFFF8E8E)
private val BubbleOther = Color(0xFF161C29)
private val Raised = Color(0xFF1B2230)

private fun senderColor(name: String) = nameColors[(name.hashCode() and 0x7fffffff) % nameColors.size]

private fun date(at: String): Date? = runCatching {
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(at.take(19))
}.getOrNull()
private fun format(at: String, pattern: String) = date(at)?.let { SimpleDateFormat(pattern, Locale("id")).format(it) }.orEmpty()

private val urlRegex = Regex("https?://\\S+")
private fun plain(m: ChatItem) = if (m.body.startsWith(REPLY) && '\n' in m.body) m.body.substringAfter('\n') else m.body
private fun quoteOf(m: ChatItem) = "${if (m.mine) "Kamu" else m.sender ?: "Teman"}: ${plain(m).replace('\n', ' ').take(60)}"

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

// ---------------------------------------------------------------------------------------------
// Header percakapan
// ---------------------------------------------------------------------------------------------

/** Header percakapan: kembali, avatar, nama, keterangan. [onClick] membuka info (grup). */
@Composable
internal fun ChatHeader(
    title: String, subtitle: String?, onBack: () -> Unit, onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xCC0B0F18))
            .drawBehind { drawLine(Color.White.copy(.08f), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(start = 6.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).jelly(21.dp, onClick = onBack), Alignment.Center) {
            Icon(NafIcons.ArrowBack, "Kembali", tint = Snow)
        }
        Row(
            Modifier.weight(1f).then(if (onClick != null) Modifier.jelly(16.dp, onClick = onClick) else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(title, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Raw(title, color = Snow, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing()
    }
}

// ---------------------------------------------------------------------------------------------
// Utas pesan
// ---------------------------------------------------------------------------------------------

/** Utas chat bersama untuk chat pribadi, grup, dan ruang dengar. */
@Composable
internal fun ChatThread(
    modifier: Modifier, items: List<ChatItem>, failed: Boolean, error: String?, busy: Boolean, limit: Int,
    onSend: (String, () -> Unit) -> Unit, onDelete: ((Long) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    var text by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Long?>(null) }
    var reply by remember { mutableStateOf<String?>(null) }
    var unread by remember { mutableIntStateOf(0) }
    var stick by remember { mutableStateOf(true) }          // true selama pembaca ada di dasar utas
    var seen by remember { mutableIntStateOf(0) }
    var emojiOpen by remember { mutableStateOf(false) }
    val room = (limit - 100).coerceAtLeast(1)
    val days = remember(items) { items.map { dayLabel(it.at) } }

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

    fun submit(body: String, quote: String? = reply, done: () -> Unit) {
        val q = quote?.let { "$REPLY$it\n" }.orEmpty()
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSend((q + body).take(limit)) { reply = null; done() }
    }

    Column(modifier) {
        AnimatedVisibility(failed) {
            Raw(
                com.nafwave.app.playback.Tr.t("Gagal memuat pesan. Mencoba lagi..."), color = Amber, fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().background(Amber.copy(.10f)).padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (items.isEmpty() && !failed) NafEmptyState("Belum ada pesan. Sapa duluan 👋", Modifier.align(Alignment.Center), icon = NafIcons.Chat)
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 10.dp), state = state, contentPadding = PaddingValues(top = 6.dp, bottom = 10.dp)) {
                itemsIndexed(items, key = { _, m -> m.id }) { i, m ->
                    val prev = items.getOrNull(i - 1)
                    val next = items.getOrNull(i + 1)
                    val day = days.getOrElse(i) { "" }
                    val newDay = m.at.isNotEmpty() && (prev == null || days.getOrElse(i - 1) { "" } != day)
                    val head = newDay || prev == null || prev.mine != m.mine || prev.sender != m.sender
                    val tail = next == null || next.mine != m.mine || next.sender != m.sender || days.getOrElse(i + 1) { "" } != day
                    Column(Modifier.animateItem().fillMaxWidth().padding(top = if (head) 10.dp else 2.dp)) {
                        if (newDay) Text(
                            day, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp).clip(CircleShape)
                                .background(Color.White.copy(.07f)).padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        MessageRow(
                            m, head, tail, selected == m.id,
                            onToggle = { selected = if (selected == m.id) null else m.id },
                            onSelect = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); selected = m.id },
                            onReply = { reply = quoteOf(m); selected = null },
                            onReact = { e -> if (!busy) submit(e, quoteOf(m)) {}; selected = null },
                            onJump = { snip ->
                                val at = items.indexOfFirst { o -> o.id != m.id && plain(o).replace('\n', ' ').startsWith(snip) }
                                if (at >= 0) scope.launch { state.animateScrollToItem(at) }
                            },
                            onDelete = if (m.mine && onDelete != null) ({ onDelete(m.id); selected = null }) else null,
                            onDone = { selected = null }
                        )
                    }
                }
            }
            // Bukan AnimatedVisibility: di dalam Box yang berada di Column, Kotlin salah memilih versi ColumnScope.
            val jump by animateFloatAsState(if (state.canScrollForward) 1f else 0f, spring(.8f, 500f), label = "jumpToLatest")
            if (jump > .01f) {
                val p = jump.coerceIn(0f, 1f)
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
                        .graphicsLayer { alpha = p; scaleX = .8f + .2f * p; scaleY = .8f + .2f * p }
                        .jelly(20.dp) { scope.launch { state.animateScrollToItem(items.lastIndex.coerceAtLeast(0)) } }
                        .clip(CircleShape).background(if (unread > 0) Brush.linearGradient(listOf(Green, lerp(Green, Blue, .55f))) else Brush.linearGradient(listOf(Raised, Raised)))
                        .border(1.dp, Color.White.copy(.14f), CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(NafIcons.KeyboardArrowDown, null, Modifier.size(16.dp), tint = if (unread > 0) Ink else Snow)
                    Text(
                        if (unread > 0) "$unread pesan baru" else "Terbaru", color = if (unread > 0) Ink else Snow,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }
        }
        error?.let { Text(it, color = Amber, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) }
        AnimatedVisibility(reply != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(Raised),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(3.dp).height(40.dp).background(Green))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    val q = reply.orEmpty()
                    Raw(q.substringBefore(": ", "").ifEmpty { com.nafwave.app.playback.Tr.t("Membalas") }, color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Raw(q.substringAfter(": ", q), color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.padding(end = 6.dp).size(34.dp).jelly(17.dp) { reply = null }, Alignment.Center) {
                    Icon(NafIcons.Close, "Batal", Modifier.size(18.dp), tint = Muted)
                }
            }
        }
        AnimatedVisibility(emojiOpen, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                pickerEmojis.forEach { e ->
                    Raw(e, fontSize = 26.sp, modifier = Modifier.jelly(16.dp) { if (text.length + e.length <= room) text += e }.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }
        Composer(
            text, { text = it.take(room) }, room, busy, emojiOpen, { emojiOpen = !emojiOpen },
            onSend = { submit(text.trim()) { text = "" } }
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Satu baris pesan
// ---------------------------------------------------------------------------------------------

@Composable
private fun MessageRow(
    m: ChatItem, head: Boolean, tail: Boolean, selected: Boolean,
    onToggle: () -> Unit, onSelect: () -> Unit, onReply: () -> Unit, onReact: (String) -> Unit,
    onJump: (String) -> Unit, onDelete: (() -> Unit)?, onDone: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val group = !m.mine && m.sender != null
    val quoted = if (m.body.startsWith(REPLY) && '\n' in m.body) m.body.substringBefore('\n').removePrefix(REPLY) else null
    val body = plain(m)
    val link = urlRegex.find(body)?.value
    val big = jumbo(body)
    val fg = if (m.mine) Ink else Snow
    val big20 = 20.dp
    val small = 6.dp
    val shape = if (m.mine) RoundedCornerShape(big20, if (head) big20 else small, if (tail) 4.dp else small, big20)
    else RoundedCornerShape(if (head) big20 else small, big20, big20, if (tail) 4.dp else small)

    val swipe = remember(m.id) { Animatable(0f) }
    val trigger = with(LocalDensity.current) { 56.dp.toPx() }

    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(30.dp)
                .graphicsLayer {
                    val p = (swipe.value / trigger).coerceIn(0f, 1f)
                    alpha = p; scaleX = .6f + .4f * p; scaleY = .6f + .4f * p
                }
                .clip(CircleShape).background(Color.White.copy(.12f)),
            Alignment.Center
        ) { Icon(NafIcons.Reply, null, Modifier.size(16.dp), tint = Snow) }

        Row(
            Modifier.fillMaxWidth().offset { IntOffset(swipe.value.roundToInt(), 0) }
                .pointerInput(m.id) {
                    var crossed = false
                    detectHorizontalDragGestures(
                        onDragStart = { crossed = false },
                        onDragEnd = {
                            if (swipe.value >= trigger) onReply()
                            scope.launch { swipe.animateTo(0f, spring(.7f, 420f)) }
                        },
                        onDragCancel = { scope.launch { swipe.animateTo(0f, spring(.7f, 420f)) } }
                    ) { change, dx ->
                        change.consume()
                        val next = (swipe.value + dx * .55f).coerceIn(0f, trigger * 1.3f)
                        if (!crossed && next >= trigger) { crossed = true; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                        if (crossed && next < trigger * .8f) crossed = false
                        scope.launch { swipe.snapTo(next) }
                    }
                },
            horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            if (group) {
                if (tail) Avatar(m.sender.orEmpty(), 28.dp) else Spacer(Modifier.width(28.dp))
                Spacer(Modifier.width(6.dp))
            }
            Column(horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
                val tap = Modifier.pointerInput(m.id) { detectTapGestures(onLongPress = { onSelect() }, onTap = { onToggle() }) }
                if (big) {
                    Column(tap.padding(horizontal = 6.dp), horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
                        if (quoted != null) QuoteBlock(quoted, m.mine, fg, onJump)
                        Raw(body.trim(), fontSize = 42.sp)
                        if (tail) Raw(format(m.at, "HH:mm"), color = Muted, fontSize = 10.sp)
                    }
                } else Column(
                    Modifier.widthIn(max = 300.dp).clip(shape)
                        .background(if (m.mine) Brush.linearGradient(listOf(Green, lerp(Green, Blue, .55f))) else Brush.linearGradient(listOf(BubbleOther, BubbleOther)))
                        .border(1.dp, if (selected) Lime.copy(.9f) else if (m.mine) Color.White.copy(.18f) else Color.White.copy(.07f), shape)
                        .then(tap).padding(horizontal = 13.dp, vertical = 8.dp)
                ) {
                    if (group && head) Raw(m.sender.orEmpty(), color = senderColor(m.sender.orEmpty()), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
                    if (quoted != null) QuoteBlock(quoted, m.mine, fg, onJump)
                    Raw(body, color = fg, fontSize = 15.sp, lineHeight = 21.sp)
                    if (tail) Raw(format(m.at, "HH:mm"), color = fg.copy(.55f), fontSize = 10.sp, modifier = Modifier.align(Alignment.End).padding(top = 2.dp))
                }
                AnimatedVisibility(selected, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Column(horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
                        Row(
                            Modifier.padding(top = 6.dp).clip(CircleShape).background(Raised)
                                .border(1.dp, Color.White.copy(.12f), CircleShape).padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            reactions.forEach { e -> Raw(e, fontSize = 21.sp, modifier = Modifier.jelly(16.dp) { onReact(e) }.padding(horizontal = 6.dp, vertical = 5.dp)) }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ActionPill("Balas") { onReply() }
                            ActionPill("Salin") {
                                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Pesan", body))
                                android.widget.Toast.makeText(context, com.nafwave.app.playback.Tr.t("Pesan disalin"), android.widget.Toast.LENGTH_SHORT).show()
                                onDone()
                            }
                            ActionPill("Bagikan") {
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                onDone()
                            }
                            if (link != null) ActionPill("Buka tautan") {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                onDone()
                            }
                            if (onDelete != null) ActionPill("Hapus", danger = true) { onDelete() }
                        }
                    }
                }
            }
        }
    }
}

/** Kutipan pesan yang dibalas: batang berwarna, nama, dan cuplikan. Ketuk untuk melompat ke pesan asal. */
@Composable
private fun QuoteBlock(quoted: String, mine: Boolean, fg: Color, onJump: (String) -> Unit) {
    val who = quoted.substringBefore(": ", "")
    val snip = quoted.substringAfter(": ", quoted)
    val bar = if (mine) Ink.copy(.55f) else senderColor(who.ifEmpty { "?" })
    Row(
        Modifier.padding(bottom = 5.dp).clip(RoundedCornerShape(10.dp)).background(fg.copy(.10f))
            .pointerInput(quoted) { detectTapGestures { onJump(snip) } }
            .height(IntrinsicSize.Min)
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(bar))
        Column(Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) {
            if (who.isNotEmpty()) Raw(who, color = if (mine) Ink.copy(.85f) else bar, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Raw(snip, color = fg.copy(.78f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ActionPill(label: String, danger: Boolean = false, onClick: () -> Unit) {
    Text(
        label, color = if (danger) Danger else Snow, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.jelly(14.dp, onClick = onClick).clip(CircleShape).background(Raised)
            .border(1.dp, if (danger) Danger.copy(.35f) else Color.White.copy(.12f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

// ---------------------------------------------------------------------------------------------
// Kolom tulis pesan
// ---------------------------------------------------------------------------------------------

@Composable
private fun Composer(
    text: String, onText: (String) -> Unit, room: Int, busy: Boolean, emojiOpen: Boolean,
    onEmoji: () -> Unit, onSend: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val edge by androidx.compose.animation.animateColorAsState(if (focused) Green.copy(.8f) else Color.White.copy(.10f), label = "composerEdge")
    val ready = text.isNotBlank() && !busy
    val left = room - text.length
    Row(
        Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(BubbleOther)
                .border(1.dp, edge, RoundedCornerShape(24.dp)).padding(start = 4.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(40.dp).jelly(20.dp, onClick = onEmoji), Alignment.Center) {
                Raw(if (emojiOpen) "⌨️" else "😊", fontSize = 20.sp)
            }
            BasicTextField(
                value = text, onValueChange = onText, maxLines = 5,
                textStyle = LocalTextStyle.current.merge(TextStyle(color = Snow, fontSize = 15.sp)),
                cursorBrush = SolidColor(Green),
                modifier = Modifier.weight(1f).padding(vertical = 11.dp).onFocusChanged { focused = it.isFocused },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) Text("Tulis pesan", color = Muted.copy(.75f), fontSize = 15.sp)
                        inner()
                    }
                }
            )
            if (left <= 60) Raw("$left", color = if (left <= 15) Amber else Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
        }
        val sendFill by animateFloatAsState(if (ready) 1f else 0f, spring(.6f, 500f), label = "sendFill")
        Box(
            Modifier.size(46.dp).graphicsLayer { scaleX = .92f + .08f * sendFill; scaleY = .92f + .08f * sendFill }
                .jelly(23.dp, ready, onClick = onSend).clip(CircleShape)
                .background(if (ready) Brush.linearGradient(listOf(Green, lerp(Green, Blue, .55f))) else Brush.linearGradient(listOf(Raised, Raised)))
                .border(1.dp, Color.White.copy(if (ready) .35f else .08f), CircleShape),
            Alignment.Center
        ) { Icon(NafIcons.Send, "Kirim", Modifier.size(21.dp), tint = if (ready) Ink else Muted.copy(.6f)) }
    }
}

@Composable
internal fun Chip(label: String, modifier: Modifier = Modifier, on: Boolean = false, onClick: () -> Unit) {
    Text(label, color = if (on) Ink else Snow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = modifier.bounceClick(onClick = onClick).clip(CircleShape)
            .background(if (on) Lime else Color(0xE6222833)).padding(horizontal = 14.dp, vertical = 7.dp))
}
