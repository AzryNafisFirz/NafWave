package com.nafwave.app.ui

import android.app.ActivityManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Settings

/** Tahap 4: Pemutaran lanjutan, tampilan lirik, performa. Semua nilai dibaca langsung oleh pemutar/lirik. */

@Composable
private fun T4Toggle(key: String, label: String, hint: String?, default: Boolean) {
    val p = rememberBoolPref(key, default)
    Row(toggleRow()) { ToggleBody(label, hint, p.value) { p.value = it } }
}

@Composable
private fun T4Choice(key: String, title: String, hint: String?, options: List<Pair<String, String>>, default: String) {
    val p = rememberTextPref(key, default)
    SettingsCard {
        Text(title, color = Snow, fontWeight = FontWeight.SemiBold)
        if (hint != null) Text(hint, color = Muted, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, l) -> NafTab(l, p.value == v, Green) { p.value = v } }
        }
    }
}

/** true bila [id] adalah halaman Tahap 4. */
@Composable
fun Tahap4Page(id: String): Boolean {
    when (id) {
        "playback2" -> PlaybackAdvanced()
        "lyrics2" -> LyricLook()
        "perf" -> PerformancePage()
        else -> return Tahap5Page(id)
    }
    return true
}

@Composable
private fun PlaybackAdvanced() {
    val ctx = LocalContext.current
    T4Choice("play_speed", "Kecepatan putar", "Lagu dipercepat atau diperlambat. Berlaku langsung.",
        listOf("0.5" to "0,5x", "0.75" to "0,75x", "1.0" to "Normal", "1.25" to "1,25x", "1.5" to "1,5x", "2.0" to "2x"), "1.0")
    T4Choice("play_pitch", "Nada (pitch)", "Mengubah tinggi nada tanpa mengubah kecepatan. Berlaku langsung.",
        listOf("0.8" to "Rendah", "0.9" to "Agak rendah", "1.0" to "Normal", "1.1" to "Agak tinggi", "1.2" to "Tinggi"), "1.0")
    T4Choice("fade_sec", "Di antara lagu", "Langsung: tanpa efek. Memudar: volume naik di awal dan turun di akhir lagu (fade, bukan tumpang tindih).",
        listOf("0" to "Langsung", "2" to "Pudar 2 dtk", "4" to "Pudar 4 dtk", "6" to "Pudar 6 dtk"), "0")
    T4Choice("norm_level", "Samakan kerasan lagu", "Standar/Keras: penguat tetap. Per lagu: memakai data kerasan dari YouTube (acuan LUFS) lalu menyesuaikan ke target; lagu tanpa data (lokal/unduhan) tidak diubah. Berlaku mulai lagu berikutnya.",
        listOf("off" to "Mati", "standard" to "Standar", "loud" to "Keras", "track14" to "Per lagu -14 LUFS", "track16" to "Per lagu -16 LUFS", "track18" to "Per lagu -18 LUFS"), "off")
    T4Toggle("float_output", "Presisi tinggi (float 32-bit)", "Keluaran audio 32-bit float. Berlaku setelah NafWave ditutup lalu dibuka lagi. Matikan bila suara pecah di HP tertentu.", false)
    T4Toggle("usb_dac", "Utamakan DAC USB", "Bila DAC atau headset USB tersambung, suara dikirim ke sana lebih dulu.", false)
    T4Toggle("bt_resume", "Lanjut putar saat Bluetooth tersambung", "Musik jalan lagi otomatis ketika earphone atau speaker Bluetooth tersambung.", false)
    T4Choice("keep_screen", "Layar tetap menyala", "Mencegah layar mati saat pemutar terbuka.",
        listOf("off" to "Mati", "lyrics" to "Saat lirik", "player" to "Seluruh pemutar"), "off")
    MorningMusicSection()
    SettingsCard(glow = Blue) {
        Text("Keluaran suara saat ini", color = Snow, fontWeight = FontWeight.SemiBold)
        val info = remember {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val rate = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE) ?: "?"
            val out = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { typeName(it.type) }.distinct().joinToString(", ")
            "Sampling rate bawaan HP: $rate Hz\nPerangkat keluaran: $out"
        }
        Text(info, color = Muted, fontSize = 13.sp)
    }
}

/** Musik pagi: notifikasi pada jam pilihan; ketuk untuk memutar playlist pilihan. */
@Composable
private fun MorningMusicSection() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(com.nafwave.app.playback.MorningMusic.enabled(ctx)) }
    var chosen by remember { mutableStateOf(com.nafwave.app.playback.MorningMusic.playlist(ctx)) }
    var hour by remember { mutableStateOf(com.nafwave.app.playback.MorningMusic.hour(ctx)) }
    val names = com.nafwave.app.playback.Library.playlists.keys.toList()
    Row(toggleRow()) {
        ToggleBody("Musik pagi", "Setiap pagi NafWave mengirim notifikasi; ketuk untuk langsung memutar playlist pilihanmu. Android tidak mengizinkan pemutaran otomatis dari latar belakang, jadi perlu satu ketukan.", on) {
            on = it
            com.nafwave.app.playback.MorningMusic.setEnabled(ctx, it)
        }
    }
    if (on) {
        SettingsCard(glow = Sky) {
            Text("Playlist Musik pagi", color = Snow, fontWeight = FontWeight.SemiBold)
            if (names.isEmpty()) {
                Text("Belum ada playlist. Buat playlist di Koleksi dulu.", color = Muted, fontSize = 13.sp)
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
                    NafTab("Belum ada", chosen == null, Green) { chosen = null; com.nafwave.app.playback.MorningMusic.setPlaylist(ctx, null) }
                    names.forEach { n ->
                        NafTab(n, chosen == n, Green) { chosen = n; com.nafwave.app.playback.MorningMusic.setPlaylist(ctx, n) }
                    }
                }
            }
            if (chosen == null) Text("Pilih playlist agar notifikasi muncul.", color = Muted, fontSize = 13.sp)
            Text("Jam", color = Snow, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
                (5..10).forEach { h ->
                    NafTab("%02d:00".format(h), hour == h, Green) { hour = h; com.nafwave.app.playback.MorningMusic.setTime(ctx, h, 0) }
                }
            }
        }
    }
}

private fun typeName(t: Int) = when (t) {
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker ponsel"
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headset kabel"
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
    AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB"
    else -> "Lainnya"
}

@Composable
private fun LyricLook() {
    T4Choice("lyric_align", "Perataan lirik", "Rata kiri, tengah, atau kanan.",
        listOf("left" to "Rata kiri", "center" to "Di tengah", "right" to "Rata kanan"),
        if (Settings.lyricLeft) "left" else "center")
    T4Toggle("lyrics_above_art", "Lirik di atas artwork", "Baris lirik yang sedang dinyanyikan tampil di atas sampul lagu pada layar pemutar, tanpa membuka layar lirik penuh.", false)
    T4Toggle("lyric_follow", "Ikuti baris yang dinyanyikan", "Lirik bergulir otomatis ke baris aktif.", true)
    T4Toggle("lyric_dim", "Baris lain dibuat samar", "Baris yang tidak aktif lebih redup supaya fokus ke baris yang dinyanyikan.", true)
    T4Toggle("lyric_dots", "Titik saat jeda", "Tiga titik terisi saat ada jeda instrumen lebih dari 4 detik.", true)
    T4Toggle("lyric_blur", "Kaburkan baris yang jauh", "Efek blur pada gaya Apple, Kabut, Isi, dan Campur. Matikan untuk HP yang lambat.", true)
    SettingsCard(glow = Violet) {
        Text("Ukuran, gaya animasi, dan terjemahan ada di Pemutaran & audio > Lirik. Duet dua sisi belum ada: sumber lirik (LRCLIB) tidak menyertakan data penyanyi per baris.", color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun PerformancePage() {
    val ctx = LocalContext.current
    var result by remember { mutableStateOf<String?>(null) }
    var recommendSaver by remember { mutableStateOf(false) }
    SettingsCard(glow = Green) {
        Text("Tes ponsel", color = Snow, fontWeight = FontWeight.SemiBold)
        Text("Memeriksa RAM, jumlah inti, dan versi Android untuk menyarankan mode performa.", color = Muted, fontSize = 13.sp)
        GlassButton("Jalankan tes") {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val ramGb = mi.totalMem / 1_073_741_824.0
            val cores = Runtime.getRuntime().availableProcessors()
            val score = (ramGb * 10).toInt() + cores * 4 + (Build.VERSION.SDK_INT - 26) * 2 - (if (am.isLowRamDevice) 40 else 0)
            recommendSaver = score < 70
            result = "RAM %.1f GB, %d inti, Android API %d, skor %d.\nSaran: %s".format(
                ramGb, cores, Build.VERSION.SDK_INT, score,
                if (recommendSaver) "Mode hemat (HP ini akan lebih lancar)." else "Mode default (tampilan penuh)."
            )
        }
        result?.let {
            Text(it, color = Snow, fontSize = 14.sp)
            GlassButton(if (recommendSaver) "Nyalakan mode hemat" else "Pakai mode default") { Settings.updateSaver(recommendSaver) }
        }
    }
    Row(toggleRow()) { ToggleBody("Mode hemat", "Gambar kecil, efek ringan, streaming sekitar 128 kbps, 60 Hz.", Settings.saver, Settings::updateSaver) }
    Row(toggleRow()) { ToggleBody("Gambar kecil saja", "Foto artis, album, dan lagu dimuat kecil tanpa menyalakan seluruh mode hemat.", Settings.lowImages, Settings::updateLowImages) }
    T4Toggle("lyric_blur", "Blur baris lirik", "Kaburkan baris jauh di layar lirik.", true)
    T4Toggle("streak_anim", "Animasi streak", "Api berdenyut di Beranda.", true)
}

/** Nilai tampilan lirik, dibaca saat komposisi lirik. */
internal class LyricPrefs(val align: TextAlign, val origin: Float, val follow: Boolean, val dim: Boolean, val dots: Boolean, val blur: Boolean)

@Composable
internal fun rememberLyricPrefs(): LyricPrefs {
    val p = LocalContext.current.getSharedPreferences("nafwave_ext", Context.MODE_PRIVATE)
    val a = p.getString("lyric_align", null) ?: if (Settings.lyricLeft) "left" else "center"
    return LyricPrefs(
        align = when (a) { "left" -> TextAlign.Start; "right" -> TextAlign.End; else -> TextAlign.Center },
        origin = when (a) { "left" -> 0f; "right" -> 1f; else -> .5f },
        follow = p.getBoolean("lyric_follow", true), dim = p.getBoolean("lyric_dim", true),
        dots = p.getBoolean("lyric_dots", true), blur = p.getBoolean("lyric_blur", true)
    )
}

/** Layar tetap menyala sesuai pilihan: "lyrics" hanya saat lirik tampil, "player" selama pemutar terbuka. */
@Composable
internal fun KeepScreenOn(lyricsShown: Boolean) {
    val ctx = LocalContext.current
    val mode = ctx.getSharedPreferences("nafwave_ext", Context.MODE_PRIVATE).getString("keep_screen", "off")
    val on = mode == "player" || (mode == "lyrics" && lyricsShown)
    DisposableEffect(on) {
        val w = (ctx as? android.app.Activity)?.window
        if (on) w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}
