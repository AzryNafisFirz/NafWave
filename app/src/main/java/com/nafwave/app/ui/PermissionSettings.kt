package com.nafwave.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as Sys
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nafwave.app.playback.Reminder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Pintasan ke halaman izin sistem, sama seperti yang tampil di Info aplikasi. */
@Composable
fun PermissionsSection() {
    val ctx = LocalContext.current
    val pkg = Uri.parse("package:${ctx.packageName}")
    PermRow(ctx, "Muncul di atas", "Mini player melayang di atas aplikasi lain.",
        Intent(Sys.ACTION_MANAGE_OVERLAY_PERMISSION, pkg))
    PermRow(ctx, "Instal aplikasi yg tdk dikenal", "Dipakai untuk memasang pembaruan NafWave dari APK.",
        if (Build.VERSION.SDK_INT >= 26) Intent(Sys.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkg) else null)
    PermRow(ctx, "Alarm & pengingat", "Pengingat tepat waktu untuk lagu dan acara dengar bersama.",
        if (Build.VERSION.SDK_INT >= 31) Intent(Sys.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg) else null)
    PermRow(ctx, "Gambar dalam gambar", "Video tetap tampil kecil saat kamu keluar dari NafWave.",
        if (Build.VERSION.SDK_INT >= 26) Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", pkg) else null)
    PermRow(ctx, "Atur sebagai default", "Buka file audio dan tautan YouTube Music dengan NafWave.",
        if (Build.VERSION.SDK_INT >= 31) Intent(Sys.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, pkg) else null)
    PermRow(ctx, "Info aplikasi", "Semua izin dan penggunaan NafWave di pengaturan sistem.",
        Intent(Sys.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
}

@Composable
private fun PermRow(ctx: Context, title: String, hint: String, intent: Intent?) {
    Column(
        Modifier.fillMaxWidth().clickable {
            val i = (intent ?: Intent(Sys.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // Bila halaman khusus tidak ada di perangkat, buka Info aplikasi saja.
            runCatching { ctx.startActivity(i) }.onFailure {
                runCatching {
                    ctx.startActivity(Intent(Sys.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }.padding(vertical = 8.dp)
    ) {
        Text(title, color = Snow)
        Text(hint, color = Muted, fontSize = 13.sp)
    }
}

/** Pengingat dengar harian: saklar dan jam. */
@Composable
fun ReminderSection() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Reminder.enabled(ctx)) }
    var h by remember { mutableStateOf(Reminder.hour(ctx)) }
    var m by remember { mutableStateOf(Reminder.minute(ctx)) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Pengingat dengar harian", color = Snow)
            Text("Notifikasi tiap hari di jam pilihanmu supaya streak tidak putus.", color = Muted, fontSize = 13.sp)
        }
        GlassSwitch(on, onChange = { on = it; Reminder.setEnabled(ctx, it) })
    }
    if (on) {
        Text(
            "Jam %02d:%02d  ·  ketuk untuk ubah".format(h, m), color = Snow,
            modifier = Modifier.fillMaxWidth().clickable {
                android.app.TimePickerDialog(ctx, { _, hh, mm ->
                    h = hh; m = mm; Reminder.setTime(ctx, hh, mm)
                }, h, m, true).show()
            }.padding(top = 10.dp, bottom = 4.dp)
        )
    }
}
