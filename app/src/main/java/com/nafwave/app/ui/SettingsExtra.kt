package com.nafwave.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.BuildConfig
import com.nafwave.app.playback.Library
import com.nafwave.app.playback.Scrobbler
import org.json.JSONArray
import org.json.JSONObject

/** Penyimpanan kecil untuk pengaturan tambahan (integrasi, Android Auto, bahasa). */
private const val EXT = "nafwave_ext"

/** Dengar Bersama aktif? (Pengaturan > Dengar Bersama) */
fun togetherEnabled(c: Context) = c.getSharedPreferences(EXT, Context.MODE_PRIVATE).getBoolean("together_on", true)

/** Tamu ikut memutar lagu host? Bila mati, tamu hanya melihat status ruang dan tetap bisa ngobrol. */
fun followHost(c: Context) = c.getSharedPreferences(EXT, Context.MODE_PRIVATE).getBoolean("together_follow", true)

@Composable
fun rememberBoolPref(key: String, default: Boolean): MutableState<Boolean> {
    val ctx = LocalContext.current
    val state = remember(key) { mutableStateOf(ctx.getSharedPreferences(EXT, Context.MODE_PRIVATE).getBoolean(key, default)) }
    return object : MutableState<Boolean> {
        override var value: Boolean
            get() = state.value
            set(v) { state.value = v; ctx.getSharedPreferences(EXT, Context.MODE_PRIVATE).edit().putBoolean(key, v).apply() }
        override fun component1() = value
        override fun component2(): (Boolean) -> Unit = { value = it }
    }
}

@Composable
fun rememberTextPref(key: String, default: String): MutableState<String> {
    val ctx = LocalContext.current
    val state = remember(key) { mutableStateOf(ctx.getSharedPreferences(EXT, Context.MODE_PRIVATE).getString(key, default) ?: default) }
    return object : MutableState<String> {
        override var value: String
            get() = state.value
            set(v) { state.value = v; ctx.getSharedPreferences(EXT, Context.MODE_PRIVATE).edit().putString(key, v).apply() }
        override fun component1() = value
        override fun component2(): (String) -> Unit = { value = it }
    }
}

@Composable
private fun PrefToggle(key: String, label: String, hint: String?, default: Boolean = false) {
    val p = rememberBoolPref(key, default)
    Row(toggleRow()) { ToggleBody(label, hint, p.value) { p.value = it } }
}

@Composable
private fun PrefChoice(key: String, title: String, options: List<Pair<String, String>>, default: String) {
    val p = rememberTextPref(key, default)
    SettingsCard {
        Text(title, color = Snow, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, l) -> NafTab(l, p.value == v, Green) { p.value = v } }
        }
    }
}

/** Menu tambahan: integrasi, Android Auto, cadangan, bahasa, tautan, tentang. */
@Composable
fun ExtraSettingsPage(id: String) {
    val ctx = LocalContext.current
    when (id) {
        "language" -> LanguagePage()
        "window" -> {
            SettingsCard(glow = Violet) {
                Text("NafWave bisa dibuka dalam jendela melayang dan layar terbelah.", color = Snow)
                Text("Tata letak mengikuti ukuran jendela yang tersedia supaya tidak terpotong.", color = Muted, fontSize = 13.sp)
            }
            PrefToggle("win_adapt", "Sesuaikan ke ukuran jendela", "Tampilan menyesuaikan saat dipakai di floating apps atau layar terbelah.", true)
        }
        "widget" -> SettingsCard(glow = Green) {
            Text("Pintasan di ikon aplikasi", color = Snow, fontWeight = FontWeight.SemiBold)
            Text("Tahan ikon NafWave di layar utama untuk Cari, Koleksi, dan Crash logs. Untuk widget pemutar: tahan area kosong layar utama, pilih Widget, lalu NafWave.", color = Muted, fontSize = 13.sp)
        }
        "backup" -> BackupPage()
        "discord" -> {
            PrefToggle("discord_on", "Aktivitas profil Discord", "Tampilkan lagu yang sedang kamu putar.", true)
            PrefToggle("discord_button", "Tombol tautan", "Sertakan tombol tautan di aktivitas.", true)
            DiscordAccountCard()
        }
        "scrobble" -> {
            PrefToggle("scrobble_on", "Scrobbling", "Laporkan lagu yang kamu dengar.", true)
            PrefToggle("scrobble_now", "Status sedang diputar", "Kirim status lagu yang sedang diputar.", true)
            ScrobbleLogin()
        }
        "device" -> {
            val dev = rememberBoolPref("device_on", false)
            Row(toggleRow()) { ToggleBody("Device Connect", "Perangkat terdekat, penyandingan, dan pemutaran jarak jauh.", dev.value) { dev.value = it } }
            DeviceConnectPage(dev.value)
        }
        "together" -> {
            PrefToggle("together_on", "Dengar Bersama", "Aktifkan ruang putar serempak dengan teman. Bila mati, ruang tidak bisa dibuka atau dimasuki.", true)
            PrefToggle("together_follow", "Ikuti lagu host", "Sebagai tamu, lagu dan posisi putarmu mengikuti host. Matikan untuk hanya melihat ruang dan ngobrol.", true)
            SettingsCard(glow = Violet) {
                Text("Cara pakai", color = Snow, fontWeight = FontWeight.SemiBold)
                Text("Buat ruang, bagikan kode 6 karakter, lalu teman menggabung. Lagu YouTube yang diputar host terdengar serempak di semua perangkat. Perlu login akun NafWave.", color = Muted, fontSize = 13.sp)
                GlassButton("Buka Dengar Bersama", enabled = togetherEnabled(ctx)) { Launch.target = "together" }
            }
        }
        "carlights" -> PrefToggle("car_lights", "Car lights", "Kirim warna tema Magic CarLight lewat Bluetooth.", false)
        "auto" -> {
            PrefToggle("auto_screens", "Layar mobil fokus pengemudi [BETA]", "Tampilkan bagian beranda dan layar pemutaran penuh di Android Auto. Matikan untuk memakai penjelajah media standar. Sambungkan ulang ponsel agar berlaku.", true)
            PrefChoice("auto_quickadd", "Tambah playlist cepat", listOf("fav" to "Favorit", "last" to "Terakhir dipakai", "ask" to "Tanya"), "fav")
            SettingsCard {
                Text("Playlist berkendara yang disematkan", color = Snow, fontWeight = FontWeight.SemiBold)
                Text("Pilih hingga enam playlist untuk ditampilkan pertama di layar beranda mobil. Disematkan: ${pinnedCount()} dari 6", color = Muted, fontSize = 13.sp)
                val names = Library.playlists.keys.toList()
                if (names.isEmpty()) Text("Belum ada playlist.", color = Muted, fontSize = 13.sp)
                PinnedPicker(names)
            }
            PrefChoice("auto_playlist", "Pemutar playlist", listOf("order" to "Berurutan", "shuffle" to "Acak"), "order")
            PrefChoice("auto_search", "Putar hasil pencarian", listOf("song" to "Lagu itu saja", "similar" to "Lagu + mirip"), "song")
            PrefChoice("auto_voice", "Nama sama untuk lagu dan artis", listOf("song" to "Putar lagu", "artist" to "Putar artis"), "song")
        }
        "links" -> SettingsCard(glow = Blue) {
            Text("Pilih tautan YouTube yang dibuka di NafWave.", color = Snow)
            Text("Buka pengaturan sistem lalu aktifkan 'Buka tautan yang mendukung'.", color = Muted, fontSize = 13.sp)
            GlassButton("Buka pengaturan sistem") { openLinkSettings(ctx) }
        }
        "crash" -> SettingsCard(glow = Coral) {
            Text("Lihat dan bagikan catatan kerusakan.", color = Snow)
            GlassButton("Buka Crash logs", accent = Coral) { Launch.target = "crashlogs" }
        }
        "about" -> AboutPage()
    }
}

@Composable
private fun pinnedCount(): Int {
    val p = rememberTextPref("auto_pinned", "")
    return p.value.split("|").count { it.isNotBlank() }
}

@Composable
private fun PinnedPicker(names: List<String>) {
    val p = rememberTextPref("auto_pinned", "")
    val set = p.value.split("|").filter { it.isNotBlank() }
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        names.forEach { n ->
            NafTab(n, n in set, Green) {
                val next = if (n in set) set - n else if (set.size < 6) set + n else set
                p.value = next.joinToString("|")
            }
        }
    }
}

private fun openLinkSettings(ctx: Context) {
    val uri = Uri.parse("package:${ctx.packageName}")
    val intents = buildList {
        if (Build.VERSION.SDK_INT >= 31) add(Intent(AndroidSettings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, uri))
        add(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
    }
    for (i in intents) if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
}

@Composable
private fun BackupPage() {
    val ctx = LocalContext.current
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            val o = JSONObject().put("app", "NafWave").put("version", 1)
                .put("favorites", Library.encode(Library.favorites))
                .put("history", Library.encode(Library.history))
            val pl = JSONObject(); Library.playlists.forEach { (n, s) -> pl.put(n, Library.encode(s)) }
            o.put("playlists", pl)
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(o.toString().toByteArray()) }
        }.isSuccess
        Toast.makeText(ctx, com.nafwave.app.playback.Tr.t(if (ok) "Cadangan tersimpan" else "Gagal menyimpan cadangan"), Toast.LENGTH_SHORT).show()
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            val o = JSONObject(ctx.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) })
            Library.addFavorites(Library.decode(o.optJSONArray("favorites") ?: JSONArray()))
            o.optJSONObject("playlists")?.let { pl -> pl.keys().forEach { Library.setPlaylist(it, Library.decode(pl.getJSONArray(it))) } }
        }.isSuccess
        Toast.makeText(ctx, com.nafwave.app.playback.Tr.t(if (ok) "Cadangan dipulihkan" else "Berkas cadangan tidak valid"), Toast.LENGTH_SHORT).show()
    }
    SettingsCard(glow = Amber) {
        Text("Favorit: ${Library.favorites.size} · Playlist: ${Library.playlists.size}", color = Snow)
        Text("Cadangan menyimpan favorit, riwayat, dan playlist ke satu berkas. Impor menambahkan ke koleksi yang ada.", color = Muted, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton("Cadangkan") { export.launch("nafwave-cadangan.json") }
            GlassButton("Impor", accent = Blue) { import.launch(arrayOf("application/json", "*/*")) }
        }
    }
}

internal val languageNames = listOf("English", "Bahasa Indonesia")

@Composable
private fun LanguagePage() {
    val p = rememberTextPref("app_language", "English")
    val current = p.value.takeIf { it in languageNames } ?: "English"
    SettingsCard(glow = Sky) {
        Text("Bahasa aplikasi: $current", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("Bahasa bawaan adalah English.", color = Muted, fontSize = 13.sp)
    }
    languageNames.chunked(3).forEach { row ->
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            row.forEach { l -> NafTab(l, current == l, Green) { p.value = l; com.nafwave.app.playback.Tr.setLanguage(l, languageNames) } }
        }
    }
}

@Composable
private fun AboutPage() {
    SettingsCard(glow = Blue) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(com.nafwave.app.R.drawable.logo), "NafWave", Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)))
            Column(Modifier.padding(start = 14.dp)) {
                Text("NafWave", color = Snow, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                Text("Versi ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = Muted, fontSize = 13.sp)
            }
        }
    }
    SettingsCard(glow = Green) {
        Text("Kreator", color = Muted, fontSize = 13.sp)
        Text("Nafis", color = Snow, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Berumur 17 tahun · satu-satunya pembuat NafWave", color = Muted, fontSize = 13.sp)
        Text("Made In Indonesia by Nafis 🇮🇩", color = Green, fontWeight = FontWeight.SemiBold)
    }
    val ctx = LocalContext.current
    val open = { url: String ->
        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }
    SettingsCard {
        Text(com.nafwave.app.playback.Tr.t("Tautan"), color = Muted, fontSize = 13.sp)
        GlassButton(com.nafwave.app.playback.Tr.t("Beranda NafWave")) { open("https://azrynafisfirz.github.io/NafWave/") }
        GlassButton(com.nafwave.app.playback.Tr.t("Kebijakan Privasi")) { open("https://azrynafisfirz.github.io/NafWave/privacy.html") }
        GlassButton(com.nafwave.app.playback.Tr.t("Ketentuan Layanan")) { open("https://azrynafisfirz.github.io/NafWave/terms.html") }
    }
}

/** Login ListenBrainz memakai token profil (listenbrainz.org/profile). */
@Composable
private fun ScrobbleLogin() {
    val ctx = LocalContext.current
    var user by remember { mutableStateOf(Scrobbler.user(ctx)) }
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    SettingsCard {
        if (user.isNotBlank()) {
            Text("Masuk sebagai $user (ListenBrainz)", color = Snow, fontWeight = FontWeight.SemiBold)
            Text("Lagu yang kamu dengar dilaporkan setelah diputar separuh, atau 4 menit.", color = Muted, fontSize = 13.sp)
            GlassButton("Keluar", accent = Coral) { Scrobbler.logout(ctx); user = "" }
        } else {
            Text("Status: belum login", color = Muted)
            Text("Salin token dari listenbrainz.org/profile lalu tempel di bawah.", color = Muted, fontSize = 13.sp)
            GlassField(token, { token = it.trim().take(64) }, "Token ListenBrainz")
            GlassButton(if (busy) "Memeriksa..." else "Masuk", enabled = token.length > 8 && !busy) {
                busy = true
                val h = android.os.Handler(android.os.Looper.getMainLooper())
                Thread {
                    val name = Scrobbler.login(ctx, token)
                    h.post {
                        busy = false
                        if (name != null) { user = name; token = "" } else Toast.makeText(ctx, com.nafwave.app.playback.Tr.t("Token tidak valid atau tidak ada koneksi"), Toast.LENGTH_SHORT).show()
                    }
                }.start()
            }
        }
    }
}
