package com.nafwave.app.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.CrashLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Daftar crash yang tercatat. Ketuk satu untuk membuka isinya; bisa dibagikan atau dihapus semua. */
@Composable
fun CrashLogsScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    var open by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { CrashLog.refresh() }
    val entries = CrashLog.entries
    val fmt = remember { SimpleDateFormat("d MMM yyyy, HH:mm:ss", com.nafwave.app.playback.Tr.locale()) }

    Column(
        Modifier.fillMaxSize().livingEdges().driftingDots()
            .androidxPointerBlock().statusBarsPadding().navigationBarsPadding()
    ) {
        GlassTopBar("Crash logs", onClose)
        if (entries.isNotEmpty()) Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NafButton("Bagikan semua", primary = true) {
                val all = entries.joinToString("\n\n----------\n\n") { it.text }
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, all), com.nafwave.app.playback.Tr.t("Bagikan crash logs")))
            }
            NafButton("Hapus semua", accent = Coral) { CrashLog.clear(); open = null }
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp)) {
            if (entries.isEmpty()) item { NafHint("Belum ada crash tercatat. Kalau NafWave berhenti tiba-tiba, catatannya muncul di sini.") }
            items(entries, key = { it.time }) { e ->
                val shown = open == e.time
                NafListRow(e.title, fmt.format(Date(e.time)), Coral, NafIcons.Bolt, onClick = { open = if (shown) null else e.time }) {
                    NafMini(if (shown) "Tutup" else "Buka", accent = Coral) { open = if (shown) null else e.time }
                }
                if (shown) {
                    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).nafPanel(20.dp, Coral, .5f).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SelectionContainer { Text(e.text, color = Muted, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace) }
                        NafMini("Bagikan", accent = Blue) {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, e.text), com.nafwave.app.playback.Tr.t("Bagikan crash log")))
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.androidxPointerBlock(): Modifier = this.then(
    Modifier.pointerInput(Unit) { detectTapGestures {} }
)
