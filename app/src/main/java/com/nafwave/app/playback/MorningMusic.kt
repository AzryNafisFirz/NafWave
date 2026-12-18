package com.nafwave.app.playback

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar

/**
 * Musik pagi: pada jam pilihan, NafWave menampilkan notifikasi; ketuk notifikasi membuka NafWave dan
 * langsung memutar playlist pilihan. Android tidak mengizinkan aplikasi memulai pemutaran sendiri dari
 * latar belakang, jadi satu ketukan diperlukan.
 */
object MorningMusic {
    private const val CHANNEL = "morning_music"
    const val TARGET = "morning"
    private fun prefs(c: Context) = c.getSharedPreferences("morning_music", Context.MODE_PRIVATE)

    fun enabled(c: Context) = prefs(c).getBoolean("on", false)
    fun playlist(c: Context): String? = prefs(c).getString("playlist", null)?.takeIf { it.isNotBlank() }
    fun hour(c: Context) = prefs(c).getInt("h", 7)
    fun minute(c: Context) = prefs(c).getInt("m", 0)

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("on", on).apply()
        if (on) schedule(c) else cancel(c)
    }

    fun setPlaylist(c: Context, name: String?) {
        prefs(c).edit().putString("playlist", name ?: "").apply()
    }

    fun setTime(c: Context, h: Int, m: Int) {
        prefs(c).edit().putInt("h", h).putInt("m", m).apply()
        if (enabled(c)) schedule(c)
    }

    private fun alarmIntent(c: Context) = PendingIntent.getBroadcast(
        c, 4301, Intent(c, MorningMusicReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun schedule(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val t = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour(c)); set(Calendar.MINUTE, minute(c))
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, alarmIntent(c))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, alarmIntent(c))
        }
    }

    fun cancel(c: Context) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(alarmIntent(c))
    }

    fun notify(c: Context) {
        val name = playlist(c) ?: return
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, Tr.tc(c, "Musik pagi"), NotificationManager.IMPORTANCE_DEFAULT))
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val launch = (c.packageManager.getLaunchIntentForPackage(c.packageName) ?: return)
            .putExtra("open", TARGET)
        val open = PendingIntent.getActivity(
            c, 4302, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(Tr.tc(c, "Selamat pagi"))
            .setContentText(Tr.tc(c, "Ketuk untuk memutar") + ": " + name)
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(c).notify(4303, n) }
    }

    /** Putar playlist pilihan. Mengembalikan false bila playlist kosong atau sudah dihapus. */
    fun start(c: Context, player: PlayerState): Boolean {
        val songs = playlist(c)?.let { Library.playlists[it] }.orEmpty().filterNot { Blocklist.isBlocked(it) }
        if (songs.isEmpty()) return false
        player.play(songs, 0)
        return true
    }
}

class MorningMusicReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (!MorningMusic.enabled(c)) return
        MorningMusic.notify(c)
        MorningMusic.schedule(c)
    }
}
