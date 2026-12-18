package com.nafwave.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Settings

private val sheetColor = Color(0xF2101522)

private val presets: List<Pair<String, (Int) -> Int>> = listOf(
    "Datar" to { _ -> 0 },
    "Bass" to { hz -> if (hz < 120) 700 else if (hz < 500) 400 else 0 },
    "Vokal" to { hz -> if (hz in 500..4000) 450 else -150 },
    "Treble" to { hz -> if (hz >= 8000) 700 else if (hz >= 2000) 400 else 0 },
    "Rock" to { hz -> if (hz < 250) 500 else if (hz < 2000) -100 else 450 },
    "Pop" to { hz -> if (hz < 150) -100 else if (hz < 4000) 350 else 100 },
    "Jazz" to { hz -> if (hz < 150) 300 else if (hz < 1000) 150 else if (hz < 4000) -100 else 300 },
    "Klasik" to { hz -> if (hz >= 4000) 350 else if (hz < 100) 250 else 0 },
    "EDM" to { hz -> if (hz < 150) 600 else if (hz < 1000) -150 else if (hz >= 6000) 500 else 150 },
    "Hip Hop" to { hz -> if (hz < 150) 700 else if (hz < 500) 300 else if (hz > 4000) 200 else 0 },
    "Akustik" to { hz -> if (hz < 150) 200 else if (hz in 1000..6000) 300 else 100 }
)

@Composable
fun EqualizerSheet(onClose: () -> Unit) {
    val eq = Settings.equalizer
    NafSheet(
        "Equalizer", onClose,
        trailing = { GlassSwitch(Settings.eqEnabled, Settings::enableEqualizer) }
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            if (eq == null) {
                NafHint("Putar lagu dulu. Bila tetap kosong, perangkat ini tidak menyediakan equalizer.")
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (name, gain) -> NafTab(name, false, Blue) { Settings.applyPreset(gain) } }
                }
                val range = eq.bandLevelRange
                Column(Modifier.fillMaxWidth().padding(top = 14.dp).nafPanel(24.dp, Blue, .7f).padding(12.dp)) {
                    Curve(Settings.bandLevels, range[0].toInt(), range[1].toInt())
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Settings.bandLevels.forEachIndexed { i, level ->
                            val hz = eq.getCenterFreq(i.toShort()) / 1000
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${level / 100} dB", color = Green, fontSize = 11.sp)
                                Band(level, range[0].toInt(), range[1].toInt()) {
                                    if (!Settings.eqEnabled) Settings.enableEqualizer(true)
                                    Settings.setBand(i, it)
                                }
                                Text(if (hz >= 1000) "${hz / 1000}k" else "$hz", color = Muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
                NafSection("Penguat suara", Green)
                Column(Modifier.fillMaxWidth().nafPanel(24.dp, Green, .6f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Penguat bass", color = Snow, fontWeight = FontWeight.SemiBold)
                    GlassSlider(Settings.bassStrength.toFloat(), { Settings.updateBass(it.toInt()) }, 0f..1000f, enabled = Settings.eqEnabled)
                    Text("Surround (suara lebih luas)", color = Snow, fontWeight = FontWeight.SemiBold)
                    GlassSlider(Settings.virtStrength.toFloat(), { Settings.updateVirtualizer(it.toInt()) }, 0f..1000f, enabled = Settings.eqEnabled, accent = Blue)
                    Text("Penguat volume", color = Snow, fontWeight = FontWeight.SemiBold)
                    GlassSlider(Settings.loudness.toFloat(), { Settings.updateLoudness(it.toInt()) }, 0f..1500f, enabled = Settings.eqEnabled, accent = Violet)
                }
            }
        }
    }
}

/** Kurva respons yang mulus dari level tiap pita; digambar langsung tanpa recomposition per drag. */
@Composable
private fun Curve(levels: List<Int>, min: Int, max: Int) {
    Canvas(Modifier.fillMaxWidth().height(64.dp).padding(vertical = 6.dp)) {
        val n = levels.size
        if (n < 2) return@Canvas
        val step = size.width / n
        fun pt(i: Int) = Offset(step * (i + .5f), size.height * (1f - (levels[i] - min).toFloat() / (max - min).coerceAtLeast(1)))
        val path = Path().apply {
            moveTo(0f, pt(0).y); lineTo(pt(0).x, pt(0).y)
            for (i in 1 until n) {
                val a = pt(i - 1); val b = pt(i); val mx = (a.x + b.x) / 2
                cubicTo(mx, a.y, mx, b.y, b.x, b.y)
            }
            lineTo(size.width, pt(n - 1).y)
        }
        drawPath(path, androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Green, Blue)), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun Band(level: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val shown by animateFloatAsState(
        (level - min).toFloat() / (max - min).coerceAtLeast(1), spring(stiffness = 700f), label = "band"
    )
    Canvas(
        Modifier.fillMaxWidth().height(170.dp).padding(vertical = 10.dp)
            .pointerInput(min, max) {
                detectTapGestures { change((max - it.y / size.height * (max - min)).toInt().coerceIn(min, max)) }
            }
            .pointerInput(min, max) {
                detectVerticalDragGestures { event, _ ->
                    change((max - event.position.y / size.height * (max - min)).toInt().coerceIn(min, max))
                }
            }
    ) {
        val x = center.x
        val y = size.height * (1f - shown)
        drawLine(Color.White.copy(.15f), Offset(x, 0f), Offset(x, size.height), 6.dp.toPx(), StrokeCap.Round)
        drawLine(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Green, Blue)), Offset(x, size.height), Offset(x, y), 6.dp.toPx(), StrokeCap.Round)
        drawCircle(Green.copy(.28f), 16.dp.toPx(), Offset(x, y))
        drawCircle(Color.White, 9.dp.toPx(), Offset(x, y))
        drawCircle(Green, 4.dp.toPx(), Offset(x, y))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricStyleSheet(onClose: () -> Unit) {
    // Latar tidak digelapkan agar perubahan gaya langsung terlihat.
    NafSheet("Animasi lirik", onClose, "${lyricStyleNames.size} gaya. \"Campur\" mengganti gaya tiap baris.", dim = false) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                lyricStyleNames.forEachIndexed { i, name ->
                    NafTab(name, Settings.lyricStyle == i) { Settings.updateLyrics(style = i) }
                }
            }
            Column(Modifier.fillMaxWidth().nafPanel(24.dp, Green, .6f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Ukuran huruf: ${Settings.lyricSize}", color = Snow, fontWeight = FontWeight.SemiBold)
                GlassSlider(Settings.lyricSize.toFloat(), { Settings.updateLyrics(size = it.toInt()) }, 18f..34f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Rata kiri", Modifier.weight(1f), color = Snow, fontWeight = FontWeight.SemiBold)
                    GlassSwitch(Settings.lyricLeft, { Settings.updateLyrics(left = it) })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Geser waktu: %+.1f dtk".format(Settings.lyricOffset / 1000f), Modifier.weight(1f), color = Snow, fontWeight = FontWeight.SemiBold)
                    NafMini("−") { Settings.updateLyrics(offset = Settings.lyricOffset - 250) }
                    NafMini("+") { Settings.updateLyrics(offset = Settings.lyricOffset + 250) }
                }
            }
        }
    }
}
