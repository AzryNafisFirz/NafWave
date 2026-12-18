package com.nafwave.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.widget.Toast
import java.io.ByteArrayInputStream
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
                val target = File(context.filesDir, "avatar_${System.currentTimeMillis()}.jpg")
                val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                // Kecilkan (maks 768 px), luruskan arah EXIF, simpan JPEG: foto 12 MP tidak perlu disimpan utuh untuk avatar.
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }
                var sample = 1
                while (bounds.outWidth / sample > 1536 || bounds.outHeight / sample > 1536) sample *= 2
                var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })!!
                val turn = when (runCatching { ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
                val k = 768f / maxOf(bmp.width, bmp.height).coerceAtLeast(1)
                val m = Matrix().apply { if (turn != 0f) postRotate(turn); if (k < 1f) postScale(k, k) }
                if (turn != 0f || k < 1f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                target.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                target
            }.getOrNull()
        } ?: return
        val old = photo
        photo = file
        if (old != file) old?.delete()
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

/** Angka ringkas: 950, 1,2 rb, 3,4 jt. Null (belum termuat) tampil "-". */
private fun compact(n: Int?): String = when {
    n == null -> "-"
    n < 1000 -> n.toString()
    n < 1_000_000 -> "%.1f".format(java.util.Locale("id"), n / 1000f).removeSuffix(",0") + " rb"
    else -> "%.1f".format(java.util.Locale("id"), n / 1_000_000f).removeSuffix(",0") + " jt"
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
    var reload by remember { mutableIntStateOf(0) }
    var tab by remember { mutableStateOf(if (mine) ProfileTab.OVERVIEW else ProfileTab.PLAYLIST) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { MyProfile.savePhoto(context, uri) }
    }
    LaunchedEffect(Unit) { MyProfile.load(context) }
    LaunchedEffect(person.id, Social.userId, reload) {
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
                val text = "$name ($handle) di NafWave: ${stats?.plays ?: Library.history.size} lagu diputar" + (stats?.streak?.takeIf { it > 0 }?.let { ", streak $it hari" } ?: "") + ". Yuk dengar musik bareng di NafWave!"
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), com.nafwave.app.playback.Tr.t("Bagikan profil")))
            },
            onPlay = if (playList.isNotEmpty()) ({ player.play(playList, 0) }) else null,
            local = listOf(compact(Library.favorites.size) to "Favorit", compact(Library.playlists.size) to "Playlist", compact(Library.history.size) to "Riwayat")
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
            AnimatedVisibility(mine && editing) {
                var newName by remember { mutableStateOf(Taste.name) }
                var bio by remember { mutableStateOf(MyProfile.bio) }
                val count = @Composable { n: Int, max: Int ->
                    androidx.compose.material3.Text("$n/$max", color = if (n >= max) Amber else Muted, fontSize = 11.sp, modifier = Modifier.padding(end = 12.dp))
                }
                Column(Modifier.fillMaxWidth().nafPanel(24.dp, Green, .6f).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NafSection("Edit profil")
                    GlassField(newName, { newName = it.take(30) }, "Nama", Modifier.fillMaxWidth(), trailing = { count(newName.length, 30) })
                    GlassField(bio, { bio = it.take(100) }, "Bio", Modifier.fillMaxWidth(), singleLine = false, maxLines = 3, trailing = { count(bio.length, 100) })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NafButton("Batal", Modifier.weight(1f)) { editing = false }
                        NafButton("Simpan", Modifier.weight(1f), primary = true, enabled = newName.isNotBlank() && !task.busy) {
                            val value = newName.trim()
                            MyProfile.saveBio(context, bio.trim())
                            Taste.save(value, Taste.genres, Taste.artists)
                            if (Social.userId != null) task.run { Social.updateName(value) }
                            Toast.makeText(context, com.nafwave.app.playback.Tr.t("Profil disimpan"), Toast.LENGTH_SHORT).show()
                            editing = false
                        }
                    }
                }
            }
            if (task.message != null && stats == null && Social.userId != null) NafErrorState(task.message.orEmpty(), { reload++ })
            else task.message?.let { Text(it, color = Green) }
            if (mine && Social.userId == null) NafHint("Masuk akun NafWave untuk melihat statistik, teman, dan badge. Angka di atas dari data di HP ini.")

            val tabs = if (mine) ProfileTab.entries else listOf(ProfileTab.PLAYLIST, ProfileTab.BADGE)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabs.forEach { t ->
                    val n = if (!mine) 0 else when (t) { ProfileTab.PLAYLIST -> Library.playlists.size; ProfileTab.LIKED -> Library.favorites.size; else -> 0 }
                    NafTab(if (n > 0) com.nafwave.app.playback.Tr.t(t.title) + " · $n" else t.title, tab == t, Green) { tab = t }
                }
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
                            if (shared.isEmpty() && (!mine || Library.playlists.isEmpty())) NafEmptyState("Belum ada playlist. Buat playlist di Koleksi, lalu muncul di sini.", icon = NafIcons.QueueMusic)
                        }
                        ProfileTab.LIKED -> {
                            val liked = Library.favorites
                            var allLiked by remember { mutableStateOf(false) }
                            if (liked.isEmpty()) NafEmptyState("Belum ada lagu yang disukai. Ketuk hati di pemutar untuk menyimpannya.", icon = NafIcons.Favorite)
                            (if (allLiked) liked else liked.take(30)).forEachIndexed { i, song -> SongRow(song) { player.play(liked, i) } }
                            if (!allLiked && liked.size > 30) NafButton("Tampilkan semua (${liked.size})", Modifier.fillMaxWidth()) { allLiked = true }
                        }
                        ProfileTab.BADGE -> {
                            val s = stats
                            val p = progress
                            if (s != null && p != null) BadgeList(s, p) else NafEmptyState("Badge muncul setelah terhubung ke server.", icon = NafIcons.EmojiEvents)
                        }
                        ProfileTab.RECAP ->
                            if (Social.userId != null) RecapSection() else NafEmptyState("Recap muncul setelah terhubung ke server.", icon = NafIcons.History)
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
            NafSection(if (player.playing) "Sedang didengar" else "Terakhir diputar")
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


/** Avatar; milikku diberi pita "ganti foto" di bawah supaya jelas bisa diketuk. */
@Composable
private fun AvatarEditable(h: PH, size: Dp) {
    Box(Modifier.size(size)) {
        h.avatar(size)
        if (h.mine) Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(size * .26f).background(Color.Black.copy(.48f)),
            Alignment.Center
        ) { Icon(NafIcons.Add, "Ganti foto", Modifier.size(size * .15f), tint = Snow) }
    }
}

/** Data yang dibutuhkan ketiga gaya header profil. */
private class PH(
    val name: String, val handle: String, val bio: String, val mine: Boolean, val stats: Stats?, val editing: Boolean,
    val avatar: @Composable (Dp) -> Unit, val onClose: () -> Unit, val onPhoto: () -> Unit,
    val onEdit: () -> Unit, val onShare: () -> Unit, val onPlay: (() -> Unit)?,
    val local: List<Pair<String, String>>
)

private val profileStyles = listOf("TikTok", "YouTube", "Spotify")

/** Chip kecil di pojok kanan atas: ketuk untuk ganti gaya profil. */
@Composable
private fun StyleChip(modifier: Modifier) {
    val context = LocalContext.current
    Text(
        "Gaya: ${profileStyles[MyProfile.style % profileStyles.size]}", color = Snow, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = modifier.clip(CircleShape).background(Color.Black.copy(.40f))
            .clickable { MyProfile.cycleStyle(context) }.padding(horizontal = 14.dp, vertical = 9.dp)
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
        Box(if (h.mine) ring.clickable { h.onPhoto() } else ring) { AvatarEditable(h, 112.dp) }
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(h.name, color = Snow, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(h.handle, color = Muted, fontSize = 13.sp)
        if (h.bio.isNotBlank()) Text(h.bio, color = Snow.copy(.85f), fontSize = 14.sp)
        NafStatStrip(listOf(
            compact(h.stats?.friends) to "Teman",
            compact(h.stats?.plays) to "Diputar",
            compact(h.stats?.ratings) to "Rating",
            compact(h.stats?.streak) to "Streak"
        ).let { if (h.stats == null && h.mine) h.local else it })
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
        Box(Modifier.size(84.dp).clip(CircleShape).then(if (h.mine) Modifier.clickable { h.onPhoto() } else Modifier)) { AvatarEditable(h, 84.dp) }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(h.name, color = Snow, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${h.handle} · ${compact(h.stats?.friends)} teman · ${compact(h.stats?.plays)} diputar", color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        InfoChip("${compact(h.stats?.streak)} hari streak")
        InfoChip("${compact(h.stats?.ratings)} rating")
        InfoChip("${compact(h.stats?.songs)} lagu")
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
            ) { AvatarEditable(h, 128.dp) }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Profil", color = Snow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(h.name, color = Snow, fontSize = 30.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${compact(h.stats?.friends)} teman · ${compact(h.stats?.plays)} diputar", color = Muted, fontSize = 13.sp)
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
