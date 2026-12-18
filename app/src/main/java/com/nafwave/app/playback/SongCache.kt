package com.nafwave.app.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/** Tahap 5: cache lagu yang diputar (streaming), dengan batas ukuran. Kunci cache = "nw:<id video>". */
@UnstableApi
object SongCache {
    private var cache: SimpleCache? = null

    fun prefs(c: Context) = c.applicationContext.getSharedPreferences("nafwave_ext", Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("cache_songs", true)
    fun limitMb(c: Context) = prefs(c).getString("song_cache_mb", "1024")?.toLongOrNull() ?: 1024L
    fun dir(c: Context) = File(c.applicationContext.filesDir, "song_cache")

    @Synchronized
    fun get(c: Context): SimpleCache {
        cache?.let { return it }
        val ctx = c.applicationContext
        val mb = limitMb(ctx)
        val limit = if (mb <= 0) Long.MAX_VALUE else mb * 1024 * 1024
        return SimpleCache(dir(ctx), LeastRecentlyUsedCacheEvictor(limit), StandaloneDatabaseProvider(ctx)).also { cache = it }
    }

    /** Pasangan (kunci, byte) terbesar dulu. Panggil dari thread IO. */
    fun entries(c: Context): List<Pair<String, Long>> {
        val sc = get(c)
        return sc.keys.map { it to sc.getCachedBytes(it, 0, Long.MAX_VALUE) }.filter { it.second > 0 }.sortedByDescending { it.second }
    }

    fun usedBytes(c: Context): Long = get(c).cacheSpace
    fun remove(c: Context, key: String) { runCatching { get(c).removeResource(key) } }
    fun clear(c: Context) { val sc = get(c); sc.keys.toList().forEach { runCatching { sc.removeResource(it) } } }

    /** Sumber data: lewat cache untuk stream jaringan, langsung untuk file lokal atau saat cache dimatikan. */
    fun factory(c: Context, upstream: DataSource.Factory): DataSource.Factory {
        val ctx = c.applicationContext
        val cached = CacheDataSource.Factory().setCache(get(ctx)).setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DataSource.Factory { Switch(cached.createDataSource(), upstream.createDataSource()) { enabled(ctx) } }
    }

    private class Switch(val cached: DataSource, val plain: DataSource, val useCache: () -> Boolean) : DataSource {
        private var active: DataSource = plain
        override fun addTransferListener(l: TransferListener) { cached.addTransferListener(l); plain.addTransferListener(l) }
        override fun open(spec: DataSpec): Long {
            val s = spec.uri.scheme
            active = if (s == "file" || s == "content" || !useCache()) plain else cached
            return active.open(spec)
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int) = active.read(buffer, offset, length)
        override fun getUri(): Uri? = active.uri
        override fun getResponseHeaders(): Map<String, List<String>> = active.responseHeaders
        override fun close() = active.close()
    }
}
