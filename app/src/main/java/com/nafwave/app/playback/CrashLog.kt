package com.nafwave.app.playback

import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nafwave.app.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Satu catatan crash: nama file, waktu, dan isi lengkapnya. */
class CrashEntry(val file: File, val time: Long, val text: String) {
    val title: String get() = text.lineSequence().firstOrNull { it.startsWith("Exception:") }?.removePrefix("Exception: ") ?: "Crash"
}

/** Mencatat crash ke penyimpanan aplikasi (maksimal 10 terakhir) supaya bisa dilihat dan dibagikan dari dalam aplikasi. */
object CrashLog {
    private var dir: File? = null
    var entries by mutableStateOf<List<CrashEntry>>(emptyList())
        private set

    fun install(context: Context) {
        if (dir != null) return
        val folder = File(context.applicationContext.filesDir, "crash").also { it.mkdirs() }
        dir = folder
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(folder, thread, error) }
            previous?.uncaughtException(thread, error)
        }
        refresh()
    }

    private fun write(folder: File, thread: Thread, error: Throwable) {
        val now = System.currentTimeMillis()
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale("id", "ID")).format(Date(now))
        val body = buildString {
            appendLine("NafWave ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Waktu: $stamp")
            appendLine("Perangkat: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine("Exception: ${error.javaClass.simpleName}: ${error.message.orEmpty()}")
            appendLine()
            appendLine(android.util.Log.getStackTraceString(error))
        }
        File(folder, "crash_$now.txt").writeText(body)
        folder.listFiles()?.sortedByDescending { it.name }?.drop(10)?.forEach { it.delete() }
    }

    fun refresh() {
        val folder = dir ?: return
        entries = folder.listFiles()?.filter { it.name.startsWith("crash_") }?.sortedByDescending { it.name }
            ?.mapNotNull { f -> runCatching { CrashEntry(f, f.name.removePrefix("crash_").removeSuffix(".txt").toLong(), f.readText()) }.getOrNull() }
            .orEmpty()
    }

    fun clear() {
        dir?.listFiles()?.forEach { it.delete() }
        refresh()
    }
}
