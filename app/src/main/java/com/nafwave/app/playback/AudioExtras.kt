package com.nafwave.app.playback

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink

/**
 * Tahap 4: setelan pemutaran lanjutan. Semua nilai dibaca dari "nafwave_ext" dan berlaku langsung
 * (kecuali keluaran float yang berlaku setelah NafWave dibuka ulang).
 */
object AudioExtras {
    private const val EXT = "nafwave_ext"
    private val main = Handler(Looper.getMainLooper())
    private var prefsRef: SharedPreferences? = null
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var loud: LoudnessEnhancer? = null
    private var btReceiver: BroadcastReceiver? = null
    private var deviceCallback: AudioDeviceCallback? = null
    private var ticker: Runnable? = null
    /** Kerasan lagu yang sedang diputar menurut YouTube (null = tidak diketahui) dan redaman volume hasil normalisasi per lagu. */
    @Volatile private var trackLoud: Double? = null
    @Volatile private var attn = 1f

    fun prefs(c: Context): SharedPreferences = c.applicationContext.getSharedPreferences(EXT, Context.MODE_PRIVATE)

    /** Dipakai saat membuat pemutar: keluaran float 32-bit (presisi lebih tinggi) bila dinyalakan. */
    @OptIn(UnstableApi::class)
    fun renderers(ctx: Context): RenderersFactory = object : DefaultRenderersFactory(ctx) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(prefs(context).getBoolean("float_output", false))
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .build()
    }

    fun install(ctx: Context, player: ExoPlayer, sessionId: Int) {
        val p = prefs(ctx)
        prefsRef = p
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        fun usbDevice(): AudioDeviceInfo? = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }

        fun apply() {
            // Kecepatan dan nada.
            val speed = p.getString("play_speed", "1.0")?.toFloatOrNull()?.coerceIn(.25f, 3f) ?: 1f
            val pitch = p.getString("play_pitch", "1.0")?.toFloatOrNull()?.coerceIn(.5f, 2f) ?: 1f
            val cur = player.playbackParameters
            if (cur.speed != speed || cur.pitch != pitch) player.playbackParameters = PlaybackParameters(speed, pitch)
            // Penyeragam kerasan (penguat tetap, bukan pengukuran LUFS).
            val mode = p.getString("norm_level", "off").orEmpty()
            val perTrack = mode.startsWith("track")
            val offset = when (mode) { "track16" -> -2.0; "track18" -> -4.0; else -> 0.0 }
            // Per lagu: gain = -loudnessDb ditambah selisih ke target (-14/-16/-18 LUFS), dibatasi -12..+9 dB.
            val trackDb = if (perTrack) trackLoud?.let { (-it + offset).coerceIn(-12.0, 9.0) } ?: 0.0 else 0.0
            attn = if (trackDb < 0) Math.pow(10.0, trackDb / 20.0).toFloat() else 1f
            val gain = if (perTrack) (maxOf(trackDb, 0.0) * 100).toInt() else when (mode) { "standard" -> 400; "loud" -> 900; else -> 0 }
            runCatching {
                if (loud == null && gain > 0) loud = LoudnessEnhancer(sessionId)
                loud?.let { it.setTargetGain(gain); it.enabled = gain > 0 }
            }
            // DAC USB diutamakan bila tersambung.
            runCatching { player.setPreferredAudioDevice(if (p.getBoolean("usb_dac", false)) usbDevice() else null) }
            // Fade di awal dan akhir lagu.
            if ((p.getString("fade_sec", "0")?.toIntOrNull() ?: 0) <= 0) player.volume = attn
        }
        apply()

        fun fetchLoudness(item: androidx.media3.common.MediaItem?) {
            trackLoud = null
            if (p.getString("norm_level", "off")?.startsWith("track") != true) { apply(); return }
            val id = item?.mediaId ?: return
            Thread {
                val db = com.nafwave.app.playback.YouTube.loudnessDb(id)
                main.post { if (player.currentMediaItem?.mediaId == id) { trackLoud = db; apply() } }
            }.start()
        }
        player.addListener(object : androidx.media3.common.Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) = fetchLoudness(mediaItem)
        })
        fetchLoudness(player.currentMediaItem)

        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> apply() }
        listener = l
        p.registerOnSharedPreferenceChangeListener(l)

        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = apply()
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = apply()
        }
        deviceCallback = cb
        am.registerAudioDeviceCallback(cb, main)

        // Fade: volume dihitung dari posisi putar tiap 100 ms.
        val t = object : Runnable {
            override fun run() {
                val sec = p.getString("fade_sec", "0")?.toIntOrNull() ?: 0
                if (sec > 0 && player.isPlaying) {
                    val fadeMs = sec * 1000f
                    val dur = player.duration
                    val pos = player.currentPosition.toFloat()
                    var v = (pos / fadeMs).coerceIn(0f, 1f)
                    if (dur != C.TIME_UNSET && dur > fadeMs * 2) v = minOf(v, ((dur - pos) / fadeMs).coerceIn(0f, 1f))
                    player.volume = v * attn
                }
                main.postDelayed(this, 100)
            }
        }
        ticker = t
        main.post(t)

        // Lanjutkan putar saat Bluetooth tersambung.
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.action == BluetoothDevice.ACTION_ACL_CONNECTED && p.getBoolean("bt_resume", false) &&
                    player.mediaItemCount > 0 && !player.isPlaying) player.play()
            }
        }
        btReceiver = r
        ContextCompat.registerReceiver(ctx, r, IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED), ContextCompat.RECEIVER_EXPORTED)
    }

    fun release(ctx: Context) {
        runCatching { listener?.let { prefsRef?.unregisterOnSharedPreferenceChangeListener(it) } }
        runCatching { btReceiver?.let { ctx.unregisterReceiver(it) } }
        runCatching { deviceCallback?.let { (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).unregisterAudioDeviceCallback(it) } }
        ticker?.let { main.removeCallbacks(it) }
        runCatching { loud?.release() }
        loud = null
    }
}
