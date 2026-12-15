package com.nafwave.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import com.nafwave.app.playback.YouTube

/** Foto artis; huruf awal tetap tampil selama memuat atau bila foto tidak ada. */
@Composable
internal fun ArtistAvatar(name: String, size: Dp) {
    val clean = name.removeSuffix(" - Topic").trim()
    val url by produceState<String?>(null, clean) { value = YouTube.artistImage(clean) }
    Box(Modifier.size(size).clip(CircleShape)) {
        Avatar(clean, size)
        url?.let { ArtImage(it, clean, Modifier.fillMaxSize()) }
    }
}
