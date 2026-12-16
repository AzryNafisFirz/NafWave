package com.nafwave.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.DeviceConnect

/** Isi Pengaturan > Device Connect: nama perangkat, kode penyandingan, perangkat terdekat, perangkat tersandingkan. */
@Composable
fun DeviceConnectPage(on: Boolean) {
    val ctx = LocalContext.current
    DisposableEffect(on) {
        if (on) DeviceConnect.start(ctx) else DeviceConnect.stop()
        onDispose { DeviceConnect.clearCode() }
    }
    if (!on) {
        SettingsCard { Text("Nyalakan Device Connect untuk mencari perangkat NafWave lain di Wi-Fi yang sama.", color = Muted, fontSize = 13.sp) }
        return
    }
    var name by remember { mutableStateOf(DeviceConnect.myName(ctx)) }
    SettingsCard {
        Text("Nama perangkat ini", color = Snow, fontWeight = FontWeight.SemiBold)
        GlassField(name, { name = it.take(24); DeviceConnect.setMyName(ctx, name) }, "Nama perangkat")
    }
    var myCode by remember { mutableStateOf<String?>(null) }
    SettingsCard(glow = Violet) {
        Text("Sandingkan perangkat", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("Di perangkat A tekan \"Tampilkan kode\". Di perangkat B pilih A dari daftar di bawah lalu masukkan kodenya. Kedua perangkat harus terhubung ke Wi-Fi yang sama.", color = Muted, fontSize = 13.sp)
        if (myCode != null) Text("Kode: $myCode", color = Green, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        GlassButton(if (myCode == null) "Tampilkan kode" else "Kode baru") { myCode = DeviceConnect.newCode() }
    }
    val paired by remember { derivedStateOf { DeviceConnect.pairedTick.size; DeviceConnect.paired(ctx) } }
    // Bila kode berhasil dipakai perangkat lain, kode dikosongkan oleh server.
    LaunchedEffect(DeviceConnect.pairedTick.size) { if (DeviceConnect.code == null) myCode = null }

    SettingsCard {
        Text("Perangkat terdekat", color = Snow, fontWeight = FontWeight.SemiBold)
        if (DeviceConnect.nearby.isEmpty()) Text("Mencari... Pastikan NafWave lain terbuka dengan Device Connect menyala.", color = Muted, fontSize = 13.sp)
        DeviceConnect.nearby.forEach { d ->
            var entering by remember(d.id) { mutableStateOf(false) }
            var typed by remember(d.id) { mutableStateOf("") }
            var busy by remember(d.id) { mutableStateOf(false) }
            Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(d.name + if (paired.containsKey(d.id)) "  ✓ tersandingkan" else "", color = Snow)
                if (!paired.containsKey(d.id)) {
                    if (!entering) GlassButton("Sandingkan") { entering = true }
                    else {
                        GlassField(typed, { typed = it.filter(Char::isDigit).take(4) }, "Kode 4 angka")
                        GlassButton(if (busy) "Memeriksa..." else "Kirim", enabled = typed.length == 4 && !busy) {
                            busy = true
                            DeviceConnect.pair(ctx, d, typed) { ok ->
                                busy = false
                                if (ok) { entering = false; typed = "" }
                                else Toast.makeText(ctx, com.nafwave.app.playback.Tr.t("Kode salah atau perangkat tidak terjangkau"), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
        }
    }
    SettingsCard {
        Text("Perangkat tersandingkan", color = Snow, fontWeight = FontWeight.SemiBold)
        if (paired.isEmpty()) Text("Belum ada.", color = Muted, fontSize = 13.sp)
        paired.forEach { (id, n) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(n, color = Snow)
                GlassButton("Lepas", accent = Coral) { DeviceConnect.unpair(ctx, id) }
            }
        }
        Text("Kontrol jarak jauh (putar, jeda, pindahkan lagu) menyusul di tahap 31b.", color = Muted, fontSize = 12.sp)
    }
}
