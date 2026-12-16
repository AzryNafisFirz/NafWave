package com.nafwave.app.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nafwave.app.playback.Discord

/** Kartu akun Discord di Pengaturan > Discord. */
@Composable
fun DiscordAccountCard() {
    val ctx = LocalContext.current
    var user by remember { mutableStateOf(Discord.user(ctx)) }
    var show by remember { mutableStateOf(false) }
    SettingsCard {
        if (user.isNotBlank()) {
            Text("Masuk sebagai $user", color = Snow, fontWeight = FontWeight.SemiBold)
            Text("Akun tersambung. Lagu yang diputar tampil sebagai \"Mendengarkan NafWave\" di profil Discord. Perubahan saklar berlaku di lagu berikutnya.", color = Muted, fontSize = 13.sp)
            Text("Opsional, untuk sampul lagu: buat aplikasi di discord.com/developers/applications lalu tempel Application ID-nya.", color = Muted, fontSize = 12.sp)
            val app = rememberTextPref("discord_appid", "")
            GlassField(app.value, { app.value = it.filter(Char::isDigit).take(24) }, "Application ID (opsional)")
            GlassButton("Keluar", accent = Coral) { Discord.logout(ctx); user = "" }
        } else {
            Text("Status: belum login", color = Muted)
            Text("Masuk lewat halaman resmi Discord. Token disimpan hanya di perangkat ini.", color = Muted, fontSize = 13.sp)
            Text("Catatan: memakai akun pribadi untuk status seperti ini tidak resmi didukung Discord. Pakai dengan risiko sendiri, sebaiknya bukan akun utama.", color = Coral, fontSize = 12.sp)
            GlassButton("Masuk ke Discord") { show = true }
        }
    }
    if (show) DiscordLoginDialog(onDone = { name -> show = false; if (name != null) user = name }, onClose = { show = false })
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DiscordLoginDialog(onDone: (String?) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val main = remember { Handler(Looper.getMainLooper()) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true)) {
        Column(Modifier.fillMaxSize().background(Ink)) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Masuk ke Discord", color = Snow, fontWeight = FontWeight.SemiBold)
                GlassButton("Tutup", accent = Coral) { onClose() }
            }
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                CookieManager.getInstance().removeAllCookies(null)
                WebStorage.getInstance().deleteAllData()
                WebView(c).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun onToken(t: String) {
                            if (t.isBlank() || t == "null" || t == "undefined") return
                            Thread {
                                val name = Discord.login(ctx, t)
                                main.post {
                                    if (name != null) onDone(name)
                                    else Toast.makeText(ctx, com.nafwave.app.playback.Tr.t("Token tidak valid atau tidak ada koneksi"), Toast.LENGTH_SHORT).show()
                                }
                            }.start()
                        }
                    }, "NafDc")
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(v: WebView, url: String?) {
                            // Setelah login, Discord membuka /channels atau /app: ambil token dari localStorage.
                            if (url != null && (url.contains("discord.com/channels") || url.contains("discord.com/app"))) {
                                v.evaluateJavascript(
                                    "(function(){try{var f=document.createElement('iframe');document.body.appendChild(f);" +
                                        "var t=f.contentWindow.localStorage.getItem('token');NafDc.onToken(t?String(t):'')}catch(e){}})()", null
                                )
                            }
                        }
                    }
                    loadUrl("https://discord.com/login")
                }
            })
        }
    }
}
