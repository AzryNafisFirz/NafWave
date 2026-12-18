package com.nafwave.app.playback

import android.content.ContentUris
import android.media.AudioManager
import android.net.Uri
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import android.provider.MediaStore
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private val prefetcher = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var prefetchTask: java.util.concurrent.Future<*>? = null
    private var lastPrefetch: String? = null
    private var extListener: android.content.SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** Lagu berikutnya di antrean disiapkan di latar (URL + awal audio) selagi lagu sekarang diputar. */
    private fun prefetchNext(player: Player) {
        val next = player.nextMediaItemIndex
        if (next == C.INDEX_UNSET) return
        val id = player.getMediaItemAt(next).mediaId
        if (!id.startsWith("http") || id == lastPrefetch) return
        lastPrefetch = id
        prefetchTask?.cancel(true)
        val app = applicationContext
        prefetchTask = prefetcher.submit(Runnable { runCatching { MediaNet.prefetch(app, id) } })
    }

    // Scrobble: dihitung dari lama benar-benar diputar (bukan posisi), supaya lompat lagu tidak ikut dihitung.
    private val tick = android.os.Handler(android.os.Looper.getMainLooper())
    private var scrobbleId: String? = null
    private var scrobbleStart = 0L
    private var playedMs = 0L
    private var scrobbled = false
    private var dcId: String? = null
    private var dcPlaying = false
    private var dcBeat = 0L
    private val scrobbleLoop = object : Runnable {
        override fun run() {
            val p = session?.player
            val item = p?.currentMediaItem
            if (p != null && item != null && p.isPlaying) {
                if (item.mediaId != dcId || !dcPlaying) {
                    dcId = item.mediaId; dcPlaying = true
                    Discord.update(applicationContext, item, p.currentPosition, p.duration)
                }
                if (System.currentTimeMillis() - dcBeat > 30_000) { dcBeat = System.currentTimeMillis(); Discord.keepAlive(applicationContext) }
                if (item.mediaId != scrobbleId) {
                    scrobbleId = item.mediaId; scrobbleStart = System.currentTimeMillis() / 1000; playedMs = 0; scrobbled = false
                    Scrobbler.nowPlaying(applicationContext, item)
                }
                playedMs += 5_000
                PlayLog.addTime(applicationContext, 5_000)
                val dur = if (p.duration > 0) p.duration else 240_000L
                val sp = applicationContext.getSharedPreferences("nafwave_ext", MODE_PRIVATE)
                val pct = sp.getInt("scrobble_pct", 50).coerceIn(10, 100)
                val minMs = sp.getInt("scrobble_min", 30).coerceIn(0, 120) * 1000L
                val maxMs = sp.getInt("scrobble_max", 240).coerceIn(30, 600) * 1000L
                val need = minOf(dur * pct / 100, maxMs)
                if (!scrobbled && playedMs >= minMs && playedMs >= need) {
                    scrobbled = true
                    PlayLog.record(applicationContext, item, scrobbleStart * 1000)
                    Scrobbler.scrobble(applicationContext, item, scrobbleStart)
                }
            }
            if (dcPlaying && (p == null || item == null || !p.isPlaying)) {
                dcPlaying = false; Discord.clear(applicationContext)
            }
            tick.postDelayed(this, 5_000)
        }
    }

    private val sbLoop = object : Runnable {
        override fun run() {
            session?.player?.let { SponsorBlock.check(applicationContext, it) }
            tick.postDelayed(this, 700)
        }
    }

    override fun onCreate() {
        super.onCreate()
        tick.postDelayed(scrobbleLoop, 5_000)
        tick.postDelayed(sbLoop, 700)
        val audio = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        // OkHttp bersama (HTTP/2, koneksi dipakai ulang) + cache disk; file lokal (file://) tidak lewat cache.
        val http = MediaNet.cached(this)
        // Dijalankan di thread loader, jadi aman mengambil URL audio di sini.
        val source = ResolvingDataSource.Factory(SongCache.factory(this, DefaultDataSource.Factory(this, http))) { spec ->
            if (spec.uri.host?.contains("youtube") == true) {
                val watch = spec.uri.toString()
                if (Settings.wifiStream && Downloads.file(watch) == null && !Downloads.onWifi())
                    throw java.io.IOException("Putar hanya lewat Wi-Fi aktif")
                val video = if (Settings.videoQuality > 0) YouTube.videoUrl(watch, Settings.videoQuality) else null
                val local = Downloads.file(watch)
                val uri = when {
                    video != null -> Uri.parse(video)
                    local != null -> Uri.fromFile(local)
                    else -> Uri.parse(YouTube.audioUrl(watch))
                }
                val id = Uri.parse(watch).getQueryParameter("v") ?: watch
                val b = spec.buildUpon().setUri(uri)
                if (local == null) b.setKey(if (video != null) "nw:$id:v${Settings.videoQuality}" else "nw:$id")
                b.build()
            } else spec
        }
        // Mulai bunyi dalam 0,4 detik, isi buffer sampai 90 detik, dan batasi memori 40 MB untuk HP RAM kecil.
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(20_000, 90_000, 400, 1_200)
            .setTargetBufferBytes(40 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(15_000, false)
            .build()
        val player = ExoPlayer.Builder(this)
            .setRenderersFactory(AudioExtras.renderers(this))
            .setLoadControl(load)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(audio, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        Library.init(this)
        Downloads.init(this)
        Settings.init(this)
        ContentPrefs.init(this)
        Blocklist.init(this)
        CarLights.init(this)
        CarLights.autoConnect()
        val sessionId = (getSystemService(AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        player.audioSessionId = sessionId
        Settings.attachEqualizer(sessionId)
        Settings.pausePlayer = { player.pause() }
        val extPrefs = getSharedPreferences("nafwave_ext", MODE_PRIVATE)
        val applyExt = {
            player.setSkipSilenceEnabled(extPrefs.getBoolean("skip_silence", false))
            player.setHandleAudioBecomingNoisy(extPrefs.getBoolean("pause_unplug", true))
            player.setAudioAttributes(audio, extPrefs.getBoolean("audio_focus", true))
        }
        applyExt()
        AudioExtras.install(this, player, sessionId)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> applyExt() }
        extListener = listener
        extPrefs.registerOnSharedPreferenceChangeListener(listener)
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) = PlayError.set(error)

            override fun onIsPlayingChanged(isPlaying: Boolean) = pushWidget(player)

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (mediaItem != null && Blocklist.isBlocked(mediaItem)) {
                    if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.pause()
                    return
                }
                pushWidget(player)
                mediaItem?.let(CarLights::onTrack)
                mediaItem?.let(Library::addHistory)
                prefetchNext(player)
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) prefetchNext(player)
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
        Library.init(this)
        Downloads.init(this)
        session = MediaLibrarySession.Builder(this, player, AutoCallback()).setSessionActivity(open).build()
    }

    private fun ext(key: String, def: String) =
        getSharedPreferences("nafwave_ext", MODE_PRIVATE).getString(key, def) ?: def

    /** URI dibangun ulang dari mediaId agar tidak hilang saat dikirim dari controller. */
    private fun resolve(it: MediaItem): MediaItem {
        val uri = if (it.mediaId.startsWith("http")) Uri.parse(it.mediaId) else
            ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it.mediaId.toLong())
        return it.buildUpon().setUri(uri).build()
    }

    private fun folder(id: String, title: String, sub: String? = null) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
        androidx.media3.common.MediaMetadata.Builder().setTitle(title).setSubtitle(sub)
            .setIsBrowsable(true).setIsPlayable(false)
            .setMediaType(androidx.media3.common.MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).build()
    ).build()

    /** Lagu yang bisa diputar; [parent] disimpan agar mengetuk satu lagu memutar seluruh daftarnya. */
    private fun song(it: MediaItem, parent: String): MediaItem {
        val extras = android.os.Bundle().apply { putString("parent", parent) }
        return it.buildUpon().setMediaMetadata(
            it.mediaMetadata.buildUpon().setIsPlayable(true).setIsBrowsable(false).setExtras(extras)
                .setMediaType(androidx.media3.common.MediaMetadata.MEDIA_TYPE_MUSIC).build()
        ).build()
    }

    private fun itemsOf(parent: String): List<MediaItem> = when {
        parent == "fav" -> Blocklist.filter(Library.favorites)
        parent == "hist" -> Blocklist.filter(Library.history)
        parent == "dl" -> Blocklist.filter(Downloads.items)
        parent.startsWith("pl:") -> Blocklist.filter(Library.playlists[parent.removePrefix("pl:")].orEmpty())
        else -> emptyList()
    }

    private fun pool(): List<MediaItem> =
        Blocklist.filter((Library.favorites + Library.history + Library.playlists.values.flatten() + Downloads.items).distinctBy { it.mediaId })

    private fun matches(q: String): List<MediaItem> {
        val k = q.trim().lowercase()
        if (k.isEmpty()) return emptyList()
        return pool().filter { (it.mediaMetadata.title?.toString().orEmpty() + " " + it.mediaMetadata.artist).lowercase().contains(k) }
    }

    /** Hasil pencarian layar mobil: lagu di pustaka dulu, lalu hasil YouTube Music. Disimpan sebentar agar ketukan berikutnya tidak mencari ulang. */
    private val searchCache = object : LinkedHashMap<String, List<MediaItem>>(16, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, List<MediaItem>>) = size > 20
    }

    /** Memakai jaringan: panggil dari thread latar saja. */
    private fun searchAll(q: String): List<MediaItem> {
        val k = q.trim().lowercase()
        if (k.isEmpty()) return emptyList()
        synchronized(searchCache) { searchCache[k]?.let { return it } }
        val local = matches(q)
        val web = runCatching { kotlinx.coroutines.runBlocking { YouTube.search(q.trim()) } }.getOrDefault(emptyList())
            .filterNot { Blocklist.isBlocked(it) }
        val all = (local + web).distinctBy { it.mediaId }.take(40)
        synchronized(searchCache) { searchCache[k] = all }
        return all
    }

    /** Hanya dari cache (tanpa jaringan); jatuh ke pustaka bila belum pernah dicari. */
    private fun searchCached(q: String): List<MediaItem> =
        synchronized(searchCache) { searchCache[q.trim().lowercase()] } ?: matches(q)

    private val quickAdd = SessionCommand("nafwave.quick_add", android.os.Bundle.EMPTY)

    /** Tombol "Tambah playlist cepat" di layar mobil: Favorit, atau playlist yang terakhir dipakai. */
    private fun quickAddButton() = CommandButton.Builder()
        .setDisplayName("Tambah ke playlist")
        .setIconResId(com.nafwave.app.R.drawable.ic_auto_add)
        .setSessionCommand(quickAdd)
        .build()

    private fun doQuickAdd(item: MediaItem?) {
        if (item == null) return
        val last = Library.lastPlaylist
        // "Tanya" tidak bisa menampilkan pilihan di mobil, jadi memakai playlist terakhir (atau Favorit).
        val target = when (ext("auto_quickadd", "fav")) {
            "last", "ask" -> if (last in Library.playlists) last else "fav"
            else -> "fav"
        }
        if (target == "fav") { if (!Library.isFavorite(item)) Library.toggleFavorite(item) }
        else Library.addTo(target, item)
    }

    private inner class AutoCallback : MediaLibrarySession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val cmds = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().add(quickAdd).build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(cmds)
                .setCustomLayout(ImmutableList.of(quickAddButton()))
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: android.os.Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == quickAdd.customAction) doQuickAdd(session.player.currentMediaItem)
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?
        ) = Futures.immediateFuture(LibraryResult.ofItem(folder("root", "NafWave"), params))

        override fun onGetChildren(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String,
            page: Int, pageSize: Int, params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val items: List<MediaItem> = when (parentId) {
                "root" -> {
                    // Playlist yang disematkan tampil lebih dulu, urutan pilihan dipertahankan.
                    val pinned = if (getSharedPreferences("nafwave_ext", MODE_PRIVATE).getBoolean("auto_screens", true)) ext("auto_pinned", "").split("|").filter { it in Library.playlists } else emptyList()
                    pinned.map { folder("pl:$it", it, "${Library.playlists[it]?.size ?: 0} lagu") } + listOf(
                        folder("fav", "Favorit", "${Library.favorites.size} lagu"),
                        folder("hist", "Terakhir diputar"),
                        folder("dl", "Unduhan", "${Downloads.items.size} lagu"),
                        folder("playlists", "Playlist", "${Library.playlists.size} playlist")
                    )
                }
                "playlists" -> Library.playlists.map { (n, s) -> folder("pl:$n", n, "${s.size} lagu") }
                else -> itemsOf(parentId).map { song(it, parentId) }
            }
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
        }

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String) =
            Futures.immediateFuture(
                pool().firstOrNull { it.mediaId == mediaId }?.let { LibraryResult.ofItem(song(it, "fav"), null) }
                    ?: LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
            )

        override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?): ListenableFuture<LibraryResult<Void>> {
            Thread { session.notifySearchResultChanged(browser, query, searchAll(query).size, params) }.start()
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String,
            page: Int, pageSize: Int, params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val f = com.google.common.util.concurrent.SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            Thread {
                val items = runCatching { searchAll(query) }.getOrDefault(matches(query))
                f.set(LibraryResult.ofItemList(ImmutableList.copyOf(items.map { song(it, "search:$query") }), params))
            }.start()
            return f
        }

        /** Perintah suara ("putar ...") datang sebagai item dengan searchQuery. */
        override fun onAddMediaItems(
            session: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val f = com.google.common.util.concurrent.SettableFuture.create<MutableList<MediaItem>>()
            Thread {
            val out = mediaItems.flatMap { item ->
                val q = item.requestMetadata.searchQuery
                if (!q.isNullOrBlank()) {
                    val hits = runCatching { searchAll(q) }.getOrDefault(matches(q))
                    val bySong = hits.filter { it.mediaMetadata.title?.toString().orEmpty().contains(q, true) }
                    val byArtist = hits.filter { it.mediaMetadata.artist?.toString().orEmpty().contains(q, true) }
                    // Nama yang cocok untuk lagu sekaligus artis: ikuti pilihan di Pengaturan > Android Auto.
                    when {
                        bySong.isNotEmpty() && byArtist.isNotEmpty() ->
                            if (ext("auto_voice", "song") == "artist") byArtist else bySong.take(1)
                        bySong.isNotEmpty() -> bySong.take(1)
                        else -> byArtist
                    }.map(::resolve)
                } else listOf(resolve(item))
            }
            f.set(out.toMutableList())
            }.start()
            return f
        }

        /** Mengetuk satu lagu di daftar memutar seluruh daftar itu, berurutan atau acak sesuai pilihan. */
        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val one = mediaItems.singleOrNull()
            val parent = one?.mediaMetadata?.extras?.getString("parent")
            if (one != null && parent != null) {
                val list = if (parent.startsWith("search:")) searchCached(parent.removePrefix("search:")) else itemsOf(parent)
                val at = list.indexOfFirst { it.mediaId == one.mediaId }
                if (at >= 0 && list.size > 1) {
                    val shuffle = parent.startsWith("pl:") && ext("auto_playlist", "order") == "shuffle"
                    val ordered = if (shuffle) listOf(list[at]) + (list - list[at]).shuffled() else list
                    val keepOnlySong = parent.startsWith("search:") && ext("auto_search", "song") == "song"
                    val final = if (keepOnlySong) listOf(list[at]) else ordered
                    val start = if (shuffle) 0 else if (keepOnlySong) 0 else at
                    return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(final.map(::resolve), start, startPositionMs))
                }
            }
            return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(mediaItems.map(::resolve), startIndex, startPositionMs))
        }
    }

    private fun pushWidget(p: androidx.media3.common.Player) {
        val m = p.currentMediaItem?.mediaMetadata
        NafWidget.save(this, m?.title?.toString(), m?.artist?.toString(), p.isPlaying)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onDestroy() {
        tick.removeCallbacks(scrobbleLoop)
        tick.removeCallbacks(sbLoop)
        prefetchTask?.cancel(true)
        prefetcher.shutdownNow()
        Settings.sleep(0)
        Settings.pausePlayer = {}
        Settings.releaseEqualizer()
        AudioExtras.release(this)
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
