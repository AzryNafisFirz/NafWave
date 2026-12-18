package com.nafwave.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Album
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.Podcasts
import com.nafwave.app.playback.YouTube

/** Koleksi > Podcast: cari podcast, ikuti, dan putar episodenya. */
@Composable
fun PodcastScreen(player: PlayerState) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { Podcasts.init(ctx) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Album>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Album?>(null) }

    LaunchedEffect(query) {
        if (query.isBlank()) { results = null; return@LaunchedEffect }
        kotlinx.coroutines.delay(500)
        loading = true
        results = runCatching { YouTube.podcasts(query) }.getOrDefault(emptyList())
        loading = false
    }

    val shown = results ?: Podcasts.followed
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 200.dp)) {
        item { GlassField(query, { query = it }, "Cari podcast", lite = true, modifier = Modifier.padding(top = 8.dp)) }
        item {
            Text(if (results == null) "Podcast yang kamu ikuti" else "Hasil pencarian", color = Snow, fontSize = 18.sp, modifier = Modifier.padding(vertical = 12.dp))
        }
        if (loading) item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator(color = Green) } }
        if (!loading && shown.isEmpty()) item {
            NafEmptyState(if (results == null) "Belum ada podcast yang diikuti. Cari di atas, lalu buka dan ketuk Ikuti." else "Tidak ada podcast ditemukan.", icon = NafIcons.Mic)
        }
        items(shown, key = { it.url }) { p ->
            Row(Modifier.fillMaxWidth().clickable { open = p }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtImage(p.image, null, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(p.name, color = Snow, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(p.artist, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                NafTab(if (Podcasts.isFollowed(p)) "Diikuti" else "Ikuti", Podcasts.isFollowed(p), Green) { Podcasts.toggle(p) }
            }
        }
    }
    open?.let { p ->
        CollectionSheet(p.name, "podcast:${p.url}", player, {
            runCatching { YouTube.albumSongs(p.url) }.getOrDefault(emptyList())
        }) { open = null }
    }
}
