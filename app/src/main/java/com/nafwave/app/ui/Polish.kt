package com.nafwave.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Kilau berjalan untuk placeholder yang sedang memuat. */
fun Modifier.nafShimmer(): Modifier = composed {
    val x by rememberInfiniteTransition(label = "shimmer").animateFloat(
        -400f, 1200f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "shimmerX"
    )
    background(
        Brush.linearGradient(
            listOf(Color.White.copy(.07f), Color.White.copy(.18f), Color.White.copy(.07f)),
            start = androidx.compose.ui.geometry.Offset(x, 0f), end = androidx.compose.ui.geometry.Offset(x + 400f, 120f)
        )
    )
}

/** Baris lagu palsu (sampul + dua garis) selama daftar dimuat. */
@Composable
fun NafSkeletonRows(count: Int = 6, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(count) { i ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).nafShimmer())
                Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth(if (i % 2 == 0) .62f else .48f).height(13.dp).clip(CircleShape).nafShimmer())
                    Box(Modifier.fillMaxWidth(if (i % 2 == 0) .36f else .30f).height(10.dp).clip(CircleShape).nafShimmer())
                }
            }
        }
    }
}

/** Pilih ikon yang pas dari kata kunci pesan kosong ("Belum ada unduhan...", "Belum ada riwayat...", dst). */
private fun iconFor(text: String): ImageVector {
    val t = text.lowercase()
    return when {
        "unduh" in t || "offline" in t -> NafIcons.Download
        "riwayat" in t -> NafIcons.History
        "favorit" in t || "disukai" in t -> NafIcons.Favorite
        "artis" in t -> NafIcons.Person
        "grup" in t || "teman" in t || "pesan" in t -> NafIcons.People
        "ulasan" in t -> NafIcons.Star
        "playlist" in t || "daftar putar" in t -> NafIcons.QueueMusic
        "podcast" in t -> NafIcons.Mic
        "crash" in t -> NafIcons.Check
        else -> NafIcons.MusicNote
    }
}

/**
 * Keadaan kosong yang ramah: lingkaran bercahaya + ikon, judul (kalimat pertama), petunjuk (sisanya),
 * dan tombol aksi opsional. Teks lama "Belum ada X. Lakukan Y." otomatis terpecah jadi judul dan petunjuk.
 */
@Composable
fun NafEmptyState(
    text: String, modifier: Modifier = Modifier, icon: ImageVector = iconFor(text), accent: Color = Green,
    actionLabel: String? = null, onAction: (() -> Unit)? = null
) {
    val full = com.nafwave.app.playback.Tr.t(text)   // terjemahkan utuh dulu, baru dipecah jadi judul dan petunjuk
    val cut = full.indexOf(". ").takeIf { it in 8..80 }
    val title = if (cut != null) full.substring(0, cut + 1) else full
    val hint = if (cut != null) full.substring(cut + 2) else null
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier.size(84.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(accent.copy(.30f), accent.copy(.06f)))),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = accent, modifier = Modifier.size(38.dp)) }
        androidx.compose.material3.Text(title, color = Snow, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (hint != null) androidx.compose.material3.Text(hint, color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) NafButton(actionLabel, Modifier.padding(top = 6.dp), onClick = onAction)
    }
}

/** Gagal memuat: pesan dan tombol Coba lagi. */
@Composable
fun NafErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    NafEmptyState(message, modifier, icon = NafIcons.Refresh, accent = Amber, actionLabel = "Coba lagi", onAction = onRetry)
}
