package com.nafwave.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.media3.common.MediaItem
import com.nafwave.app.playback.AudioOption
import com.nafwave.app.playback.DownloadPack
import com.nafwave.app.playback.Downloads
import com.nafwave.app.playback.Settings
import com.nafwave.app.playback.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pilih resolusi audio sebelum mengunduh; pilihan nyata diambil dari stream yang tersedia untuk lagu ini. */
@Composable
fun DownloadQualityDialog(item: MediaItem, onDismiss: () -> Unit) {
    var options by remember { mutableStateOf<List<AudioOption>?>(null) }
    var asDefault by remember { mutableStateOf(false) }
    var withLyrics by remember { mutableStateOf(Downloads.packLyrics) }
    var withArt by remember { mutableStateOf(Downloads.packArt) }
    var withTr by remember { mutableStateOf(Downloads.packTranslation) }
    LaunchedEffect(item.mediaId) {
        val r = withContext(Dispatchers.IO) { runCatching { YouTube.audioOptions(item.mediaId) } }
        options = r.getOrNull().orEmpty()
    }
    fun pack() = DownloadPack(withLyrics || withTr, withArt, withTr)
    fun choose(kbps: Int, top: Boolean) {
        if (asDefault) { Settings.updateDownloadQuality(if (top) 0 else kbps); Downloads.savePackDefault(pack()) }
        Downloads.download(item, kbps, pack())
        onDismiss()
    }
    GlassDialog(onDismiss) {
        Text("Resolusi audio unduhan", color = Snow, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            "${item.mediaMetadata.title ?: "Tanpa judul"} · ${item.mediaMetadata.artist ?: ""}",
            color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        val list = options
        when {
            list == null -> LoadingDots()
            list.isEmpty() -> {
                Text("Pilihan resolusi tidak bisa dimuat. Unduh dengan resolusi default?", color = Snow)
                GlassButton("Unduh dengan default") { Downloads.download(item, null, pack()); onDismiss() }
            }
            else -> list.forEachIndexed { i, o ->
                val tag = when {
                    i == 0 -> "Tertinggi"
                    i == list.lastIndex -> "Hemat kuota"
                    else -> ""
                }
                GlassCard(
                    Modifier.fillMaxWidth(), corner = 20.dp, glow = if (i == 0) Green else androidx.compose.ui.graphics.Color.Black,
                    onClick = { choose(o.kbps, i == 0) }, padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(38.dp).clip(CircleShape)
                                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Green, Blue))),
                            Alignment.Center
                        ) { Icon(NafIcons.GraphicEq, null, Modifier.size(22.dp), tint = Ink) }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("${o.kbps} kbps", color = Snow, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(o.codec, color = Muted, fontSize = 13.sp)
                        }
                        if (tag.isNotEmpty()) Text(tag, color = if (i == 0) Green else Amber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Text("Isi unduhan (lagu selalu ikut)", color = Snow, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        PackRow("Lirik", withLyrics || withTr) { withLyrics = it; if (!it) withTr = false }
        PackRow("Gambar sampul", withArt) { withArt = it }
        PackRow("Terjemahan lirik (${com.nafwave.app.playback.LyricTranslate.languages.firstOrNull { it.first == com.nafwave.app.playback.LyricTranslate.target }?.second ?: ""})", withTr) {
            withTr = it; if (it) withLyrics = true
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Jadikan default", color = Snow, modifier = Modifier.weight(1f))
            GlassSwitch(asDefault, { asDefault = it })
        }
        GlassButton("Batal", Modifier.align(Alignment.End), accent = Muted, onClick = onDismiss)
    }
}

/** Tombol "Unduh semua" untuk daftar lagu apa pun (playlist, favorit, riwayat, playlist publik, otomatis). */
@Composable
fun DownloadAllButton(list: List<MediaItem>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val n = remember(list, Downloads.items) { list.count { Downloads.canDownload(it) && !Downloads.isDownloaded(it) } }
    val label = when {
        n > 0 -> "Unduh semua ($n)"
        list.any { Downloads.canDownload(it) } -> "Semua sudah terunduh"
        else -> "Unduh semua"
    }
    NafButton(label, modifier, accent = Blue, enabled = n > 0) { open = true }
    if (open) DownloadAllDialog(list, n) { open = false }
}

/** Pilih resolusi (satu untuk semua lagu) dan isi unduhan, lalu antre semua lagu yang belum terunduh. */
@Composable
private fun DownloadAllDialog(list: List<MediaItem>, count: Int, onDismiss: () -> Unit) {
    // -1 = ikut default di Setelan; 0 = tertinggi; selain itu batas bitrate.
    var choice by remember { mutableIntStateOf(-1) }
    var withLyrics by remember { mutableStateOf(Downloads.packLyrics) }
    var withArt by remember { mutableStateOf(Downloads.packArt) }
    var withTr by remember { mutableStateOf(Downloads.packTranslation) }
    val choices = listOf(
        -1 to (if (Settings.downloadKbps == 0) "Ikut default (tertinggi)" else "Ikut default (maks ${Settings.downloadKbps} kbps)"),
        0 to "Tertinggi",
        130 to "Sedang (sekitar 128 kbps)",
        70 to "Hemat kuota (sekitar 50-70 kbps)"
    )
    GlassDialog(onDismiss) {
        Text("Unduh $count lagu", color = Snow, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        Text("Resolusi audio (sama untuk semua lagu; bila tidak tersedia dipakai yang terdekat)", color = Muted, fontSize = 13.sp)
        choices.forEach { (value, text) ->
            GlassCard(
                Modifier.fillMaxWidth(), corner = 20.dp,
                glow = if (choice == value) Green else androidx.compose.ui.graphics.Color.Black,
                onClick = { choice = value }, padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(text, color = if (choice == value) Green else Snow, fontWeight = if (choice == value) FontWeight.Bold else FontWeight.Normal)
            }
        }
        Text("Isi unduhan (lagu selalu ikut)", color = Snow, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        PackRow("Lirik", withLyrics || withTr) { withLyrics = it; if (!it) withTr = false }
        PackRow("Gambar sampul", withArt) { withArt = it }
        PackRow("Terjemahan lirik", withTr) { withTr = it; if (it) withLyrics = true }
        Text(
            "Lagu diunduh satu per satu (maksimal dua sekaligus). Biarkan aplikasi tetap terbuka sampai selesai; " +
                "lagu yang gagal dilewati, dan sisa antrean bisa dibatalkan di Koleksi > Offline.",
            color = Muted, fontSize = 12.sp
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            GlassButton("Batal", accent = Muted, onClick = onDismiss)
            Spacer(Modifier.width(8.dp))
            GlassButton("Unduh") {
                Downloads.downloadAll(list, if (choice < 0) null else choice, DownloadPack(withLyrics || withTr, withArt, withTr))
                onDismiss()
            }
        }
    }
}

@Composable
internal fun LoadingDots() {
    val t = rememberInfiniteTransition(label = "dl")
    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.Center, Alignment.CenterVertically) {
        repeat(3) { i ->
            val s by t.animateFloat(
                .5f, 1f, infiniteRepeatable(tween(560, delayMillis = i * 140, easing = LinearEasing), RepeatMode.Reverse), label = "d$i"
            )
            Box(
                Modifier.padding(horizontal = 5.dp).size(12.dp).graphicsLayer { scaleX = s; scaleY = s; alpha = s }
                    .clip(CircleShape).background(Green)
            )
        }
    }
}

@Composable
private fun PackRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Muted, modifier = Modifier.weight(1f))
        GlassSwitch(checked, onChange)
    }
}
