package com.nafwave.app.playback

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject

data class Recognized(val title: String, val artist: String)

/**
 * Pengenalan lagu lewat mikrofon: rekam 10 detik, kirim ke AudD (token milik pengguna).
 * Ini bukan Shazam; Shazam butuh SDK dan token pengembang terpisah.
 */
object Recognizer {
    private const val SECONDS = 10
    private val client = OkHttpClient.Builder().readTimeout(40, TimeUnit.SECONDS).build()
    private var prefs: android.content.SharedPreferences? = null

    var hasToken by mutableStateOf(false)
        private set

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("recognize", Context.MODE_PRIVATE)
        hasToken = !prefs?.getString("audd", null).isNullOrBlank()
    }

    fun saveToken(token: String) {
        prefs?.edit()?.putString("audd", token.trim())?.apply()
        hasToken = token.isNotBlank()
    }

    fun clearToken() = saveToken("")

    /** Izin RECORD_AUDIO harus sudah diberikan. onTick menerima sisa detik rekaman. */
    suspend fun listen(context: Context, onTick: (Int) -> Unit, onSending: () -> Unit): Recognized {
        val token = prefs?.getString("audd", null)?.takeIf { it.isNotBlank() }
            ?: throw IOException("Isi token AudD dulu di Setelan > Pengenalan lagu.")
        val file = File(context.cacheDir, "recognize.m4a")
        try {
            record(context, file, onTick)
            onSending()
            return withContext(Dispatchers.IO) { send(token, file) }
        } finally {
            file.delete()
        }
    }

    private suspend fun record(context: Context, file: File, onTick: (Int) -> Unit) {
        val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(44100)
            recorder.setAudioEncodingBitRate(128_000)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            for (left in SECONDS downTo 1) {
                onTick(left)
                delay(1000)
            }
            recorder.stop()
        } catch (e: IOException) {
            throw IOException("Mikrofon tidak bisa dipakai.")
        } catch (e: IllegalStateException) {
            throw IOException("Mikrofon sedang dipakai aplikasi lain.")
        } finally {
            runCatching { recorder.release() }
        }
    }

    private fun send(token: String, file: File): Recognized {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("api_token", token)
            .addFormDataPart("file", "clip.m4a", file.asRequestBody("audio/mp4".toMediaType()))
            .build()
        val request = Request.Builder().url("https://api.audd.io/").post(body).build()
        client.newCall(request).execute().use {
            val json = runCatching { JSONObject(it.body?.string().orEmpty()) }.getOrNull()
                ?: throw IOException("Server pengenalan tidak merespons (${it.code}).")
            if (json.optString("status") == "error") {
                throw IOException(json.optJSONObject("error")?.optString("error_message").orEmpty().ifBlank { "Token AudD ditolak." })
            }
            val result = json.optJSONObject("result")
                ?: throw IOException("Lagu tidak dikenali. Dekatkan mikrofon ke sumber suara lalu coba lagi.")
            return Recognized(result.optString("title"), result.optString("artist"))
        }
    }
}
