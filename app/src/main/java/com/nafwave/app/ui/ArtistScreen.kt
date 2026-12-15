package com.nafwave.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import coil.compose.AsyncImage
import com.nafwave.app.playback.Album
import com.nafwave.app.playback.Social
import androidx.compose.foundation.lazy.itemsIndexed
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.YouTube

/** Halaman artis: lagu populer, album, serta rating dan ulasan untuk artis itu. */
@Composable
fun ArtistScreen(rawName: String, player: PlayerState, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val name = rawName.removeSuffix(" - Topic").trim().ifBlank { rawName }
    var tab by remember(name) { mutableIntStateOf(0) }
    var songs by remember(name) { mutableStateOf<List<MediaItem>?>(null) }
    var albums by remember(name) { mutableStateOf<List<Album>?>(null) }
    var album by remember { mutableStateOf<Album?>(null) }
    var listeners by remember(name) { mutableStateOf<Social.Listeners?>(null) }
    var counts by remember(name) { mutableStateOf<Map<String, Social.Listeners>>(emptyMap()) }
    var bio by remember(name) { mutableStateOf<String?>(null) }
    var fullBio by remember(name) { mutableStateOf(false) }
    LaunchedEffect(name) { bio = YouTube.artistBio(name) }
    LaunchedEffect(name, Social.userId) {
        if (Social.userId != null) listeners = runCatching { Social.artistListeners(name) }.getOrNull()
    }
    LaunchedEffect(songs, Social.userId) {
        val ids = songs?.take(15)?.map { it.mediaId } ?: return@LaunchedEffect
        if (Social.userId != null) counts = runCatching { Social.songListeners(ids) }.getOrDefault(emptyMap())
    }
    LaunchedEffect(name) { songs = runCatching { YouTube.search(name) }.getOrDefault(emptyList()) }
    LaunchedEffect(name) { albums = runCatching { YouTube.albums(name) }.getOrDefault(emptyList()) }

    Column(
        Modifier.fillMaxSize().background(Ink).pointerInput(Unit) { detectTapGestures {} }
            .statusBarsPadding().padding(horizontal = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(NafIcons.ArrowBack, "Kembali", tint = Snow) }
            Text("Artis", color = Muted, fontSize = 13.sp, letterSpacing = 2.sp)
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SpinningRing { ArtistAvatar(name, 88.dp) }
            Text(name, color = Snow, fontSize = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp))
            listeners?.let { Text(it.label, color = Muted, fontSize = 13.sp) }
            bio?.let {
                Text(it, color = Muted, fontSize = 13.sp, maxLines = if (fullBio) 8 else 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp).clickable { fullBio = !fullBio })
            }
            val list = songs.orEmpty()
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton("Putar", accent = Lime, enabled = list.isNotEmpty()) { player.play(list, 0) }
                GlassButton("Acak", accent = Blue, enabled = list.isNotEmpty()) { player.play(list.shuffled(), 0) }
            }
        }
        TabRow(tab, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
            listOf("Lagu", "Album", "Rating dan ulasan").forEachIndexed { i, label ->
                Tab(tab == i, { tab = i }, text = { Text(label, maxLines = 1) })
            }
        }
        when (tab) {
            0 -> Loadable(songs) { list ->
                LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 200.dp)) {
                    // Yang paling banyak didengar di NafWave di atas; sisanya tetap urutan YouTube Music.
                    val popular = list.take(15).sortedByDescending { counts[it.mediaId]?.total ?: 0 }
                    if (popular.isEmpty()) item { Text("Tidak ada lagu. Cek internet.", color = Muted) }
                    itemsIndexed(popular, key = { _, s -> s.mediaId }) { i, song ->
                        SongRow(song) { player.play(popular, i) }
                    }
                }
            }
            1 -> Loadable(albums) { list ->
                LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 200.dp)) {
                    if (list.isEmpty()) item { Text("Tidak ada album ditemukan.", color = Muted) }
                    items(list, key = { it.url }) { a ->
                        Row(Modifier.fillMaxWidth().clickable { album = a }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            ArtImage(a.image, null, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(a.name, color = Snow, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(a.artist, color = Muted, fontSize = 13.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
            else -> Box(Modifier.fillMaxSize().padding(top = 8.dp)) { CommentsView("artist:$name".take(250)) }
        }
    }
    album?.let { a ->
        CollectionSheet(a.name, "album:${a.url}", player, {
            runCatching { YouTube.albumSongs(a.url) }.getOrDefault(emptyList())
        }) { album = null }
    }
}

@Composable
private fun <T> Loadable(value: T?, content: @Composable (T) -> Unit) {
    if (value == null) Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) { CircularProgressIndicator(color = Lime) }
    else content(value)
}
