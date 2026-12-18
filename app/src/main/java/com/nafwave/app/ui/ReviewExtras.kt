package com.nafwave.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.AspectRow
import com.nafwave.app.playback.Social
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private val aspectNames = listOf("Vokal", "Lirik", "Musik", "Produksi")
private val moodTags = listOf("Bikin semangat", "Galau", "Santai", "Candu", "Nostalgia", "Liriknya ngena", "Enak buat belajar", "Underrated")

internal fun timeAgo(at: String): String {
    val time = runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(at.take(19))?.time
    }.getOrNull() ?: return ""
    val min = (System.currentTimeMillis() - time).coerceAtLeast(0) / 60_000
    return when {
        min < 1 -> "baru saja"
        min < 60 -> "$min menit lalu"
        min < 1440 -> "${min / 60} jam lalu"
        else -> "${min / 1440} hari lalu"
    }
}

/** Nilai rinci per aspek + label suasana, beserta rata-rata semua pendengar. */
@Composable
internal fun AspectPanel(key: String) {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var rows by remember { mutableStateOf<List<AspectRow>>(emptyList()) }
    var mine by remember { mutableStateOf(listOf(7, 7, 7, 7)) }
    var tags by remember { mutableStateOf(emptySet<String>()) }
    var open by remember { mutableStateOf(false) }
    suspend fun reload() {
        rows = Social.aspects(key)
        rows.firstOrNull { it.userId == Social.userId }?.let { mine = it.scores; tags = it.tags.toSet() }
    }
    LaunchedEffect(key) { task.run { reload() } }

    Column(Modifier.fillMaxWidth().padding(top = 12.dp).nafPanel(24.dp, Blue, .5f).padding(16.dp)) {
        Text("Penilaian rinci", color = Snow, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(if (rows.isEmpty()) "Belum ada yang menilai detail" else "Rata-rata dari ${rows.size} pendengar", color = Muted, fontSize = 12.sp)
        aspectNames.forEachIndexed { i, name ->
            val avg = if (rows.isEmpty()) 0f else rows.sumOf { it.scores[i] }.toFloat() / rows.size
            val fill by animateFloatAsState(avg / 10f, tween(700), label = "aspect")
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = Snow, fontSize = 13.sp, modifier = Modifier.width(72.dp))
                Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(Color.White.copy(.12f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fill.coerceIn(0f, 1f)).background(Gold))
                }
                Text(if (rows.isEmpty()) "–" else "%.1f".format(avg), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
        val popular = rows.flatMap { it.tags }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3)
        if (popular.isNotEmpty()) Text(popular.joinToString("  •  ") { "${it.key} ${it.value}" }, color = Lime, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        Chip(if (open) "Tutup" else "Beri nilai rinci", Modifier.padding(top = 12.dp), on = !open) { open = !open }
        AnimatedVisibility(open) {
            Column {
                aspectNames.forEachIndexed { i, name ->
                    Text("$name: ${mine[i]}/10", color = Snow, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    Slider(
                        mine[i].toFloat(), { v -> mine = mine.toMutableList().also { it[i] = Math.round(v) } },
                        valueRange = 1f..10f, steps = 8,
                        colors = SliderDefaults.colors(thumbColor = Lime, activeTrackColor = Lime)
                    )
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    moodTags.forEach { t -> Chip(t, on = t in tags) { tags = if (t in tags) tags - t else tags + t } }
                }
                Chip(if (task.busy) "Menyimpan…" else "Simpan nilai rinci", Modifier.padding(top = 10.dp), on = true) {
                    task.run { Social.saveAspects(key, mine, tags.toList()); reload(); open = false }
                }
            }
        }
        task.message?.let { Text(it, color = Green, fontSize = 12.sp) }
    }
}
