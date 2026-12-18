package com.nafwave.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tahap 3: Navigasi dan gestur, plus kepadatan tampilan (setara Metrolist). Semuanya langsung berlaku. */
@Composable
fun NavSettingsPage() {
    val ctx = LocalContext.current
    SettingsCard(glow = Blue) {
        Text("Halaman awal", color = Snow, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            listOf("Home" to "Beranda", "Search" to "Cari", "Library" to "Koleksi", "Friends" to "Teman", "Last" to "Terakhir dipakai").forEach { (id, name) ->
                NafTab(name, ThemePrefs.startTab == id, Blue) { ThemePrefs.setStartTab(ctx, id) }
            }
        }
        Text("Tab yang terbuka saat NafWave dijalankan.", color = Muted, fontSize = 13.sp)
    }
    Row(toggleRow()) { ToggleBody("Lagu ditambahkan di atas playlist", "Lagu baru yang masuk ke playlist diletakkan di urutan teratas. Mati: di urutan terbawah.", com.nafwave.app.playback.Library.addOnTop) { com.nafwave.app.playback.Library.updateAddOnTop(it) } }
    SettingsCard(glow = Violet) {
        Text("Sensitivitas geser ganti lagu", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("${ThemePrefs.swipeSens}%", color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        GlassSlider(
            value = ThemePrefs.swipeSens.toFloat(), onChange = { ThemePrefs.setSwipeSens(ctx, it.toInt()) },
            range = 40f..160f, enabled = true, accent = Violet
        )
        Text("Makin tinggi, makin pendek geseran yang dibutuhkan untuk berpindah lagu di pemutar.", color = Muted, fontSize = 13.sp)
    }
    SettingsCard(glow = Sky) {
        Text("Kepadatan tampilan", color = Snow, fontWeight = FontWeight.SemiBold)
        Choices(
            listOf(85 to "Padat 85%", 92 to "92%", 100 to "Asli (100%)", 110 to "110%", 120 to "Lega 120%"),
            ThemePrefs.density, { ThemePrefs.setDensity(ctx, it) }, Sky
        )
        Text("Mengatur ukuran teks, ikon, dan kontrol di seluruh aplikasi.", color = Muted, fontSize = 13.sp)
    }
    Row(toggleRow()) {
        ToggleBody(
            "Skala lanskap", "Mengecilkan antarmuka saat ponsel dimiringkan agar muat lebih banyak di layar yang pendek.",
            ThemePrefs.landscapeScale
        ) { ThemePrefs.setLandscapeScale(ctx, it) }
    }
}
