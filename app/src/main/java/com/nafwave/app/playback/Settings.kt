package com.nafwave.app.playback

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.media.audiofx.Equalizer
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Setelan, equalizer, dan timer tidur. Service dan UI berjalan di proses yang sama. */
object Settings {
    private var prefs: SharedPreferences? = null

    /** 0 = otomatis, -1 = tertinggi, selain itu target Hz. Bawaan 120 sejak aplikasi dipasang. */
    var refreshRate by mutableIntStateOf(120)
        private set
    var livingEdges by mutableStateOf(true)
        private set
    var fpsMeter by mutableStateOf(false)
        private set
    /** 0 = audio saja; selain itu tinggi video (mis. 360). Hanya berlaku selama aplikasi terbuka. */
    var videoQuality by mutableIntStateOf(0)
        private set

    fun updateVideoQuality(value: Int) { videoQuality = value }

    /** Tahap 3: video lagu ikut tampil di pemutar mini (bila kualitas video sedang dipilih). */
    var miniVideo by mutableStateOf(false)
        private set
    fun updateMiniVideo(value: Boolean) { miniVideo = value; prefs?.edit()?.putBoolean("miniVideo", value)?.apply() }

    /** Sorot lirik kata demi kata (bila mati, seluruh baris aktif menyala sekaligus). */
    var wordLyrics by mutableStateOf(true)
        private set
    /** Streaming hanya lewat Wi-Fi atau jaringan tak berbayar; unduhan offline tidak terpengaruh. */
    var wifiStream by mutableStateOf(false)
        private set
    /** Audio bitrate tertinggi; bila mati, memilih sekitar 128 kbps untuk hemat kuota. */
    var highQuality by mutableStateOf(true)
        private set

    /**
     * Mode hemat. Mati (bawaan sejak dipasang): semua gambar artis, album, dan lagu memakai resolusi tertinggi,
     * efek kaca penuh. Menyala: gambar kecil, efek ringan, streaming sekitar 128 kbps, 60 Hz.
     */
    var saver by mutableStateOf(false)
        private set
    /** Batas bitrate unduhan dalam kbps; 0 = tertinggi yang tersedia. */
    var downloadKbps by mutableIntStateOf(0)
        private set
    /** Bila menyala, setiap unduhan menanyakan resolusi audio dulu; bila mati langsung memakai [downloadKbps]. */
    var askDownloadQuality by mutableStateOf(true)
        private set
    /** Streaming memakai bitrate tertinggi hanya bila setelan audio tinggi menyala dan mode hemat mati. */
    val streamHigh: Boolean get() = highQuality && !saver

    /** 0 Hemat, 1 Seimbang, 2 Jernih, 3 Hi-Fi (tertinggi yang tersedia). */
    var streamLevel by mutableIntStateOf(3)
        private set
    /** Batas kbps streaming; 0 = tertinggi. Mode hemat tidak pernah melewati 130. */
    val streamLimit: Int get() {
        val cap = when (streamLevel) { 0 -> 64; 1 -> 130; 2 -> 160; else -> 0 }
        return if (saver) (if (cap in 1..130) cap else 130) else cap
    }
    fun updateStreamLevel(value: Int) {
        streamLevel = value.coerceIn(0, 3)
        updateHighQuality(streamLevel >= 2)
        prefs?.edit()?.putInt("streamLevel", streamLevel)?.apply()
    }

    /** Gambar kecil saja (tanpa mengaktifkan seluruh mode hemat). */
    var lowImages by mutableStateOf(false)
        private set
    fun updateLowImages(value: Boolean) { lowImages = value; prefs?.edit()?.putBoolean("lowImages", value)?.apply() }

    fun updateSaver(value: Boolean) { saver = value; prefs?.edit()?.putBoolean("saver", value)?.apply() }
    fun updateDownloadQuality(kbps: Int) { downloadKbps = kbps; prefs?.edit()?.putInt("dlKbps", kbps)?.apply() }
    fun updateAskDownload(value: Boolean) { askDownloadQuality = value; prefs?.edit()?.putBoolean("dlAsk", value)?.apply() }

    fun updateWordLyrics(value: Boolean) { wordLyrics = value; prefs?.edit()?.putBoolean("wordLyrics", value)?.apply() }
    fun updateWifiStream(value: Boolean) { wifiStream = value; prefs?.edit()?.putBoolean("wifiStream", value)?.apply() }
    fun updateHighQuality(value: Boolean) { highQuality = value; prefs?.edit()?.putBoolean("highQuality", value)?.apply() }

    /** Catat riwayat dengar ke akun (dasar streak, badge, recap, dan aktivitas teman). */
    var recordPlays by mutableStateOf(true)
        private set

    fun updateRecordPlays(value: Boolean) {
        recordPlays = value
        prefs?.edit()?.putBoolean("recordPlays", value)?.apply()
    }

    /** Saat lagu terakhir di antrean diputar, tambahkan lagu serupa. */
    var autoplay by mutableStateOf(true)
        private set

    fun updateAutoplay(value: Boolean) {
        autoplay = value
        prefs?.edit()?.putBoolean("autoplay", value)?.apply()
    }

    var equalizer by mutableStateOf<Equalizer?>(null)
        private set
    var eqEnabled by mutableStateOf(false)
        private set
    var bandLevels by mutableStateOf<List<Int>>(emptyList())
        private set

    var bassStrength by mutableIntStateOf(0)
        private set
    private var bass: BassBoost? = null

    /** Surround/spasial (0..1000) dan penguat volume (milibel, 0..1500). */
    var virtStrength by mutableIntStateOf(0)
        private set
    var loudness by mutableIntStateOf(0)
        private set
    private var virt: Virtualizer? = null
    private var loud: LoudnessEnhancer? = null

    fun updateVirtualizer(value: Int) {
        virtStrength = value
        runCatching {
            if (virt?.strengthSupported == true) virt?.setStrength(value.toShort())
            virt?.enabled = eqEnabled && value > 0
        }
        prefs?.edit()?.putInt("virt", value)?.apply()
    }

    fun updateLoudness(value: Int) {
        loudness = value
        runCatching { loud?.setTargetGain(value); loud?.enabled = eqEnabled && value > 0 }
        prefs?.edit()?.putInt("loud", value)?.apply()
    }

    var lyricStyle by mutableIntStateOf(0)
        private set
    var lyricSize by mutableIntStateOf(30)
        private set
    var lyricLeft by mutableStateOf(false)
        private set
    /** Positif = lirik dimajukan (milidetik). */
    var lyricOffset by mutableIntStateOf(0)
        private set

    fun updateLyrics(style: Int = lyricStyle, size: Int = lyricSize, left: Boolean = lyricLeft, offset: Int = lyricOffset) {
        lyricStyle = style
        lyricSize = size
        lyricLeft = left
        lyricOffset = offset
        prefs?.edit()?.putInt("lyricStyle", style)?.putInt("lyricSize", size)
            ?.putBoolean("lyricLeft", left)?.putInt("lyricOffset", offset)?.apply()
    }

    fun updateBass(value: Int) {
        bassStrength = value
        runCatching { bass?.setStrength(value.toShort()); bass?.enabled = eqEnabled && value > 0 }
        prefs?.edit()?.putInt("bass", value)?.apply()
    }

    /** [gain] menerima frekuensi pita (Hz) dan mengembalikan penguatan dalam milibel. */
    fun applyPreset(gain: (Int) -> Int) {
        val eq = equalizer ?: return
        val range = eq.bandLevelRange
        enableEqualizer(true)
        repeat(bandLevels.size) { i ->
            setBand(i, gain(eq.getCenterFreq(i.toShort()) / 1000).coerceIn(range[0].toInt(), range[1].toInt()))
        }
    }

    var sleepMinutes by mutableIntStateOf(0)
        private set
    private val handler = Handler(Looper.getMainLooper())
    private var sleepTask: Runnable? = null
    var pausePlayer: () -> Unit = {}

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = p
        // Sekali jalan: streaming boleh lewat data seluler dan kualitas tertinggi (bisa diubah lagi di Setelan).
        if (!p.getBoolean("net2", false)) p.edit().putBoolean("wifiStream", false).putBoolean("highQuality", true).putBoolean("net2", true).apply()
        refreshRate = p.getInt("refresh", 120)
        livingEdges = p.getBoolean("edges", true)
        fpsMeter = p.getBoolean("fpsMeter", false)
        autoplay = p.getBoolean("autoplay", true)
        recordPlays = p.getBoolean("recordPlays", true)
        wordLyrics = p.getBoolean("wordLyrics", true)
        wifiStream = p.getBoolean("wifiStream", false)
        highQuality = p.getBoolean("highQuality", true)
        streamLevel = p.getInt("streamLevel", if (highQuality) 3 else 1)
        saver = p.getBoolean("saver", false)
        lowImages = p.getBoolean("lowImages", false)
        downloadKbps = p.getInt("dlKbps", 0)
        askDownloadQuality = p.getBoolean("dlAsk", true)
        eqEnabled = p.getBoolean("eq", false)
        bassStrength = p.getInt("bass", 0)
        virtStrength = p.getInt("virt", 0)
        loudness = p.getInt("loud", 0)
        lyricStyle = p.getInt("lyricStyle", 0)
        lyricSize = p.getInt("lyricSize", 30)
        lyricLeft = p.getBoolean("lyricLeft", false)
        lyricOffset = p.getInt("lyricOffset", 0)
        miniVideo = p.getBoolean("miniVideo", false)
    }

    fun updateRefreshRate(value: Int) {
        refreshRate = value
        prefs?.edit()?.putInt("refresh", value)?.apply()
    }

    fun updateFpsMeter(value: Boolean) {
        fpsMeter = value
        prefs?.edit()?.putBoolean("fpsMeter", value)?.apply()
    }

    fun updateLivingEdges(value: Boolean) {
        livingEdges = value
        prefs?.edit()?.putBoolean("edges", value)?.apply()
    }

    fun attachEqualizer(sessionId: Int) {
        // Sebagian perangkat tidak menyediakan efek audio.
        val eq = runCatching { Equalizer(0, sessionId) }.getOrNull() ?: return
        val saved = prefs?.getString("bands", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
        if (saved?.size == eq.numberOfBands.toInt()) {
            saved.forEachIndexed { i, level -> eq.setBandLevel(i.toShort(), level.toShort()) }
        }
        bandLevels = (0 until eq.numberOfBands).map { eq.getBandLevel(it.toShort()).toInt() }
        eq.enabled = eqEnabled
        equalizer = eq
        bass = runCatching { BassBoost(0, sessionId) }.getOrNull()
        updateBass(bassStrength)
        virt = runCatching { Virtualizer(0, sessionId) }.getOrNull()
        loud = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()
        updateVirtualizer(virtStrength)
        updateLoudness(loudness)
    }

    fun releaseEqualizer() {
        equalizer?.release()
        equalizer = null
        bass?.release()
        bass = null
        runCatching { virt?.release(); loud?.release() }
        virt = null
        loud = null
    }

    fun enableEqualizer(value: Boolean) {
        eqEnabled = value
        equalizer?.enabled = value
        runCatching { bass?.enabled = value && bassStrength > 0 }
        runCatching { virt?.enabled = value && virtStrength > 0; loud?.enabled = value && loudness > 0 }
        prefs?.edit()?.putBoolean("eq", value)?.apply()
    }

    fun setBand(index: Int, level: Int) {
        equalizer?.setBandLevel(index.toShort(), level.toShort()) ?: return
        bandLevels = bandLevels.toMutableList().also { it[index] = level }
        prefs?.edit()?.putString("bands", bandLevels.joinToString(","))?.apply()
    }

    fun sleep(minutes: Int) {
        sleepTask?.let(handler::removeCallbacks)
        sleepTask = null
        sleepMinutes = minutes
        if (minutes > 0) {
            // postDelayed memakai uptime; selama musik diputar wake lock menjaga CPU tetap bangun.
            sleepTask = Runnable { pausePlayer(); sleepMinutes = 0 }
                .also { handler.postDelayed(it, minutes * 60_000L) }
        }
    }
}
