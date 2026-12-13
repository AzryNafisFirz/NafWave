package com.nafwave.app.ui

import android.content.Context
import android.os.PowerManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Settings

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val power = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    var powerSave by remember { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(Unit) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: android.content.Intent) { powerSave = power.isPowerSaveMode }
        }
        context.registerReceiver(receiver, android.content.IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        powerSave = power.isPowerSaveMode
        onDispose { context.unregisterReceiver(receiver) }
    }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 200.dp)
    ) {
        Title("Akun")
        AccountSection()

        Title("Scrobbling")
        ScrobbleSection()

        Title("Pengenalan lagu")
        RecognizeSettings()

        Title("Equalizer")
        val eq = Settings.equalizer
        if (eq == null) Text("Equalizer tidak tersedia di perangkat ini.", color = Muted)
        else {
            Toggle("Aktifkan equalizer", Settings.eqEnabled, Settings::enableEqualizer)
            val range = eq.bandLevelRange
            Settings.bandLevels.forEachIndexed { i, level ->
                val hz = eq.getCenterFreq(i.toShort()) / 1000
                Text("${if (hz >= 1000) "${hz / 1000f} kHz" else "$hz Hz"}  ·  ${level / 100} dB", color = Muted, fontSize = 13.sp)
                Slider(
                    value = level.toFloat(),
                    onValueChange = { Settings.setBand(i, it.toInt()) },
                    valueRange = range[0].toFloat()..range[1].toFloat(),
                    enabled = Settings.eqEnabled
                )
            }
        }

        Title("Timer tidur")
        Choices(listOf(0 to "Mati", 15 to "15 mnt", 30 to "30 mnt", 60 to "60 mnt"), Settings.sleepMinutes, Settings::sleep)

        Title("Refresh rate dan FPS")
        Choices(
            listOf(
                0 to "Otomatis", 60 to "60 Hz", 90 to "90 Hz", 120 to "120 Hz",
                144 to "144 Hz", 165 to "165 Hz", 240 to "240 Hz", -1 to "Tertinggi"
            ),
            Settings.refreshRate, Settings::updateRefreshRate
        )
        Text(
            "Di Android, FPS tampilan mengikuti refresh rate layar, jadi satu pilihan ini mengatur keduanya. " +
                "Aplikasi meminta Hz yang dipilih; bila layar tidak mendukung, sistem memakai Hz tertinggi yang tersedia.",
            color = Muted, fontSize = 13.sp
        )
        if (powerSave) Text("Penghemat baterai aktif. Matikan agar refresh rate tidak diturunkan sistem.", color = Green, fontSize = 13.sp)
        Toggle("Tampilkan meter FPS", Settings.fpsMeter, Settings::updateFpsMeter)

        Title("Tampilan")
        Toggle("Gradien pinggir bergerak", Settings.livingEdges, Settings::updateLivingEdges)

        Title("Pemutaran dan lirik")
        Toggle("Kualitas audio tinggi", Settings.highQuality, Settings::updateHighQuality)
        Text("Mati: sekitar 128 kbps, lebih hemat kuota.", color = Muted, fontSize = 12.sp)
        Toggle("Putar hanya lewat Wi-Fi", Settings.wifiStream, Settings::updateWifiStream)
        Text("Streaming ditahan di data seluler. Lagu terunduh tetap bisa diputar.", color = Muted, fontSize = 12.sp)
        Toggle("Lirik per kata", Settings.wordLyrics, Settings::updateWordLyrics)
        Text("Sorot kata demi kata mengikuti lagu. Mati: satu baris menyala sekaligus.", color = Muted, fontSize = 12.sp)

        Title("Penyimpanan")
        StorageSection()

        Title("Privasi")
        PrivacySection()
    }
}

@Composable
private fun Title(text: String) {
    Text(text, color = Snow, fontSize = 20.sp, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = Snow)
        Switch(checked, onChange)
    }
}

@Composable
private fun Choices(options: List<Pair<Int, String>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}
