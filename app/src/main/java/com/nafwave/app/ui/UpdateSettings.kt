package com.nafwave.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.BuildConfig
import com.nafwave.app.playback.Updater
import kotlinx.coroutines.launch

/** Pembaruan aplikasi: cek rilis, perbarui dari dalam aplikasi, pemberitahuan, dan pembaruan otomatis. */
@Composable
fun UpdateSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var notify by remember { mutableStateOf(Updater.notifyEnabled(ctx)) }
    var auto by remember { mutableStateOf(Updater.autoEnabled(ctx)) }
    val st = Updater.state
    LaunchedEffect(Unit) { if (st is Updater.State.Idle) Updater.check() }

    Text("Versi terpasang ${BuildConfig.VERSION_NAME}", color = Snow, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    val line = when (st) {
        is Updater.State.Idle -> ""
        is Updater.State.Checking -> "Memeriksa pembaruan…"
        is Updater.State.UpToDate -> "NafWave sudah versi terbaru."
        is Updater.State.Available -> "Versi ${st.info.version} tersedia" +
            (if (st.info.size > 0) " (${st.info.size / 1_048_576} MB)." else ".")
        is Updater.State.Downloading -> "Mengunduh… ${st.percent}%"
        is Updater.State.Installing -> "Memasang pembaruan…"
        is Updater.State.Failed -> st.message
    }
    if (line.isNotEmpty()) Text(line, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    if (st is Updater.State.Available && st.info.notes.isNotBlank())
        Text(st.info.notes.take(400), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))

    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (st is Updater.State.Available)
            NafTab("Perbarui sekarang", true, Green) { scope.launch { Updater.updateNow(ctx, st.info) } }
        if (st !is Updater.State.Checking && st !is Updater.State.Downloading && st !is Updater.State.Installing)
            NafTab("Cek pembaruan", false, Blue) { scope.launch { Updater.check() } }
    }

    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Beri tahu saat ada versi baru", color = Snow)
            Text("Notifikasi muncul meski NafWave tidak dibuka.", color = Muted, fontSize = 13.sp)
        }
        GlassSwitch(notify, onChange = { notify = it; Updater.setNotify(ctx, it) })
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Perbarui otomatis", color = Snow)
            Text("Unduh dan pasang sendiri lewat Wi-Fi. Pemasangan pertama tetap meminta konfirmasi.", color = Muted, fontSize = 13.sp)
        }
        GlassSwitch(auto, onChange = {
            auto = it; Updater.setAuto(ctx, it)
            if (it && !Updater.canInstall(ctx)) Updater.openInstallPermission(ctx)
        })
    }
}
