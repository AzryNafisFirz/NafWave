package com.nafwave.app.ui

import androidx.compose.foundation.clickable
import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Settings

private data class SItem(val id: String, val title: String, val sub: String, val icon: ImageVector, val a: Color = Green, val b: Color = Blue)
private data class SCat(val id: String, val title: String, val sub: String, val icon: ImageVector, val a: Color, val b: Color, val items: List<SItem>)

private val categories = listOf(
    SCat("ui", "Antarmuka & tampilan", "Mode, layar, bahasa, widget, multi-jendela", NafIcons.Palette, Coral, Violet, listOf(
        SItem("mode", "Mode performa", "Default atau hemat", NafIcons.Bolt, Green, Blue),
        SItem("display", "Tampilan", "Tema, font, tampilan pemutar", NafIcons.Palette, Coral, Violet),
        SItem("perf", "Performa & tes ponsel", "Tes HP, gambar kecil, blur lirik", NafIcons.Bolt, Amber, Green),
        SItem("refresh", "Refresh rate dan FPS", "60 sampai 240 Hz, meter FPS", NafIcons.Speed, Amber, Coral),
        SItem("language", "Bahasa & negara", "Inggris atau Indonesia", NafIcons.AutoAwesome, Sky, Green),
        SItem("content", "Konten", "Bahasa dan negara konten", NafIcons.AutoAwesome, Sky, Violet),
        SItem("proxy", "Proxy", "HTTP atau SOCKS untuk semua koneksi", NafIcons.Lock, Blue, Sky),
        SItem("feed", "Feed beranda", "Pilih rak yang tampil di Beranda", NafIcons.Star, Amber, Coral),
        SItem("explore", "Jelajah", "Kategori dan pencarian terakhir", NafIcons.Speed, Green, Sky),
        SItem("window", "Floating & layar terbelah", "Tampilan menyesuaikan jendela", NafIcons.OpenInFull, Violet, Blue),
        SItem("lockscreen", "Layar kunci pemutar", "Jam besar, kartu lagu, lirik berjalan", NafIcons.Lock, Violet, Sky),
        SItem("island", "Dynamic Island", "Kapsul pemutar: warna, kartu, letak, sentuhan", NafIcons.PlayCircle, Coral, Violet),
        SItem("widget", "Widget & pintasan", "Cari, Koleksi, Crash logs", NafIcons.Add, Green, Sky),
        SItem("nav", "Navigasi & gestur", "Halaman awal, geser, kepadatan, lanskap", NafIcons.OpenInFull, Blue, Violet)
    )),
    SCat("play", "Pemutaran & audio", "Audio, equalizer, lirik, unduhan", NafIcons.PlayCircle, Green, Blue, listOf(
        SItem("playback", "Pemutar dan audio", "Kualitas, Wi-Fi, autoplay", NafIcons.PlayCircle, Green, Blue),
        SItem("eq", "Equalizer", "Pita frekuensi", NafIcons.Equalizer, Blue, Violet),
        SItem("sleep", "Timer tidur", "Berhenti otomatis", NafIcons.Bedtime, Violet, Blue),
        SItem("lyrics", "Lirik", "Pengambilan dan penerjemahan lirik", NafIcons.Mic, Green, Sky),
        SItem("download", "Unduhan", "Resolusi audio unduhan", NafIcons.Download, Violet, Coral),
        SItem("playback2", "Pemutaran lanjutan", "Kecepatan, nada, fade, DAC USB, Bluetooth", NafIcons.Speed, Green, Sky),
        SItem("lyrics2", "Tampilan lirik", "Perataan, jeda, samar, blur", NafIcons.Mic, Sky, Violet),
        SItem("transition", "Transisi & antrean", "Lewati hening, autoplay, fokus audio", NafIcons.Refresh, Sky, Blue)
    )),
    SCat("data", "Privasi, data & penyimpanan", "Riwayat, cache, cadangan, akun", NafIcons.Lock, Violet, Blue, listOf(
        SItem("privacy", "Privasi", "Riwayat dan data yang dikirim", NafIcons.Lock, Violet, Blue),
        SItem("blocklist", "Daftar blokir", "Lagu dan artis yang diblokir", NafIcons.Lock, Coral, Violet),
        SItem("history", "Riwayat", "Catat riwayat dengar", NafIcons.History, Amber, Coral),
        SItem("screenshot", "Batas tangkapan layar", "Blokir foto dan rekam layar", NafIcons.Lock, Coral, Violet),
        SItem("storage", "Penyimpanan", "Unduhan dan cache", NafIcons.Storage, Sky, Green),
        SItem("cache", "Cache lagu & gambar", "Batas ukuran, lihat lagu tersimpan", NafIcons.Storage, Sky, Blue),
        SItem("libvis", "Item koleksi tersembunyi", "Sembunyikan bagian dan playlist", NafIcons.Lock, Violet, Coral),
        SItem("backup", "Cadangkan dan impor", "Cadangkan koleksi atau impor", NafIcons.History, Amber, Coral),
        SItem("account", "Akun", "Profil dan masuk", NafIcons.Person, Green, Blue)
    )),
    SCat("link", "Integrasi & kendaraan", "Discord, scrobbling, Android Auto", NafIcons.Headphones, Blue, Green, listOf(
        SItem("discord", "Discord", "Aktivitas profil dan tombol tautan", NafIcons.Chat, Violet, Blue),
        SItem("scrobble", "Scrobbling", "Laporan dengar dan status", NafIcons.History, Coral, Amber),
        SItem("device", "Device Connect", "Perangkat terdekat dan jarak jauh", NafIcons.OpenInFull, Sky, Blue),
        SItem("together", "Dengar Bersama", "Server dan permintaan bergabung", NafIcons.Headphones, Green, Blue),
        SItem("carlights", "Car lights", "Warna tema CarLight lewat Bluetooth", NafIcons.Spa, Amber, Coral),
        SItem("auto", "Android Auto", "Playlist di mobil, tambah cepat", NafIcons.Speed, Blue, Violet)
    )),
    SCat("app", "Aplikasi & tentang", "Pembaruan, tautan, izin, tentang", NafIcons.Star, Sky, Green, listOf(
        SItem("update", "Pembaruan", "Cek, notifikasi, pembaruan otomatis", NafIcons.Refresh, Sky, Green),
        SItem("links", "Buka tautan yang didukung", "Tautan YouTube dibuka di NafWave", NafIcons.Send, Blue, Violet),
        SItem("perm", "Izin & sistem", "Pengingat dan izin aplikasi", NafIcons.Lock, Green, Sky),
        SItem("crash", "Crash logs", "Catatan kerusakan aplikasi", NafIcons.Delete, Coral, Amber),
        SItem("about", "Tentang NafWave", "Versi dan kreator", NafIcons.Star, Green, Blue)
    ))
)

@Composable
fun SettingsScreen() {
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    androidx.activity.compose.BackHandler(page != null) { page = null }
    val item = categories.flatMap { it.items }.firstOrNull { it.id == page }
    val listScroll = rememberScrollState()
    val pageScroll = key(page) { rememberScrollState() }

    Column(
        Modifier.verticalScroll(if (item == null) listScroll else pageScroll).padding(start = 20.dp, end = 20.dp, bottom = 220.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (item != null) {
            Text("← Pengaturan", color = Lime, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.bounceClick { page = null }.padding(top = 16.dp, bottom = 4.dp))
            Text(item.title, color = Snow, fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.Black)
            Text(item.sub, color = Muted, fontSize = 13.sp)
            SettingsPage(item.id)
        } else {
        Text("Pengaturan", color = Snow, fontSize = 36.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 20.dp))
        val name = com.nafwave.app.playback.Taste.name.ifBlank { "Pengguna" }
        Row(
            Modifier.fillMaxWidth().bounceClick { page = "account" }.clip(RoundedCornerShape(22.dp))
                .background(Color.White.copy(.08f)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Lime), Alignment.Center) {
                Text(name.take(1).uppercase(), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(name, color = Snow, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(if (com.nafwave.app.playback.Social.userId != null) "Akun tersambung" else "Ketuk untuk masuk", color = Muted, fontSize = 13.sp)
            }
            Icon(NafIcons.ChevronRight, null, tint = Muted)
        }
        GlassField(query, { query = it.take(40) }, "Cari pengaturan")
        if (query.isBlank()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Semua", on = filter == null) { filter = null }
            categories.forEach { c -> Chip(c.title, on = filter == c.id) { filter = c.id } }
        }
        val q = query.trim()
        val sections = categories.filter { q.isNotEmpty() || filter == null || it.id == filter }.map { c ->
            c to c.items.filter { q.isEmpty() || (it.title + " " + it.sub + " " + c.title).contains(q, ignoreCase = true) }
        }.filter { it.second.isNotEmpty() }
        // Pencarian dalam: tiap pengaturan di dalam halaman, bukan hanya judul halaman.
        val allItems = categories.flatMap { it.items }
        val hits = if (q.isEmpty()) emptyList() else settingsIndex.filter {
            (it.label + " " + it.words).contains(q, ignoreCase = true) && allItems.any { r -> r.id == it.page }
        }.filterNot { h -> sections.any { s -> s.second.any { it.id == h.page && it.title.equals(h.label, true) } } }
        if (sections.isEmpty() && hits.isEmpty()) Text("Tidak ada pengaturan yang cocok.", color = Muted)
        if (hits.isNotEmpty()) {
            Text("Di dalam halaman", color = Lime, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, top = 10.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(.07f))) {
                hits.forEachIndexed { n, h ->
                    val host = allItems.first { it.id == h.page }
                    if (n > 0) Box(Modifier.padding(start = 54.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(.08f)))
                    Row(
                        Modifier.fillMaxWidth().clickable { page = h.page; query = "" }.padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(host.icon, null, Modifier.size(22.dp), tint = Snow)
                        Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
                            Text(h.label, color = Snow, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(host.title, color = Muted, fontSize = 12.sp)
                        }
                        Icon(NafIcons.ChevronRight, null, Modifier.size(18.dp), tint = Muted)
                    }
                }
            }
        }
        sections.forEach { (c, items) ->
            Text(c.title, color = Lime, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, top = 10.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(.07f))) {
                items.forEachIndexed { n, row ->
                    if (n > 0) Box(Modifier.padding(start = 54.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(.08f)))
                    Row(
                        Modifier.fillMaxWidth().clickable { page = row.id; query = "" }.padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(row.icon, null, Modifier.size(22.dp), tint = Snow)
                        Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
                            Text(row.title, color = Snow, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(row.sub, color = Muted, fontSize = 12.sp)
                        }
                        Icon(NafIcons.ChevronRight, null, Modifier.size(18.dp), tint = Muted)
                    }
                }
            }
        }
        Text("NafWave ${com.nafwave.app.BuildConfig.VERSION_NAME} · dibuat oleh Nafis", color = Muted, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 18.dp))
        }
    }
}

@Composable
private fun SettingsPage(id: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (id) {
            "mode" -> ModeHero()
            "display" -> DisplayPage()
            "nav" -> NavSettingsPage()
            "island" -> IslandPage()
            "lockscreen" -> LockScreenPage()
            "refresh" -> RefreshPage()
            "playback" -> PlaybackPage()
            "eq" -> EqPage()
            "sleep" -> SettingsCard(glow = Violet) { Choices(listOf(0 to "Mati", 15 to "15 mnt", 30 to "30 mnt", 60 to "60 mnt"), Settings.sleepMinutes, Settings::sleep) }
            "lyrics" -> LyricsPage()
            "download" -> DownloadQualityCard()
            "blocklist" -> BlocklistPage()
            "privacy" -> SettingsCard(glow = Violet) { PrivacySection() }
            "storage" -> SettingsCard(glow = Sky) { StorageSection() }
            "account" -> SettingsCard(glow = Green) { AccountSection() }
            "perm" -> SettingsCard(glow = Green) { ReminderSection(); PermissionsSection() }
            "update" -> SettingsCard(glow = Sky) { UpdateSection() }
            else -> if (!MoreSettingsPage(id)) ExtraSettingsPage(id)
        }
    }
}

@Composable
private fun RefreshPage() {
    val context = LocalContext.current
    val power = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    var powerSave by remember { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(Unit) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: android.content.Intent) { powerSave = power.isPowerSaveMode }
        }
        context.registerReceiver(receiver, android.content.IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        powerSave = power.isPowerSaveMode
        onDispose { context.unregisterReceiver(receiver) }
    }
    SettingsCard(glow = Amber) {
        if (Settings.saver) Text("Mode hemat aktif: layar dibatasi 60 Hz.", color = Amber, fontSize = 13.sp)
        Choices(
            listOf(0 to "Otomatis", 60 to "60 Hz", 90 to "90 Hz", 120 to "120 Hz", 144 to "144 Hz", 165 to "165 Hz", 240 to "240 Hz", -1 to "Tertinggi"),
            Settings.refreshRate, Settings::updateRefreshRate
        )
        Text(
            "Di Android, FPS tampilan mengikuti refresh rate layar, jadi satu pilihan ini mengatur keduanya. " +
                "Aplikasi meminta Hz yang dipilih; bila layar tidak mendukung, sistem memakai Hz tertinggi yang tersedia.",
            color = Muted, fontSize = 13.sp
        )
        if (powerSave) Text("Penghemat baterai aktif. Matikan agar refresh rate tidak diturunkan sistem.", color = Green, fontSize = 13.sp)
    }
    Row(toggleRow()) { ToggleBody("Tampilkan meter FPS", null, Settings.fpsMeter, Settings::updateFpsMeter) }
}

@Composable
private fun PlaybackPage() {
    SettingsCard(glow = Green) {
        Text("Kualitas audio streaming", color = Snow, fontWeight = FontWeight.SemiBold)
        Choices(listOf(0 to "Hemat", 1 to "Seimbang", 2 to "Jernih", 3 to "Hi-Fi"), Settings.streamLevel, Settings::updateStreamLevel)
        Text(
            when (Settings.streamLevel) {
                0 -> "Sekitar 64 kbps atau yang terdekat. Paling hemat kuota."
                1 -> "Sekitar 128 kbps. Seimbang untuk data seluler."
                2 -> "Sampai 160 kbps. Tinggi di Wi-Fi atau data yang lega."
                else -> "Bitrate tertinggi yang tersedia untuk tiap lagu."
            } + " Mode hemat tetap membatasi di 128 kbps. Berlaku untuk lagu berikutnya.",
            color = Muted, fontSize = 13.sp
        )
    }
    Row(toggleRow()) {
        ToggleBody("Kualitas audio tinggi", "Mati: sekitar 128 kbps, lebih hemat kuota. Mode hemat selalu memakai 128 kbps.", Settings.highQuality, Settings::updateHighQuality)
    }
    Row(toggleRow()) { ToggleBody("Putar hanya lewat Wi-Fi", "Streaming ditahan di data seluler. Lagu terunduh tetap bisa diputar.", Settings.wifiStream, Settings::updateWifiStream) }
}

@Composable
private fun LyricsPage() {
    val romanCtx = LocalContext.current
    LaunchedEffect(Unit) { com.nafwave.app.playback.LyricRoman.init(romanCtx) }
    Row(toggleRow()) {
        ToggleBody("Romanisasi lirik", "Lirik berhuruf non-Latin (Jepang, Korea, Mandarin, Rusia, Arab, dll) ditampilkan dalam huruf Latin di bawah barisnya. Tanpa internet. Kanji dibaca sebagai pinyin.",
            com.nafwave.app.playback.LyricRoman.enabled, com.nafwave.app.playback.LyricRoman::updateEnabled)
    }
    Row(toggleRow()) { ToggleBody("Lirik per kata", "Sorot kata demi kata mengikuti lagu. Mati: satu baris menyala sekaligus.", Settings.wordLyrics, Settings::updateWordLyrics) }
    Row(toggleRow()) {
        ToggleBody("Terjemahan lirik", "Terjemahan tampil kecil di bawah tiap baris. Teks lirik dikirim ke layanan terjemahan (Google) saat dipakai.",
            com.nafwave.app.playback.LyricTranslate.enabled, com.nafwave.app.playback.LyricTranslate::updateEnabled)
    }
    if (com.nafwave.app.playback.LyricTranslate.enabled) {
        Text("Terjemahkan ke", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            com.nafwave.app.playback.LyricTranslate.languages.forEach { (code, name) ->
                NafTab(name, com.nafwave.app.playback.LyricTranslate.target == code, Green) {
                    com.nafwave.app.playback.LyricTranslate.updateTarget(code)
                }
            }
        }
    }
}

@Composable
private fun EqPage() {
    val eq = Settings.equalizer
    if (eq == null) { SettingsCard { Text("Equalizer tidak tersedia di perangkat ini.", color = Muted) }; return }
    Row(toggleRow()) { ToggleBody("Aktifkan equalizer", null, Settings.eqEnabled, Settings::enableEqualizer) }
    val range = eq.bandLevelRange
    SettingsCard(glow = if (Settings.eqEnabled) Blue else Color.Black) {
        Settings.bandLevels.forEachIndexed { i, level ->
            val hz = eq.getCenterFreq(i.toShort()) / 1000
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (hz >= 1000) "${hz / 1000f} kHz" else "$hz Hz", color = Snow, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("${level / 100} dB", color = if (level == 0) Muted else Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            GlassSlider(
                value = level.toFloat(), onChange = { Settings.setBand(i, it.toInt()) },
                range = range[0].toFloat()..range[1].toFloat(), enabled = Settings.eqEnabled, accent = Blue
            )
        }
    }
}

/** Kartu utama: pilih mode default atau hemat. */
@Composable
internal fun ModeHero() {
    val saver = Settings.saver
    val accent by animateColorAsState(if (saver) Amber else Green, tween(500), label = "modeAccent")
    Column(Modifier.fillMaxWidth().nafPanel(34.dp, accent, 1f).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NafBadge(if (saver) NafIcons.Eco else NafIcons.Bolt, accent, Blue, 54.dp)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text("Mode performa", color = Muted, fontSize = 13.sp)
                AnimatedContent(
                    if (saver) "Mode hemat" else "Mode default",
                    transitionSpec = { (fadeIn(tween(260)) + slideInVertically(tween(300)) { it / 2 }).togetherWith(fadeOut(tween(140)) + slideOutVertically { -it / 2 }) },
                    label = "modeTitle"
                ) { Text(it, color = Snow, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) }
            }
            PulseDot(accent)
        }
        Spacer(Modifier.height(14.dp))
        GlassSegmented(
            listOf("Default", "Hemat"), if (saver) 1 else 0, listOf(Green, Amber), Modifier.fillMaxWidth()
        ) { Settings.updateSaver(it == 1) }
        Spacer(Modifier.height(14.dp))
        ModeLine("Foto artis, album, lagu", if (saver) "Kecil, 256 px" else "Resolusi tertinggi", saver)
        ModeLine("Efek liquid glass", if (saver) "Ringan, tanpa blur" else "Penuh, bias lensa", saver)
        ModeLine("Streaming audio", if (saver) "Sekitar 128 kbps" else "Bitrate tertinggi", saver)
        ModeLine("Layar", if (saver) "60 Hz" else "Sesuai pilihanmu", saver)
        ModeLine(
            "Resolusi unduhan",
            if (Settings.askDownloadQuality) "Tanya tiap unduh" else if (Settings.downloadKbps == 0) "Tertinggi" else "${Settings.downloadKbps} kbps",
            saver
        )
    }
}

@Composable
private fun ModeLine(label: String, value: String, saver: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(if (saver) Amber else Green))
        Text(label, color = Snow, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 10.dp))
        AnimatedContent(value, transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(120))) }, label = "modeLine") {
            Text(it, color = if (saver) Amber else Green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Resolusi audio unduhan: default, dan apakah ditanya setiap kali. */
@Composable
internal fun DownloadQualityCard() {
    SettingsCard(glow = Violet) {
        Text("Resolusi audio default", color = Snow, fontWeight = FontWeight.SemiBold)
        Choices(listOf(0 to "Tertinggi", 160 to "160 kbps", 128 to "128 kbps", 64 to "64 kbps"), Settings.downloadKbps, Settings::updateDownloadQuality, Violet)
        Text(
            "Dipakai saat mengunduh tanpa bertanya. Bila lagu tidak punya persis resolusi itu, dipilih yang terdekat tanpa melebihinya.",
            color = Muted, fontSize = 13.sp
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tanya resolusi setiap unduh", color = Snow)
                Text("Menampilkan pilihan nyata yang tersedia untuk lagu itu.", color = Muted, fontSize = 13.sp)
            }
            GlassSwitch(Settings.askDownloadQuality, Settings::updateAskDownload, Violet)
        }
    }
}

@Composable
internal fun Title(text: String, icon: ImageVector, a: Color = Green, b: Color = Blue) {
    Text(text, color = Lime, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, top = 18.dp))
}

@Composable
internal fun SettingsCard(glow: Color = Color.Black, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(.07f)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content
    )
}

@Composable
internal fun toggleRow(): Modifier =
    Modifier.fillMaxWidth().nafPanel(22.dp, Green, .45f).padding(horizontal = 16.dp, vertical = 14.dp)

@Composable
internal fun RowScope.ToggleBody(label: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(label, color = Snow, fontWeight = FontWeight.Medium)
        if (hint != null) Text(hint, color = Muted, fontSize = 13.sp)
    }
    GlassSwitch(checked, onChange)
}

@Composable
internal fun Choices(options: List<Pair<Int, String>>, selected: Int, onSelect: (Int) -> Unit, accent: Color = Green) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> GlassChip(label, value == selected, accent) { onSelect(value) } }
    }
}
