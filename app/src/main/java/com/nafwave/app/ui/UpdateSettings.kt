package com.nafwave.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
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

    var showNotes by remember { mutableStateOf(false) }
    if (st is Updater.State.Available) {
        Box(Modifier.padding(top = 8.dp)) { NafTab("Apa yang baru", false, Violet) { showNotes = true } }
        if (showNotes) WhatsNewDialog(st.info) { showNotes = false }
    }

    var showHistory by remember { mutableStateOf(false) }
    Box(Modifier.padding(top = 8.dp)) { NafTab("Riwayat pembaruan", false, Sky) { showHistory = true } }
    if (showHistory) UpdateHistoryDialog { showHistory = false }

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
    Row(Modifier.padding(top = 10.dp)) { NafTab("Pengaturan notifikasi Android", false, Sky) { Updater.openNotificationSettings(ctx) } }
}

/** Dialog "Apa yang baru" (setara Metrolist): catatan rilis lengkap, Tidak sekarang / Perbarui. */
@Composable
fun WhatsNewDialog(info: Updater.Info, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.clip(RoundedCornerShape(26.dp)).background(Ink).padding(20.dp)) {
            Text("NafWave ${info.version} tersedia", color = Snow, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Apa yang baru", color = Green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
            Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp)) {
                val notes = Updater.cleanNotes(info.notes)
                Text(if (notes.isBlank()) "Tidak ada catatan rilis." else notes, color = Muted, fontSize = 13.sp)
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
                GlassButton("Tidak sekarang", Modifier.weight(1f), accent = Muted) { onDismiss() }
                GlassButton("Perbarui", Modifier.weight(1f)) { scope.launch { Updater.updateNow(ctx, info) }; onDismiss() }
            }
        }
    }
}

/** Dipasang di App: sekali per versi baru, tampilkan dialog "Apa yang baru" saat NafWave dibuka. */
@Composable
fun UpdatePrompt() {
    val ctx = LocalContext.current
    var info by remember { mutableStateOf<Updater.Info?>(null) }
    LaunchedEffect(Unit) {
        if (!Updater.notifyEnabled(ctx)) return@LaunchedEffect
        val found = runCatching { Updater.fetchLatest() }.getOrNull() ?: return@LaunchedEffect
        if (!Updater.wasPrompted(ctx, found.version)) { Updater.markPrompted(ctx, found.version); info = found }
    }
    info?.let { WhatsNewDialog(it) { info = null } }
}


/** Riwayat pembaruan (setara Metrolist): daftar versi sebelumnya lengkap dengan tanggal dan catatan rilis. */
@Composable
fun UpdateHistoryDialog(onDismiss: () -> Unit) {
    var list by remember { mutableStateOf<List<Updater.Release>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try { list = Updater.history() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "tidak ada koneksi" }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Ink).padding(18.dp)) {
            Text("Riwayat pembaruan", color = Snow, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(top = 10.dp)) {
                when {
                    error != null -> Text("Gagal memuat: $error", color = Muted, fontSize = 13.sp)
                    list == null -> NafSkeletonRows(3)
                    list!!.isEmpty() -> Text("Belum ada riwayat rilis.", color = Muted, fontSize = 13.sp)
                    else -> list!!.forEach { r ->
                        val current = r.version == BuildConfig.VERSION_NAME
                        Text(r.version + (if (current) " (terpasang)" else ""), color = if (current) Green else Snow, fontWeight = FontWeight.SemiBold)
                        if (r.date.isNotBlank()) Text(r.date, color = Muted, fontSize = 12.sp)
                        Text(r.notes.ifBlank { "Tidak ada catatan rilis." }.take(600), color = Muted, fontSize = 13.sp,
                            modifier = Modifier.padding(top = 2.dp, bottom = 14.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) { NafMini("Tutup", onClick = onDismiss) }
        }
    }
}
