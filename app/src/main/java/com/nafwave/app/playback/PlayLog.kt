package com.nafwave.app.playback

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Catatan pemutaran di perangkat: tiap lagu yang benar-benar didengar (30 detik atau separuh lagu) dan
 * total waktu mendengar per hari. Dipakai Statistik, Speed dial, dan Mix lagu. Tidak dikirim ke mana pun.
 */
object PlayLog {
    data class Entry(val at: Long, val id: String, val title: String, val artist: String, val art: String?, val album: String?) {
        fun toItem(): MediaItem = MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder().setTitle(title).setArtist(artist)
                    .setAlbumTitle(album).setArtworkUri(art?.let(Uri::parse)).build()
            ).build()
    }

    private const val FILE = "playlog.jsonl"
    private const val EXT = "nafwave_ext"
    private val lock = Any()
    private val day = SimpleDateFormat("yyyyMMdd", Locale.US)

    private fun file(c: Context) = File(c.applicationContext.filesDir, FILE)

    /** Dipanggil di thread utama; penulisan berjalan di thread latar. */
    fun record(c: Context, item: MediaItem, startedAtMs: Long) {
        if (!Settings.recordPlays) return
        val app = c.applicationContext
        val title = item.mediaMetadata.title?.toString()?.trim().orEmpty()
        if (title.isEmpty()) return
        val line = JSONObject()
            .put("t", startedAtMs).put("id", item.mediaId).put("n", title)
            .put("a", item.mediaMetadata.artist?.toString()?.removeSuffix(" - Topic")?.trim().orEmpty())
            .put("r", item.mediaMetadata.artworkUri?.toString() ?: JSONObject.NULL)
            .put("b", item.mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .toString()
        Thread {
            synchronized(lock) {
                runCatching {
                    val f = file(app)
                    f.appendText(line + "\n")
                    if (f.length() > 3_000_000) f.writeText(f.readLines().takeLast(20_000).joinToString("\n") + "\n")
                }
            }
        }.start()
    }

    /** Tambah waktu mendengar hari ini (milidetik). */
    fun addTime(c: Context, ms: Long) {
        if (!Settings.recordPlays) return
        val p = c.applicationContext.getSharedPreferences(EXT, Context.MODE_PRIVATE)
        val key = "pl_t_" + day.format(Date())
        p.edit().putLong(key, p.getLong(key, 0L) + ms).apply()
    }

    /** Total waktu mendengar sejak [sinceMs] (0 = selamanya), dalam milidetik. */
    fun timeSince(c: Context, sinceMs: Long): Long {
        val p = c.applicationContext.getSharedPreferences(EXT, Context.MODE_PRIVATE)
        val from = if (sinceMs <= 0) "00000000" else day.format(Date(sinceMs))
        return p.all.entries.filter { it.key.startsWith("pl_t_") && it.key.removePrefix("pl_t_") >= from }
            .sumOf { (it.value as? Long) ?: 0L }
    }

    /** Baca semua catatan. Jalankan di thread latar. */
    fun load(c: Context): List<Entry> = synchronized(lock) {
        runCatching {
            val f = file(c)
            if (!f.exists()) emptyList() else f.readLines().mapNotNull { l ->
                runCatching {
                    val o = JSONObject(l)
                    fun s(k: String) = if (o.isNull(k)) null else o.getString(k)
                    Entry(o.getLong("t"), o.getString("id"), o.getString("n"), o.optString("a"), s("r"), s("b"))
                }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    /** Hari beruntun: berapa hari berturut-turut (sampai hari ini atau kemarin) ada lagu yang didengar. */
    fun streak(entries: List<Entry>): Int {
        val zone = java.time.ZoneId.systemDefault()
        val days = entries.map { java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.toSet()
        var d = java.time.LocalDate.now(zone)
        if (d !in days) d = d.minusDays(1)
        var n = 0
        while (d in days) { n++; d = d.minusDays(1) }
        return n
    }

    /** Hari beruntun terpanjang sepanjang riwayat, dan jumlah hari yang ada musik didengar. */
    fun longestStreak(entries: List<Entry>): Int {
        val zone = java.time.ZoneId.systemDefault()
        val days = entries.map { java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.toSortedSet()
        var best = 0; var run = 0; var prev: java.time.LocalDate? = null
        for (d in days) {
            run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
            if (run > best) best = run
            prev = d
        }
        return best
    }

    fun musicDays(entries: List<Entry>): Int {
        val zone = java.time.ZoneId.systemDefault()
        return entries.map { java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.toSet().size
    }

    /** Waktu mendengar per hari untuk [n] hari terakhir (hari ini paling akhir), dalam milidetik. */
    fun dailyMs(c: Context, n: Int): List<Pair<java.time.LocalDate, Long>> {
        val p = c.applicationContext.getSharedPreferences(EXT, Context.MODE_PRIVATE)
        val today = java.time.LocalDate.now()
        return (n - 1 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            d to p.getLong("pl_t_" + d.toString().replace("-", ""), 0L)
        }
    }

    /** Lagu teratas (paling sering didengar) dalam rentang waktu. */
    fun top(entries: List<Entry>, sinceMs: Long, limit: Int): List<Pair<Entry, Int>> =
        entries.filter { it.at >= sinceMs }.groupBy { it.id }
            .map { (_, v) -> v.maxByOrNull { it.at }!! to v.size }
            .sortedByDescending { it.second }.take(limit)
}

/** Lagu atau artis yang disembunyikan dari Beranda. Disimpan di perangkat. */
object HomeHidden {
    private const val EXT = "nafwave_ext"
    private const val KEY = "hidden_home_json"
    private var ctx: Context? = null
    var items by mutableStateOf<List<MediaItem>>(emptyList())
        private set

    fun init(c: Context) {
        if (ctx != null) return
        ctx = c.applicationContext
        val raw = ctx!!.getSharedPreferences(EXT, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        items = runCatching { Library.decode(JSONArray(raw)) }.getOrDefault(emptyList())
    }

    fun isHidden(id: String) = items.any { it.mediaId == id }

    fun hide(item: MediaItem) {
        if (isHidden(item.mediaId)) return
        items = listOf(item) + items
        save()
    }

    fun show(id: String) {
        items = items.filter { it.mediaId != id }
        save()
    }

    private fun save() {
        ctx?.getSharedPreferences(EXT, Context.MODE_PRIVATE)?.edit()?.putString(KEY, Library.encode(items).toString())?.apply()
    }
}
