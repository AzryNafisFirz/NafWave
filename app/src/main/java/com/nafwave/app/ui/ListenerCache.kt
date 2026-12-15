package com.nafwave.app.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.YouTube
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Jumlah putar lagu dari YouTube, diambil paling banyak 3 sekaligus dan disimpan selama aplikasi hidup. */
internal object PlayCache {
    val counts = mutableStateMapOf<String, Long>()
    private val asked = HashSet<String>()
    private val gate = Semaphore(3)
    private val scope = MainScope()

    fun want(id: String) {
        if (!id.startsWith("http") || !asked.add(id)) return
        scope.launch {
            gate.withPermit {
                val n = YouTube.songPlays(id)
                if (n == null) asked.remove(id) else counts[id] = n
            }
        }
    }
}

/** 1.234 -> "1,2 rb", 3.400.000 -> "3,4 jt". */
internal fun compact(n: Long): String {
    fun f(v: Double, unit: String) = (if (v >= 100) "%.0f".format(v) else "%.1f".format(v).removeSuffix(".0").removeSuffix(",0")).replace('.', ',') + " $unit"
    return when {
        n >= 1_000_000_000 -> f(n / 1e9, "M")
        n >= 1_000_000 -> f(n / 1e6, "jt")
        n >= 1_000 -> f(n / 1e3, "rb")
        else -> n.toString()
    }
}

@Composable
internal fun RowListeners(id: String) {
    LaunchedEffect(id) { PlayCache.want(id) }
    PlayCache.counts[id]?.let { Text("${compact(it)} kali diputar", color = Muted, fontSize = 13.sp, maxLines = 1) }
}
