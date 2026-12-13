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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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

private enum class Tab(val title: String, val icon: ImageVector) {
    Home("Beranda", Icons.Rounded.Home),
    Search("Cari", Icons.Rounded.Search),
    Library("Koleksi", Icons.Rounded.LibraryMusic),
    Friends("Teman", Icons.Rounded.People),
    Settings("Setelan", Icons.Rounded.Settings)
}

@Composable
fun NafWaveApp() {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var artist by remember { mutableStateOf<String?>(null) }
    val haze = remember { HazeState() }
    val player = rememberPlayerState()
    val context = LocalContext.current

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
    var publicPlaylist by remember { mutableStateOf<PlaylistInfo?>(null) }
    var chat by remember { mutableStateOf<Person?>(null) }
    var together by remember { mutableStateOf(false) }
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
        val startedAt = System.currentTimeMillis() / 1000 - 30
        if (Social.userId != null && Settings.recordPlays) runCatching { Social.recordPlay(id, title, artist) }
        runCatching { Scrobbler.scrobble(title, artist, startedAt) }
    }
    LaunchedEffect(granted) { if (granted) songs = loadLocalSongs(context) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().hazeSource(haze).livingEdges().statusBarsPadding()) {
            AnimatedContent(
                if (tab == Tab.Home && Taste.name.isNotBlank()) "Halo, ${Taste.name}" else tab.title,
                transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 3 }).togetherWith(fadeOut(tween(120))) },
                label = "header"
            ) { Header(it) }
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (fadeIn(tween(260)) + slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it / 8 * dir })
                        .togetherWith(fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { -it / 10 * dir })
                },
                label = "tab"
            ) { t ->
                when (t) {
                    Tab.Home -> HomeScreen(player)
                    Tab.Library -> LibraryScreen(player, songs, granted, request)
                    Tab.Search -> SearchScreen(search, player)
                    Tab.Friends -> FriendsScreen(onChat = { chat = it }, onProfile = { profile = it }, onPlaylist = { publicPlaylist = it },
                        onTogether = { together = true }, onGroups = { groupsOpen = true })
                    Tab.Settings -> SettingsScreen()
                }
            }
        }
        publicPlaylist?.let { PublicPlaylistScreen(it, player) { publicPlaylist = null } }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (player.error) Text("Gagal memutar. Cek internet (atau setelan Wi-Fi saja) lalu tekan putar lagi.", color = Snow,
                modifier = Modifier.fillMaxWidth().liquidGlass(haze, RoundedCornerShape(20.dp)).padding(12.dp))
            val mini = player.current
            AnimatedVisibility(
                visible = mini != null,
                enter = slideInVertically(spring(.7f, 300f)) { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) { if (mini != null) MiniPlayer(mini, player, haze) { expanded = true } }
            Row(Modifier.fillMaxWidth().liquidGlass(haze, RoundedCornerShape(32.dp)).padding(8.dp)) {
                Tab.entries.forEach { t ->
                    val selected = t == tab
                    val color by animateColorAsState(if (selected) Green else Muted, tween(250), label = "navColor")
                    val bg by animateColorAsState(if (selected) Green.copy(.16f) else Green.copy(0f), tween(300), label = "navBg")
                    val lift by animateFloatAsState(if (selected) 1.18f else 1f, spring(.4f, 500f), label = "navLift")
                    Column(
                        Modifier.weight(1f).clip(CircleShape).background(bg)
                            .bounceClick { tab = t }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(t.icon, null, tint = color, modifier = Modifier.graphicsLayer { scaleX = lift; scaleY = lift })
                        Text(t.title, color = color, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
        if (Settings.fpsMeter) FpsMeter(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp))
        val cur = player.current
        AnimatedVisibility(
            visible = expanded && cur != null,
            enter = slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(250)),
            exit = slideOutVertically(tween(300)) { it } + fadeOut(tween(200))
        ) { if (cur != null) PlayerScreen(cur, player, onArtist = { artist = it }) { expanded = false } }
        artist?.let { ArtistScreen(it, player) { artist = null } }
        profile?.let { ProfileScreen(it, onPlaylist = { profile = null; publicPlaylist = it }) { profile = null } }
        chat?.let { ChatScreen(it) { chat = null } }
        AnimatedVisibility(together, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            TogetherScreen(player) { together = false }
        }
        AnimatedVisibility(groupsOpen, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            GroupsScreen { groupsOpen = false }
        }
    }
}

@Composable
private fun Header(title: String) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.logo), "NafWave", Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))
        Spacer(Modifier.width(12.dp))
        Column {
            Text("NAFWAVE", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
            Text(title, color = Green, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Cover(item: MediaItem) {
    Box(
        Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Green, Blue))),
        Alignment.Center
    ) {
        Icon(Icons.Rounded.MusicNote, null, tint = Ink)
        AsyncImage(item.mediaMetadata.artworkUri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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
    Row(
        Modifier.fillMaxWidth().bounceClick(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cover(song)
        Titles(song, Modifier.weight(1f))
    }
}

@Composable
private fun MiniPlayer(item: MediaItem, player: PlayerState, haze: HazeState, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().liquidGlass(haze, RoundedCornerShape(28.dp))
            .bounceClick(onClick = onOpen).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cover(item)
        Titles(item, Modifier.weight(1f))
        IconButton(onClick = player::toggle) {
            Icon(if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda", tint = Snow)
        }
        IconButton(onClick = player::next) { Icon(Icons.Rounded.SkipNext, "Berikutnya", tint = Snow) }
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
