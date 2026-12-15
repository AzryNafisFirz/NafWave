package com.nafwave.app.playback

import android.content.ContentUris
import android.media.AudioManager
import android.net.Uri
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import android.provider.MediaStore
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val audio = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(YouTube.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
        // Dijalankan di thread loader, jadi aman mengambil URL audio di sini.
        val source = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, http)) { spec ->
            if (spec.uri.host?.contains("youtube") == true) {
                val watch = spec.uri.toString()
                if (Settings.wifiStream && Downloads.file(watch) == null && !Downloads.onWifi())
                    throw java.io.IOException("Putar hanya lewat Wi-Fi aktif")
                val video = if (Settings.videoQuality > 0) YouTube.videoUrl(watch, Settings.videoQuality) else null
                val local = Downloads.file(watch)
                spec.withUri(
                    when {
                        video != null -> Uri.parse(video)
                        local != null -> Uri.fromFile(local)
                        else -> Uri.parse(YouTube.audioUrl(watch))
                    }
                )
            } else spec
        }
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(audio, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        Library.init(this)
        Downloads.init(this)
        Settings.init(this)
        val sessionId = (getSystemService(AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        player.audioSessionId = sessionId
        Settings.attachEqualizer(sessionId)
        Settings.pausePlayer = { player.pause() }
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) = PlayError.set(error)

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                mediaItem?.let(Library::addHistory)
            }
        })
        setMediaNotificationProvider(
            androidx.media3.session.DefaultMediaNotificationProvider(this).apply { setSmallIcon(com.nafwave.app.R.drawable.ic_notif) }
        )
        // Ketuk notifikasi membuka NafWave.
        val open = android.app.PendingIntent.getActivity(
            this, 0,
            packageManager.getLaunchIntentForPackage(packageName)!!.addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, player).setSessionActivity(open).setCallback(object : MediaSession.Callback {
            // URI dibangun ulang dari mediaId agar tidak hilang saat dikirim dari controller.
            override fun onAddMediaItems(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                mediaItems.map {
                    val uri = if (it.mediaId.startsWith("http")) Uri.parse(it.mediaId) else
                        ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it.mediaId.toLong())
                    it.buildUpon().setUri(uri).build()
                }.toMutableList()
            )
        }).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        Settings.sleep(0)
        Settings.pausePlayer = {}
        Settings.releaseEqualizer()
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
