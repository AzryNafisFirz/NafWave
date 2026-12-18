package com.nafwave.app.ui

import com.nafwave.app.playback.Taste
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import com.nafwave.app.R
import com.nafwave.app.playback.*
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset

private enum class Tab(val title: String, val icon: ImageVector) {
    Home("Beranda", NafIcons.Home),
    Search("Cari", NafIcons.Search),
    Library("Koleksi", NafIcons.LibraryMusic),
    Friends("Teman", NafIcons.People),
    Settings("Setelan", NafIcons.Settings)
}

@Composable
fun NafWaveApp() {
    val tabCtx = androidx.compose.ui.platform.LocalContext.current
    var tab by rememberSaveable {
        val start = if (ThemePrefs.startTab == "Last")
            tabCtx.getSharedPreferences("nafwave_ext", android.content.Context.MODE_PRIVATE).getString("last_tab", "Home") ?: "Home"
        else ThemePrefs.startTab
        mutableStateOf(when (start) { "Search" -> Tab.Search; "Library" -> Tab.Library; "Friends" -> Tab.Friends; else -> Tab.Home })
    }
    LaunchedEffect(tab) {
        tabCtx.getSharedPreferences("nafwave_ext", android.content.Context.MODE_PRIVATE).edit().putString("last_tab", tab.name).apply()
    }
    var artist by remember { mutableStateOf<String?>(null) }
    val haze = remember { HazeState() }
    val player = rememberPlayerState()
    val context = LocalContext.current
    if (PipState.inPip) { PipVideo(player); return }

    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it[permission] == true) granted = true
    }
    val request = {
        ask.launch(
            if (Build.VERSION.SDK_INT >= 33) arrayOf(permission, Manifest.permission.POST_NOTIFICATIONS)
            else arrayOf(permission)
        )
    }
    var profile by remember { mutableStateOf<Person?>(null) }
    var crashLogs by remember { mutableStateOf(false) }
    var together by remember { mutableStateOf(false) }
    val appCtx = androidx.compose.ui.platform.LocalContext.current
    /** Dengar Bersama bisa dimatikan di Pengaturan > Dengar Bersama. */
    val openTogether = {
        if (togetherEnabled(appCtx)) together = true
        else android.widget.Toast.makeText(appCtx, com.nafwave.app.playback.Tr.t("Dengar Bersama dimatikan di Pengaturan"), android.widget.Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(Launch.target) {
        when (Launch.target) {
            "search" -> tab = Tab.Search
            "library" -> tab = Tab.Library
            "settings" -> tab = Tab.Settings
            "crashlogs" -> crashLogs = true
            "together" -> openTogether()
            "morning" -> {
                // Pemutar butuh sesaat untuk tersambung setelah aplikasi dibuka dari notifikasi.
                var tries = 0
                while (player.controller == null && tries++ < 40) kotlinx.coroutines.delay(150)
                if (player.controller != null && !com.nafwave.app.playback.MorningMusic.start(appCtx, player))
                    android.widget.Toast.makeText(appCtx, com.nafwave.app.playback.Tr.t("Playlist Musik pagi kosong atau sudah dihapus"), android.widget.Toast.LENGTH_LONG).show()
            }
        }
        Launch.target = null
    }
    var publicPlaylist by remember { mutableStateOf<PlaylistInfo?>(null) }
    var chat by remember { mutableStateOf<Person?>(null) }
    var groupsOpen by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val search = remember { SearchState() }
    var songs by remember { mutableStateOf<List<MediaItem>?>(null) }
    // Hitung sebagai "didengar" setelah 30 detik pada lagu yang sama.
    LaunchedEffect(player.current?.mediaId) {
        val id = player.current?.mediaId ?: return@LaunchedEffect
        kotlinx.coroutines.delay(30_000)
        if (!player.playing) return@LaunchedEffect
        val meta = player.current?.mediaMetadata
        val title = meta?.title?.toString()
        val artist = meta?.artist?.toString()
        if (Social.userId != null && Settings.recordPlays) runCatching { Social.recordPlay(id, title, artist) }
    }
    LaunchedEffect(granted) { if (granted) songs = loadLocalSongs(context) }

    // Floating apps / layar terbelah: ukuran jendela menentukan tata letak ringkas.
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val adaptOn = context.getSharedPreferences("nafwave_ext", android.content.Context.MODE_PRIVATE).getBoolean("win_adapt", true)
    val compact = adaptOn && cfg.screenWidthDp < 360
    val short = adaptOn && cfg.screenHeightDp < 480
    val glassEnv = rememberGlassEnv()
    CompositionLocalProvider(LocalGlass provides glassEnv, LocalPlayerState provides player) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().hazeSource(haze).captureTo(glassEnv.scene)) {
        Box(Modifier.fillMaxSize().captureTo(glassEnv.backdrop).livingEdges().driftingDots())
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (!short) AnimatedContent(
                if (tab == Tab.Home && Taste.name.isNotBlank()) "${greeting()}, ${Taste.name.trim().substringBefore(' ')}" else tab.title,
                transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 3 }).togetherWith(fadeOut(tween(120))) },
                label = "header"
            ) { Header(it) { profile = Person("", "") } }
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (fadeIn(tween(240, delayMillis = 40)) + slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { it / 9 * dir } +
                        scaleIn(tween(340, easing = FastOutSlowInEasing), initialScale = .97f))
                        .togetherWith(fadeOut(tween(140)) + slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 12 * dir })
                },
                label = "tab"
            ) { t ->
                when (t) {
                    Tab.Home -> HomeScreen(player)
                    Tab.Library -> LibraryScreen(player, songs, granted, request)
                    Tab.Search -> SearchScreen(search, player, onArtist = { artist = it })
                    Tab.Friends -> FriendsScreen(onChat = { chat = it }, onProfile = { profile = it }, onPlaylist = { publicPlaylist = it },
                        onTogether = { openTogether() }, onGroups = { groupsOpen = true })
                    Tab.Settings -> SettingsScreen()
                }
            }
        }
        }
        OverlayHost(publicPlaylist) { PublicPlaylistScreen(it, player) { publicPlaylist = null } }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (player.error) Text("Gagal memutar. Cek internet (atau setelan Wi-Fi saja) lalu tekan putar lagi.\n" + com.nafwave.app.playback.PlayError.detail, color = Snow, fontSize = 11.sp, maxLines = 9,
                modifier = Modifier.fillMaxWidth().glass(20.dp, floating = true, haze = haze, glow = Coral).padding(12.dp))
            val mini = player.current
            AnimatedVisibility(
                visible = mini != null,
                enter = slideInVertically(spring(.7f, 300f)) { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) { if (mini != null) MiniPlayer(mini, player, haze, compact, showVideo = !expanded && Settings.miniVideo && Settings.videoQuality > 0) { expanded = true } }
            NavBar(tab, haze, compact, short) { tab = it }
        }
        if (Settings.fpsMeter) FpsMeter(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp))
        val cur = player.current
        AnimatedVisibility(
            visible = expanded && cur != null,
            enter = slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(250)),
            exit = slideOutVertically(tween(300)) { it } + fadeOut(tween(200))
        ) { if (cur != null) PlayerScreen(cur, player, onArtist = { artist = it }) { expanded = false } }
        DynamicIsland(player, hidden = expanded, onOpenPlayer = { expanded = true }, modifier = Modifier.align(Alignment.TopCenter))
        OverlayHost(artist) { ArtistScreen(it, player) { artist = null } }
        OverlayHost(profile) { shown -> ProfileScreen(shown, player, onPlaylist = { profile = null; publicPlaylist = it }) { profile = null } }
        OverlayHost(chat) { ChatScreen(it) { chat = null } }
        UpdatePrompt()
        if (LockScreenState.open) LockScreenPlayer(player) { LockScreenState.open = false }
        if (crashLogs) CrashLogsScreen { crashLogs = false }
        AnimatedVisibility(together, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            TogetherScreen(player) { together = false }
        }
        AnimatedVisibility(groupsOpen, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            GroupsScreen { groupsOpen = false }
        }
    }
    }
}

/**
 * Bilah navigasi kaca cair: gelembung hijau meluncur dengan pegas dan melar saat berpindah,
 * ikon naik dan membesar, serta titik kecil menandai tab aktif.
 */
@Composable
private fun NavBar(tab: Tab, haze: HazeState, compact: Boolean, short: Boolean, onSelect: (Tab) -> Unit) {
    val index = Tab.entries.indexOf(tab)
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .glass(34.dp, floating = true, haze = haze, elevation = 14.dp, tintAlpha = .02f, refraction = 1.8f, blur = 8.dp)
            .background(Ink.copy(alpha = .68f))
            .padding(6.dp)
    ) {
        val itemW = maxWidth / Tab.entries.size
        val x by animateDpAsState(itemW * index, spring(.6f, 280f), label = "navX")
        val travel = (x - itemW * index).value / itemW.value
        val stretch = 1f + (kotlin.math.abs(travel)).coerceAtMost(1f) * .45f
        // Lensa cair: kaca kedua yang meluncur, membiaskan isi layar di bawahnya lebih kuat dan lebih jernih.
        Box(
            Modifier.offset(x = x).width(itemW).height(if (short) 44.dp else 56.dp)
                .graphicsLayer { scaleX = stretch; scaleY = 1f / (1f + (stretch - 1f) * .4f) }
                .glass(28.dp, floating = true, glow = Green, elevation = 0.dp, tintAlpha = .16f, refraction = 1.7f, blur = 1.dp, sheen = false)
        )
        Row {
            Tab.entries.forEach { t ->
                val selected = t == tab
                val color by animateColorAsState(if (selected) Green else Snow.copy(.78f), tween(250), label = "navColor")
                val lift by animateFloatAsState(if (selected) 1.14f else 1f, spring(.35f, 480f), label = "navLift")
                Column(
                    Modifier.weight(1f).height(if (short) 44.dp else 56.dp).jelly(28.dp) { onSelect(t) },
                    Arrangement.Center, Alignment.CenterHorizontally
                ) {
                    Icon(t.icon, null, tint = color, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = lift; scaleY = lift })
                    if (!compact && !short) Text(t.title, color = color, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(top = 1.dp))
                }
            }
        }
    }
}

@Composable
private fun Header(title: String, onProfile: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.logo), "NafWave", Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("NAFWAVE", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
            Text(title, color = Snow, fontSize = if (title.length > 22) 17.sp else if (title.length > 15) 20.sp else 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        MyAvatar(Taste.name, 44.dp, Modifier.jelly(22.dp, onClick = onProfile))
    }
}

@Composable
private fun Cover(item: MediaItem) {
    Box(
        Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Green, Blue))),
        Alignment.Center
    ) {
        Icon(NafIcons.MusicNote, null, tint = Ink)
        ArtImage(item.mediaMetadata.artworkUri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun Titles(item: MediaItem, modifier: Modifier) {
    Column(modifier.padding(horizontal = 12.dp)) {
        Text(item.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(item.mediaMetadata.artist?.toString() ?: "Artis tidak diketahui", color = Muted,
            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun SongRow(song: MediaItem, onClick: () -> Unit) {
    val ps = LocalPlayerState.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var menu by remember { mutableStateOf(false) }
    Box {
    NafMenu(menu, { menu = false }, if (ps == null) emptyList() else songMenuItems(song, ps, ctx))
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).jelly(20.dp, onLongClick = if (ps != null) ({ menu = true }) else null, onClick = onClick)
            .nafPanel(20.dp, Blue, .45f).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cover(song)
        Column(Modifier.weight(1f)) {
            Titles(song, Modifier.fillMaxWidth())
            // Titles memberi jarak kiri sendiri; samakan untuk baris pendengar.
            Box(Modifier.padding(start = 12.dp)) { RowListeners(song.mediaId) }
        }
    }
    }
}

/** Menu tekan-lama di baris lagu mana pun (Tahap 2). */
internal val LocalPlayerState = androidx.compose.runtime.staticCompositionLocalOf<PlayerState?> { null }

internal fun songMenuItems(song: MediaItem, ps: PlayerState, ctx: android.content.Context): List<NafMenuItem> = buildList {
    add(NafMenuItem("Putar berikutnya", NafIcons.QueueMusic) { ps.playNext(song) })
    add(NafMenuItem("Tambah ke akhir antrean", NafIcons.QueueMusic) { ps.addToQueue(song) })
    add(NafMenuItem("Mulai radio", NafIcons.PlayCircle) { ps.startRadio(song) })
    add(NafMenuItem(if (Library.isFavorite(song)) "Hapus dari favorit" else "Tambah ke favorit", NafIcons.Favorite) { Library.toggleFavorite(song) })
    add(NafMenuItem("Bagikan", NafIcons.OpenInFull) {
        val text = (song.mediaMetadata.title?.toString().orEmpty() + " - " + song.mediaMetadata.artist?.toString().orEmpty()).trim(' ', '-') +
            song.mediaId.takeIf { it.startsWith("http") }?.let { "\n$it" }.orEmpty()
        ctx.startActivity(android.content.Intent.createChooser(
            android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), null))
    })
}

@Composable
private fun MiniPlayer(item: MediaItem, player: PlayerState, haze: HazeState, compact: Boolean, showVideo: Boolean, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().swipeSongs(player::next, player::previous).jelly(28.dp, onClick = onOpen)
            .glass(28.dp, floating = true, haze = haze, glow = Green).background(Ink.copy(alpha = .68f)).padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showVideo) {
                Box(Modifier.size(width = 92.dp, height = 52.dp).clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.Black)) {
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { c -> android.view.SurfaceView(c).also { player.attachVideo(it) } },
                        onRelease = { player.detachVideo(it) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.width(10.dp))
            } else Cover(item)
            Titles(item, Modifier.weight(1f))
            Box(
                Modifier.padding(horizontal = 4.dp).size(42.dp).bounceClick(onClick = player::toggle)
                    .clip(CircleShape).background(Green),
                Alignment.Center
            ) { Icon(if (player.playing) NafIcons.Pause else NafIcons.PlayArrow, "Putar atau jeda", Modifier.size(26.dp), tint = Ink) }
            if (!compact) IconButton(onClick = player::next) { Icon(NafIcons.SkipNext, "Berikutnya", tint = Snow) }
        }
        if (!compact) MiniWave(
            { player.controller?.currentPosition ?: 0L }, { player.controller?.duration ?: 0L },
            player.playing, Green, Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp)
        )
    }
}

/** Menghitung frame per detik yang benar-benar datang dari sistem, dan menampilkan Hz layar. */
@Composable
private fun FpsMeter(modifier: Modifier) {
    var fps by remember { mutableIntStateOf(0) }
    val hz = androidx.compose.ui.platform.LocalView.current.display?.refreshRate?.toInt() ?: 0
    DisposableEffect(Unit) {
        val choreographer = android.view.Choreographer.getInstance()
        var frames = 0
        var last = 0L
        val callback = object : android.view.Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (last == 0L) last = frameTimeNanos
                frames++
                if (frameTimeNanos - last >= 1_000_000_000L) {
                    fps = frames
                    frames = 0
                    last = frameTimeNanos
                }
                choreographer.postFrameCallback(this)
            }
        }
        choreographer.postFrameCallback(callback)
        onDispose { choreographer.removeFrameCallback(callback) }
    }
    Text("$fps fps · layar $hz Hz", color = Green, fontSize = 12.sp,
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(Ink.copy(alpha = .7f)).padding(horizontal = 8.dp, vertical = 4.dp))
}

/** Sapaan menurut jam, seperti beranda Spotify. */
private fun greeting(): String = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
    in 4..10 -> "Selamat pagi"
    in 11..14 -> "Selamat siang"
    in 15..17 -> "Selamat sore"
    else -> "Selamat malam"
}
