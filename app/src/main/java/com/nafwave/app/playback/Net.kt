package com.nafwave.app.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Credentials
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.Proxy

/** Satu klien HTTP untuk seluruh aplikasi: koneksi (TLS, HTTP/2) dipakai ulang, bukan dibuat baru tiap permintaan. */
object Net {
    /** Proxy (Pengaturan > Konten > Proxy). Dibaca sekali saat aplikasi mulai; berlaku setelah NafWave dibuka ulang. */
    @Volatile private var proxy: Proxy? = null
    @Volatile private var proxyAuth: String? = null

    fun loadProxy(p: android.content.SharedPreferences) {
        val host = p.getString("proxy_host", "").orEmpty().trim()
        val port = p.getString("proxy_port", "").orEmpty().trim().toIntOrNull()
        if (!p.getBoolean("proxy_on", false) || host.isEmpty() || port == null || port !in 1..65535) { proxy = null; proxyAuth = null; return }
        val type = if (p.getString("proxy_type", "http") == "socks") Proxy.Type.SOCKS else Proxy.Type.HTTP
        proxy = Proxy(type, InetSocketAddress.createUnresolved(host, port))
        val user = p.getString("proxy_user", "").orEmpty()
        proxyAuth = if (user.isNotEmpty() && type == Proxy.Type.HTTP) Credentials.basic(user, p.getString("proxy_pass", "").orEmpty()) else null
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .apply {
                proxy?.let { proxy(it) }
                proxyAuth?.let { a -> proxyAuthenticator { _, r -> r.request.newBuilder().header("Proxy-Authorization", a).build() } }
            }
            .connectionPool(ConnectionPool(24, 5, TimeUnit.MINUTES))
            .dispatcher(Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 16 })
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}

/** Cache disk untuk streaming: lagu yang pernah/segera diputar langsung mulai tanpa menunggu jaringan. */
object MediaNet {
    private var cache: SimpleCache? = null

    @Synchronized
    fun cache(context: Context): SimpleCache = cache ?: SimpleCache(
        File(context.applicationContext.cacheDir, "media"),
        LeastRecentlyUsedCacheEvictor(200L * 1024 * 1024),
        StandaloneDatabaseProvider(context.applicationContext)
    ).also { cache = it }

    /** URL googlevideo berganti-ganti tiap diminta; kunci cache memakai id + itag yang tetap. */
    private val keyFactory = CacheKeyFactory { spec ->
        val u = spec.uri
        val id = u.getQueryParameter("id")
        val itag = u.getQueryParameter("itag")
        if (id != null && itag != null && u.host.orEmpty().contains("googlevideo")) "yt:$id:$itag" else u.toString()
    }

    fun cached(context: Context): CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(cache(context))
        .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(Net.client).setUserAgent(YouTube.USER_AGENT))
        .setCacheKeyFactory(keyFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /** Blocking. Siapkan URL dan awal lagu berikutnya ke cache supaya pindah lagu langsung berbunyi. */
    fun prefetch(context: Context, watch: String) {
        if (Downloads.file(watch) != null) return
        if (Settings.wifiStream && !Downloads.onWifi()) return
        val video = if (Settings.videoQuality > 0) YouTube.videoUrl(watch, Settings.videoQuality) else null
        val url = video ?: YouTube.audioUrl(watch)
        val bytes = if (video != null) 1_000_000L else 600_000L
        val spec = DataSpec.Builder().setUri(url).setPosition(0).setLength(bytes).build()
        CacheWriter(cached(context).createDataSource(), spec, null, null).cache()
    }
}
