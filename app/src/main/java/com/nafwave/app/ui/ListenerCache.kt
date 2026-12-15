package com.nafwave.app.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Social
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Menggabungkan permintaan dari banyak baris lagu menjadi satu panggilan, disimpan 5 menit. */
private object ListenerCache {
    val counts = mutableStateMapOf<String, Social.Listeners>()
    private val fetched = HashMap<String, Long>()
    private val pending = LinkedHashSet<String>()
    private val scope = MainScope()
    private var running = false

    fun want(id: String) {
        if (System.currentTimeMillis() - (fetched[id] ?: 0L) < 300_000) return
        pending.add(id)
        if (running) return
        running = true
        scope.launch {
            while (pending.isNotEmpty()) {
                delay(300)
                val batch = pending.take(50)
                pending.removeAll(batch.toSet())
                runCatching { Social.songListeners(batch) }.onSuccess { result ->
                    counts.putAll(result)
                    batch.forEach { fetched[it] = System.currentTimeMillis() }
                }
            }
            running = false
        }
    }
}

@Composable
internal fun RowListeners(id: String) {
    if (!id.startsWith("http") || Social.userId == null) return
    LaunchedEffect(id) { ListenerCache.want(id) }
    ListenerCache.counts[id]?.let { Text(it.label, color = Muted, fontSize = 11.sp, maxLines = 1) }
}
