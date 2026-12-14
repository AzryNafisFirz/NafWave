package com.nafwave.app.playback

/**
 * Mengubah URL gambar YouTube/Google ke resolusi yang sesuai mode. Tidak hemat (bawaan): resolusi tertinggi.
 * Hemat: kecil. URL lain (file lokal, situs lain) dibiarkan.
 */
object Art {
    private val googleSized = Regex("=w\\d+-h\\d+.*$")
    private val channelSized = Regex("=s\\d+.*$")
    private val ytThumb = Regex("/(maxres|sd|hq|mq)?default(_live)?\\.jpg.*$")

    fun url(raw: String, saver: Boolean = Settings.saver): String {
        if (!raw.startsWith("http")) return raw
        return when {
            googleSized.containsMatchIn(raw) ->
                raw.replace(googleSized, if (saver) "=w256-h256-l80-rj" else "=w1200-h1200-l100-rj")
            channelSized.containsMatchIn(raw) && ("ggpht.com" in raw || "googleusercontent.com" in raw) ->
                raw.replace(channelSized, if (saver) "=s128-c-k-c0x00ffffff-no-rj" else "=s1000-c-k-c0x00ffffff-no-rj")
            saver && "ytimg.com" in raw -> raw.replace(ytThumb, "/mqdefault.jpg")
            else -> raw
        }
    }
}
