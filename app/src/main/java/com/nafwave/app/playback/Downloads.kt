package com.nafwave.app.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

/** Unduhan offline. File selesai = ada di folder offline; saat diputar, service memakainya tanpa internet. */
object Downloads {
    private var ctx: Context? = null
    private var dir: File? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()

    var items by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    /** mediaId -> 0f..1f untuk unduhan yang sedang berjalan. */
    var progress by mutableStateOf<Map<String, Float>>(emptyMap())
        private set
    var wifiOnly by mutableStateOf(true)
        private set

    fun init(context: Context) {
        if (ctx != null) return
        val app = context.applicationContext
        ctx = app
        dir = File(app.filesDir, "offline").also { it.mkdirs() }
        val p = app.getSharedPreferences("downloads", Context.MODE_PRIVATE)
        wifiOnly = p.getBoolean("wifi", true)
        items = Library.decode(JSONArray(p.getString("items", "[]")))
            .filter { file(it.mediaId) != null }
    }

    fun updateWifiOnly(value: Boolean) {
        wifiOnly = value
        ctx?.getSharedPreferences("downloads", Context.MODE_PRIVATE)?.edit()?.putBoolean("wifi", value)?.apply()
    }

    private fun name(id: String) =
        MessageDigest.getInstance("MD5").digest(id.toByteArray()).joinToString("") { "%02x".format(it) } + ".audio"

    /** Aman dipanggil dari thread mana pun (dipakai thread loader pemutar). */
    fun file(id: String): File? = dir?.let { File(it, name(id)) }?.takeIf { it.exists() && it.length() > 0 }

    fun isDownloaded(item: MediaItem) = items.any { it.mediaId == item.mediaId }

    fun canDownload(item: MediaItem) = item.mediaId.startsWith("http")

    private fun toast(text: String) {
        val c = ctx ?: return
        android.os.Handler(android.os.Looper.getMainLooper()).post { Toast.makeText(c, text, Toast.LENGTH_SHORT).show() }
    }

    fun onWifi(): Boolean {
        val cm = ctx?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun setProgress(id: String, value: Float?) {
        progress = if (value == null) progress - id else progress + (id to value)
    }

    /** [kbps] = batas bitrate pilihan pengguna (0 = tertinggi); null memakai default di setelan. */
    fun download(item: MediaItem, kbps: Int? = null) {
        val id = item.mediaId
        if (!canDownload(item) || isDownloaded(item) || id in progress) return
        if (wifiOnly && !onWifi()) { toast("Pengaturan: hanya unduh lewat Wi-Fi. Matikan di Koleksi > Offline."); return }
        val target = File(dir ?: return, name(id))
        scope.launch {
            withContext(Dispatchers.Main) { setProgress(id, 0f) }
            val part = File(target.path + ".part")
            try {
                val url = YouTube.audioUrl(id, kbps ?: Settings.downloadKbps)
                val request = Request.Builder().url(url).header("User-Agent", YouTube.USER_AGENT).build()
                client.newCall(request).execute().use { r ->
                    if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                    val body = r.body ?: throw IOException("Kosong")
                    val total = body.contentLength().coerceAtLeast(1)
                    var done = 0L
                    var last = -1
                    part.outputStream().use { out ->
                        body.byteStream().use { input ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                val pct = (done * 100 / total).toInt().coerceIn(0, 99)
                                if (pct != last) {
                                    last = pct
                                    withContext(Dispatchers.Main) { setProgress(id, pct / 100f) }
                                }
                            }
                        }
                    }
                }
                if (!part.renameTo(target)) throw IOException("Gagal menyimpan")
                withContext(Dispatchers.Main) {
                    items = listOf(item) + items.filter { it.mediaId != id }
                    persist()
                    setProgress(id, null)
                }
                toast("Terunduh: ${item.mediaMetadata.title}")
            } catch (e: Exception) {
                part.delete()
                withContext(Dispatchers.Main) { setProgress(id, null) }
                toast("Gagal mengunduh. Periksa internet lalu coba lagi.")
            }
        }
    }

    /** Ukuran semua file unduhan, dalam byte. */
    fun sizeBytes(): Long = dir?.listFiles()?.sumOf { it.length() } ?: 0L

    fun clearAll() {
        dir?.listFiles()?.forEach { it.delete() }
        items = emptyList()
        persist()
    }

    fun remove(item: MediaItem) {
        file(item.mediaId)?.delete()
        items = items.filter { it.mediaId != item.mediaId }
        persist()
    }

    private fun persist() {
        ctx?.getSharedPreferences("downloads", Context.MODE_PRIVATE)?.edit()
            ?.putString("items", Library.encode(items).toString())?.apply()
    }
}
