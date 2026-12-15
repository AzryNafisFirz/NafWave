package com.nafwave.app.ui

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Tujuan yang diminta dari luar aplikasi: shortcut tekan lama ikon atau tombol "Konfigurasikan" di info aplikasi. */
object Launch {
    const val EXTRA = "open"
    var target by mutableStateOf<String?>(null)

    fun from(intent: Intent?) {
        intent ?: return
        target = when {
            intent.action == Intent.ACTION_APPLICATION_PREFERENCES -> "settings"
            else -> intent.getStringExtra(EXTRA)
        }
    }
}
