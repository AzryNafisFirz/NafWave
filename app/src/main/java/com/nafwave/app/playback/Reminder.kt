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

/** Pengingat dengar harian: satu alarm per hari, dijadwalkan ulang setiap kali berbunyi. */
object Reminder {
    private const val CHANNEL = "daily_reminder"
    private fun prefs(c: Context) = c.getSharedPreferences("reminder", Context.MODE_PRIVATE)

    fun enabled(c: Context) = prefs(c).getBoolean("on", false)
    fun hour(c: Context) = prefs(c).getInt("h", 19)
    fun minute(c: Context) = prefs(c).getInt("m", 0)

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("on", on).apply()
        if (on) schedule(c) else cancel(c)
    }

    fun setTime(c: Context, h: Int, m: Int) {
        prefs(c).edit().putInt("h", h).putInt("m", m).apply()
        if (enabled(c)) schedule(c)
    }

    private fun intent(c: Context) = PendingIntent.getBroadcast(
        c, 4201, Intent(c, ReminderReceiver::class.java),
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
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, intent(c))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, intent(c))
        }
    }

    fun cancel(c: Context) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(intent(c))
    }

    fun notify(c: Context) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, com.nafwave.app.playback.Tr.tc(c, "Pengingat dengar"), NotificationManager.IMPORTANCE_DEFAULT))
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(
            c, 4202, c.packageManager.getLaunchIntentForPackage(c.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(com.nafwave.app.playback.Tr.tc(c, "Waktunya dengar musik"))
            .setContentText(com.nafwave.app.playback.Tr.tc(c, "Buka NafWave dan lanjutkan streak-mu hari ini."))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(c).notify(4203, n) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (!Reminder.enabled(c)) return
        Reminder.notify(c)
        Reminder.schedule(c)
    }
}

/** Jadwalkan ulang setelah HP dinyalakan ulang atau aplikasi diperbarui. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (Reminder.enabled(c)) Reminder.schedule(c)
        if (MorningMusic.enabled(c)) MorningMusic.schedule(c)
    }
}
