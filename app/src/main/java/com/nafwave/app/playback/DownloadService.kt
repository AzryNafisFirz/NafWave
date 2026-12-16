package com.nafwave.app.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nafwave.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Menjaga proses tetap hidup selama unduh banyak lagu (atau melengkapi unduhan) berjalan di latar belakang.
 * Unduhannya sendiri tetap dikerjakan [Downloads]; service ini hanya menampilkan notifikasi progres
 * dan berhenti sendiri saat tidak ada pekerjaan tersisa.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, com.nafwave.app.playback.Tr.tc(this, "Unduhan offline"), NotificationManager.IMPORTANCE_LOW))
        }
        val first = build("Menyiapkan unduhan…", 0, 0)
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(ID, first)
        if (loop?.isActive != true) loop = scope.launch {
            var idle = 0
            while (true) {
                val total = Downloads.batchTotal
                val done = Downloads.batchDone + Downloads.batchFailed
                val completing = Downloads.completeTotal
                when {
                    total > 0 -> {
                        idle = 0
                        notify(build("Mengunduh lagu $done/$total", total, done))
                    }
                    completing > 0 -> {
                        idle = 0
                        notify(build("Melengkapi unduhan ${Downloads.completeDone}/$completing", completing, Downloads.completeDone))
                    }
                    else -> if (++idle >= 3) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return@launch }
                }
                delay(700)
            }
        }
        return START_NOT_STICKY
    }

    private fun notify(n: Notification) = getSystemService(NotificationManager::class.java).notify(ID, n)

    private fun build(text: String, max: Int, now: Int): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("NafWave")
            .setContentText(com.nafwave.app.playback.Tr.tc(this, text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(max, now, max == 0)
            .build()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "downloads"
        private const val ID = 4107

        /** Panggil saat pengguna memulai pekerjaan unduh (aplikasi sedang tampil). Gagal memulai tidak menghentikan unduhan. */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java)) }
        }
    }
}
