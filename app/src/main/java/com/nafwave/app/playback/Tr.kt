package com.nafwave.app.playback

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/** Terjemahan tampilan dari assets/i18n/<kode>.json. Sepenuhnya offline; teks sumber berbahasa Indonesia. */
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
    private var table: Map<String, String> = emptyMap()
    private var app: Context? = null

    fun init(c: Context, languageNames: List<String>) {
        if (app != null) return
        app = c.applicationContext
        val name = c.getSharedPreferences("nafwave_ext", Context.MODE_PRIVATE).getString("app_language", "English") ?: "English"
        setLanguage(name, languageNames)
    }

    fun setLanguage(name: String, languageNames: List<String>) {
        lang = codes.getOrElse(languageNames.indexOf(name)) { "en" }
        table = if (lang == "id") emptyMap() else load(lang).ifEmpty { load("en") }
        patterns = table.entries.filter { slot.containsMatchIn(it.key) }
            .sortedByDescending { slot.replace(it.key, "").length }
            .map { toRegex(it.key) to it.value }
        version++
    }

    private fun toRegex(key: String): Regex {
        val out = StringBuilder()
        var from = 0
        slot.findAll(key).forEach {
            out.append(Regex.escape(key.substring(from, it.range.first)))
            out.append(if (it.value == "{n}") "([0-9][0-9.,]*)" else "([\\s\\S]*?)")
            from = it.range.last + 1
        }
        out.append(Regex.escape(key.substring(from)))
        return Regex(out.toString())
    }

    private var patterns: List<Pair<Regex, String>> = emptyList()

    private fun load(code: String): Map<String, String> = runCatching {
        val o = JSONObject(app!!.assets.open("i18n/$code.json").bufferedReader().use { it.readText() })
        o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap())

    fun t(s: String): String = table[s] ?: fill(s) ?: s

    /** Untuk notifikasi dan widget, yang bisa berjalan sebelum MainActivity dibuka. */
    fun tc(c: Context, s: String): String {
        init(c, com.nafwave.app.ui.languageNames)
        return t(s)
    }

    fun locale(): java.util.Locale = java.util.Locale.forLanguageTag(if (lang == "jw") "jv" else lang)

    private val slot = Regex("\\{[ns0-9]\\}")

    /** Kalimat berisi angka atau nama: kunci memakai {n} (angka) dan {s} (teks bebas). */
    private fun fill(s: String): String? {
        for ((pattern, out) in patterns) {
            val m = pattern.matchEntire(s) ?: continue
            var i = 1
            // Di bahasa lain urutan bisa bertukar, jadi slotnya bernomor ({0}, {1}).
            return slot.replace(out) { r ->
                val n = r.value[1].digitToIntOrNull()
                m.groupValues.getOrElse(if (n != null) n + 1 else i++) { "" }
            }
        }
        return null
    }
}
