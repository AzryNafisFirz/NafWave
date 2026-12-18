package com.nafwave.app.playback

import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem

data class AudioOption(val kbps: Int, val codec: String)

data class ArtistHit(val name: String, val url: String, val image: String?, val subscribers: Long)

data class Album(val url: String, val name: String, val artist: String, val image: String?)

object YouTube {
    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
    private val cache = ConcurrentHashMap<String, Pair<String, Long>>()

    private val service by lazy {
        NewPipe.init(Http, Localization(ContentPrefs.hl, ContentPrefs.gl), ContentCountry(ContentPrefs.gl))
        ServiceList.YouTube
    }

    /** Gambar beresolusi tertinggi dari daftar thumbnail (bukan sekadar yang terakhir). */
    private fun List<org.schabi.newpipe.extractor.Image>.best(): String? =
        filter { it.height > 0 }.maxByOrNull { it.height }?.url ?: lastOrNull()?.url

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val extractor = service.getSearchExtractor(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<StreamInfoItem>().distinctBy { it.url }
            .filterNot { ContentPrefs.hides(it.name, it.duration) }.map {
            MediaItem.Builder()
                .setMediaId(it.url)
                .setUri(it.url)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(it.name)
                        .setArtist(it.uploaderName)
                        .setArtworkUri(it.thumbnails.best()?.let(Uri::parse))
                        .build()
                )
                .build()
        }
    }

    suspend fun albums(query: String): List<Album> = withContext(Dispatchers.IO) {
        val extractor = service.getSearchExtractor(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS), "")
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<PlaylistInfoItem>().distinctBy { it.url }.map {
            Album(it.url, it.name, it.uploaderName.orEmpty(), it.thumbnails.best())
        }
    }

    /** Podcast = daftar putar YouTube berisi episode; dicari dengan kata kunci "podcast". */
    suspend fun podcasts(query: String): List<Album> = withContext(Dispatchers.IO) {
        val extractor = service.getSearchExtractor("$query podcast", listOf(YoutubeSearchQueryHandlerFactory.PLAYLISTS), "")
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<PlaylistInfoItem>().distinctBy { it.url }.map {
            Album(it.url, it.name, it.uploaderName.orEmpty(), it.thumbnails.best())
        }
    }

    suspend fun searchArtists(query: String): List<ArtistHit> = withContext(Dispatchers.IO) {
        val extractor = service.getSearchExtractor(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS), "")
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<ChannelInfoItem>().distinctBy { it.url }.take(8)
            .map { ArtistHit(it.name, it.url, it.thumbnails.best(), it.subscriberCount) }
    }

    /** Panggil di awal aplikasi: menyiapkan NewPipe dan skrip YouTube sehingga lagu pertama tidak menunggu. */
    fun warmUp() {
        Thread {
            runCatching {
                service.getStreamExtractor("https://www.youtube.com/watch?v=dQw4w9WgXcQ").also { it.fetchPage() }.audioStreams
            }
        }.apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }

    private val loudCache = ConcurrentHashMap<String, Double>()

    /**
     * Kerasan lagu menurut YouTube (playerConfig.audioConfig.loudnessDb, relatif ke acuan -14 LUFS; positif = lebih keras dari acuan).
     * Blocking; null bila tidak tersedia (lagu lokal, jaringan gagal, atau YouTube tidak mengirimnya).
     */
    fun loudnessDb(watchUrl: String): Double? {
        val id = Regex("(?:v=|youtu\\.be/)([A-Za-z0-9_-]{11})").find(watchUrl)?.groupValues?.get(1) ?: return null
        loudCache[id]?.let { return it }
        return runCatching {
            val client = org.json.JSONObject().put("clientName", "ANDROID_VR").put("clientVersion", "1.60.19")
                .put("deviceMake", "Oculus").put("deviceModel", "Quest 3").put("androidSdkVersion", 32)
                .put("osName", "Android").put("osVersion", "12L").put("hl", ContentPrefs.hl).put("gl", ContentPrefs.gl)
            val body = org.json.JSONObject().put("videoId", id).put("contentCheckOk", true).put("racyCheckOk", true)
                .put("context", org.json.JSONObject().put("client", client))
            val req = okhttp3.Request.Builder().url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .header("User-Agent", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip")
                .header("X-YouTube-Client-Name", "28").header("X-YouTube-Client-Version", "1.60.19")
                .post(body.toString().toRequestBody("application/json".toMediaType())).build()
            Net.client.newCall(req).execute().use { r ->
                org.json.JSONObject(r.body?.string().orEmpty()).optJSONObject("playerConfig")?.optJSONObject("audioConfig")
                    ?.takeIf { it.has("loudnessDb") }?.getDouble("loudnessDb")
            }
        }.getOrNull()?.also { loudCache[id] = it }
    }

    private val plays = ConcurrentHashMap<String, Long>()

    /** Jumlah putar total sebuah lagu menurut YouTube; null bila tidak tersedia. */
    suspend fun songPlays(watchUrl: String): Long? = plays[watchUrl] ?: withContext(Dispatchers.IO) {
        runCatching {
            val extractor = service.getStreamExtractor(watchUrl)
            extractor.fetchPage()
            extractor.viewCount.takeIf { it >= 0 }
        }.getOrNull()?.also { plays[watchUrl] = it }
    }

    private val monthly = ConcurrentHashMap<String, String>()
    private val json = "application/json".toMediaType()

    /** Teks "pendengar bulanan" dari halaman artis YouTube Music; null bila tidak ada. */
    suspend fun monthlyListeners(name: String): String? = monthly[name] ?: withContext(Dispatchers.IO) {
        runCatching {
            val hits = searchArtists(name)
            val hit = hits.firstOrNull { it.name.equals(name, true) } ?: hits.firstOrNull() ?: return@runCatching null
            val id = hit.url.substringAfter("/channel/").substringBefore('?').substringBefore('/')
            val body = org.json.JSONObject().put("browseId", id).put("context", org.json.JSONObject().put("client",
                org.json.JSONObject().put("clientName", "WEB_REMIX").put("clientVersion", "1.20250101.01.00")
                    .put("hl", ContentPrefs.hl).put("gl", ContentPrefs.gl))).toString()
            val request = okhttp3.Request.Builder().url("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false")
                .header("User-Agent", USER_AGENT).header("Origin", "https://music.youtube.com")
                .post(body.toRequestBody(json)).build()
            val text = Net.client.newCall(request).execute().use { it.body?.string().orEmpty() }
            findText(org.json.JSONObject(text), "monthlyListenerCount")
        }.getOrNull()?.also { monthly[name] = it }
    }

    private fun findText(node: Any?, key: String): String? = when (node) {
        is org.json.JSONObject -> {
            if (node.has(key)) node.optJSONObject(key)?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() }
                ?: node.optJSONObject(key)?.optString("simpleText")?.takeIf { it.isNotBlank() }
            else node.keys().asSequence().firstNotNullOfOrNull { findText(node.opt(it), key) }
        }
        is org.json.JSONArray -> (0 until node.length()).firstNotNullOfOrNull { findText(node.opt(it), key) }
        else -> null
    }

    private val artistImages = ConcurrentHashMap<String, String>()

    /** Foto kanal artis dari YouTube Music; null bila tidak ketemu. */
    suspend fun artistImage(name: String): String? = artistImages[name] ?: withContext(Dispatchers.IO) {
        runCatching {
            val extractor = service.getSearchExtractor(name, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS), "")
            extractor.fetchPage()
            val found = extractor.initialPage.items.filterIsInstance<ChannelInfoItem>()
            (found.firstOrNull { it.name.equals(name, true) } ?: found.firstOrNull())?.thumbnails?.best()
        }.getOrNull()?.also { artistImages[name] = it }
    }

    /** Deskripsi artis dari ringkasan Wikipedia (Indonesia, lalu Inggris); null bila bukan artikel musik. */
    suspend fun artistBio(name: String): String? = withContext(Dispatchers.IO) {
        val music = Regex("penyanyi|musisi|grup musik|band|rapper|produser musik|komposer|singer|musician|songwriter|record producer|composer|vocaloid", RegexOption.IGNORE_CASE)
        listOf("id", "en").firstNotNullOfOrNull { lang ->
            runCatching {
                val url = "https://$lang.wikipedia.org/api/rest_v1/page/summary/" + Uri.encode(name.replace(' ', '_'))
                val request = okhttp3.Request.Builder().url(url).header("User-Agent", "NafWave/1.0").build()
                Net.client.newCall(request).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    val o = org.json.JSONObject(r.body?.string().orEmpty())
                    o.optString("extract").takeIf { o.optString("type") == "standard" && music.containsMatchIn(it) }
                }
            }.getOrNull()
        }
    }

    suspend fun albumSongs(url: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val extractor = service.getPlaylistExtractor(url)
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<StreamInfoItem>().distinctBy { it.url }
            .filterNot { ContentPrefs.hides(it.name, it.duration) }.map { it.toMedia() }
    }

    private fun StreamInfoItem.toMedia() = MediaItem.Builder()
        .setMediaId(url)
        .setUri(url)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(name)
                .setArtist(uploaderName)
                .setArtworkUri(thumbnails.best()?.let(Uri::parse))
                .build()
        )
        .build()

    /**
     * Blocking. URL audio YouTube berlaku sekitar 6 jam, jadi disimpan 3 jam. [cap] = batas kbps (0 = tertinggi);
     * bila null, mengikuti setelan streaming (hemat: sekitar 128 kbps).
     */
    fun audioUrl(watchUrl: String, cap: Int? = null): String {
        val limit = cap ?: Settings.streamLimit
        val key = "$watchUrl#a$limit"
        cache[key]?.let { (url, at) -> if (System.currentTimeMillis() - at < 10_800_000) return url }
        try {
            val streams = audioStreams(watchUrl)
            val pick = if (limit == 0) streams.maxByOrNull { it.averageBitrate }
                else streams.filter { it.averageBitrate in 1..limit }.maxByOrNull { it.averageBitrate }
                    ?: streams.minByOrNull { it.averageBitrate }
            val url = pick?.content ?: throw IOException("Audio tidak tersedia")
            cache[key] = url to System.currentTimeMillis()
            return url
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e)
        }
    }

    private fun audioStreams(watchUrl: String) = service.getStreamExtractor(watchUrl)
        .also { it.fetchPage() }.audioStreams
        .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }

    /** Blocking. Pilihan resolusi audio nyata yang tersedia untuk lagu ini, dari tertinggi. */
    fun audioOptions(watchUrl: String): List<AudioOption> = audioStreams(watchUrl)
        .filter { it.averageBitrate > 0 }
        .map { AudioOption(it.averageBitrate, if (it.format?.suffix == "webm") "Opus" else "AAC") }
        .distinctBy { it.kbps }
        .sortedByDescending { it.kbps }

    /** Stream video+audio sekaligus (progresif); YouTube hanya memberi beberapa tinggi, biasanya 360p dan kadang 720p. */
    private fun muxed(watchUrl: String) = service.getStreamExtractor(watchUrl).also { it.fetchPage() }.videoStreams
        .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.height > 0 }

    /** Blocking. Tinggi video yang tersedia untuk lagu ini, naik. */
    fun videoHeights(watchUrl: String): List<Int> = try {
        muxed(watchUrl).map { it.height }.distinct().sorted()
    } catch (e: Exception) { emptyList() }

    /** Blocking. URL video untuk tinggi yang diminta; bila tidak ada, yang terdekat di bawahnya, atau yang terendah. */
    fun videoUrl(watchUrl: String, height: Int): String? {
        val key = "$watchUrl#v$height"
        cache[key]?.let { (url, at) -> if (System.currentTimeMillis() - at < 10_800_000) return url }
        return try {
            val all = muxed(watchUrl)
            val pick = all.filter { it.height <= height }.maxByOrNull { it.height } ?: all.minByOrNull { it.height }
            pick?.content?.also { cache[key] = it to System.currentTimeMillis() }
        } catch (e: Exception) { null }
    }

    private object Http : Downloader() {
        private val client = Net.client

        override fun execute(request: Request): Response {
            val builder = okhttp3.Request.Builder()
                .url(request.url())
                .method(request.httpMethod(), request.dataToSend()?.toRequestBody())
                .header("User-Agent", USER_AGENT)
            request.headers().forEach { (name, values) ->
                builder.removeHeader(name)
                values.forEach { builder.addHeader(name, it) }
            }
            client.newCall(builder.build()).execute().use {
                return Response(it.code, it.message, it.headers.toMultimap(), it.body?.string(), it.request.url.toString())
            }
        }
    }
}
