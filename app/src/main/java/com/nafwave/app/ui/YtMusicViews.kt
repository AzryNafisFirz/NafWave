package com.nafwave.app.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nafwave.app.playback.Library
import com.nafwave.app.playback.YtMusic
import com.nafwave.app.playback.YtPlaylist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YtLoginDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Ink).statusBarsPadding()) {
            AndroidView(
                modifier = Modifier.fillMaxSize().padding(top = 48.dp),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = YtMusic.BROWSER_UA
                        CookieManager.getInstance().setAcceptCookie(true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String) {
                                if (!url.startsWith("https://music.youtube.com")) return
                                val raw = CookieManager.getInstance().getCookie("https://music.youtube.com") ?: return
                                if (YtMusic.accept(context, raw)) onClose()
                            }
                        }
                        loadUrl(YtMusic.LOGIN_URL)
                    }
                },
                onRelease = { it.destroy() }
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Masuk ke Google", color = Snow, fontSize = 18.sp, fontFamily = Display, modifier = Modifier.weight(1f))
                GlassMini("Tutup", accent = Muted) { onClose() }
            }
        }
    }
}

/** Masuk ke akun YouTube Music, pilih playlist, lalu salin ke pustaka NafWave. */
@Composable
fun YtMusicImportDialog(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { YtMusic.init(context) }
    var lists by remember { mutableStateOf<List<YtPlaylist>?>(null) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var login by remember { mutableStateOf(false) }

    LaunchedEffect(YtMusic.cookie) {
        lists = null
        if (!YtMusic.loggedIn) return@LaunchedEffect
        status = "Membaca pustaka akunmu..."
        try {
            val found = YtMusic.playlists()
            lists = found
            picked = found.map { it.id }.toSet()
            status = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = e.message ?: "Gagal membaca pustaka. Cek internet."
        }
    }

    fun start() {
        val chosen = lists.orEmpty().filter { it.id in picked }
        busy = true
        scope.launch {
            try {
                var songsTotal = 0
                chosen.forEachIndexed { index, p ->
                    status = "(${index + 1}/${chosen.size}) Mengambil \"${p.title}\"..."
                    val songs = YtMusic.songs(p.id) { status = "(${index + 1}/${chosen.size}) \"${p.title}\": $it lagu..." }
                    if (songs.isEmpty()) return@forEachIndexed
                    songsTotal += songs.size
                    if (p.id == "VLLM") Library.addFavorites(songs)
                    else {
                        var name = p.title.take(50)
                        var n = 2
                        while (name in Library.playlists) name = "${p.title.take(44)} ($n)".also { n++ }
                        Library.setPlaylist(name, songs)
                    }
                }
                status = "Selesai: $songsTotal lagu dari ${chosen.size} daftar masuk ke pustaka."
                finished = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = e.message ?: "Gagal. Cek internet."
            } finally {
                busy = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDone() },
        title = { Text("YouTube Music") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!YtMusic.loggedIn) {
                    Text(
                        "Masuk dengan akun Google yang sama dengan YouTube Music. Loginnya lewat halaman resmi Google; " +
                            "NafWave tidak melihat password-mu dan hanya menyimpan sesi di HP ini.",
                        color = Muted, fontSize = 13.sp
                    )
                } else if (!finished) {
                    lists?.let { all ->
                        Text("Pilih yang mau disalin:", color = Muted, fontSize = 13.sp)
                        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                            all.forEach { p ->
                                Row(
                                    Modifier.fillMaxWidth().clickable(enabled = !busy) {
                                        picked = if (p.id in picked) picked - p.id else picked + p.id
                                    }.padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        p.id in picked, null, enabled = !busy,
                                        colors = CheckboxDefaults.colors(checkedColor = Green, uncheckedColor = Muted, checkmarkColor = Ink)
                                    )
                                    Column(Modifier.padding(start = 8.dp)) {
                                        Text(p.title, color = Snow, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (p.subtitle.isNotBlank()) Text(p.subtitle, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
                status?.let { Text(it, color = Green) }
                if (busy || (YtMusic.loggedIn && lists == null && status != null && !status!!.contains("habis") && !status!!.contains("Gagal"))) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            when {
                finished -> GlassMini("Selesai") { onDone() }
                !YtMusic.loggedIn -> GlassMini("Masuk dengan Google") { login = true }
                else -> GlassMini("Impor ${picked.size}", enabled = !busy && picked.isNotEmpty() && lists != null) { start() }
            }
        },
        dismissButton = {
            if (!busy && !finished) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (YtMusic.loggedIn) GlassMini("Keluar akun", accent = Muted) { YtMusic.logout(); lists = null; status = null }
                    GlassMini("Batal", accent = Muted) { onDone() }
                }
            }
        }
    )
    if (login) YtLoginDialog { login = false }
}
