package com.nafwave.app.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as Sys
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import com.nafwave.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Pembaruan dari rilis GitHub: cek, unduh, lalu pasang lewat PackageInstaller. */
object Updater {
    const val REPO = "AzryNafisFirz/NafWave"
    private const val CHANNEL = "app_update"

    data class Info(val version: String, val url: String, val size: Long, val notes: String)

    sealed class State {
        object Idle : State()
        object Checking : State()
        object UpToDate : State()
        data class Available(val info: Info) : State()
        data class Downloading(val percent: Int) : State()
        object Installing : State()
        data class Failed(val message: String) : State()
    }

    var state by mutableStateOf<State>(State.Idle)
    @Volatile var foreground = false

    private val http = Net.client.newBuilder().callTimeout(0, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private fun prefs(c: Context) = c.getSharedPreferences("updater", Context.MODE_PRIVATE)

    fun notifyEnabled(c: Context) = prefs(c).getBoolean("notify", true)
    fun autoEnabled(c: Context) = prefs(c).getBoolean("auto", false)
    fun setNotify(c: Context, v: Boolean) { prefs(c).edit().putBoolean("notify", v).apply(); schedule(c) }
    fun setAuto(c: Context, v: Boolean) { prefs(c).edit().putBoolean("auto", v).apply(); schedule(c) }

    fun canInstall(c: Context) = Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()

    /** Buka layar izin "Instal aplikasi yg tdk dikenal" untuk NafWave. */
    fun openInstallPermission(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        runCatching {
            c.startActivity(Intent(Sys.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun newer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 }
        val a = parts(remote); val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Info rilis terbaru bila lebih baru dari versi terpasang, null bila sudah terbaru. */
    suspend fun fetchLatest(): Info? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json").build()
        http.newCall(req).execute().use { r ->
            if (r.code == 404) return@withContext null
            if (!r.isSuccessful) error("Server pembaruan membalas ${r.code}")
            val j = JSONObject(r.body!!.string())
            val tag = j.getString("tag_name").removePrefix("v")
            val assets = j.getJSONArray("assets")
            var url: String? = null; var size = 0L
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) { url = a.getString("browser_download_url"); size = a.optLong("size"); break }
            }
            if (url == null || !newer(tag, BuildConfig.VERSION_NAME)) null
            else Info(tag, url, size, j.optString("body"))
        }
    }

    data class Release(val version: String, val date: String, val notes: String)

    /** Daftar rilis sebelumnya (terbaru dulu) dari GitHub, untuk layar Riwayat pembaruan. */
    suspend fun history(): List<Release> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://api.github.com/repos/$REPO/releases?per_page=30")
            .header("Accept", "application/vnd.github+json").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("Server pembaruan membalas ${r.code}")
            val arr = org.json.JSONArray(r.body!!.string())
            (0 until arr.length()).map { arr.getJSONObject(it) }.filter { !it.optBoolean("draft") }.map {
                Release(it.getString("tag_name").removePrefix("v"), it.optString("published_at").take(10), it.optString("body"))
            }
        }
    }

    suspend fun check() {
        state = State.Checking
        state = try {
            fetchLatest()?.let { State.Available(it) } ?: State.UpToDate
        } catch (e: Exception) { State.Failed("Gagal memeriksa: ${e.message ?: "tidak ada koneksi"}") }
    }

    suspend fun download(c: Context, info: Info, onProgress: (Int) -> Unit = {}): File = withContext(Dispatchers.IO) {
        val dir = File(c.cacheDir, "update").apply { mkdirs() }
        dir.listFiles()?.forEach { if (!it.name.contains(info.version)) it.delete() }
        val file = File(dir, "NafWave-${info.version}.apk")
        if (file.exists() && info.size > 0 && file.length() == info.size) return@withContext file
        val part = File(dir, file.name + ".part")
        http.newCall(Request.Builder().url(info.url).build()).execute().use { r ->
            if (!r.isSuccessful) error("Unduhan gagal (${r.code})")
            val body = r.body!!; val total = body.contentLength().takeIf { it > 0 } ?: info.size
            var done = 0L; var last = -1
            body.byteStream().use { input -> part.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n); done += n
                    if (total > 0) { val p = (done * 100 / total).toInt(); if (p != last) { last = p; onProgress(p) } }
                }
            } }
        }
        part.renameTo(file); file
    }

    /** Pasang APK lewat sesi PackageInstaller. Sistem bisa meminta konfirmasi (ditangani InstallReceiver). */
    fun install(c: Context, apk: File) {
        val pi = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            apk.inputStream().use { i -> s.openWrite("nafwave.apk", 0, apk.length()).use { o -> i.copyTo(o); s.fsync(o) } }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val cb = PendingIntent.getBroadcast(c, id, Intent(c, InstallReceiver::class.java).setPackage(c.packageName), flags)
            s.commit(cb.intentSender)
        }
    }

    /** Dipakai tombol "Perbarui sekarang": unduh lalu pasang. */
    suspend fun updateNow(c: Context, info: Info) {
        if (!canInstall(c)) { openInstallPermission(c); state = State.Failed("Izinkan \"Instal aplikasi yg tdk dikenal\" untuk NafWave, lalu coba lagi."); return }
        try {
            state = State.Downloading(0)
            val f = download(c, info) { state = State.Downloading(it) }
            state = State.Installing
            install(c, f)
        } catch (e: Exception) { state = State.Failed("Gagal memperbarui: ${e.message}") }
    }

    private fun ensureChannel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26)
            (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(NotificationChannel(CHANNEL, com.nafwave.app.playback.Tr.tc(c, "Pembaruan aplikasi"), NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun notify(c: Context, id: Int, title: String, text: String, tap: PendingIntent?) {
        ensureChannel(c)
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(com.nafwave.app.playback.Tr.tc(c, title)).setContentText(com.nafwave.app.playback.Tr.tc(c, text)).setStyle(NotificationCompat.BigTextStyle().bigText(com.nafwave.app.playback.Tr.tc(c, text)))
            .setContentIntent(tap).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(c).notify(id, n) }
    }

    fun openApp(c: Context): PendingIntent {
        val i = (c.packageManager.getLaunchIntentForPackage(c.packageName) ?: Intent())
            .putExtra("open", "settings").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(c, 4301, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Pemeriksaan berkala tiap 6 jam selama pemberitahuan atau pembaruan otomatis menyala. */
    fun schedule(c: Context) {
        val wm = WorkManager.getInstance(c)
        if (!notifyEnabled(c) && !autoEnabled(c)) { wm.cancelUniqueWork("nafwave_update"); return }
        wm.enqueueUniquePeriodicWork(
            "nafwave_update", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        )
    }

    fun isMetered(c: Context) = (c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
    fun markNotified(c: Context, v: String) = prefs(c).edit().putString("notified", v).apply()
    fun wasPrompted(c: Context, v: String) = prefs(c).getString("prompted", null) == v
    fun markPrompted(c: Context, v: String) = prefs(c).edit().putString("prompted", v).apply()

    /** Buka pengaturan notifikasi Android untuk saluran pembaruan NafWave. */
    fun openNotificationSettings(c: Context) {
        ensureChannel(c)
        val i = Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.packageName)
            .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CHANNEL)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { c.startActivity(i) }.onFailure {
            runCatching {
                c.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    /** Catatan rilis GitHub (markdown) dibersihkan jadi teks biasa dengan butir "•". */
    fun cleanNotes(md: String): String = md.lines().map { l ->
        l.trim().replace(Regex("^#{1,6}\\s*"), "").replace(Regex("^[*-]\\s+"), "• ")
            .replace("**", "").replace("`", "").replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
    }.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()

    fun wasNotified(c: Context, v: String) = prefs(c).getString("notified", null) == v
}

class UpdateWorker(private val c: Context, params: WorkerParameters) : CoroutineWorker(c, params) {
    override suspend fun doWork(): Result {
        val info = try { Updater.fetchLatest() } catch (e: Exception) { return Result.retry() } ?: return Result.success()
        if (Updater.autoEnabled(c) && Updater.canInstall(c) && !Updater.isMetered(c)) {
            return try {
                val f = Updater.download(c, info)
                Updater.install(c, f)
                Result.success()
            } catch (e: Exception) { Result.retry() }
        }
        if (Updater.notifyEnabled(c) && !Updater.wasNotified(c, info.version)) {
            val extra = if (Updater.autoEnabled(c) && !Updater.canInstall(c)) " Izinkan \"Instal aplikasi yg tdk dikenal\" agar bisa otomatis." else ""
            Updater.notify(c, 4302, "NafWave ${info.version} tersedia", "Ketuk untuk membuka Setelan dan memperbarui.$extra", Updater.openApp(c))
            Updater.markNotified(c, info.version)
        }
        return Result.success()
    }
}

/** Hasil sesi pemasangan: meneruskan permintaan konfirmasi dari sistem bila perlu. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    else i.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (Updater.foreground) runCatching { c.startActivity(confirm) }
                else Updater.notify(c, 4303, "Pembaruan NafWave siap dipasang", "Ketuk untuk memasang.",
                    PendingIntent.getActivity(c, 4303, confirm, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> Updater.state = Updater.State.Failed(i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Pemasangan gagal.")
        }
    }
}
