package com.nafwave.app.playback

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

/** Terjemahan lirik: tampil sebagai baris kecil di bawah tiap baris lirik. Tidak butuh API key. */
object LyricTranslate {
    val languages = listOf(
        "id" to "Indonesia", "en" to "Inggris", "ja" to "Jepang", "ko" to "Korea", "zh-CN" to "Mandarin",
        "es" to "Spanyol", "pt" to "Portugis", "fr" to "Prancis", "de" to "Jerman", "ar" to "Arab",
        "hi" to "Hindi", "ru" to "Rusia", "tr" to "Turki"
    )

    var enabled by mutableStateOf(false); private set
    var target by mutableStateOf("id"); private set
    private var prefs: SharedPreferences? = null
    private val cache = HashMap<String, List<String>?>()
    private val http = OkHttpClient()

    fun init(c: Context) {
        if (prefs != null) return
        val p = c.getSharedPreferences("lyric_translate", Context.MODE_PRIVATE)
        prefs = p
        enabled = p.getBoolean("on", false)
        target = p.getString("to", "id") ?: "id"
    }

    fun updateEnabled(v: Boolean) { enabled = v; prefs?.edit()?.putBoolean("on", v)?.apply() }
    fun updateTarget(code: String) { target = code; prefs?.edit()?.putString("to", code)?.apply() }

    /**
     * Terjemahan sejajar dengan [lines] (string kosong untuk baris kosong atau tanpa terjemahan).
     * Null bila lirik sudah berbahasa target atau terjemahan gagal.
     */
    suspend fun translate(songId: String, lines: List<LyricLine>, to: String): List<String>? {
        Downloads.translation(songId, to)?.let { return it }
        val key = "$songId|$to"
        synchronized(cache) { if (cache.containsKey(key)) return cache[key] }
        val out = runCatching { withContext(Dispatchers.IO) { run(lines, to) } }.getOrNull()
        // Kegagalan jaringan tidak disimpan supaya bisa dicoba lagi.
        if (out != null) synchronized(cache) { cache[key] = out }
        return out
    }

    /**
     * Seperti [translate] tetapi kegagalan jaringan dilempar sebagai exception; null hanya bila lirik
     * sudah berbahasa [to]. Dipakai saat melengkapi unduhan agar kegagalan tidak dianggap "tidak perlu".
     */
    suspend fun translateStrict(songId: String, lines: List<LyricLine>, to: String): List<String>? {
        Downloads.translation(songId, to)?.let { return it }
        return withContext(Dispatchers.IO) { run(lines, to) }
    }

    private fun run(lines: List<LyricLine>, to: String): List<String>? {
        val idx = lines.indices.filter { lines[it].text.isNotBlank() }
        if (idx.isEmpty()) return null
        val src = idx.map { lines[it].text.replace('\n', ' ') }
        val result = arrayOfNulls<String>(src.size)
        var detected = ""
        // Potong per ~3000 karakter; satu permintaan per potongan, baris dipisah newline.
        var start = 0
        while (start < src.size) {
            var end = start; var size = 0
            while (end < src.size && (size + src[end].length < 3000 || end == start)) { size += src[end].length + 1; end++ }
            val part = src.subList(start, end)
            val (texts, lang) = request(part.joinToString("\n"), to)
            if (lang.isNotEmpty()) detected = lang
            val split = texts.split("\n")
            if (split.size == part.size) split.forEachIndexed { i, t -> result[start + i] = t.trim() }
            else {
                // Jumlah baris tidak cocok: terjemahkan satu per satu (maks 6 sekaligus).
                kotlinx.coroutines.runBlocking {
                    val gate = Semaphore(6)
                    coroutineScope {
                        part.mapIndexed { i, line -> async { gate.withPermit { result[start + i] = request(line, to).first.trim() } } }.awaitAll()
                    }
                }
            }
            start = end
        }
        if (detected.substringBefore('-') == to.substringBefore('-')) return null
        val full = MutableList(lines.size) { "" }
        idx.forEachIndexed { k, i ->
            val t = result[k].orEmpty()
            full[i] = if (t.equals(lines[i].text.trim(), ignoreCase = true)) "" else t
        }
        return full
    }

    /** (teks terjemahan, kode bahasa asal) */
    private fun request(text: String, to: String): Pair<String, String> {
        val req = Request.Builder()
            .url("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$to&dt=t")
            .post(FormBody.Builder().add("q", text).build()).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("Terjemahan ${r.code}")
            val root = JSONArray(r.body!!.string())
            val segs = root.getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until segs.length()) sb.append(segs.getJSONArray(i).optString(0))
            return sb.toString() to root.optString(2)
        }
    }
}
