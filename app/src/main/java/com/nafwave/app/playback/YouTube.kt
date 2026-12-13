package com.nafwave.app.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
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

data class Album(val url: String, val name: String, val artist: String, val image: String?)

object YouTube {
    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
    private val cache = ConcurrentHashMap<String, Pair<String, Long>>()

    private val service by lazy {
        NewPipe.init(Http, Localization("id", "ID"), ContentCountry("ID"))
        ServiceList.YouTube
    }

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val extractor = service.getSearchExtractor(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<StreamInfoItem>().distinctBy { it.url }.map {
            MediaItem.Builder()
                .setMediaId(it.url)
                .setUri(it.url)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(it.name)
                        .setArtist(it.uploaderName)
                        .setArtworkUri(it.thumbnails.lastOrNull()?.url?.let(Uri::parse))
                        .build()
                )
                .build()
        }
    }

    suspend fun albums(query: String): List<Album> = withContext(Dispatchers.IO) {
        val extractor = service.getSearchExtractor(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS), "")
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<PlaylistInfoItem>().distinctBy { it.url }.map {
            Album(it.url, it.name, it.uploaderName.orEmpty(), it.thumbnails.lastOrNull()?.url)
        }
    }

    suspend fun albumSongs(url: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val extractor = service.getPlaylistExtractor(url)
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<StreamInfoItem>().distinctBy { it.url }.map { it.toMedia() }
    }

    private fun StreamInfoItem.toMedia() = MediaItem.Builder()
        .setMediaId(url)
        .setUri(url)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(name)
                .setArtist(uploaderName)
                .setArtworkUri(thumbnails.lastOrNull()?.url?.let(Uri::parse))
                .build()
        )
        .build()

    /** Blocking. URL audio YouTube kedaluwarsa, jadi hanya disimpan 1 jam. */
    fun audioUrl(watchUrl: String): String {
        cache[watchUrl]?.let { (url, at) -> if (System.currentTimeMillis() - at < 3_600_000) return url }
        try {
            val extractor = service.getStreamExtractor(watchUrl)
            extractor.fetchPage()
            val url = extractor.audioStreams
                .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                .maxByOrNull { it.averageBitrate }?.content
                ?: throw IOException("Audio tidak tersedia")
            cache[watchUrl] = url to System.currentTimeMillis()
            return url
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e)
        }
    }

    private object Http : Downloader() {
        private val client = OkHttpClient()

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
