package com.nafwave.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nafwave.app.playback.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Foto dan bio milik sendiri. Disimpan di HP ini saja, tidak diunggah. */
object MyProfile {
    var photo by mutableStateOf<File?>(null)
        private set
    var bio by mutableStateOf("")
        private set
    /** Gaya halaman profil: 0 TikTok, 1 YouTube, 2 Spotify. Disimpan di HP ini. */
    var style by mutableIntStateOf(0)
        private set
    private var loaded = false

    private fun prefs(context: Context) = context.getSharedPreferences("profile", Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        bio = prefs(context).getString("bio", "").orEmpty()
        style = prefs(context).getInt("style", 0).coerceIn(0, 2)
        photo = prefs(context).getString("photo", null)?.let { File(context.filesDir, it) }?.takeIf { it.exists() }
    }

    fun cycleStyle(context: Context) {
        style = (style + 1) % 3
        prefs(context).edit().putInt("style", style).apply()
    }

    fun saveBio(context: Context, value: String) {
        bio = value
        prefs(context).edit().putString("bio", value).apply()
    }

    suspend fun savePhoto(context: Context, uri: Uri) {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                val target = File(context.filesDir, "avatar_${System.currentTimeMillis()}")
                context.contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
                target
            }.getOrNull()
        } ?: return
        photo?.delete()
        photo = file
        prefs(context).edit().putString("photo", file.name).apply()
    }
}

@Composable
fun MyAvatar(name: String, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { MyProfile.load(context) }
    Box(modifier.size(size).clip(CircleShape)) {
        Avatar(name.ifBlank { "N" }, size)
        MyProfile.photo?.let { AsyncImage(it, "Foto profil", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

private enum class ProfileTab(val title: String) { OVERVIEW("Ringkasan"), PLAYLIST("Playlist"), LIKED("Disukai"), BADGE("Badge"), RECAP("Recap") }

@Composable
fun ProfileScreen(
    person: Person, player: PlayerState,
    onPlaylist: (PlaylistInfo) -> Unit, onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    val mine = person.id.isEmpty() || person.id == Social.userId
    val name = if (mine) Taste.name.ifBlank { "Pengguna NafWave" } else person.name
    var stats by remember { mutableStateOf<Stats?>(null) }
    var progress by remember { mutableStateOf<Progress?>(null) }
    var shared by remember { mutableStateOf<List<PlaylistInfo>>(emptyList()) }
    var editing by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(if (mine) ProfileTab.OVERVIEW else ProfileTab.PLAYLIST) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { MyProfile.savePhoto(context, uri) }
    }
    LaunchedEffect(Unit) { MyProfile.load(context) }
    LaunchedEffect(person.id, Social.userId) {
        val id = if (mine) Social.userId else person.id
        if (id != null) task.run { stats = Social.stats(id); progress = Social.progress(id); shared = Social.publicPlaylists(id) }
    }

    Column(
        Modifier.fillMaxSize().livingEdges().driftingDots().pointerInput(Unit) { detectTapGestures {} }
            .statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())
    ) {
        val handle = "@" + name.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "nafwave" }
        val playList = if (mine) Library.history.ifEmpty { Library.favorites } else emptyList()
        val header = PH(
            name = name, handle = handle, bio = if (mine) MyProfile.bio else "", mine = mine, stats = stats, editing = editing,
            avatar = { size -> if (mine) MyAvatar(name, size) else Avatar(name, size) },
            onClose = onClose, onPhoto = { pick.launch("image/*") }, onEdit = { editing = !editing },
            onShare = {
                val text = "Cari aku di NafWave: $name"
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Bagikan profil"))
            },
            onPlay = if (playList.isNotEmpty()) ({ player.play(playList, 0) }) else null
        )
        when (MyProfile.style) {
            1 -> YouTubeHeader(header)
            2 -> SpotifyHeader(header)
            else -> TikTokHeader(header)
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (mine && editing) {
                var newName by remember { mutableStateOf(Taste.name) }
                var bio by remember { mutableStateOf(MyProfile.bio) }
                GlassField(newName, { newName = it.take(30) }, "Nama", Modifier.fillMaxWidth())
                GlassField(bio, { bio = it.take(100) }, "Bio", Modifier.fillMaxWidth())
                NafButton("Simpan", enabled = newName.isNotBlank() && !task.busy) {
                    val value = newName.trim()
                    MyProfile.saveBio(context, bio.trim())
                    Taste.save(value, Taste.genres, Taste.artists)
                    if (Social.userId != null) task.run { Social.updateName(value) }
                    editing = false
                }
            }
            task.message?.let { Text(it, color = Green) }

            val tabs = if (mine) ProfileTab.entries else listOf(ProfileTab.PLAYLIST, ProfileTab.BADGE)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabs.forEach { t -> NafTab(t.title, tab == t, Green) { tab = t } }
            }
            AnimatedContent(tab, label = "profileTab") { shown ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (shown) {
                        ProfileTab.OVERVIEW -> Overview(player, stats?.streak ?: 0)
                        ProfileTab.PLAYLIST -> {
                            if (mine) Library.playlists.forEach { (title, songs) ->
                                SongLine(title, "${songs.size} lagu di HP ini") { if (songs.isNotEmpty()) player.play(songs, 0) }
                            }
                            if (shared.isNotEmpty()) PublicPlaylistRows(shared, onPlaylist)
                            if (shared.isEmpty() && (!mine || Library.playlists.isEmpty())) NafHint("Belum ada playlist.")
                        }
                        ProfileTab.LIKED -> {
                            val liked = Library.favorites
                            if (liked.isEmpty()) NafHint("Belum ada lagu yang disukai.")
                            liked.take(30).forEachIndexed { i, song -> SongRow(song) { player.play(liked, i) } }
                        }
                        ProfileTab.BADGE -> {
                            val s = stats
                            val p = progress
                            if (s != null && p != null) BadgeList(s, p) else NafHint("Badge muncul setelah terhubung ke server.")
                        }
                        ProfileTab.RECAP ->
                            if (Social.userId != null) RecapSection() else NafHint("Recap muncul setelah terhubung ke server.")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Number(value: Int?, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value?.toString() ?: "-", color = Snow, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun SongLine(title: String, sub: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().jelly(20.dp, onClick = onClick).nafPanel(20.dp, Violet, .55f).padding(14.dp)
    ) {
        Text(title, color = Snow, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun Overview(player: PlayerState, streak: Int) {
    val history = Library.history
    val artists = remember(history) {
        history.mapNotNull { it.mediaMetadata.artist?.toString()?.takeIf { a -> a.isNotBlank() } }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        StreakCard(streak)
        player.current?.let { song ->
            NafSection("Sedang didengar")
            SongRow(song) { player.play(listOf(song), 0) }
        }
        if (artists.isNotEmpty()) {
            NafSection("Artis teratas")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(artists.size) { i ->
                    Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ArtistAvatar(artists[i].key, 68.dp)
                        Text(artists[i].key, color = Snow, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        if (history.isNotEmpty()) {
            NafSection("Baru diputar")
            history.take(5).forEachIndexed { i, s -> SongRow(s) { player.play(history, i) } }
        } else NafHint("Putar beberapa lagu, ringkasan seleramu muncul di sini.")
    }
}


/** Data yang dibutuhkan ketiga gaya header profil. */
private class PH(
    val name: String, val handle: String, val bio: String, val mine: Boolean, val stats: Stats?, val editing: Boolean,
    val avatar: @Composable (Dp) -> Unit, val onClose: () -> Unit, val onPhoto: () -> Unit,
    val onEdit: () -> Unit, val onShare: () -> Unit, val onPlay: (() -> Unit)?
)

private val profileStyles = listOf("TikTok", "YouTube", "Spotify")

/** Chip kecil di pojok kanan atas: ketuk untuk ganti gaya profil. */
@Composable
private fun StyleChip(modifier: Modifier) {
    val context = LocalContext.current
    Text(
        "Gaya: ${profileStyles[MyProfile.style % profileStyles.size]}", color = Snow, fontSize = 11.sp,
        modifier = modifier.clip(CircleShape).background(Color.Black.copy(.35f))
            .clickable { MyProfile.cycleStyle(context) }.padding(horizontal = 12.dp, vertical = 5.dp)
    )
}

@Composable
private fun InfoChip(text: String) {
    Text(
        text, color = Snow, fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(.08f)).padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

/** Gaya TikTok: avatar bercincin di tengah, deretan angka besar, tombol di bawahnya. */
@Composable
private fun TikTokHeader(h: PH) {
    Box(
        Modifier.fillMaxWidth().height(200.dp).drawBehind {
            drawRect(Brush.verticalGradient(listOf(Green.copy(.26f), Blue.copy(.14f), Color.Transparent)))
            val c = Offset(size.width * .85f, size.height * .15f)
            drawCircle(Brush.radialGradient(listOf(Violet.copy(.26f), Color.Transparent), c, size.width * .6f), size.width * .6f, c)
        }
    ) {
        Box(Modifier.padding(start = 20.dp, top = 8.dp)) { GlassBackButton(h.onClose) }
        StyleChip(Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 16.dp))
        val ring = Modifier.align(Alignment.BottomCenter).clip(CircleShape)
            .background(Brush.sweepGradient(listOf(Green, Blue, Violet, Green))).padding(3.dp)
            .clip(CircleShape).background(Ink).padding(3.dp)
        Box(if (h.mine) ring.clickable { h.onPhoto() } else ring) { h.avatar(112.dp) }
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(h.name, color = Snow, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(h.handle, color = Muted, fontSize = 13.sp)
        if (h.bio.isNotBlank()) Text(h.bio, color = Snow.copy(.85f), fontSize = 14.sp)
        NafStatStrip(listOf(
            (h.stats?.friends?.toString() ?: "-") to "Teman",
            (h.stats?.plays?.toString() ?: "-") to "Diputar",
            (h.stats?.ratings?.toString() ?: "-") to "Rating",
            (h.stats?.streak?.toString() ?: "-") to "Streak"
        ))
        if (h.mine) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NafButton(if (h.editing) "Tutup" else "Edit profil", primary = true) { h.onEdit() }
            NafButton("Ganti foto") { h.onPhoto() }
            NafButton("Bagikan") { h.onShare() }
        }
    }
}

/** Gaya YouTube: banner lebar, avatar di kiri dengan nama dan ringkasan satu baris, tombol selebar layar. */
@Composable
private fun YouTubeHeader(h: PH) {
    val photo = if (h.mine) MyProfile.photo else null
    Box(
        Modifier.fillMaxWidth().height(140.dp)
            .drawBehind { drawRect(Brush.linearGradient(listOf(Blue.copy(.35f), Violet.copy(.30f), Green.copy(.22f)))) }
    ) {
        if (photo != null) AsyncImage(
            model = photo, contentDescription = null, modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop, alpha = .55f
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Ink.copy(.85f)))))
        Box(Modifier.padding(start = 20.dp, top = 8.dp)) { GlassBackButton(h.onClose) }
        StyleChip(Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 16.dp))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(84.dp).clip(CircleShape).then(if (h.mine) Modifier.clickable { h.onPhoto() } else Modifier)) { h.avatar(84.dp) }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(h.name, color = Snow, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${h.handle} · ${h.stats?.friends ?: "-"} teman · ${h.stats?.plays ?: "-"} diputar", color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (h.bio.isNotBlank()) Text(h.bio, color = Snow.copy(.85f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    if (h.mine) Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        NafButton(if (h.editing) "Tutup" else "Edit profil", Modifier.weight(1f), primary = true) { h.onEdit() }
        NafButton("Bagikan", Modifier.weight(1f)) { h.onShare() }
    }
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InfoChip("${h.stats?.streak ?: "-"} hari streak")
        InfoChip("${h.stats?.ratings ?: "-"} rating")
        InfoChip("${h.stats?.songs ?: "-"} lagu")
    }
}

/** Gaya Spotify: latar gradien besar (warna dari nama), avatar dan nama besar rata kiri, tombol putar hijau bulat. */
@Composable
private fun SpotifyHeader(h: PH) {
    val tint = Color(android.graphics.Color.HSVToColor(floatArrayOf(Math.floorMod(h.name.hashCode(), 360).toFloat(), .55f, .55f)))
    Box(
        Modifier.fillMaxWidth().height(290.dp)
            .drawBehind { drawRect(Brush.verticalGradient(listOf(tint.copy(.95f), tint.copy(.4f), Color.Transparent))) }
    ) {
        Box(Modifier.padding(start = 20.dp, top = 8.dp)) { GlassBackButton(h.onClose) }
        StyleChip(Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 16.dp))
        Row(Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp), verticalAlignment = Alignment.Bottom) {
            Box(
                Modifier.size(128.dp).shadow(16.dp, CircleShape).clip(CircleShape)
                    .then(if (h.mine) Modifier.clickable { h.onPhoto() } else Modifier)
            ) { h.avatar(128.dp) }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Profil", color = Snow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(h.name, color = Snow, fontSize = 30.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${h.stats?.friends ?: "-"} teman · ${h.stats?.plays ?: "-"} diputar", color = Muted, fontSize = 13.sp)
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        h.onPlay?.let { play ->
            Box(Modifier.size(54.dp).clip(CircleShape).background(Green).clickable { play() }, Alignment.Center) {
                Icon(NafIcons.PlayArrow, "Putar", Modifier.size(30.dp), tint = Ink)
            }
        }
        if (h.mine) {
            NafButton(if (h.editing) "Tutup" else "Edit profil", primary = true) { h.onEdit() }
            NafButton("Bagikan") { h.onShare() }
        }
        Text(h.handle, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (h.bio.isNotBlank()) Text(h.bio, color = Snow.copy(.85f), fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}
