package com.nafwave.app.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import android.widget.RemoteViews
import com.nafwave.app.R

/** Widget layar utama: lagu yang sedang diputar, tombol sebelumnya/putar/berikutnya, dan pintasan Cari. */
class NafWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        ids.forEach { m.updateAppWidget(it, build(c)) }
    }

    companion object {
        private const val PREFS = "nafwave_widget"

        /** Dipanggil service pemutar tiap lagu atau status putar berubah. */
        fun save(c: Context, title: String?, artist: String?, playing: Boolean) {
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("title", title ?: "").putString("artist", artist ?: "").putBoolean("playing", playing).apply()
            runCatching {
                val m = AppWidgetManager.getInstance(c)
                val ids = m.getAppWidgetIds(ComponentName(c, NafWidget::class.java))
                if (ids.isNotEmpty()) ids.forEach { m.updateAppWidget(it, build(c)) }
            }
        }

        private fun key(c: Context, code: Int, request: Int): PendingIntent {
            val i = Intent(Intent.ACTION_MEDIA_BUTTON).setClass(c, PlaybackService::class.java)
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))
            return PendingIntent.getForegroundService(c, request, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private fun build(c: Context): RemoteViews {
            val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val v = RemoteViews(c.packageName, R.layout.widget_player)
            val title = p.getString("title", "").orEmpty()
            v.setTextViewText(R.id.w_title, title.ifBlank { "NafWave" })
            v.setTextViewText(R.id.w_artist, p.getString("artist", "").orEmpty().ifBlank { com.nafwave.app.playback.Tr.tc(c, "Ketuk untuk membuka") })
            v.setImageViewResource(R.id.w_play, if (p.getBoolean("playing", false)) R.drawable.ic_w_pause else R.drawable.ic_w_play)
            v.setOnClickPendingIntent(R.id.w_play, key(c, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 1))
            v.setOnClickPendingIntent(R.id.w_next, key(c, KeyEvent.KEYCODE_MEDIA_NEXT, 2))
            v.setOnClickPendingIntent(R.id.w_prev, key(c, KeyEvent.KEYCODE_MEDIA_PREVIOUS, 3))
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val open = Intent(Intent.ACTION_VIEW).setClassName(c.packageName, "com.nafwave.app.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            v.setOnClickPendingIntent(R.id.w_search, PendingIntent.getActivity(c, 4, Intent(open).putExtra("open", "search"), flags))
            v.setOnClickPendingIntent(R.id.w_logo, PendingIntent.getActivity(c, 5, Intent(open), flags))
            v.setOnClickPendingIntent(R.id.w_title, PendingIntent.getActivity(c, 5, Intent(open), flags))
            return v
        }
    }
}
