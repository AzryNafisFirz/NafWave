package com.nafwave.app.playback

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nafwave.app.BuildConfig
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64

/**
 * Masuk/daftar lewat Google, Discord, Facebook (dan YouTube Music = Google + sambung pustaka).
 * Alur PKCE lewat Supabase Auth: browser (Custom Tab) -> penyedia -> nafwave://auth?code=... -> tukar kode jadi sesi.
 */
object OAuth {
    enum class Provider(val id: String, val label: String) {
        Google("google", "Google"), Discord("discord", "Discord"),
        Facebook("facebook", "Facebook")
    }

    const val REDIRECT = "nafwave://auth"

    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    /** Setelah masuk, tampilkan login YouTube Music untuk menyambungkan pustaka. */
    var wantYt by mutableStateOf(false)
    /** Nama dari penyedia, dipakai mengisi kolom nama di personalisasi. */
    var suggestedName by mutableStateOf("")

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("oauth", Context.MODE_PRIVATE)

    private fun verifier(): String {
        val bytes = ByteArray(48).also { SecureRandom().nextBytes(it) }
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun challenge(v: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(v.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun start(ctx: Context, provider: Provider, thenYt: Boolean = false) {
        if (!Social.configured) { error = "Server belum diatur di build ini."; return }
        error = null
        val v = verifier()
        prefs(ctx).edit().putString("verifier", v).putString("provider", provider.id).apply()
        wantYt = thenYt
        val url = Uri.parse("${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/authorize").buildUpon()
            .appendQueryParameter("provider", provider.id)
            .appendQueryParameter("redirect_to", REDIRECT)
            .appendQueryParameter("code_challenge", challenge(v))
            .appendQueryParameter("code_challenge_method", "s256")
            .build()
        busy = true
        runCatching {
            CustomTabsIntent.Builder().setShowTitle(true).build().apply {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }.launchUrl(ctx, url)
        }.onFailure {
            busy = false
            error = "Tidak ada browser untuk membuka halaman masuk."
        }
    }

    fun isCallback(intent: android.content.Intent?): Boolean {
        val d = intent?.data ?: return false
        return d.scheme == "nafwave" && d.host == "auth"
    }

    /** Dipanggil MainActivity saat nafwave://auth terbuka. */
    suspend fun finish(ctx: Context, uri: Uri) {
        val frag = runCatching { Uri.parse("x://x?" + uri.fragment.orEmpty()) }.getOrNull()
        fun param(k: String) = uri.getQueryParameter(k) ?: frag?.getQueryParameter(k)
        val err = param("error_description") ?: param("error")
        val code = param("code")
        try {
            if (err != null) { error = err; wantYt = false; return }
            if (code.isNullOrBlank()) { error = "Kode masuk tidak diterima. Coba lagi."; wantYt = false; return }
            val v = prefs(ctx).getString("verifier", null)
            if (v == null) { error = "Sesi masuk kedaluwarsa. Coba lagi."; wantYt = false; return }
            val name = Social.exchangePkce(code, v)
            prefs(ctx).edit().remove("verifier").apply()
            if (!name.isNullOrBlank()) suggestedName = name.take(30)
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Gagal masuk. Cek internet."
            wantYt = false
        } finally {
            busy = false
        }
    }

    /** Pengguna menutup browser tanpa menyelesaikan login. */
    fun cancel() { busy = false }
}
