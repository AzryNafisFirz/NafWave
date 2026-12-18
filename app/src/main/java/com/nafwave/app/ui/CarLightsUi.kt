package com.nafwave.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.CarLights
import com.nafwave.app.playback.Tr

/** Pengaturan > Car lights: pilih lampu BLE, uji warna, dan lihat warna terakhir yang dikirim. */
@Composable
fun CarLightsPage() {
    val ctx = LocalContext.current
    val on = rememberBoolPref("car_lights", false)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) CarLights.scan()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(toggleRow()) {
            ToggleBody("Car lights", "Kirim warna dominan sampul lagu ke lampu LED Bluetooth saat lagu berganti.", on.value) {
                on.value = it
                if (it) CarLights.autoConnect() else CarLights.disconnect()
            }
        }
        NafHint("Eksperimental: protokol cocok dengan lampu keluarga ELK-BLEDOM (termasuk banyak lampu Magic CarLight). Model lain mungkin tidak merespons.")
        SettingsCard(glow = Amber) {
            Text(Tr.t("Status") + ": " + Tr.t(CarLights.status), color = Snow)
            CarLights.lastColor?.let { c ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Tr.t("Warna terakhir"), color = Muted, fontSize = 13.sp)
                    Row(Modifier.size(22.dp).clip(CircleShape).background(Color(c))) {}
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(if (CarLights.scanning) "Mencari..." else "Cari lampu", Modifier.weight(1f), enabled = on.value && !CarLights.scanning) {
                    if (CarLights.hasPermission(ctx)) CarLights.scan() else ask.launch(CarLights.permissions())
                }
                GlassButton("Tes warna", Modifier.weight(1f), enabled = CarLights.connected) {
                    CarLights.send(android.graphics.Color.rgb((60..255).random(), (60..255).random(), (60..255).random()))
                }
            }
            if (CarLights.connected) TextButton(onClick = { CarLights.disconnect() }) { Text(Tr.t("Putuskan")) }
        }
        CarLights.found.sortedByDescending { it.likely }.forEach { f ->
            NafListRow(f.name, if (f.likely) Tr.t("Kemungkinan lampu LED") else f.address, Amber, NafIcons.Spa) {
                TextButton(onClick = { CarLights.connect(f.address) }) { Text(Tr.t("Hubungkan")) }
            }
        }
    }
}
