package com.nafwave.app.ui

/** Tahap 3: indeks pencarian untuk tiap pengaturan di dalam halaman (bukan hanya judul halaman). */
internal class SIndex(val label: String, val page: String, val words: String = "")

internal val settingsIndex: List<SIndex> = listOf(
    // Tampilan
    SIndex("Warna tema", "display", "palet aksen"), SIndex("Latar hitam murni (AMOLED)", "display", "oled gelap"),
    SIndex("Gradien pinggir bergerak", "display", "tepi"), SIndex("Font", "display", "huruf"), SIndex("Ukuran teks", "display", "besar kecil"),
    SIndex("Warna dari sampul lagu", "display", "aksen pemutar"), SIndex("Latar sampul buram", "display", "backdrop"),
    SIndex("Titik melayang", "display", "partikel"), SIndex("Mode ambient", "display", "latar bergerak sampul"),
    SIndex("Judul lagu multibaris", "display", "multiline panjang lipat"), SIndex("Gaya tombol pemutar", "display", "kaca polos"),
    SIndex("Gaya slider", "display", "gelombang standar tipis seekbar"),
    SIndex("Dynamic Island", "island", "kapsul pulau notch"), SIndex("Warna dan cahaya Dynamic Island", "island", "hitam aksen kaca sampul glow"),
    SIndex("Bentuk kapsul", "island", "pil bulat kotak"), SIndex("Kartu Dynamic Island", "island", "lengkap ringkas progres"),
    SIndex("Letak dan ukuran Dynamic Island", "island", "kiri tengah kanan jarak besar kecil"), SIndex("Sentuhan Dynamic Island", "island", "ketuk tekan lama geser getaran"),
    SIndex("Layar kunci pemutar", "lockscreen", "jam besar tanggal dok meja"), SIndex("Jam 24 jam", "lockscreen", "format waktu detik"),
    SIndex("Lirik berjalan di layar kunci", "lockscreen", "baris lirik"), SIndex("Redupkan layar kunci", "lockscreen", "gelap silau"),
    // Navigasi
    SIndex("Halaman awal", "nav", "tab pembuka start"), SIndex("Sensitivitas geser ganti lagu", "nav", "gestur swipe"),
    SIndex("Kepadatan tampilan", "nav", "density skala ikon"), SIndex("Skala lanskap", "nav", "miring landscape"),
    // Performa
    SIndex("Mode hemat", "mode", "baterai performa"), SIndex("Gambar kecil saja", "perf", "hemat data"),
    SIndex("Refresh rate", "refresh", "hz fps layar"), SIndex("Tampilkan meter FPS", "refresh", "frame"),
    // Pemutaran
    SIndex("Kualitas audio", "playback", "hemat seimbang jernih hi-fi bitrate"), SIndex("Putar hanya lewat Wi-Fi", "playback", "data seluler kuota"),
    SIndex("Putar video di pemutar mini", "display", "video mini player"), SIndex("Riwayat pembaruan", "update", "versi changelog rilis"), SIndex("Unduh lagu yang disukai", "storage", "otomatis favorit offline"), SIndex("SponsorBlock", "transition", "sponsor promosi intro lewati iklan"), SIndex("Lewati bagian hening", "transition", "skip silence"), SIndex("Putar otomatis lagu serupa", "transition", "autoplay"),
    SIndex("Fokus audio", "transition", "telepon"), SIndex("Jeda saat headset dicabut", "transition", "earphone bluetooth"),
    SIndex("Kecepatan dan nada", "playback2", "speed pitch tempo"), SIndex("Fade antar lagu", "playback2", "crossfade transisi"),
    SIndex("DAC USB", "playback2", "output"), SIndex("Normalisasi volume", "playback2", "loudness"),
    SIndex("Equalizer", "eq", "bass pita frekuensi"), SIndex("Timer tidur", "sleep", "berhenti otomatis"),
    // Lirik
    SIndex("Lirik per kata", "lyrics", "karaoke"), SIndex("Terjemahan lirik", "lyrics", "translate"),
    SIndex("Romanisasi lirik", "lyrics", "romaji pinyin latin"),
    SIndex("Perataan lirik", "lyrics2", "rata tengah kiri"), SIndex("Lirik samar dan blur", "lyrics2", "redup kabur"),
    SIndex("Lirik di atas artwork", "lyrics2", "lirik sampul cover"), SIndex("Jeda titik lirik", "lyrics2", "dots"),
    // Data
    SIndex("Catat riwayat dengar", "history", "history"), SIndex("Blokir tangkapan layar", "screenshot", "rekam layar"),
    SIndex("Daftar blokir", "blocklist", "artis lagu"), SIndex("Batas cache lagu dan gambar", "cache", "ukuran mb"),
    SIndex("Unduhan", "storage", "offline lokasi"), SIndex("Cadangkan dan impor", "backup", "restore"),
    // Integrasi
    SIndex("Discord Rich Presence", "discord", "aktivitas status"), SIndex("Scrobbling Last.fm", "scrobble", "lastfm laporan"),
    SIndex("Dengar Bersama", "together", "server host"), SIndex("Device Connect", "device", "perangkat"),
    SIndex("Car lights", "carlights", "bluetooth mobil"),
    SIndex("Playlist cepat Android Auto", "auto", "mobil"), SIndex("Pemutar playlist Android Auto", "auto", "acak berurutan"),
    SIndex("Pencarian suara", "auto", "voice nama sama"),
    // Beranda
    SIndex("Streak di Beranda", "feed", "api hari beruntun"), SIndex("Banner Wrapped", "feed", "ringkasan tahun"),
    SIndex("Selera kamu", "feed", "akrab campur baru"), SIndex("Speed dial", "feed", "petak"),
    // Aplikasi
    SIndex("Cek pembaruan", "update", "versi update"), SIndex("Buka tautan yang didukung", "links", "youtube"),
    SIndex("Izin dan pengingat", "perm", "notifikasi"), SIndex("Crash logs", "crash", "kerusakan"),
    SIndex("Sesuaikan ke ukuran jendela", "window", "floating split screen"), SIndex("Tentang NafWave", "about", "versi kreator")
)
