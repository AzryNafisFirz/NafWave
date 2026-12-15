package com.nafwave.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Downloads
import com.nafwave.app.playback.LyricTranslate
import com.nafwave.app.playback.PlayerState

/** Bagian "Terunduh" di Koleksi > Offline: pengaturan Wi-Fi, unduhan berjalan, dan daftar lagu offline. */
fun LazyListScope.downloadsSection(player: PlayerState) {
    item(key = "dl-title") {
        Text("Terunduh (${Downloads.items.size})", color = Snow, fontSize = 18.sp, modifier = Modifier.padding(top = 12.dp))
    }
    item(key = "dl-wifi") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Unduh hanya lewat Wi-Fi", Modifier.weight(1f), color = Muted, fontSize = 14.sp)
            GlassSwitch(Downloads.wifiOnly, Downloads::updateWifiOnly)
        }
    }
    item(key = "dl-fast") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Unduh cepat", color = Muted, fontSize = 14.sp)
                Text("File diambil lewat beberapa koneksi sekaligus. Mati: satu koneksi.", color = Muted, fontSize = 12.sp)
            }
            GlassSwitch(Downloads.fast, Downloads::updateFast)
        }
    }
    item(key = "dl-pack") {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("Isi unduhan bawaan (lagu selalu ikut)", color = Snow, fontSize = 14.sp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Lirik", Modifier.weight(1f), color = Muted, fontSize = 14.sp)
                GlassSwitch(Downloads.packLyrics, Downloads::updatePackLyrics)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Gambar sampul", Modifier.weight(1f), color = Muted, fontSize = 14.sp)
                GlassSwitch(Downloads.packArt, Downloads::updatePackArt)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Terjemahan lirik", Modifier.weight(1f), color = Muted, fontSize = 14.sp)
                GlassSwitch(Downloads.packTranslation, Downloads::updatePackTranslation)
            }
            if (Downloads.items.isNotEmpty()) Text(
                "Terunduh: ${Downloads.countWith('L')} dengan lirik, ${Downloads.countWith('A')} dengan gambar, ${Downloads.countWith('T')} dengan terjemahan.",
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
    item(key = "dl-complete") { CompleteRow() }
    if (Downloads.batchTotal > 0) item(key = "dl-batch") {
        val handled = Downloads.batchDone + Downloads.batchFailed
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(
                "Unduh banyak lagu: $handled/${Downloads.batchTotal}" + if (Downloads.batchFailed > 0) " · ${Downloads.batchFailed} gagal" else "",
                color = Snow, fontSize = 14.sp
            )
            LinearProgressIndicator(progress = { handled.toFloat() / Downloads.batchTotal }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            NafButton("Batalkan sisa", Modifier.padding(top = 6.dp), accent = Coral) { Downloads.cancelBatch() }
        }
    }
    Downloads.progress.forEach { (id, value) ->
        item(key = "dl-$id") {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text("Mengunduh… ${(value * 100).toInt()}%", color = Snow, fontSize = 14.sp)
                LinearProgressIndicator(progress = { value }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
    songList(Downloads.items, player, "Belum ada unduhan. Buka menu pemutar (titik tiga) > Unduh untuk offline.") {
        Downloads.remove(it)
    }
}

/** Lengkapi lirik/gambar/terjemahan untuk lagu yang sudah terunduh, tanpa mengunduh audionya lagi. */
@Composable
private fun CompleteRow() {
    if (Downloads.items.isEmpty()) return
    var missing by remember { mutableIntStateOf(0) }
    LaunchedEffect(
        Downloads.items, Downloads.packLyrics, Downloads.packArt, Downloads.packTranslation,
        LyricTranslate.target, Downloads.completeTotal
    ) { missing = Downloads.countMissing(Downloads.defaultPack()) }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        if (Downloads.completeTotal > 0) {
            Text("Melengkapi unduhan: ${Downloads.completeDone}/${Downloads.completeTotal}", color = Snow, fontSize = 14.sp)
            LinearProgressIndicator(
                progress = { Downloads.completeDone.toFloat() / Downloads.completeTotal },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
            NafButton("Batalkan", Modifier.padding(top = 6.dp), accent = Coral) { Downloads.cancelComplete() }
        } else if (missing > 0) {
            Text(
                "$missing lagu terunduh belum punya isi yang dipilih di atas (lirik, gambar, atau terjemahan). Audio tidak diunduh ulang.",
                color = Muted, fontSize = 12.sp
            )
            NafButton("Lengkapi sekarang", Modifier.padding(top = 6.dp), accent = Blue) { Downloads.completeAll() }
        }
    }
}
