package com.nafwave.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nafwave.app.playback.Blocklist
import com.nafwave.app.playback.Tr

/** Pengaturan > Privasi > Daftar blokir: lagu dan artis diblokir, ditambah yang disembunyikan dari Beranda. */
@Composable
fun BlocklistPage() {
    var name by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NafHint("Lagu dan artis yang diblokir tidak muncul di Beranda, pencarian, antrean, dan putar otomatis. Lagu yang sedang diputar dilewati otomatis.")
        NafSection("Blokir artis", Violet)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = name, onValueChange = { name = it }, singleLine = true,
                label = { Text(Tr.t("Nama artis")) }, modifier = Modifier.weight(1f)
            )
            NafMini(Tr.t("Blokir"), accent = Violet, enabled = name.isNotBlank()) { Blocklist.blockArtist(name); name = "" }
        }
        NafSection("Artis yang diblokir", Violet)
        if (Blocklist.artists.isEmpty()) NafHint("Belum ada artis yang diblokir. Pakai menu titik tiga di pemutar atau ketik nama di atas.")
        Blocklist.artists.forEach { a ->
            NafListRow(a, null, Violet, NafIcons.Person) {
                TextButton(onClick = { Blocklist.unblockArtist(a) }) { Text(Tr.t("Buka blokir")) }
            }
        }
        NafSection("Lagu yang diblokir", Violet)
        if (Blocklist.songs.isEmpty()) NafHint("Belum ada lagu yang diblokir. Pakai menu titik tiga di pemutar.")
        Blocklist.songs.forEach { s ->
            NafListRow(s.mediaMetadata.title?.toString().orEmpty(), s.mediaMetadata.artist?.toString(), Violet, NafIcons.MusicNote) {
                TextButton(onClick = { Blocklist.unblockSong(s.mediaId) }) { Text(Tr.t("Buka blokir")) }
            }
        }
        HiddenFromHome()
    }
}
