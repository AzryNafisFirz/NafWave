package com.nafwave.app.playback

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.*
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Terjemahan tampilan aplikasi. Teks sumber berbahasa Indonesia; hanya teks UI yang tercatat di
 * assets/ui_strings.txt yang diterjemahkan (judul lagu, nama artis, dan isi buatan pengguna tidak pernah dikirim).
 * Hasil disimpan di perangkat per bahasa, jadi setelah pertama kali bisa dipakai offline.
 */
object Tr {
    /** Urutan sama dengan daftar nama bahasa di pengaturan. */
    private val codes = listOf(
        "en", "id", "ms", "jw", "su", "es", "fr", "de", "it", "pt", "nl", "ru", "uk", "pl", "cs", "ro", "hu", "el", "tr", "ar",
        "iw", "fa", "hi", "bn", "ta", "te", "th", "vi", "tl", "ko", "ja", "zh-CN", "zh-TW", "sv", "no", "da", "fi", "is", "bg", "hr",
        "sr", "sk", "sl", "lt", "lv", "et", "kk", "uz", "ka", "hy", "az", "ur", "si", "my", "km", "lo", "sw", "af", "ca", "eu"
    )

    /** Naik tiap kali ada terjemahan baru, supaya teks yang membacanya digambar ulang. */
    var version by mutableIntStateOf(0)
        private set

    private var lang = "en"
    private var known: Set<String> = emptySet()
    private val cache = ConcurrentHashMap<String, String>()
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private var dir: File? = null
    private var job: Job? = null
    private var retryAt = 0L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(c: Context, languageNames: List<String>) {
        if (known.isNotEmpty()) return
        dir = File(c.filesDir, "tr").also { it.mkdirs() }
        known = runCatching { c.assets.open("ui_strings.txt").bufferedReader().readLines().toHashSet() }.getOrDefault(emptySet())
        val name = c.getSharedPreferences("nafwave_ext", Context.MODE_PRIVATE).getString("app_language", "English") ?: "English"
        select(languageNames.indexOf(name).let { if (it in codes.indices) codes[it] else "en" })
    }

    fun setLanguage(name: String, languageNames: List<String>) {
        val i = languageNames.indexOf(name)
        select(if (i in codes.indices) codes[i] else "en")
    }

    private fun select(code: String) {
        lang = code
        cache.clear(); pending.clear()
        runCatching {
            val f = File(dir, "$code.json")
            if (f.exists()) JSONObject(f.readText()).let { o -> o.keys().forEach { cache[it] = o.getString(it) } }
        }
        version++
    }

    /** Terjemahan dari cache, atau teks asli sambil menunggu terjemahan datang. */
    fun t(s: String): String {
        if (lang == "id" || s !in known) return s
        cache[s]?.let { return it }
        pending.add(s)
        schedule()
        return s
    }

    private fun schedule() {
        if (job?.isActive == true || System.currentTimeMillis() < retryAt) return
        val code = lang
        job = scope.launch {
            delay(250)
            while (pending.isNotEmpty() && code == lang) {
                val batch = pending.take(40)
                val ok = runCatching { translate(batch, code) }.getOrNull()
                if (ok == null) { retryAt = System.currentTimeMillis() + 30_000; return@launch }
                batch.forEachIndexed { i, s -> cache[s] = ok[i]; pending.remove(s) }
                runCatching {
                    val o = JSONObject(); cache.forEach { (k, v) -> o.put(k, v) }
                    File(dir, "$code.json").writeText(o.toString())
                }
                withContext(Dispatchers.Main) { version++ }
            }
        }
    }

    private fun translate(list: List<String>, to: String): List<String> {
        val joined = list.joinToString("\n")
        val req = Request.Builder()
            .url("https://translate.googleapis.com/translate_a/single?client=gtx&sl=id&tl=$to&dt=t")
            .post(FormBody.Builder().add("q", joined).build()).build()
        val text = Net.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("Terjemahan ${r.code}")
            val segs = JSONArray(r.body!!.string()).getJSONArray(0)
            buildString { for (i in 0 until segs.length()) append(segs.getJSONArray(i).optString(0)) }
        }
        val parts = text.split("\n")
        if (parts.size == list.size) return parts.map { it.trim() }
        // Jumlah baris tidak cocok: terjemahkan satu per satu.
        return list.map { one ->
            val r = Request.Builder()
                .url("https://translate.googleapis.com/translate_a/single?client=gtx&sl=id&tl=$to&dt=t")
                .post(FormBody.Builder().add("q", one).build()).build()
            Net.client.newCall(r).execute().use { resp ->
                val segs = JSONArray(resp.body!!.string()).getJSONArray(0)
                buildString { for (i in 0 until segs.length()) append(segs.getJSONArray(i).optString(0)) }.trim()
            }
        }
    }
}
