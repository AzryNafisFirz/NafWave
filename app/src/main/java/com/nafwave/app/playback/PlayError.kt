package com.nafwave.app.playback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.PlaybackException

/** Penyebab asli kegagalan putar terakhir. Diisi di service, karena controller tidak menerima rinciannya. */
object PlayError {
    var detail by mutableStateOf("")
        private set

    fun set(error: PlaybackException) {
        val chain = generateSequence<Throwable>(error) { it.cause }.take(6).toList()
        // Alamat audio dibuang agar tangkapan layar tidak memuat tautan panjang atau IP.
        val causes = chain.drop(1).joinToString("\n") {
            "${it.javaClass.simpleName}: ${it.message.orEmpty().replace(Regex("https?://\\S+"), "[url]").take(160)}"
        }
        detail = "${error.errorCodeName}\n$causes"
    }
}
