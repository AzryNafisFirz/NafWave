package com.nafwave.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Downloads
import com.nafwave.app.playback.PlayerState

/** Bagian "Terunduh" di Koleksi > Offline: pengaturan Wi-Fi, unduhan berjalan, dan daftar lagu offline. */
fun LazyListScope.downloadsSection(player: PlayerState) {
    item(key = "dl-title") {
        Text("Terunduh (${Downloads.items.size})", color = Snow, fontSize = 18.sp, fontFamily = Display, modifier = Modifier.padding(top = 12.dp))
    }
    item(key = "dl-wifi") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Unduh hanya lewat Wi-Fi", Modifier.weight(1f), color = Muted, fontSize = 14.sp)
            Switch(Downloads.wifiOnly, Downloads::updateWifiOnly)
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
