package com.nafwave.app.playback

import androidx.media3.common.MediaItem
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class TrackRef(val title: String, val artist: String)
data class Imported(val name: String, val tracks: List<TrackRef>, val truncated: Boolean)

/** Impor playlist dari layanan lain: baca daftar lagu, lalu cocokkan satu per satu ke YouTube Music. */
object Importer {
    private const val MAX = 150
    private val client = Net.client

    suspend fun read(input: String, fallbackName: String): Imported = withContext(Dispatchers.IO) {
        val text = input.trim()
        val first = text.lineSequence().first().trim()
        val ytList = if (first.startsWith("http", true) && text.lines().size == 1)
            Regex("(?:music|www|m)\\.youtube\\.com/(?:playlist|watch)\\?[^ ]*?list=([A-Za-z0-9_-]+)").find(first) else null
        val all = when {
            ytList != null -> fromYoutube(ytList.groupValues[1], fallbackName)
            first.startsWith("http", true) && text.lines().size == 1 -> fromLink(first)
            else -> fromText(text, fallbackName)
        }
        if (all.tracks.isEmpty()) throw IOException("Tidak ada lagu yang terbaca.")
        Imported(all.name, all.tracks.take(MAX), all.tracks.size > MAX || all.truncated)
    }


    private const val FILE_MAX = 400

    /**
     * Berkas dari Spotify (data pribadi resmi: .zip, Playlist1.json, YourLibrary.json) atau CSV Exportify.
     * Satu berkas bisa berisi banyak playlist; hasilnya satu Imported per playlist.
     */
    suspend fun readFile(bytes: ByteArray, fallbackName: String): List<Imported> = withContext(Dispatchers.IO) {
        val texts = mutableListOf<String>()
        if (bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            java.util.zip.ZipInputStream(bytes.inputStream()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (!e.isDirectory && Regex("(?i).*(playlist\\d*|yourlibrary)\\.json$").matches(e.name)) {
                        texts += zip.readBytes().toString(Charsets.UTF_8)
                    }
                }
            }
        } else texts += bytes.toString(Charsets.UTF_8)
        val lists = texts.flatMap { t ->
            val x = t.trim().removePrefix("\uFEFF")
            when {
                x.startsWith("{") -> fromExport(JSONObject(x), fallbackName)
                x.startsWith("[") -> fromExport(JSONArray(x), fallbackName)
                x.isNotEmpty() -> listOf(fromText(x, fallbackName))
                else -> emptyList()
            }
        }.filter { it.tracks.isNotEmpty() }.map {
            val uniq = it.tracks.distinctBy { t -> t.title.lowercase() + "|" + t.artist.lowercase() }
            Imported(it.name, uniq.take(FILE_MAX), uniq.size > FILE_MAX)
        }
        if (lists.isEmpty()) throw IOException("Tidak ada lagu yang terbaca di berkas ini.")
        lists
    }

    private fun refOf(o: JSONObject): TrackRef? {
        fun str(k: String) = (o.opt(k) as? String)?.trim().orEmpty()
        val title = str("trackName").ifEmpty { str("track") }
        val artist = str("artistName").ifEmpty { str("artist") }
        return if (title.isEmpty()) null else TrackRef(title, artist)
    }

    private fun fromExport(root: Any, fallback: String): List<Imported> {
        val out = mutableListOf<Imported>()
        val playlists = (root as? JSONObject)?.optJSONArray("playlists")
        if (playlists != null) {
            for (i in 0 until playlists.length()) {
                val pl = playlists.optJSONObject(i) ?: continue
                val items = pl.optJSONArray("items") ?: continue
                val tracks = (0 until items.length()).mapNotNull { j ->
                    val it = items.optJSONObject(j) ?: return@mapNotNull null
                    refOf(it.optJSONObject("track") ?: it)
                }
                out += Imported(pl.optString("name").ifBlank { "Playlist ${i + 1}" }, tracks, false)
            }
            return out
        }
        // YourLibrary.json: lagu yang disukai ("tracks"); selain itu cari objek lagu di mana saja.
        val liked = (root as? JSONObject)?.optJSONArray("tracks")
        val found = mutableListOf<TrackRef>()
        fun walk(n: Any?) {
            when (n) {
                is JSONObject -> { refOf(n)?.let { found += it } ?: n.keys().forEach { k -> walk(n.opt(k)) } }
                is JSONArray -> for (i in 0 until n.length()) walk(n.opt(i))
            }
        }
        walk(liked ?: root)
        out += Imported(if (liked != null) "Lagu disukai Spotify" else fallback, found, false)
        return out
    }

    private fun fromLink(url: String): Imported {
        val deezer = Regex("""deezer\.com/(?:[a-z]{2}/)?playlist/(\d+)""").find(url)
        val spotify = Regex("""open\.spotify\.com/(?:intl-[a-z]+/)?playlist/([A-Za-z0-9]+)""").find(url)
        val apple = Regex("music\\.apple\\.com/[^ ]*playlist/").containsMatchIn(url)
        return when {
            apple -> appleMusic(url)
            deezer != null -> deezer(deezer.groupValues[1])
            spotify != null -> spotify(spotify.groupValues[1])
            else -> throw IOException(
                "Link ini belum bisa dibaca langsung (Tidal, Amazon Music butuh login). " +
                    "Salin daftar lagunya, satu baris \"Artis - Judul\", lalu tempel di sini."
            )
        }
    }

    /** Playlist YouTube / YouTube Music publik (tautan berisi list=...). Judul dan artis dicocokkan ulang ke YouTube Music. */
    private fun fromYoutube(listId: String, fallback: String): Imported {
        val items = kotlinx.coroutines.runBlocking { YouTube.albumSongs("https://www.youtube.com/playlist?list=$listId") }
        return Imported(fallback, items.map {
            TrackRef(it.mediaMetadata.title?.toString().orEmpty(), it.mediaMetadata.artist?.toString()?.removeSuffix(" - Topic").orEmpty())
        }.filter { it.title.isNotBlank() }, false)
    }

    /** Playlist publik Apple Music: halaman web memuat data JSON-LD (nama lagu dan artis, biasanya sekitar 100 lagu pertama). */
    private fun appleMusic(url: String): Imported {
        val html = get(url)
        val ld = Regex("<script[^>]*type=\"application/ld\\+json\"[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL).findAll(html).map { it.groupValues[1] }.toList()
        for (block in ld) {
            val root = runCatching { JSONObject(block.trim()) }.getOrNull() ?: continue
            val arr = root.optJSONArray("track") ?: continue
            val tracks = (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val title = o.optString("name").trim()
                val by = o.opt("byArtist")
                val artist = when (by) {
                    is JSONObject -> by.optString("name")
                    is JSONArray -> by.optJSONObject(0)?.optString("name").orEmpty()
                    is String -> by
                    else -> ""
                }.trim()
                if (title.isEmpty()) null else TrackRef(title, artist)
            }
            if (tracks.isNotEmpty()) return Imported(root.optString("name").ifBlank { "Playlist Apple Music" }, tracks, true)
        }
        throw IOException("Playlist Apple Music tidak terbaca. Pastikan playlist publik, atau tempel daftar lagunya.")
    }

    private fun get(url: String): String {
        val request = Request.Builder().url(url).header("User-Agent", YouTube.USER_AGENT).build()
        client.newCall(request).execute().use {
            if (!it.isSuccessful) throw IOException("Gagal membuka playlist (${it.code}). Pastikan playlist publik.")
            return it.body?.string().orEmpty()
        }
    }

    private fun deezer(id: String): Imported {
        val head = JSONObject(get("https://api.deezer.com/playlist/$id"))
        if (head.has("error")) throw IOException("Playlist Deezer tidak ditemukan atau tidak publik.")
        val tracks = mutableListOf<TrackRef>()
        var index = 0
        while (tracks.size < MAX + 1 && index < 600) {
            val page = JSONObject(get("https://api.deezer.com/playlist/$id/tracks?limit=100&index=$index")).optJSONArray("data") ?: break
            if (page.length() == 0) break
            for (i in 0 until page.length()) {
                val o = page.getJSONObject(i)
                tracks += TrackRef(o.optString("title"), o.optJSONObject("artist")?.optString("name").orEmpty())
            }
            index += 100
        }
        return Imported(head.optString("title", "Deezer"), tracks.filter { it.title.isNotBlank() }, false)
    }

    private fun spotify(id: String): Imported {
        val html = get("https://open.spotify.com/embed/playlist/$id")
        val raw = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1)
            ?: throw IOException("Spotify tidak bisa dibaca. Salin daftar lagunya lalu tempel.")
        val entity = findKey(JSONObject(raw), "trackList") ?: throw IOException("Playlist Spotify kosong atau tidak publik.")
        val list = entity.getJSONArray("trackList")
        val tracks = (0 until list.length()).map {
            val o = list.getJSONObject(it)
            TrackRef(o.optString("title"), o.optString("subtitle").replace('\u00a0', ' '))
        }.filter { it.title.isNotBlank() }
        val name = entity.optString("name").ifBlank { entity.optString("title") }.ifBlank { "Spotify" }
        // Halaman embed Spotify hanya memuat sekitar 100 lagu pertama.
        return Imported(name, tracks, tracks.size >= 100)
    }

    private fun findKey(node: Any?, key: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                if (node.opt(key) is JSONArray) return node
                for (k in node.keys()) findKey(node.opt(k), key)?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) findKey(node.opt(i), key)?.let { return it }
        }
        return null
    }

    /** Mendukung baris "Artis - Judul" dan CSV Exportify (kolom Track Name dan Artist Name). */
    private fun fromText(text: String, name: String): Imported {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val header = csv(lines.first()).map { it.lowercase() }
        val titleCol = header.indexOfFirst { it == "track name" || it == "title" || it == "track" }
        val artistCol = header.indexOfFirst { it.startsWith("artist") }
        if (titleCol >= 0 && artistCol >= 0) {
            val tracks = lines.drop(1).mapNotNull { line ->
                val c = csv(line)
                val t = c.getOrNull(titleCol)?.trim().orEmpty()
                if (t.isEmpty()) null else TrackRef(t, c.getOrNull(artistCol)?.trim()?.substringBefore(';')?.trim().orEmpty())
            }
            return Imported(name, tracks, false)
        }
        val tracks = lines.map { line ->
            val i = line.indexOf(" - ")
            if (i > 0) TrackRef(line.substring(i + 3).trim(), line.substring(0, i).trim()) else TrackRef(line, "")
        }
        return Imported(name, tracks, false)
    }

    private fun csv(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && quoted && line.getOrNull(i + 1) == '"' -> { cur.append('"'); i++ }
                ch == '"' -> quoted = !quoted
                ch == ',' && !quoted -> { out += cur.toString(); cur.clear() }
                else -> cur.append(ch)
            }
            i++
        }
        return out + cur.toString()
    }

    private fun words(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 }.toSet()

    /** Mengembalikan lagu yang ketemu, sesuai urutan asli. Tiap hasil harus berbagi kata dengan judul aslinya. */
    suspend fun match(tracks: List<TrackRef>, onProgress: (Int) -> Unit): List<MediaItem> = coroutineScope {
        val gate = Semaphore(3)
        var done = 0
        tracks.map { t ->
            async {
                val hit = gate.withPermit {
                    runCatching { YouTube.search("${t.artist} ${t.title}".trim()).firstOrNull() }.getOrNull()
                }
                synchronized(this@Importer) { done++; onProgress(done) }
                val want = words(t.title)
                hit?.takeIf { want.isEmpty() || want.intersect(words(it.mediaMetadata.title?.toString().orEmpty())).isNotEmpty() }
            }
        }.awaitAll().filterNotNull()
    }
}
