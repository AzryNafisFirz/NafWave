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
import androidx.compose.foundation.clickable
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

/** Slider bilangan bulat yang tersimpan langsung; label menampilkan nilai dan satuannya. */
@Composable
private fun PrefIntSlider(key: String, title: String, hint: String, default: Int, range: ClosedFloatingPointRange<Float>, unit: String) {
    val ctx = LocalContext.current
    var value by remember(key) { mutableStateOf(ctx.getSharedPreferences(EXT, Context.MODE_PRIVATE).getInt(key, default)) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Snow, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text("$value$unit", color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
    GlassSlider(
        value = value.toFloat(), onChange = { value = it.toInt(); ctx.getSharedPreferences(EXT, Context.MODE_PRIVATE).edit().putInt(key, value).apply() },
        range = range, enabled = true, accent = Green
    )
    Text(hint, color = Muted, fontSize = 13.sp)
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
            PrefToggle("discord_art", "Gambar sampul", "Tampilkan sampul lagu di aktivitas.", true)
            PrefToggle("discord_time", "Bilah waktu", "Tampilkan sisa waktu lagu di aktivitas.", true)
            PrefChoice("discord_status", "Status akun saat memutar", listOf("online" to "Online", "idle" to "Tidak aktif", "dnd" to "Jangan ganggu", "invisible" to "Tak terlihat"), "online")
            PrefChoice("discord_type", "Jenis aktivitas", listOf("2" to "Mendengarkan", "0" to "Bermain", "3" to "Menonton"), "2")
            val actName = rememberTextPref("discord_name", "NafWave")
            SettingsCard {
                Text("Nama aktivitas", color = Snow, fontWeight = FontWeight.SemiBold)
                GlassField(actName.value, { actName.value = it.take(60) }, "NafWave")
                Text("Tampil sebagai nama aplikasi di profil Discord. Berlaku di lagu berikutnya.", color = Muted, fontSize = 13.sp)
            }
            DiscordAccountCard()
        }
        "scrobble" -> {
            PrefToggle("scrobble_on", "Scrobbling", "Laporkan lagu yang kamu dengar.", true)
            PrefToggle("scrobble_now", "Status sedang diputar", "Kirim status lagu yang sedang diputar.", true)
            SettingsCard {
                PrefIntSlider("scrobble_pct", "Jeda scrobble", "Laporan dikirim setelah lagu diputar sekian persen.", 50, 10f..100f, "%")
                PrefIntSlider("scrobble_min", "Durasi lagu minimum", "Lagu diputar sekurangnya sekian detik sebelum dilaporkan.", 30, 0f..120f, " detik")
                PrefIntSlider("scrobble_max", "Jeda maksimal", "Lagu panjang tetap dilaporkan setelah sekian detik.", 240, 30f..600f, " detik")
            }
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
        "carlights" -> CarLightsPage()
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
            Text("Alamat web yang didukung", color = Snow, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            listOf("music.youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be").forEach { h ->
                Text("• $h", color = Muted, fontSize = 13.sp)
            }
            Text("Tautan lagu dan video dari alamat ini bisa langsung diputar di NafWave.", color = Muted, fontSize = 12.sp)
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
            val o = JSONObject().put("app", "NafWave").put("version", 2)
                .put("favorites", Library.encode(Library.favorites))
                .put("history", Library.encode(Library.history))
                .put("prefs", com.nafwave.app.playback.Backup.exportPrefs(ctx))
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
            Library.restoreHistory(Library.decode(o.optJSONArray("history") ?: JSONArray()))
            o.optJSONObject("prefs")?.let { com.nafwave.app.playback.Backup.importPrefs(ctx, it) }
            o.optJSONObject("playlists")?.let { pl -> pl.keys().forEach { Library.setPlaylist(it, Library.decode(pl.getJSONArray(it))) } }
        }.isSuccess
        Toast.makeText(ctx, com.nafwave.app.playback.Tr.t(if (ok) "Cadangan dipulihkan. Tutup dan buka ulang NafWave agar semua setelan berlaku" else "Berkas cadangan tidak valid"), Toast.LENGTH_SHORT).show()
    }
    SettingsCard(glow = Amber) {
        Text("Favorit: ${Library.favorites.size} · Playlist: ${Library.playlists.size}", color = Snow)
        Text("Cadangan menyimpan favorit, riwayat, playlist, dan setelan (daftar blokir, podcast, tampilan, dll) ke satu berkas. Token dan kata sandi akun (ListenBrainz, Last.fm, proxy, login) tidak ikut disimpan. Impor menambahkan ke koleksi yang ada.", color = Muted, fontSize = 13.sp)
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
    var showLicenses by remember { mutableStateOf(false) }
    SettingsCard(glow = Violet) {
        Text("Lisensi sumber terbuka", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("NafWave memakai pustaka sumber terbuka berikut. NewPipeExtractor berlisensi GPL-3.0, sisanya Apache-2.0.", color = Muted, fontSize = 13.sp)
        NafTab(if (showLicenses) "Sembunyikan daftar" else "Lihat daftar", showLicenses, Violet) { showLicenses = !showLicenses }
        if (showLicenses) {
            listOf(
                Triple("NewPipeExtractor", "GPL-3.0", "https://github.com/TeamNewPipe/NewPipeExtractor"),
                Triple("OkHttp", "Apache-2.0", "https://github.com/square/okhttp"),
                Triple("Coil", "Apache-2.0", "https://github.com/coil-kt/coil"),
                Triple("Haze", "Apache-2.0", "https://github.com/chrisbanes/haze"),
                Triple("AndroidX Media3", "Apache-2.0", "https://github.com/androidx/media"),
                Triple("Jetpack Compose dan Material 3", "Apache-2.0", "https://developer.android.com/jetpack/androidx"),
                Triple("AndroidX WorkManager, Activity, Lifecycle, Browser", "Apache-2.0", "https://developer.android.com/jetpack/androidx"),
                Triple("Kotlin dan kotlinx.coroutines", "Apache-2.0", "https://github.com/Kotlin/kotlinx.coroutines")
            ).forEach { (name, lic, url) ->
                Row(Modifier.fillMaxWidth().clickable { open(url) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name, color = Snow, fontSize = 14.sp)
                        Text(url.removePrefix("https://"), color = Muted, fontSize = 11.sp)
                    }
                    Text(lic, color = Violet, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
    }
}

/** Login ListenBrainz memakai token profil (listenbrainz.org/profile). */
@Composable
private fun ScrobbleLogin() {
    val ctx = LocalContext.current
    var svc by remember { mutableStateOf(Scrobbler.service(ctx)) }
    fun pick(id: String) { svc = id; ctx.getSharedPreferences("nafwave_ext", android.content.Context.MODE_PRIVATE).edit().putString("scrobble_service", id).apply() }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NafTab("ListenBrainz", svc == "lb", Green) { pick("lb") }
        NafTab("Last.fm", svc == "lastfm", Green) { pick("lastfm") }
        NafTab("Sonosphere", svc == "sonosphere", Green) { pick("sonosphere") }
        NafTab("teal.fm", svc == "teal", Green) { pick("teal") }
    }
    if (svc == "lastfm") { LastFmLogin(); return }
    if (svc == "teal") { TealLogin(); return }
    val svcName = if (svc == "sonosphere") "Sonosphere" else "ListenBrainz"
    var user by remember(svc) { mutableStateOf(Scrobbler.user(ctx)) }
    var token by remember(svc) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    SettingsCard {
        if (user.isNotBlank()) {
            Text("Masuk sebagai $user ($svcName)", color = Snow, fontWeight = FontWeight.SemiBold)
            Text("Lagu yang kamu dengar dilaporkan sesuai aturan jeda scrobble di halaman ini.", color = Muted, fontSize = 13.sp)
            GlassButton("Keluar", accent = Coral) { Scrobbler.logout(ctx); user = "" }
        } else {
            Text("Status: belum login", color = Muted)
            Text(if (svc == "sonosphere") "Buat token di sonosphere.fm (Settings > Applications) lalu tempel di bawah." else "Salin token dari listenbrainz.org/profile lalu tempel di bawah.", color = Muted, fontSize = 13.sp)
            GlassField(token, { token = it.trim().take(64) }, "Token $svcName")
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

/** Login Last.fm: API key dan secret milik sendiri (last.fm/api/account/create), lalu nama pengguna dan kata sandi. */
@Composable
private fun LastFmLogin() {
    val ctx = LocalContext.current
    var user by remember { mutableStateOf(com.nafwave.app.playback.LastFm.user(ctx)) }
    var key by remember { mutableStateOf(com.nafwave.app.playback.LastFm.key(ctx)) }
    var secret by remember { mutableStateOf(com.nafwave.app.playback.LastFm.secret(ctx)) }
    var name by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    SettingsCard {
        if (user.isNotBlank()) {
            Text("Masuk sebagai $user (Last.fm)", color = Snow, fontWeight = FontWeight.SemiBold)
            Text("Lagu yang kamu dengar dilaporkan ke Last.fm sesuai aturan jeda scrobble di halaman ini.", color = Muted, fontSize = 13.sp)
            GlassButton("Keluar", accent = Coral) { com.nafwave.app.playback.LastFm.logout(ctx); user = "" }
        } else {
            Text("Status: belum login", color = Muted)
            Text("Buat API key gratis di last.fm/api/account/create, isi key dan secret, lalu masuk dengan akun Last.fm. Kata sandi tidak disimpan.", color = Muted, fontSize = 13.sp)
            GlassField(key, { key = it.trim() }, "API key", lite = true)
            GlassField(secret, { secret = it.trim() }, "Shared secret", password = true, lite = true)
            GlassField(name, { name = it }, "Nama pengguna Last.fm", lite = true)
            GlassField(pass, { pass = it }, "Kata sandi", password = true, lite = true)
            GlassButton(if (busy) "Memeriksa..." else "Masuk", enabled = key.length > 8 && secret.length > 8 && name.isNotBlank() && pass.isNotBlank() && !busy) {
                busy = true
                com.nafwave.app.playback.LastFm.saveKeys(ctx, key, secret)
                val h = android.os.Handler(android.os.Looper.getMainLooper())
                Thread {
                    val n = com.nafwave.app.playback.LastFm.login(ctx, name, pass)
                    h.post {
                        busy = false
                        if (n != null) { user = n; pass = "" } else Toast.makeText(ctx, com.nafwave.app.playback.Tr.t("Login gagal: periksa key, secret, akun, dan koneksi"), Toast.LENGTH_SHORT).show()
                    }
                }.start()
            }
        }
    }
}

/** Login teal.fm: handle dan app password atproto (buat di Bluesky: Settings > Privacy and security > App passwords). */
@Composable
private fun TealLogin() {
    val ctx = LocalContext.current
    var user by remember { mutableStateOf(com.nafwave.app.playback.TealFm.user(ctx).takeIf { com.nafwave.app.playback.TealFm.loggedIn(ctx) }.orEmpty()) }
    var handle by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var pds by remember { mutableStateOf("bsky.social") }
    var busy by remember { mutableStateOf(false) }
    SettingsCard {
        if (user.isNotBlank()) {
            Text("Masuk sebagai $user (teal.fm)", color = Snow, fontWeight = FontWeight.SemiBold)
            Text("Setiap lagu yang kamu dengar ditulis ke akun atproto-mu sebagai catatan teal.fm, sesuai aturan jeda scrobble di halaman ini. Status sedang diputar belum didukung untuk teal.fm.", color = Muted, fontSize = 13.sp)
            GlassButton("Keluar", accent = Coral) { com.nafwave.app.playback.TealFm.logout(ctx); user = "" }
        } else {
            Text("Status: belum login", color = Muted)
            Text("Masuk dengan handle dan app password (bukan kata sandi utama). Buat app password di pengaturan akun Bluesky/atproto-mu. Kata sandi tidak disimpan.", color = Muted, fontSize = 13.sp)
            GlassField(handle, { handle = it.trim() }, "Handle (mis. nama.bsky.social)", lite = true)
            GlassField(pass, { pass = it.trim() }, "App password", password = true, lite = true)
            GlassField(pds, { pds = it.trim() }, "Server data (PDS), bawaan bsky.social", lite = true)
            GlassButton(if (busy) "Memeriksa..." else "Masuk", enabled = handle.length > 2 && pass.length > 8 && !busy) {
                busy = true
                val h = android.os.Handler(android.os.Looper.getMainLooper())
                Thread {
                    val n = com.nafwave.app.playback.TealFm.login(ctx, handle, pass, pds)
                    h.post {
                        busy = false
                        if (n != null) { user = n; pass = "" } else Toast.makeText(ctx, com.nafwave.app.playback.Tr.t("Login gagal: periksa handle, app password, server, dan koneksi"), Toast.LENGTH_SHORT).show()
                    }
                }.start()
            }
        }
    }
}
