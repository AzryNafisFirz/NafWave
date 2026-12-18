package com.nafwave.app.playback

/**
 * Mengubah URL gambar YouTube/Google ke resolusi yang sesuai mode. Tidak hemat (bawaan): 720 px untuk daftar, 1200 px bila [hd].
 * Hemat: kecil. URL lain (file lokal, situs lain) dibiarkan.
 */
object Art {
    private val googleSized = Regex("=w\\d+-h\\d+.*$")
    private val channelSized = Regex("=s\\d+.*$")
    private val ytThumb = Regex("/(maxres|sd|hq|mq)?default(_live)?\\.jpg.*$")

    fun url(raw: String, saver: Boolean = Settings.saver || Settings.lowImages, hd: Boolean = false): String {
        if (!raw.startsWith("http")) return raw
        return when {
            googleSized.containsMatchIn(raw) ->
                raw.replace(googleSized, if (saver) "=w256-h256-l80-rj" else if (hd) "=w1200-h1200-l100-rj" else "=w720-h720-l95-rj")
            channelSized.containsMatchIn(raw) && ("ggpht.com" in raw || "googleusercontent.com" in raw) ->
                raw.replace(channelSized, if (saver) "=s128-c-k-c0x00ffffff-no-rj" else if (hd) "=s1000-c-k-c0x00ffffff-no-rj" else "=s512-c-k-c0x00ffffff-no-rj")
            saver && "ytimg.com" in raw -> raw.replace(ytThumb, "/mqdefault.jpg")
            else -> raw
        }
    }
}
