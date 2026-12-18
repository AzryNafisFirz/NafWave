package com.nafwave.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Settings

/** Tahap 29: Pengaturan > Tampilan (tema, font, tampilan pemutar). */
@Composable
fun DisplayPage() {
    val ctx = LocalContext.current
    SettingsCard(glow = Coral) {
        Text("Warna tema", color = Snow, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            ThemePrefs.palettes.forEach { pal ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(Brush.linearGradient(listOf(pal.a, pal.b))))
                    Spacer(Modifier.width(6.dp))
                    NafTab(pal.name, ThemePrefs.palette == pal.id, pal.a) { ThemePrefs.setPalette(ctx, pal.id) }
                }
            }
        }
        Text("Mengubah warna aksen, tombol, dan gradien di seluruh aplikasi.", color = Muted, fontSize = 13.sp)
    }
    Row(toggleRow()) { ToggleBody("Latar hitam murni (AMOLED)", "Latar benar-benar hitam, hemat baterai di layar OLED.", ThemePrefs.amoled) { ThemePrefs.setAmoled(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Gradien pinggir bergerak", "Mode hemat membuatnya diam.", Settings.livingEdges, Settings::updateLivingEdges) }
    SettingsCard(glow = Violet) {
        Text("Font", color = Snow, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            ThemePrefs.fonts.forEach { (id, name) -> NafTab(name, ThemePrefs.font == id, Violet) { ThemePrefs.setFont(ctx, id) } }
        }
        Text("Ukuran teks", color = Snow, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            ThemePrefs.scales.forEach { (v, name) -> NafTab(name, ThemePrefs.fontScale == v, Violet) { ThemePrefs.setFontScale(ctx, v) } }
        }
        Text("Berlaku di semua halaman, ditambah ukuran teks bawaan sistem.", color = Muted, fontSize = 13.sp)
    }
    SettingsCard(glow = Green) {
        Text("Tampilan pemutar", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("Pengaturan untuk layar pemutar penuh.", color = Muted, fontSize = 13.sp)
    }
    Row(toggleRow()) { ToggleBody("Warna dari sampul lagu", "Aksen pemutar mengikuti rona sampul. Mati: warna tetap.", ThemePrefs.playerAccentCover) { ThemePrefs.setPlayerAccentCover(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Latar sampul buram", "Sampul lagu jadi latar pemutar. Mati: latar polos.", ThemePrefs.playerBackdrop) { ThemePrefs.setPlayerBackdrop(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Titik melayang", "Titik halus di latar pemutar.", ThemePrefs.playerDots) { ThemePrefs.setPlayerDots(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Mode ambient", "Latar sampul besar yang bergerak pelan di pemutar.", ThemePrefs.ambient) { ThemePrefs.setAmbient(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Judul lagu multibaris", "Judul panjang dilipat sampai 3 baris, tidak dipotong.", ThemePrefs.multilineTitle) { ThemePrefs.setMultilineTitle(ctx, it) } }
    Row(toggleRow()) { ToggleBody("Putar video di pemutar mini", "Saat video lagu aktif (pilih kualitas video di layar pemutar), videonya tampil kecil di pemutar mini setelah layar pemutar ditutup.", Settings.miniVideo, Settings::updateMiniVideo) }
    SettingsCard(glow = Green) {
        Text("Gaya tombol pemutar", color = Snow, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            NafTab("Kaca", ThemePrefs.keyStyle == "glass", Green) { ThemePrefs.setKeyStyle(ctx, "glass") }
            NafTab("Polos", ThemePrefs.keyStyle == "solid", Green) { ThemePrefs.setKeyStyle(ctx, "solid") }
        }
        Text("Gaya slider", color = Snow, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            NafTab("Gelombang", ThemePrefs.sliderStyle == "wave", Green) { ThemePrefs.setSliderStyle(ctx, "wave") }
            NafTab("Standar", ThemePrefs.sliderStyle == "standard", Green) { ThemePrefs.setSliderStyle(ctx, "standard") }
            NafTab("Tipis", ThemePrefs.sliderStyle == "thin", Green) { ThemePrefs.setSliderStyle(ctx, "thin") }
        }
    }
    GlassButton("Kembalikan tampilan bawaan", accent = Coral) { ThemePrefs.reset(ctx) }
}
