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
import androidx.compose.material3.Text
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
    private var loaded = false

    private fun prefs(context: Context) = context.getSharedPreferences("profile", Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        bio = prefs(context).getString("bio", "").orEmpty()
        photo = prefs(context).getString("photo", null)?.let { File(context.filesDir, it) }?.takeIf { it.exists() }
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
        // Hero aurora lembut (bukan spanduk neon): cahaya hijau-biru memudar ke latar, avatar besar di tengah.
        Box(
            Modifier.fillMaxWidth().height(200.dp).drawBehind {
                drawRect(Brush.verticalGradient(listOf(Green.copy(.26f), Blue.copy(.14f), Color.Transparent)))
                val c = Offset(size.width * .85f, size.height * .15f)
                drawCircle(Brush.radialGradient(listOf(Violet.copy(.26f), Color.Transparent), c, size.width * .6f), size.width * .6f, c)
            }
        ) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { GlassBackButton(onClose) }
            val ring = Modifier.align(Alignment.BottomCenter).clip(CircleShape)
                .background(Brush.sweepGradient(listOf(Green, Blue, Violet, Green))).padding(3.dp)
                .clip(CircleShape).background(Ink).padding(3.dp)
            Box(if (mine) ring.clickable { pick.launch("image/*") } else ring) {
                if (mine) MyAvatar(name, 112.dp) else Avatar(name, 112.dp)
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(name, color = Snow, fontSize = 24.sp, fontFamily = Display, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val handle = "@" + name.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "nafwave" }
            Text(handle, color = Muted, fontSize = 13.sp)
            if (mine && MyProfile.bio.isNotBlank()) Text(MyProfile.bio, color = Snow.copy(.85f), fontSize = 14.sp)

            // Deretan angka besar (gaya profil video pendek).
            Row(
                Modifier.fillMaxWidth().glass(24.dp, elevation = 0.dp, sheen = false).padding(vertical = 16.dp),
                Arrangement.SpaceEvenly
            ) {
                Number(stats?.friends, "Teman")
                Number(stats?.plays, "Diputar")
                Number(stats?.ratings, "Rating")
                Number(stats?.streak, "Streak")
            }
            if (mine) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(if (editing) "Tutup" else "Edit profil") { editing = !editing }
                GlassButton("Ganti foto") { pick.launch("image/*") }
                GlassButton("Bagikan") {
                    val text = "Cari aku di NafWave: $name"
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Bagikan profil"))
                }
            }
            if (mine && editing) {
                var newName by remember { mutableStateOf(Taste.name) }
                var bio by remember { mutableStateOf(MyProfile.bio) }
                GlassField(newName, { newName = it.take(30) }, "Nama", Modifier.fillMaxWidth())
                GlassField(bio, { bio = it.take(100) }, "Bio", Modifier.fillMaxWidth())
                GlassButton("Simpan", enabled = newName.isNotBlank() && !task.busy) {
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
                tabs.forEach { t -> GlassChip(t.title, tab == t, Green) { tab = t } }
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
                            if (shared.isEmpty() && (!mine || Library.playlists.isEmpty())) EmptyHint("Belum ada playlist.")
                        }
                        ProfileTab.LIKED -> {
                            val liked = Library.favorites
                            if (liked.isEmpty()) EmptyHint("Belum ada lagu yang disukai.")
                            liked.take(30).forEachIndexed { i, song -> SongRow(song) { player.play(liked, i) } }
                        }
                        ProfileTab.BADGE -> {
                            val s = stats
                            val p = progress
                            if (s != null && p != null) BadgeList(s, p) else EmptyHint("Badge muncul setelah terhubung ke server.")
                        }
                        ProfileTab.RECAP ->
                            if (Social.userId != null) RecapSection() else EmptyHint("Recap muncul setelah terhubung ke server.")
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
        Text(value?.toString() ?: "-", color = Snow, fontSize = 20.sp, fontFamily = Display, fontWeight = FontWeight.Bold)
        Text(label, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun SongLine(title: String, sub: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().jelly(18.dp, onClick = onClick).glass(18.dp, elevation = 0.dp, sheen = false)
            .padding(14.dp)
    ) {
        Text(title, color = Snow, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            GlassSectionTitle("Sedang didengar")
            SongRow(song) { player.play(listOf(song), 0) }
        }
        if (artists.isNotEmpty()) {
            GlassSectionTitle("Artis teratas")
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
            GlassSectionTitle("Baru diputar")
            history.take(5).forEachIndexed { i, s -> SongRow(s) { player.play(history, i) } }
        } else EmptyHint("Putar beberapa lagu, ringkasan seleramu muncul di sini.")
    }
}
