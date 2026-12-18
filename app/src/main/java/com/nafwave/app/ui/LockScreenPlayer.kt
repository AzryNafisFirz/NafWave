package com.nafwave.app.ui

import android.content.Context
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Downloads
import com.nafwave.app.playback.LyricLine
import com.nafwave.app.playback.Lyrics
import com.nafwave.app.playback.PlayerState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** Tahap 4: layar kunci pemutar (setara Auvalys): jam besar, tanggal, kartu lagu, lirik berjalan, kontrol. Dibuka dari menu pemutar. */
object LockScreenState {
    var open by mutableStateOf(false)
}

object LockPrefs {
    var clock24 by mutableStateOf(true); private set
    var seconds by mutableStateOf(false); private set
    var date by mutableStateOf(true); private set
    var lyric by mutableStateOf(true); private set
    var keepOn by mutableStateOf(true); private set
    var coverBackdrop by mutableStateOf(true); private set
    /** Seberapa gelap layar ditutup, 0..80 persen. */
    var dim by mutableIntStateOf(0); private set

    private fun p(c: Context) = c.getSharedPreferences("nafwave_lock", Context.MODE_PRIVATE)

    fun init(c: Context) {
        val s = p(c)
        clock24 = s.getBoolean("c24", true); seconds = s.getBoolean("sec", false); date = s.getBoolean("date", true)
        lyric = s.getBoolean("lyric", true); keepOn = s.getBoolean("keep", true)
        coverBackdrop = s.getBoolean("cover", true); dim = s.getInt("dim", 0)
    }

    fun setClock24(c: Context, v: Boolean) { clock24 = v; p(c).edit().putBoolean("c24", v).apply() }
    fun setSeconds(c: Context, v: Boolean) { seconds = v; p(c).edit().putBoolean("sec", v).apply() }
    fun setDate(c: Context, v: Boolean) { date = v; p(c).edit().putBoolean("date", v).apply() }
    fun setLyric(c: Context, v: Boolean) { lyric = v; p(c).edit().putBoolean("lyric", v).apply() }
    fun setKeepOn(c: Context, v: Boolean) { keepOn = v; p(c).edit().putBoolean("keep", v).apply() }
    fun setCoverBackdrop(c: Context, v: Boolean) { coverBackdrop = v; p(c).edit().putBoolean("cover", v).apply() }
    fun setDim(c: Context, v: Int) { dim = v; p(c).edit().putInt("dim", v).apply() }
}

private fun mmss(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(t / 60, t % 60)
}

@Composable
fun LockScreenPlayer(player: PlayerState, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val item = player.current
    val accent = LocalAccent.current.let { if (it == Lime) Green else it }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    DisposableEffect(LockPrefs.keepOn) {
        val w = (ctx as? android.app.Activity)?.window
        if (LockPrefs.keepOn) w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var seeking by remember { mutableStateOf(false) }
    LaunchedEffect(player.playing, item?.mediaId) {
        while (true) {
            if (!seeking) {
                pos = player.controller?.currentPosition ?: 0L
                dur = (player.controller?.duration ?: 0L).coerceAtLeast(0L)
            }
            delay(400)
        }
    }

    var lines by remember(item?.mediaId) { mutableStateOf<List<LyricLine>>(emptyList()) }
    LaunchedEffect(item?.mediaId, dur > 0, LockPrefs.lyric) {
        val it = item ?: return@LaunchedEffect
        if (!LockPrefs.lyric) return@LaunchedEffect
        Downloads.lyrics(it.mediaId)?.let { l -> lines = l; return@LaunchedEffect }
        if (dur <= 0) return@LaunchedEffect
        lines = runCatching {
            Lyrics.load(it.mediaMetadata.title?.toString().orEmpty(), it.mediaMetadata.artist?.toString().orEmpty(), dur)
        }.getOrDefault(emptyList())
    }
    val currentLine = remember(lines, pos) {
        lines.lastOrNull { it.timeMs in 0..pos }?.text?.takeIf { it.isNotBlank() }
    }

    val locale = Locale.getDefault()
    val timePattern = (if (LockPrefs.clock24) "HH:mm" else "h:mm") + (if (LockPrefs.seconds) ":ss" else "")
    val clock = SimpleDateFormat(timePattern, locale).format(Date(now))
    val dateText = SimpleDateFormat("EEEE, d MMMM", locale).format(Date(now))

    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }
    ) {
        if (LockPrefs.coverBackdrop && item != null) {
            ArtImage(item.mediaMetadata.artworkUri, null, Modifier.fillMaxSize().graphicsLayer { alpha = .22f }, contentScale = ContentScale.Crop)
        }
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = .14f))
                        .pointerInput(Unit) { detectTapGestures { onClose() } },
                    Alignment.Center
                ) { Text("✕", color = Snow, fontSize = 16.sp) }
            }
            Spacer(Modifier.height(10.dp))
            Text(clock, color = Snow, fontSize = 68.sp, fontWeight = FontWeight.Bold)
            if (LockPrefs.date) Text(dateText, color = Muted, fontSize = 15.sp)
            Spacer(Modifier.height(18.dp))
            if (item == null) {
                Text("Belum ada lagu yang diputar", color = Muted, fontSize = 15.sp)
            } else {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color.White.copy(alpha = .10f)).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.fillMaxWidth(.72f).aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(accent),
                        Alignment.Center
                    ) {
                        Icon(NafIcons.MusicNote, null, Modifier.size(48.dp), tint = Ink)
                        ArtImage(item.mediaMetadata.artworkUri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, hd = true)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        item.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                    )
                    Text(
                        item.mediaMetadata.artist?.toString() ?: "Artis tidak diketahui", color = Muted, fontSize = 14.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (LockPrefs.lyric && currentLine != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(currentLine, color = accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.height(10.dp))
                    GlassSlider(
                        value = if (dur > 0) pos.toFloat() / dur else 0f,
                        onChange = { f -> seeking = true; pos = (f * dur).toLong(); player.controller?.seekTo(pos); seeking = false },
                        range = 0f..1f, enabled = dur > 0, accent = accent
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(mmss(pos), color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text("-" + mmss(dur - pos), color = Muted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).pointerInput(Unit) { detectTapGestures { player.previous() } }, Alignment.Center) { Icon(NafIcons.SkipPrevious, "Sebelumnya", Modifier.size(30.dp), tint = Snow) }
                        Box(Modifier.size(68.dp).clip(CircleShape).background(accent).pointerInput(Unit) { detectTapGestures { player.toggle() } }, Alignment.Center) {
                            Icon(if (player.playing) NafIcons.Pause else NafIcons.PlayArrow, "Putar atau jeda", Modifier.size(38.dp), tint = Ink)
                        }
                        Box(Modifier.size(52.dp).pointerInput(Unit) { detectTapGestures { player.next() } }, Alignment.Center) { Icon(NafIcons.SkipNext, "Berikutnya", Modifier.size(30.dp), tint = Snow) }
                    }
                }
            }
        }
        if (LockPrefs.dim > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = LockPrefs.dim / 100f)))
    }
}

/** Pengaturan > Layar kunci pemutar. */
@Composable
fun LockScreenPage() {
    val ctx = LocalContext.current
    SettingsCard(glow = Violet) {
        Text("Layar kunci pemutar", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("Layar gelap berisi jam besar, tanggal, kartu lagu, lirik berjalan, dan kontrol. Cocok untuk ponsel di dok atau meja.", color = Muted, fontSize = 13.sp)
        NafButton("Buka sekarang", primary = true, accent = Violet) { LockScreenState.open = true }
        Text("Bisa juga dibuka dari menu titik tiga di pemutar > Layar kunci.", color = Muted, fontSize = 13.sp)
    }
    Row(toggleRow()) { ToggleBody("Jam 24 jam", "Mati: format 12 jam.", LockPrefs.clock24) { LockPrefs.setClock24(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Tampilkan detik", null, LockPrefs.seconds) { LockPrefs.setSeconds(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Tampilkan tanggal", null, LockPrefs.date) { LockPrefs.setDate(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Lirik berjalan", "Baris lirik yang sedang dinyanyikan tampil di bawah judul.", LockPrefs.lyric) { LockPrefs.setLyric(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Latar sampul redup", "Sampul lagu jadi latar yang sangat redup.", LockPrefs.coverBackdrop) { LockPrefs.setCoverBackdrop(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Layar tetap menyala", "Layar tidak mati selama layar kunci pemutar terbuka.", LockPrefs.keepOn) { LockPrefs.setKeepOn(ctx, it) } }
    SettingsCard(glow = Sky) {
        Text("Redupkan layar", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("${LockPrefs.dim}%", color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        GlassSlider(value = LockPrefs.dim.toFloat(), onChange = { LockPrefs.setDim(ctx, it.toInt()) }, range = 0f..80f, enabled = true, accent = Sky)
        Text("Menutup layar dengan lapisan hitam agar tidak silau di ruang gelap.", color = Muted, fontSize = 13.sp)
    }
}
