package com.nafwave.app.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import com.nafwave.app.playback.ContentPrefs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Settings

/** Tahap 27: menu pengaturan baru. Semua saklar di sini benar-benar dipakai aplikasi. */
@Composable
private fun ExtToggle(key: String, label: String, hint: String?, default: Boolean) {
    val p = rememberBoolPref(key, default)
    Row(toggleRow()) { ToggleBody(label, hint, p.value) { p.value = it } }
}

private val contentLangs = listOf("id" to "Indonesia", "en" to "English", "ms" to "Melayu", "ja" to "日本語", "ko" to "한국어", "es" to "Español",
    "pt" to "Português", "fr" to "Français", "de" to "Deutsch", "hi" to "हिन्दी", "ar" to "العربية", "tr" to "Türkçe", "th" to "ไทย", "vi" to "Tiếng Việt")
private val contentCountries = listOf("ID" to "Indonesia", "US" to "Amerika", "GB" to "Inggris", "MY" to "Malaysia", "SG" to "Singapura", "JP" to "Jepang",
    "KR" to "Korea", "ES" to "Spanyol", "BR" to "Brasil", "FR" to "Prancis", "DE" to "Jerman", "IN" to "India", "SA" to "Saudi", "TR" to "Turki", "TH" to "Thailand", "VN" to "Vietnam")

/** Mengembalikan true bila [id] adalah menu baru dan sudah digambar. */
@Composable
fun MoreSettingsPage(id: String): Boolean {
    val ctx = LocalContext.current
    when (id) {
        "transition" -> {
            ExtToggle("sb_on", "SponsorBlock", "Lewati otomatis segmen sponsor, promosi, dan intro pada video/podcast YouTube memakai data komunitas SponsorBlock. Butuh internet. Berlaku langsung.", false)
            com.nafwave.app.playback.SponsorBlock.categories.forEach { (key, _, label) ->
                ExtToggle(key, "SponsorBlock: $label", null, key in setOf("sb_sponsor", "sb_selfpromo", "sb_interaction"))
            }
            ExtToggle("skip_silence", "Lewati bagian hening", "Bagian senyap di lagu dilewati otomatis. Berlaku langsung.", false)
            Row(toggleRow()) { ToggleBody("Putar otomatis lagu serupa", "Saat lagu terakhir di antrean selesai, lagu serupa ditambahkan.", Settings.autoplay, Settings::updateAutoplay) }
            ExtToggle("audio_focus", "Fokus audio", "Jeda otomatis saat aplikasi lain (telepon, video) memakai suara. Berlaku langsung.", true)
            ExtToggle("pause_unplug", "Jeda saat headset dicabut", "Musik berhenti bila earphone atau Bluetooth terlepas. Berlaku langsung.", true)
        }
        "content" -> {
            val hl = rememberTextPref("content_hl", "id")
            val gl = rememberTextPref("content_gl", "ID")
            SettingsCard(glow = Sky) {
                Text("Bahasa konten", color = Snow, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    contentLangs.forEach { (code, name) -> NafTab(name, hl.value == code, Green) { hl.value = code; ContentPrefs.set(ctx, code, gl.value) } }
                }
                Text("Negara konten", color = Snow, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    contentCountries.forEach { (code, name) -> NafTab(name, gl.value == code, Green) { gl.value = code; ContentPrefs.set(ctx, hl.value, code) } }
                }
                Text("Memengaruhi bahasa dan tren dari YouTube Music. Pencarian lagu memakai pilihan baru setelah NafWave dibuka ulang.", color = Muted, fontSize = 13.sp)
            }
            val shareLink = rememberTextPref("share_link", "ytmusic")
            SettingsCard(glow = Green) {
                Text("Song links (tautan bagikan lagu)", color = Snow, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    NafTab("YouTube Music", shareLink.value == "ytmusic", Green) { shareLink.value = "ytmusic" }
                    NafTab("YouTube", shareLink.value == "youtube", Green) { shareLink.value = "youtube" }
                    NafTab("song.link", shareLink.value == "songlink", Green) { shareLink.value = "songlink" }
                }
                Text("song.link membuka halaman yang menampilkan lagu di banyak layanan musik. Berlaku untuk menu Bagikan di pemutar.", color = Muted, fontSize = 13.sp)
            }
            val hideShort = rememberBoolPref("hide_short", false)
            val shortSec = rememberTextPref("short_sec", "60")
            val hideExp = rememberBoolPref("hide_explicit", false)
            val onlyExp = rememberBoolPref("only_explicit", false)
            fun saveFilters() {
                ContentPrefs.setFilters(ctx, hideShort.value, shortSec.value.toIntOrNull()?.coerceIn(10, 600) ?: 60, hideExp.value, onlyExp.value)
                if (hideExp.value) onlyExp.value = false
            }
            Row(toggleRow()) { ToggleBody("Sembunyikan lagu pendek", "Lagu yang lebih pendek dari batas di bawah tidak muncul di pencarian dan album.", hideShort.value) { hideShort.value = it; saveFilters() } }
            if (hideShort.value) {
                SettingsCard(glow = Sky) {
                    Text("Batas durasi (detik)", color = Snow, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    GlassField(shortSec.value, { shortSec.value = it.filter(Char::isDigit).take(3); saveFilters() }, "60", lite = true)
                }
            }
            Row(toggleRow()) { ToggleBody("Sembunyikan lagu eksplisit", "Menyembunyikan lagu yang judulnya bertanda (Explicit). Lagu eksplisit tanpa tanda di judul tetap tampil.", hideExp.value) { hideExp.value = it; if (it) onlyExp.value = false; saveFilters() } }
            Row(toggleRow()) { ToggleBody("Mode hanya eksplisit", "Hanya lagu yang judulnya bertanda (Explicit) yang tampil di pencarian dan album. Tidak bisa menyala bersamaan dengan Sembunyikan lagu eksplisit.", onlyExp.value) { onlyExp.value = it; if (it) hideExp.value = false; saveFilters() } }
        }
        "proxy" -> {
            val on = rememberBoolPref("proxy_on", false)
            val type = rememberTextPref("proxy_type", "http")
            val host = rememberTextPref("proxy_host", "")
            val port = rememberTextPref("proxy_port", "")
            val user = rememberTextPref("proxy_user", "")
            val pass = rememberTextPref("proxy_pass", "")
            Row(toggleRow()) { ToggleBody("Pakai proxy", "Semua koneksi NafWave (pencarian, streaming, unduhan) lewat proxy. Berlaku setelah NafWave ditutup dan dibuka ulang.", on.value) { on.value = it } }
            SettingsCard(glow = Sky) {
                Text("Jenis proxy", color = Snow, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    NafTab("HTTP", type.value == "http", Green) { type.value = "http" }
                    NafTab("SOCKS", type.value == "socks", Green) { type.value = "socks" }
                }
                GlassField(host.value, { host.value = it.trim() }, "Alamat (host)", lite = true)
                GlassField(port.value, { port.value = it.filter(Char::isDigit).take(5) }, "Port", lite = true)
                GlassField(user.value, { user.value = it }, "Nama pengguna (opsional, khusus HTTP)", lite = true)
                GlassField(pass.value, { pass.value = it }, "Kata sandi (opsional)", password = true, lite = true)
                Text("Proxy SOCKS tanpa kata sandi didukung penuh; autentikasi hanya untuk proxy HTTP.", color = Muted, fontSize = 13.sp)
            }
        }
        "feed" -> {
            ExtToggle("feed_streak", "Streak di Beranda", "Kartu api hari beruntun di bagian atas.", true)
            ExtToggle("streak_anim", "Animasi streak", "Api berdenyut. Matikan untuk menghemat baterai.", true)
            ExtToggle("feed_wrapped", "Banner Wrapped", "Tampil di bulan Desember.", true)
            ExtToggle("feed_taste", "Selera kamu", "Tab Akrab, Campur, dan Baru dari lagu yang kamu putar.", true)
            ExtToggle("feed_chips", "Pintasan Statistik dan suasana", "Baris tombol di bawah Putar semua.", true)
            ExtToggle("feed_speed", "Speed dial", "Petak 3x3 lagu yang paling sering kamu putar. Tahan lagu untuk menyembunyikannya.", true)
            ExtToggle("feed_mix", "Mix lagu", "Campuran lagu yang sering kamu putar dan favoritmu (butuh Speed dial aktif).", true)
            ExtToggle("feed_quick", "Pilihan cepat", "Lagu dari riwayat dan favorit di bagian atas (dipakai bila Speed dial mati).", true)
            ExtToggle("feed_mood", "Suasana hati", "Petak mix sesuai perasaan.", true)
            ExtToggle("feed_week", "Populer minggu ini", null, true)
            ExtToggle("feed_artists", "Artis favoritmu", null, true)
            ExtToggle("feed_month", "Populer bulan ini", null, true)
            ExtToggle("feed_albums", "Album pilihan", null, true)
            ExtToggle("feed_history", "Terakhir diputar", null, true)
            HiddenFromHome()
        }
        "explore" -> {
            ExtToggle("explore_recent", "Pencarian terakhir", "Tampilkan daftar pencarian terakhir di halaman Cari.", true)
            ExtToggle("explore_cats", "Jelajahi semua", "Tampilkan petak kategori di halaman Cari.", true)
        }
        "screenshot" -> {
            val p = rememberBoolPref("block_capture", false)
            Row(toggleRow()) {
                ToggleBody("Blokir tangkapan layar", "Layar NafWave tidak bisa difoto atau direkam, dan tampil hitam di daftar aplikasi terbaru.", p.value) { on ->
                    p.value = on
                    (ctx as? Activity)?.window?.let { w ->
                        if (on) w.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                        else w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }
        }
        "history" -> {
            Row(toggleRow()) { ToggleBody("Catat riwayat dengar", "Dipakai untuk streak, badge, recap, dan aktivitas teman.", Settings.recordPlays, Settings::updateRecordPlays) }
            SettingsCard(glow = Violet) {
                Text("Riwayat putar di perangkat tetap tersimpan untuk daftar Terakhir diputar dan Android Auto.", color = Muted, fontSize = 13.sp)
            }
        }
        else -> return Tahap4Page(id)
    }
    return true
}
