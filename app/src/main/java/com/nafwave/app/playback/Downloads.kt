package com.nafwave.app.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** Isi unduhan selain audio: lirik, gambar sampul, dan terjemahan lirik (butuh lirik). */
data class DownloadPack(val lyrics: Boolean, val art: Boolean, val translation: Boolean)

/** Unduhan offline. File selesai = ada di folder offline; saat diputar, service memakainya tanpa internet. */
object Downloads {
    private var ctx: Context? = null
    private var dir: File? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // HTTP/1.1 supaya tiap blok memakai koneksi TCP sendiri; satu koneksi HTTP/2 sering dibatasi server.
    private val client = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectionPool(ConnectionPool(32, 5, TimeUnit.MINUTES))
        .dispatcher(Dispatcher().apply { maxRequests = 96; maxRequestsPerHost = 32 })
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    /** Maksimal tiga lagu diunduh bersamaan; tiap lagu memakai beberapa koneksi. */
    private val gate = Semaphore(3)
    private const val BLOCK = 2L * 1024 * 1024

    var items by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    /** mediaId -> 0f..1f untuk unduhan yang sedang berjalan. */
    var progress by mutableStateOf<Map<String, Float>>(emptyMap())
        private set
    var wifiOnly by mutableStateOf(true)
        private set
    /** Unduh cepat: file dipecah menjadi blok yang diambil lewat beberapa koneksi sekaligus. */
    var fast by mutableStateOf(true)
        private set
    var packLyrics by mutableStateOf(true)
        private set
    var packArt by mutableStateOf(true)
        private set
    var packTranslation by mutableStateOf(false)
        private set
    private var packs = JSONObject()

    /** Unduh banyak lagu (playlist): jumlah lagu dalam antrean, yang selesai, dan yang gagal. 0 bila tidak ada batch. */
    var batchTotal by mutableStateOf(0)
        private set
    var batchDone by mutableStateOf(0)
        private set
    var batchFailed by mutableStateOf(0)
        private set
    private val batchJobs = CopyOnWriteArrayList<Job>()
    private val queued = ConcurrentHashMap.newKeySet<String>()

    /** Melengkapi lirik/gambar/terjemahan untuk unduhan lama: total dan yang sudah diproses (0 bila tidak berjalan). */
    var completeTotal by mutableStateOf(0)
        private set
    var completeDone by mutableStateOf(0)
        private set
    private var completeJob: Job? = null
    private val working = ConcurrentHashMap.newKeySet<String>()

    fun defaultPack() = DownloadPack(packLyrics || packTranslation, packArt, packTranslation)

    fun init(context: Context) {
        if (ctx != null) return
        val app = context.applicationContext
        ctx = app
        dir = File(app.filesDir, "offline").also { it.mkdirs() }
        val p = app.getSharedPreferences("downloads", Context.MODE_PRIVATE)
        // Sekali jalan: unduhan tanpa batas Wi-Fi dan mode cepat aktif (masih bisa diubah di Koleksi > Offline).
        if (!p.getBoolean("net2", false)) p.edit().putBoolean("wifi", false).putBoolean("fast", true).putBoolean("net2", true).apply()
        wifiOnly = p.getBoolean("wifi", false)
        fast = p.getBoolean("fast", true)
        packLyrics = p.getBoolean("packLyrics", true)
        packArt = p.getBoolean("packArt", true)
        packTranslation = p.getBoolean("packTr", false)
        packs = runCatching { JSONObject(p.getString("packs", "{}")) }.getOrDefault(JSONObject())
        items = Library.decode(JSONArray(p.getString("items", "[]")))
            .filter { file(it.mediaId) != null }
    }

    fun updateWifiOnly(value: Boolean) {
        wifiOnly = value
        ctx?.getSharedPreferences("downloads", Context.MODE_PRIVATE)?.edit()?.putBoolean("wifi", value)?.apply()
    }

    private fun prefs() = ctx?.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    fun updateFast(v: Boolean) { fast = v; prefs()?.edit()?.putBoolean("fast", v)?.apply() }
    fun updatePackLyrics(v: Boolean) {
        packLyrics = v; if (!v) packTranslation = false
        prefs()?.edit()?.putBoolean("packLyrics", v)?.putBoolean("packTr", packTranslation)?.apply()
    }
    fun updatePackArt(v: Boolean) { packArt = v; prefs()?.edit()?.putBoolean("packArt", v)?.apply() }
    fun updatePackTranslation(v: Boolean) {
        packTranslation = v; if (v) packLyrics = true
        prefs()?.edit()?.putBoolean("packTr", v)?.putBoolean("packLyrics", packLyrics)?.apply()
    }
    /** Simpan pilihan dialog sebagai bawaan. */
    fun savePackDefault(p: DownloadPack) {
        packLyrics = p.lyrics; packArt = p.art; packTranslation = p.translation && p.lyrics
        prefs()?.edit()?.putBoolean("packLyrics", packLyrics)?.putBoolean("packArt", packArt)?.putBoolean("packTr", packTranslation)?.apply()
    }

    /** Huruf isi unduhan satu lagu: L lirik, A gambar, T terjemahan. */
    fun packOf(id: String): String = packs.optString(id, "")
    fun countWith(letter: Char) = items.count { packOf(it.mediaId).contains(letter) }

    private fun base(id: String) = name(id).removeSuffix(".audio")
    private fun lyricsFile(id: String) = dir?.let { File(it, base(id) + ".lrc") }?.takeIf { it.exists() }

    /** Lirik yang ikut terunduh, atau null. Cepat (file kecil), aman dipanggil dari UI. */
    fun lyrics(id: String): List<LyricLine>? = runCatching {
        val j = JSONObject(lyricsFile(id)?.readText() ?: return null).getJSONArray("lines")
        List(j.length()) { i -> j.getJSONArray(i).let { LyricLine(it.getLong(0), it.getString(1)) } }
    }.getOrNull()

    /** Terjemahan lirik yang ikut terunduh untuk bahasa [to], atau null. */
    fun translation(id: String, to: String): List<String>? = runCatching {
        val t = JSONObject(lyricsFile(id)?.readText() ?: return null).optJSONObject("tr") ?: return null
        val a = t.optJSONArray(to) ?: return null
        List(a.length()) { a.getString(it) }
    }.getOrNull()

    private fun saveLyrics(id: String, lines: List<LyricLine>, lang: String?, tr: List<String>?) {
        val j = JSONObject()
        j.put("lines", JSONArray().also { a -> lines.forEach { a.put(JSONArray().put(it.timeMs).put(it.text)) } })
        if (lang != null && tr != null) j.put("tr", JSONObject().put(lang, JSONArray(tr)))
        File(dir ?: return, base(id) + ".lrc").writeText(j.toString())
    }

    private fun name(id: String) =
        MessageDigest.getInstance("MD5").digest(id.toByteArray()).joinToString("") { "%02x".format(it) } + ".audio"

    /** Aman dipanggil dari thread mana pun (dipakai thread loader pemutar). */
    fun file(id: String): File? = dir?.let { File(it, name(id)) }?.takeIf { it.exists() && it.length() > 0 }

    fun isDownloaded(item: MediaItem) = items.any { it.mediaId == item.mediaId }

    fun canDownload(item: MediaItem) = item.mediaId.startsWith("http")

    private fun toast(text: String) {
        val c = ctx ?: return
        android.os.Handler(android.os.Looper.getMainLooper()).post { Toast.makeText(c, com.nafwave.app.playback.Tr.t(text), Toast.LENGTH_SHORT).show() }
    }

    fun onWifi(): Boolean {
        val cm = ctx?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun setProgress(id: String, value: Float?) {
        progress = if (value == null) progress - id else progress + (id to value)
    }

    /** [kbps] = batas bitrate pilihan pengguna (0 = tertinggi); null memakai default di setelan. */
    fun download(item: MediaItem, kbps: Int? = null, pack: DownloadPack = defaultPack()) {
        val id = item.mediaId
        if (!canDownload(item) || isDownloaded(item) || id in progress) return
        if (wifiOnly && !onWifi()) { toast("Pengaturan: hanya unduh lewat Wi-Fi. Matikan di Koleksi > Offline."); return }
        val target = File(dir ?: return, name(id))
        scope.launch {
            withContext(Dispatchers.Main) { setProgress(id, 0f) }
            gate.withPermit { execute(item, kbps, pack, target) }
        }
    }

    /** [quiet] = tanpa toast per lagu (dipakai unduh banyak). Mengembalikan true bila lagunya berhasil terunduh. */
    private suspend fun execute(item: MediaItem, kbps: Int?, pack: DownloadPack, target: File, quiet: Boolean = false): Boolean {
        val id = item.mediaId
        val part = File(target.path + ".part")
        try {
            val url = YouTube.audioUrl(id, kbps ?: Settings.downloadKbps)
            val conns = if (!fast) 1 else if (onWifi()) 10 else 8
            val last = AtomicInteger(-1)
            val report: suspend (Long, Long) -> Unit = { done, total ->
                val pct = (done * 100 / total.coerceAtLeast(1)).toInt().coerceIn(0, 99)
                if (last.getAndSet(pct) != pct) withContext(Dispatchers.Main) { setProgress(id, pct / 100f) }
            }
            if (conns > 1) fetchParallel(url, part, conns, report) else fetchSingle(url, part, report)
            if (!part.renameTo(target)) throw IOException("Gagal menyimpan")

            // Isi tambahan tidak menggagalkan unduhan lagu bila salah satunya gagal.
            var letters = ""
            var saved = item
            if (pack.art) runCatching { saveArt(item) }.getOrNull()?.let { art ->
                letters += "A"
                saved = item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkUri(Uri.fromFile(art)).build()).build()
            }
            if (pack.lyrics) runCatching {
                val dur = duration(target)
                val lines = Lyrics.load(item.mediaMetadata.title?.toString().orEmpty(), item.mediaMetadata.artist?.toString().orEmpty(), dur)
                if (lines.isNotEmpty()) {
                    var tr: List<String>? = null
                    val lang = LyricTranslate.target
                    if (pack.translation) tr = runCatching { LyricTranslate.translate(id, lines, lang) }.getOrNull()
                    saveLyrics(id, lines, lang, tr)
                    letters += "L" + (if (tr != null) "T" else "")
                } else letters += "N"
            }
            withContext(Dispatchers.Main) {
                items = listOf(saved) + items.filter { it.mediaId != id }
                packs.put(id, letters)
                persist()
                setProgress(id, null)
            }
            if (!quiet) toast("Terunduh: ${item.mediaMetadata.title}")
            return true
        } catch (e: CancellationException) {
            part.delete()
            withContext(NonCancellable + Dispatchers.Main) { setProgress(id, null) }
            throw e
        } catch (e: Exception) {
            part.delete()
            withContext(Dispatchers.Main) { setProgress(id, null) }
            if (!quiet) toast("Gagal mengunduh. Periksa internet lalu coba lagi.")
            return false
        }
    }


    // ---------- Unduh banyak lagu ----------

    /**
     * Unduh semua lagu YouTube Music di [list] yang belum terunduh. Berjalan berurutan dengan batas dua lagu
     * sekaligus (sama seperti unduhan satu lagu); satu lagu gagal tidak menghentikan yang lain.
     */
    fun downloadAll(list: List<MediaItem>, kbps: Int? = null, pack: DownloadPack = defaultPack()) {
        val d = dir ?: return
        val todo = list.filter { canDownload(it) && !isDownloaded(it) && it.mediaId !in progress && it.mediaId !in queued }
            .distinctBy { it.mediaId }
        if (todo.isEmpty()) { toast("Semua lagu sudah terunduh atau sedang diantre."); return }
        if (wifiOnly && !onWifi()) { toast("Pengaturan: hanya unduh lewat Wi-Fi. Matikan di Koleksi > Offline."); return }
        todo.forEach { queued.add(it.mediaId) }
        ctx?.let { DownloadService.start(it) }
        val handled = AtomicInteger(0)
        val job = scope.launch {
            withContext(Dispatchers.Main) { batchTotal += todo.size }
            try {
                coroutineScope {
                    for (item in todo) {
                        gate.acquire()
                        // ATOMIC: izin yang sudah diambil pasti dilepas di finally walau dibatalkan sebelum mulai.
                        launch(start = CoroutineStart.ATOMIC) {
                            try {
                                val id = item.mediaId
                                withContext(Dispatchers.Main) { setProgress(id, 0f) }
                                val ok = execute(item, kbps, pack, File(d, name(id)), quiet = true)
                                withContext(Dispatchers.Main) {
                                    handled.incrementAndGet()
                                    if (ok) batchDone++ else batchFailed++
                                }
                            } finally {
                                gate.release()
                                queued.remove(item.mediaId)
                            }
                        }
                    }
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main) {
                    todo.forEach { queued.remove(it.mediaId) }
                    // Lagu yang tidak sempat diproses (dibatalkan) tidak dihitung lagi.
                    batchTotal -= todo.size - handled.get()
                    if (batchDone + batchFailed >= batchTotal) {
                        val ok = batchDone; val bad = batchFailed
                        batchTotal = 0; batchDone = 0; batchFailed = 0
                        if (ok + bad > 0) toast(if (bad == 0) "$ok lagu terunduh" else "$ok lagu terunduh, $bad gagal")
                    }
                }
            }
        }
        batchJobs.add(job)
        job.invokeOnCompletion { batchJobs.remove(job) }
    }

    /** Batalkan sisa antrean unduh banyak. Lagu yang sudah selesai tetap tersimpan. */
    fun cancelBatch() {
        batchJobs.forEach { it.cancel() }
        toast("Sisa unduhan dibatalkan")
    }

    // ---------- Lengkapi isi unduhan lama (tanpa mengunduh audio lagi) ----------

    private fun hasArt(id: String) = dir?.let { File(it, base(id) + ".art") }?.let { it.exists() && it.length() > 0 } == true

    private fun readLyricsJson(id: String): JSONObject? = runCatching { JSONObject(lyricsFile(id)?.readText() ?: return null) }.getOrNull()

    private fun trSkipped(j: JSONObject?, lang: String): Boolean =
        j?.optJSONArray("trSkip")?.let { a -> (0 until a.length()).any { a.getString(it) == lang } } == true

    /** Simpan terjemahan [tr] untuk [lang]; null = lirik sudah berbahasa itu, jadi tidak perlu dicoba lagi. */
    private fun putTranslation(id: String, lang: String, tr: List<String>?) {
        val j = readLyricsJson(id) ?: return
        if (tr != null) (j.optJSONObject("tr") ?: JSONObject().also { j.put("tr", it) }).put(lang, JSONArray(tr))
        else (j.optJSONArray("trSkip") ?: JSONArray().also { j.put("trSkip", it) }).put(lang)
        File(dir ?: return, base(id) + ".lrc").writeText(j.toString())
    }

    private fun lettersFor(id: String, noLyrics: Boolean): String {
        val j = readLyricsJson(id)
        var s = ""
        if (j != null) { s += "L"; if ((j.optJSONObject("tr")?.length() ?: 0) > 0) s += "T" }
        if (hasArt(id)) s += "A"
        if (noLyrics) s += "N"
        return s
    }

    private fun needsArt(item: MediaItem, pack: DownloadPack) =
        pack.art && !hasArt(item.mediaId) && item.mediaMetadata.artworkUri?.toString()?.startsWith("http") == true

    private fun needsLyrics(id: String, pack: DownloadPack) =
        (pack.lyrics || pack.translation) && lyricsFile(id) == null && !packOf(id).contains('N')

    private fun needsTranslation(id: String, pack: DownloadPack): Boolean {
        if (!pack.translation || packOf(id).contains('N')) return false
        val lang = LyricTranslate.target
        val j = readLyricsJson(id) ?: return false
        return j.optJSONObject("tr")?.has(lang) != true && !trSkipped(j, lang)
    }

    /** Ada isi yang diminta [pack] tetapi belum ada untuk lagu ini? (baca file kecil; panggil dari thread IO) */
    fun missing(item: MediaItem, pack: DownloadPack = defaultPack()) =
        needsArt(item, pack) || needsLyrics(item.mediaId, pack) || needsTranslation(item.mediaId, pack)

    suspend fun countMissing(pack: DownloadPack = defaultPack()): Int = withContext(Dispatchers.IO) { items.count { missing(it, pack) } }

    private suspend fun completeOne(item: MediaItem, pack: DownloadPack) {
        val id = item.mediaId
        val audio = file(id) ?: return
        if (!working.add(id)) return
        try {
            var saved = items.firstOrNull { it.mediaId == id } ?: item
            var noLyrics = packOf(id).contains('N')
            if (needsArt(saved, pack)) runCatching { saveArt(saved) }.getOrNull()?.let { art ->
                saved = saved.buildUpon().setMediaMetadata(saved.mediaMetadata.buildUpon().setArtworkUri(Uri.fromFile(art)).build()).build()
            }
            if (needsLyrics(id, pack)) {
                val lines = runCatching {
                    Lyrics.load(saved.mediaMetadata.title?.toString().orEmpty(), saved.mediaMetadata.artist?.toString().orEmpty(), duration(audio))
                }.getOrNull()
                // null = gagal (internet): dicoba lagi lain kali. Kosong = LRCLIB tidak punya: ditandai N supaya tidak dicari terus.
                if (lines != null) { if (lines.isEmpty()) noLyrics = true else saveLyrics(id, lines, null, null) }
            }
            if (needsTranslation(id, pack)) {
                val lines = lyrics(id)
                val lang = LyricTranslate.target
                if (lines != null) runCatching { LyricTranslate.translateStrict(id, lines, lang) }.onSuccess { putTranslation(id, lang, it) }
            }
            val letters = lettersFor(id, noLyrics)
            val result = saved
            withContext(Dispatchers.Main) {
                if (items.any { it.mediaId == id }) {
                    items = items.map { if (it.mediaId == id) result else it }
                    packs.put(id, letters)
                    persist()
                }
            }
        } finally {
            working.remove(id)
        }
    }

    /** Lengkapi satu lagu yang sudah terunduh sesuai [pack] (bawaan: pilihan isi di Koleksi > Offline). */
    fun complete(item: MediaItem, pack: DownloadPack = defaultPack()) {
        if (file(item.mediaId) == null) return
        if (wifiOnly && !onWifi()) { toast("Pengaturan: hanya unduh lewat Wi-Fi. Matikan di Koleksi > Offline."); return }
        scope.launch {
            completeOne(item, pack)
            val still = items.firstOrNull { it.mediaId == item.mediaId }?.let { missing(it, pack) } == true
            toast(if (still) "Sebagian belum bisa diambil. Periksa internet lalu coba lagi." else "Isi unduhan dilengkapi")
        }
    }

    /** Lengkapi semua unduhan yang isinya belum sesuai [pack]; tiga lagu diproses bersamaan. */
    fun completeAll(pack: DownloadPack = defaultPack()) {
        if (completeJob?.isActive == true) return
        if (wifiOnly && !onWifi()) { toast("Pengaturan: hanya unduh lewat Wi-Fi. Matikan di Koleksi > Offline."); return }
        ctx?.let { DownloadService.start(it) }
        completeJob = scope.launch {
            val todo = items.filter { missing(it, pack) }
            if (todo.isEmpty()) { toast("Semua unduhan sudah lengkap."); return@launch }
            withContext(Dispatchers.Main) { completeTotal = todo.size; completeDone = 0 }
            val gate3 = Semaphore(3)
            try {
                coroutineScope {
                    todo.forEach { item ->
                        launch {
                            gate3.withPermit { completeOne(item, pack) }
                            withContext(Dispatchers.Main) { completeDone++ }
                        }
                    }
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main) { completeTotal = 0; completeDone = 0 }
            }
            val left = items.count { missing(it, pack) }
            toast(
                if (left == 0) "${todo.size} lagu dilengkapi"
                else "${(todo.size - left).coerceAtLeast(0)} lagu dilengkapi, $left belum lengkap (internet bermasalah atau gambar gagal diambil)"
            )
        }
    }

    fun cancelComplete() { completeJob?.cancel() }

    private fun duration(f: File): Long = runCatching {
        val r = MediaMetadataRetriever()
        try { r.setDataSource(f.path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L } finally { r.release() }
    }.getOrDefault(0L)

    private fun saveArt(item: MediaItem): File? {
        val uri = item.mediaMetadata.artworkUri?.toString()?.takeIf { it.startsWith("http") } ?: return null
        val out = File(dir ?: return null, base(item.mediaId) + ".art")
        client.newCall(Request.Builder().url(uri).build()).execute().use { r ->
            if (!r.isSuccessful) return null
            out.outputStream().use { o -> r.body!!.byteStream().copyTo(o) }
        }
        return out.takeIf { it.length() > 0 }
    }

    /** Satu koneksi, berurutan (dipakai bila Unduh cepat dimatikan atau server menolak Range). */
    private suspend fun fetchSingle(url: String, part: File, report: suspend (Long, Long) -> Unit) {
        val request = Request.Builder().url(url).header("User-Agent", YouTube.USER_AGENT).build()
        client.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            val body = r.body ?: throw IOException("Kosong")
            val total = body.contentLength().coerceAtLeast(1)
            var done = 0L
            part.outputStream().use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        report(done, total)
                    }
                }
            }
        }
    }

    /** Pecah file jadi blok 2 MB; [conns] pekerja mengambil blok bergantian lewat Range dan menulis di posisinya. */
    private suspend fun fetchParallel(url: String, part: File, conns: Int, report: suspend (Long, Long) -> Unit) {
        val probe = Request.Builder().url(url).header("User-Agent", YouTube.USER_AGENT).header("Range", "bytes=0-0").build()
        val total = client.newCall(probe).execute().use { r ->
            if (r.code != 206) -1L else r.header("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: -1L
        }
        if (total <= BLOCK) { fetchSingle(url, part, report); return }
        RandomAccessFile(part, "rw").use { raf ->
            raf.setLength(total)
            val channel = raf.channel
            val blocks = ((total + BLOCK - 1) / BLOCK).toInt()
            val next = AtomicInteger(0)
            val done = AtomicLong(0)
            coroutineScope {
                repeat(conns.coerceAtMost(blocks)) {
                    launch(Dispatchers.IO) {
                        while (true) {
                            val b = next.getAndIncrement()
                            if (b >= blocks) break
                            val from = b * BLOCK
                            val to = minOf(from + BLOCK, total) - 1
                            var ok = false
                            var failure: Exception? = null
                            for (attempt in 1..4) {
                                var got = 0L
                                try {
                                    val req = Request.Builder().url(url).header("User-Agent", YouTube.USER_AGENT)
                                        .header("Range", "bytes=$from-$to").build()
                                    client.newCall(req).execute().use { r ->
                                        if (r.code != 206) throw IOException("HTTP ${r.code}")
                                        val buf = ByteArray(64 * 1024)
                                        var pos = from
                                        r.body!!.byteStream().use { input ->
                                            while (true) {
                                                val n = input.read(buf)
                                                if (n < 0) break
                                                channel.write(ByteBuffer.wrap(buf, 0, n), pos)
                                                pos += n
                                                got += n
                                                report(done.addAndGet(n.toLong()), total)
                                            }
                                        }
                                        if (pos != to + 1) throw IOException("Blok terpotong")
                                    }
                                    ok = true; break
                                } catch (e: Exception) {
                                    failure = e
                                    // Byte percobaan yang gagal dibatalkan agar progres tidak melebihi total saat mengulang.
                                    done.addAndGet(-got)
                                    kotlinx.coroutines.delay(300L * attempt)
                                }
                            }
                            if (!ok) throw failure ?: IOException("Blok gagal")
                        }
                    }
                }
            }
        }
    }

    /** Ukuran semua file unduhan, dalam byte. */
    fun sizeBytes(): Long = dir?.listFiles()?.sumOf { it.length() } ?: 0L

    fun clearAll() {
        dir?.listFiles()?.forEach { it.delete() }
        packs = JSONObject()
        items = emptyList()
        persist()
    }

    fun remove(item: MediaItem) {
        file(item.mediaId)?.delete()
        dir?.let { d -> File(d, base(item.mediaId) + ".art").delete(); File(d, base(item.mediaId) + ".lrc").delete() }
        packs.remove(item.mediaId)
        items = items.filter { it.mediaId != item.mediaId }
        persist()
    }

    private fun persist() {
        ctx?.getSharedPreferences("downloads", Context.MODE_PRIVATE)?.edit()
            ?.putString("items", Library.encode(items).toString())?.putString("packs", packs.toString())?.apply()
    }
}
