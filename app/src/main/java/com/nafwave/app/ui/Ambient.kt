package com.nafwave.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.nafwave.app.playback.Settings

/** Satu jam bersama untuk semua animasi latar (gradien hidup, titik melayang, kilau kaca), maksimal 30 kali per detik. */
object AmbientClock {
    var nanos by mutableLongStateOf(0L)
        internal set
}

/** Panggil sekali di akar UI. Satu loop frame menggantikan loop terpisah per layar/modifier. Mode hemat: berhenti. */
@Composable
fun AmbientClockHost() {
    val saver = Settings.saver
    LaunchedEffect(saver) {
        if (saver) return@LaunchedEffect
        var last = 0L
        while (true) withFrameNanos { now ->
            if (now - last >= 32_000_000L) {
                last = now
                AmbientClock.nanos = now
            }
        }
    }
}

/**
 * Fase 0..1 untuk animasi latar yang lambat. Diperbarui paling cepat 30 kali per detik: gerakannya
 * tetap halus di mata, tetapi latar dan kaca di atasnya tidak digambar ulang 120 kali per detik.
 */
@Composable
fun rememberAmbientPhase(periodMillis: Int): State<Float> {
    val period = periodMillis * 1_000_000L
    // Dibaca hanya saat menggambar; berubah mengikuti [AmbientClock].
    return remember(period) { derivedStateOf { (AmbientClock.nanos % period).toFloat() / period } }
}
