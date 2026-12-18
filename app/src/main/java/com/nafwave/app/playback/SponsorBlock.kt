package com.nafwave.app.playback

import android.content.Context
import androidx.media3.common.Player
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Tahap 1: SponsorBlock. Melewati segmen sponsor, promosi, intro, dll berdasarkan data komunitas sponsor.ajay.app. */
object SponsorBlock {
    /** key pengaturan -> nama kategori di API */
    val categories = listOf(
        Triple("sb_sponsor", "sponsor", "Sponsor"),
        Triple("sb_selfpromo", "selfpromo", "Promosi diri"),
        Triple("sb_interaction", "interaction", "Ajakan suka dan langganan"),
        Triple("sb_intro", "intro", "Intro"),
        Triple("sb_outro", "outro", "Outro dan kredit"),
        Triple("sb_preview", "preview", "Cuplikan dan rekap"),
        Triple("sb_filler", "filler", "Obrolan tak penting"),
        Triple("sb_offtopic", "music_offtopic", "Bagian non-musik")
    )
    private val defaultOn = setOf("sb_sponsor", "sb_selfpromo", "sb_interaction")

    private val cache = ConcurrentHashMap<String, List<LongArray>>()
    private val loading = ConcurrentHashMap.newKeySet<String>()

    fun videoId(mediaId: String): String? =
        Regex("""(?:v=|youtu\.be/|/shorts/)([A-Za-z0-9_-]{11})""").find(mediaId)?.groupValues?.get(1)

    fun enabled(ctx: Context) = ctx.getSharedPreferences("nafwave_ext", Context.MODE_PRIVATE).getBoolean("sb_on", false)

    private fun active(ctx: Context): List<String> {
        val p = ctx.getSharedPreferences("nafwave_ext", Context.MODE_PRIVATE)
        return categories.filter { p.getBoolean(it.first, it.first in defaultOn) }.map { it.second }
    }

    private fun load(ctx: Context, id: String, key: String) {
        if (cache.containsKey(key) || !loading.add(key)) return
        Thread {
            try {
                val cats = URLEncoder.encode("[" + active(ctx).joinToString(",") { "\"$it\"" } + "]", "UTF-8")
                val req = okhttp3.Request.Builder()
                    .url("https://sponsor.ajay.app/api/skipSegments?videoID=$id&categories=$cats&actionType=skip")
                    .header("User-Agent", "NafWave/1.0").build()
                Net.client.newCall(req).execute().use { r ->
                    if (r.code == 404) cache[key] = emptyList()
                    else if (r.isSuccessful) {
                        val arr = org.json.JSONArray(r.body?.string().orEmpty())
                        cache[key] = (0 until arr.length()).mapNotNull {
                            val seg = arr.getJSONObject(it).optJSONArray("segment") ?: return@mapNotNull null
                            longArrayOf((seg.getDouble(0) * 1000).toLong(), (seg.getDouble(1) * 1000).toLong())
                        }
                    }
                }
            } catch (_: Exception) {
            } finally { loading.remove(key) }
        }.start()
    }

    /** Dipanggil tiap ~0,7 detik dari service saat musik berjalan. */
    fun check(ctx: Context, player: Player) {
        if (!enabled(ctx) || !player.isPlaying) return
        val item = player.currentMediaItem ?: return
        val id = videoId(item.mediaId) ?: return
        val key = id + active(ctx).joinToString(",")
        val segs = cache[key] ?: run { load(ctx, id, key); return }
        val pos = player.currentPosition
        val hit = segs.firstOrNull { pos >= it[0] && pos < it[1] - 300 } ?: return
        val dur = player.duration
        if (dur > 0 && hit[1] >= dur - 800) {
            if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.seekTo(dur - 500)
        } else player.seekTo(hit[1])
    }

    /** Dipanggil saat pilihan kategori berubah supaya data diambil ulang. */
    fun reset() = cache.clear()
}
