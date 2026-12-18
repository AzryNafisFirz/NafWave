package com.nafwave.app.playback

import android.content.ComponentName
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PlayerState {
    var controller by mutableStateOf<MediaController?>(null)
    var current by mutableStateOf<MediaItem?>(null)
    var playing by mutableStateOf(false)
    var error by mutableStateOf(false)
    var queue by mutableStateOf<List<MediaItem>>(emptyList())
    var queueIndex by mutableIntStateOf(0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var filling = false
    private var emptyFor: String? = null

    /** Muat ulang lagu yang sedang diputar di posisi yang sama (dipakai saat mengganti kualitas video). */
    fun reload() {
        controller?.run {
            if (mediaItemCount == 0) return
            val items = List(mediaItemCount) { getMediaItemAt(it) }
            setMediaItems(items, currentMediaItemIndex, currentPosition)
            prepare()
        }
    }

    fun attachVideo(view: android.view.SurfaceView?) {
        controller?.run { if (view != null) setVideoSurfaceView(view) else clearVideoSurface() }
    }

    /** Melepas permukaan video hanya bila [view] masih yang aktif, supaya tidak menimpa permukaan milik layar lain. */
    fun detachVideo(view: android.view.SurfaceView) { controller?.clearVideoSurfaceView(view) }

    fun seekTo(index: Int) { controller?.run { seekTo(index, 0L); prepare(); play() } }

    fun remove(index: Int) { controller?.removeMediaItem(index) }

    /** Menu lagu: putar setelah lagu yang sedang berjalan. */
    fun playNext(item: MediaItem) {
        controller?.run {
            if (mediaItemCount == 0) { setMediaItem(item); prepare(); play() }
            else addMediaItem(currentMediaItemIndex + 1, item)
        }
    }

    /** Menu lagu: tambahkan ke akhir antrean. */
    fun addToQueue(item: MediaItem) {
        controller?.run {
            if (mediaItemCount == 0) { setMediaItem(item); prepare(); play() } else addMediaItem(item)
        }
    }

    /** Menu lagu: mulai radio. Lagu ini tetap diputar, sisa antrean diganti lagu mirip dari artis/judul yang sama. */
    fun startRadio(item: MediaItem, onDone: (Boolean) -> Unit = {}) {
        val seed = item.mediaMetadata.artist?.toString()?.takeIf { it.isNotBlank() }
            ?: item.mediaMetadata.title?.toString() ?: return onDone(false)
        scope.launch {
            val more = runCatching { YouTube.search(seed) }.getOrDefault(emptyList())
                .filter { it.mediaId != item.mediaId && !Blocklist.isBlocked(it) }.take(25)
            if (more.isEmpty()) { onDone(false); return@launch }
            controller?.run {
                val first = currentMediaItem?.mediaId == item.mediaId
                if (first && mediaItemCount > 1) {
                    removeMediaItems(currentMediaItemIndex + 1, mediaItemCount)
                    addMediaItems(more)
                } else {
                    setMediaItems(listOf(item) + more, 0, 0L); prepare(); play()
                }
            }
            onDone(true)
        }
    }

    /** Lagu terakhir sedang diputar dan putar otomatis aktif: tambahkan lagu serupa dari artis yang sama. */
    private fun autofill(p: Player) {
        val cur = p.currentMediaItem ?: return
        if (!Settings.autoplay || filling || emptyFor == cur.mediaId || !cur.mediaId.startsWith("http")) return
        if (p.currentMediaItemIndex < p.mediaItemCount - 1 || p.repeatMode != Player.REPEAT_MODE_OFF) return
        val seed = cur.mediaMetadata.artist?.toString() ?: cur.mediaMetadata.title?.toString() ?: return
        filling = true
        scope.launch {
            val have = queue.map { it.mediaId }.toSet()
            val more = runCatching { YouTube.search(seed) }.getOrDefault(emptyList())
                .filter { it.mediaId !in have && !Blocklist.isBlocked(it) }.take(10)
            if (more.isNotEmpty()) controller?.addMediaItems(more) else emptyFor = cur.mediaId
            filling = false
        }
    }

    fun play(songs: List<MediaItem>, index: Int) {
        controller?.run { setMediaItems(songs, index, 0L); prepare(); play() }
    }

    fun toggle() {
        controller?.run { if (isPlaying) pause() else { prepare(); play() } }
    }

    fun next() { controller?.run { seekToNext(); prepare() } }

    fun previous() { controller?.run { seekToPrevious(); prepare() } }

    fun sync(p: Player) {
        current = p.currentMediaItem
        playing = p.isPlaying
        error = p.playerError != null
        queue = List(p.mediaItemCount) { p.getMediaItemAt(it) }
        queueIndex = p.currentMediaItemIndex
        autofill(p)
    }
}

@Composable
fun rememberPlayerState(): PlayerState {
    val context = LocalContext.current
    val state = remember { PlayerState() }
    DisposableEffect(Unit) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            if (!future.isCancelled) {
                val c = future.get()
                c.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) = state.sync(player)
                })
                state.controller = c
                state.sync(c)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { MediaController.releaseFuture(future) }
    }
    return state
}
