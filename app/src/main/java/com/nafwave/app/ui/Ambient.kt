package com.nafwave.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos

/**
 * Fase 0..1 untuk animasi latar yang lambat. Diperbarui paling cepat 30 kali per detik: gerakannya
 * tetap halus di mata, tetapi latar dan kaca di atasnya tidak digambar ulang 120 kali per detik.
 */
@Composable
fun rememberAmbientPhase(periodMillis: Int): State<Float> {
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(periodMillis) {
        val period = periodMillis * 1_000_000L
        var last = 0L
        while (true) withFrameNanos { now ->
            if (now - last >= 32_000_000L) {
                last = now
                phase.floatValue = (now % period).toFloat() / period
            }
        }
    }
    return phase
}
