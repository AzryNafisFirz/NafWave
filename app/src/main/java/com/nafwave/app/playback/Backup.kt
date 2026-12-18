package com.nafwave.app.playback

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Cadangan setelan (tahap 14): semua SharedPreferences yang aman, tanpa token, kata sandi, sesi, atau cookie. */
object Backup {
    private val files = listOf("nafwave_ext", "settings", "nafwave_island", "nafwave_lock", "reminder", "lyric_roman", "lyric_translate", "taste")
    private val secret = Regex("token|secret|pass|session|cookie|_key$|queue", RegexOption.IGNORE_CASE)

    fun exportPrefs(c: Context): JSONObject {
        val out = JSONObject()
        for (f in files) {
            val o = JSONObject()
            c.applicationContext.getSharedPreferences(f, Context.MODE_PRIVATE).all.forEach { (k, v) ->
                if (secret.containsMatchIn(k)) return@forEach
                val e = JSONObject()
                when (v) {
                    is Boolean -> e.put("t", "b").put("v", v)
                    is Int -> e.put("t", "i").put("v", v)
                    is Long -> e.put("t", "l").put("v", v)
                    is Float -> e.put("t", "f").put("v", v.toDouble())
                    is String -> e.put("t", "s").put("v", v)
                    is Set<*> -> e.put("t", "x").put("v", JSONArray(v.map { it.toString() }))
                    else -> return@forEach
                }
                o.put(k, e)
            }
            out.put(f, o)
        }
        return out
    }

    /** Menulis kembali setelan; berlaku penuh setelah NafWave ditutup dan dibuka ulang. Mengembalikan jumlah setelan yang dipulihkan. */
    fun importPrefs(c: Context, root: JSONObject): Int {
        var n = 0
        for (f in files) {
            val o = root.optJSONObject(f) ?: continue
            val ed = c.applicationContext.getSharedPreferences(f, Context.MODE_PRIVATE).edit()
            o.keys().forEach { k ->
                if (secret.containsMatchIn(k)) return@forEach
                val e = o.optJSONObject(k) ?: return@forEach
                when (e.optString("t")) {
                    "b" -> ed.putBoolean(k, e.getBoolean("v"))
                    "i" -> ed.putInt(k, e.getInt("v"))
                    "l" -> ed.putLong(k, e.getLong("v"))
                    "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                    "s" -> ed.putString(k, e.getString("v"))
                    "x" -> ed.putStringSet(k, e.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() })
                    else -> return@forEach
                }
                n++
            }
            ed.apply()
        }
        return n
    }
}
