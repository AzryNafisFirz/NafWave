package com.nafwave.app.ui

import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.PlayerState
import kotlinx.coroutines.delay

/** Tahap 3: Dynamic Island (setara Auvalys): kapsul di atas layar yang melebar jadi kartu. Disimpan di prefs "nafwave_island". */
object IslandPrefs {
    var enabled by mutableStateOf(true); private set
    /** black, accent, glass, cover */
    var color by mutableStateOf("black"); private set
    var glow by mutableStateOf(true); private set
    /** pill, round, square */
    var shape by mutableStateOf("pill"); private set
    /** full atau compact */
    var cardStyle by mutableStateOf("full"); private set
    var showProgress by mutableStateOf(true); private set
    var autoExpand by mutableStateOf(true); private set
    /** left, center, right */
    var align by mutableStateOf("center"); private set
    var offsetY by mutableIntStateOf(4); private set
    /** small, medium, large */
    var size by mutableStateOf("medium"); private set
    /** card, player, toggle, none */
    var tap by mutableStateOf("card"); private set
    /** card, player, toggle, next, none */
    var longPress by mutableStateOf("player"); private set
    var swipe by mutableStateOf(true); private set
    var haptic by mutableStateOf(true); private set

    private fun p(c: Context) = c.getSharedPreferences("nafwave_island", Context.MODE_PRIVATE)

    fun init(c: Context) {
        val s = p(c)
        enabled = s.getBoolean("on", true); color = s.getString("color", "black") ?: "black"
        glow = s.getBoolean("glow", true); shape = s.getString("shape", "pill") ?: "pill"
        cardStyle = s.getString("card", "full") ?: "full"; showProgress = s.getBoolean("progress", true)
        autoExpand = s.getBoolean("auto", true); align = s.getString("align", "center") ?: "center"
        offsetY = s.getInt("offset", 4); size = s.getString("size", "medium") ?: "medium"
        tap = s.getString("tap", "card") ?: "card"; longPress = s.getString("long", "player") ?: "player"
        swipe = s.getBoolean("swipe", true); haptic = s.getBoolean("haptic", true)
    }

    fun setEnabled(c: Context, v: Boolean) { enabled = v; p(c).edit().putBoolean("on", v).apply() }
    fun setColor(c: Context, v: String) { color = v; p(c).edit().putString("color", v).apply() }
    fun setGlow(c: Context, v: Boolean) { glow = v; p(c).edit().putBoolean("glow", v).apply() }
    fun setShape(c: Context, v: String) { shape = v; p(c).edit().putString("shape", v).apply() }
    fun setCardStyle(c: Context, v: String) { cardStyle = v; p(c).edit().putString("card", v).apply() }
    fun setShowProgress(c: Context, v: Boolean) { showProgress = v; p(c).edit().putBoolean("progress", v).apply() }
    fun setAutoExpand(c: Context, v: Boolean) { autoExpand = v; p(c).edit().putBoolean("auto", v).apply() }
    fun setAlign(c: Context, v: String) { align = v; p(c).edit().putString("align", v).apply() }
    fun setOffsetY(c: Context, v: Int) { offsetY = v; p(c).edit().putInt("offset", v).apply() }
    fun setSize(c: Context, v: String) { size = v; p(c).edit().putString("size", v).apply() }
    fun setTap(c: Context, v: String) { tap = v; p(c).edit().putString("tap", v).apply() }
    fun setLongPress(c: Context, v: String) { longPress = v; p(c).edit().putString("long", v).apply() }
    fun setSwipe(c: Context, v: Boolean) { swipe = v; p(c).edit().putBoolean("swipe", v).apply() }
    fun setHaptic(c: Context, v: Boolean) { haptic = v; p(c).edit().putBoolean("haptic", v).apply() }

    fun reset(c: Context) { p(c).edit().clear().apply(); init(c) }
}

@Composable
private fun IslandBars(playing: Boolean, color: Color) {
    val t = rememberInfiniteTransition(label = "islandBars")
    Row(Modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        listOf(420, 560, 360).forEachIndexed { i, ms ->
            val h by t.animateFloat(
                .3f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Reverse, StartOffset(i * 90)), label = "bar$i"
            )
            Box(Modifier.width(3.dp).height((16 * (if (playing) h else .3f)).dp).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

/** Kapsul/kartu Dynamic Island di atas layar (di dalam aplikasi). */
@Composable
fun DynamicIsland(player: PlayerState, hidden: Boolean, onOpenPlayer: () -> Unit, modifier: Modifier = Modifier) {
    val item = player.current
    if (!IslandPrefs.enabled || item == null || hidden) return
    val haptics = LocalHapticFeedback.current
    var open by remember { mutableStateOf(false) }
    val accent = LocalAccent.current.let { if (it == Lime) Green else it }

    LaunchedEffect(item.mediaId, IslandPrefs.autoExpand) {
        if (IslandPrefs.autoExpand) { open = true; delay(3000); open = false }
    }

    val onAccent = IslandPrefs.color == "accent"
    val bg = when (IslandPrefs.color) {
        "accent" -> accent.copy(alpha = .94f)
        "glass" -> Color(0xCC20232B)
        else -> Color.Black
    }
    val fg = if (onAccent) Ink else Snow
    val sub = if (onAccent) Ink.copy(alpha = .7f) else Muted
    val scale = when (IslandPrefs.size) { "small" -> .86f; "large" -> 1.18f; else -> 1f }
    val radius = when (IslandPrefs.shape) { "square" -> if (open) 14.dp else 10.dp; "round" -> if (open) 24.dp else 18.dp; else -> if (open) 32.dp else 50.dp }
    val shape = if (IslandPrefs.shape == "pill" && !open) RoundedCornerShape(50) else RoundedCornerShape(radius)

    val act = remember(onOpenPlayer, player) {
        { a: String ->
            when (a) {
                "card" -> { open = !open }
                "player" -> { onOpenPlayer() }
                "toggle" -> { player.toggle() }
                "next" -> { player.next() }
                else -> { }
            }
            Unit
        }
    }
    val actState by rememberUpdatedState(act)

    Box(
        modifier.fillMaxWidth().statusBarsPadding().padding(top = IslandPrefs.offsetY.dp),
        contentAlignment = when (IslandPrefs.align) { "left" -> Alignment.TopStart; "right" -> Alignment.TopEnd; else -> Alignment.TopCenter }
    ) {
        Box(
            Modifier.padding(horizontal = 12.dp)
                .graphicsLayer {
                    scaleX = scale; scaleY = scale
                    transformOrigin = TransformOrigin(when (IslandPrefs.align) { "left" -> 0f; "right" -> 1f; else -> .5f }, 0f)
                }
                .then(if (IslandPrefs.glow) Modifier.shadow(14.dp, shape, ambientColor = accent, spotColor = accent) else Modifier)
                .animateContentSize(spring(.75f, 420f))
                .clip(shape).background(bg)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { actState(IslandPrefs.tap) },
                        onLongPress = {
                            if (IslandPrefs.haptic) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            actState(IslandPrefs.longPress)
                        }
                    )
                }
                .pointerInput(Unit) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            if (IslandPrefs.swipe && kotlin.math.abs(total) > 60f) {
                                if (IslandPrefs.haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (total < 0) player.next() else player.previous()
                            }
                        }
                    ) { _, d -> total += d }
                }
        ) {
            if (IslandPrefs.color == "cover") {
                ArtImage(item.mediaMetadata.artworkUri, null, Modifier.matchParentSize().graphicsLayer { alpha = .32f }, contentScale = ContentScale.Crop)
            }
            if (open) IslandCard(item, player, fg, sub, accent, onAccent) else IslandCapsule(item, player, fg, accent, onAccent)
        }
    }
}

@Composable
private fun IslandCapsule(item: androidx.media3.common.MediaItem, player: PlayerState, fg: Color, accent: Color, onAccent: Boolean) {
    Row(Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(accent), Alignment.Center) {
            Icon(NafIcons.MusicNote, null, Modifier.size(14.dp), tint = Ink)
            ArtImage(item.mediaMetadata.artworkUri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            item.mediaMetadata.title?.toString() ?: "Tanpa judul", color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp)
        )
        Spacer(Modifier.width(8.dp))
        IslandBars(player.playing, if (onAccent) Ink else accent)
    }
}

@Composable
private fun IslandCard(
    item: androidx.media3.common.MediaItem, player: PlayerState, fg: Color, sub: Color, accent: Color, onAccent: Boolean
) {
    val full = IslandPrefs.cardStyle == "full"
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(1L) }
    LaunchedEffect(player.playing, item.mediaId, full, IslandPrefs.showProgress) {
        while (full && IslandPrefs.showProgress) {
            pos = player.controller?.currentPosition ?: 0L
            dur = (player.controller?.duration ?: 1L).coerceAtLeast(1L)
            delay(500)
        }
    }
    val tint = if (onAccent) Ink else accent
    Column(Modifier.width(300.dp).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (full) 50.dp else 38.dp).clip(RoundedCornerShape(12.dp)).background(accent), Alignment.Center) {
                Icon(NafIcons.MusicNote, null, Modifier.size(18.dp), tint = Ink)
                ArtImage(item.mediaMetadata.artworkUri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(item.mediaMetadata.title?.toString() ?: "Tanpa judul", color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.mediaMetadata.artist?.toString() ?: "Artis tidak diketahui", color = sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (full) IslandBars(player.playing, tint)
            else Box(Modifier.size(34.dp).clip(CircleShape).background(tint).pointerInput(Unit) { detectTapGestures { player.toggle() } }, Alignment.Center) {
                Icon(if (player.playing) NafIcons.Pause else NafIcons.PlayArrow, null, Modifier.size(20.dp), tint = if (onAccent) accent else Ink)
            }
        }
        if (full) {
            if (IslandPrefs.showProgress) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(fg.copy(alpha = .22f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((pos.toFloat() / dur).coerceIn(0f, 1f)).background(tint))
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).pointerInput(Unit) { detectTapGestures { player.previous() } }, Alignment.Center) { Icon(NafIcons.SkipPrevious, "Sebelumnya", tint = fg) }
                Box(Modifier.size(42.dp).clip(CircleShape).background(tint).pointerInput(Unit) { detectTapGestures { player.toggle() } }, Alignment.Center) {
                    Icon(if (player.playing) NafIcons.Pause else NafIcons.PlayArrow, "Putar atau jeda", Modifier.size(26.dp), tint = if (onAccent) accent else Ink)
                }
                Box(Modifier.size(38.dp).pointerInput(Unit) { detectTapGestures { player.next() } }, Alignment.Center) { Icon(NafIcons.SkipNext, "Berikutnya", tint = fg) }
            }
        }
    }
}

/** Pengaturan > Dynamic Island dan widget. */
@Composable
fun IslandPage() {
    val ctx = LocalContext.current
    Row(toggleRow()) { ToggleBody("Dynamic Island", "Kapsul pemutar di atas layar. Ketuk untuk membuka kartunya.", IslandPrefs.enabled) { IslandPrefs.setEnabled(ctx, it) } }
    SettingsCard(glow = Coral) {
        Text("Warna dan cahaya", color = Snow, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            listOf("black" to "Hitam", "accent" to "Aksen", "glass" to "Kaca", "cover" to "Sampul").forEach { (id, n) ->
                NafTab(n, IslandPrefs.color == id, Coral) { IslandPrefs.setColor(ctx, id) }
            }
        }
        Text("Sampul memakai gambar lagu yang redup di belakang kapsul.", color = Muted, fontSize = 13.sp)
    }
    Row(toggleRow()) { ToggleBody("Cahaya di tepi", "Bayangan berwarna aksen di sekeliling kapsul.", IslandPrefs.glow) { IslandPrefs.setGlow(ctx, it) } }
    SettingsCard(glow = Violet) {
        Text("Kapsul", color = Snow, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            listOf("pill" to "Pil", "round" to "Bulat", "square" to "Kotak").forEach { (id, n) ->
                NafTab(n, IslandPrefs.shape == id, Violet) { IslandPrefs.setShape(ctx, id) }
            }
        }
    }
    SettingsCard(glow = Green) {
        Text("Kartu", color = Snow, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            listOf("full" to "Lengkap", "compact" to "Ringkas").forEach { (id, n) ->
                NafTab(n, IslandPrefs.cardStyle == id, Green) { IslandPrefs.setCardStyle(ctx, id) }
            }
        }
        Text("Lengkap: sampul, progres, dan tombol sebelumnya/putar/berikutnya. Ringkas: judul dan tombol putar saja.", color = Muted, fontSize = 13.sp)
    }
    Row(toggleRow()) { ToggleBody("Tampilkan progres", "Garis kemajuan lagu di kartu lengkap.", IslandPrefs.showProgress) { IslandPrefs.setShowProgress(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Buka otomatis saat lagu berganti", "Kartu terbuka 3 detik setiap lagu baru dimulai.", IslandPrefs.autoExpand) { IslandPrefs.setAutoExpand(ctx, it) } }
    SettingsCard(glow = Sky) {
        Text("Letak dan ukuran", color = Snow, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            listOf("left" to "Kiri", "center" to "Tengah", "right" to "Kanan").forEach { (id, n) ->
                NafTab(n, IslandPrefs.align == id, Sky) { IslandPrefs.setAlign(ctx, id) }
            }
        }
        Text("Jarak dari atas: ${IslandPrefs.offsetY} dp", color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        GlassSlider(value = IslandPrefs.offsetY.toFloat(), onChange = { IslandPrefs.setOffsetY(ctx, it.toInt()) }, range = 0f..60f, enabled = true, accent = Sky)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            listOf("small" to "Kecil", "medium" to "Sedang", "large" to "Besar").forEach { (id, n) ->
                NafTab(n, IslandPrefs.size == id, Sky) { IslandPrefs.setSize(ctx, id) }
            }
        }
    }
    SettingsCard(glow = Amber) {
        Text("Sentuhan", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("Ketuk", color = Muted, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            listOf("card" to "Buka kartu", "player" to "Buka pemutar", "toggle" to "Putar/jeda", "none" to "Tidak ada").forEach { (id, n) ->
                NafTab(n, IslandPrefs.tap == id, Amber) { IslandPrefs.setTap(ctx, id) }
            }
        }
        Text("Tekan lama", color = Muted, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            listOf("player" to "Buka pemutar", "card" to "Buka kartu", "toggle" to "Putar/jeda", "next" to "Berikutnya", "none" to "Tidak ada").forEach { (id, n) ->
                NafTab(n, IslandPrefs.longPress == id, Amber) { IslandPrefs.setLongPress(ctx, id) }
            }
        }
    }
    Row(toggleRow()) { ToggleBody("Geser untuk ganti lagu", "Geser kapsul ke kiri atau kanan.", IslandPrefs.swipe) { IslandPrefs.setSwipe(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Getaran", "Getar halus saat tekan lama dan geser.", IslandPrefs.haptic) { IslandPrefs.setHaptic(ctx, it) } }
    SettingsCard(glow = Coral) {
        NafMini("Atur ulang Dynamic Island", accent = Coral) { IslandPrefs.reset(ctx) }
    }
}
