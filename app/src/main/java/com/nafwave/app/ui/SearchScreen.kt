package com.nafwave.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.core.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.focus.onFocusChanged
import kotlin.math.sin
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.YouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private class Category(val name: String, val icon: ImageVector, val from: Color, val to: Color)

private val categories = listOf(
    Category("Pop Indonesia", NafIcons.Star, Green, Blue),
    Category("Dangdut", NafIcons.Celebration, Color(0xFFE0B070), Color(0xFFDB7F8F)),
    Category("Hip Hop", NafIcons.Mic, Violet, Color(0xFFD683AE)),
    Category("K-Pop", NafIcons.Favorite, Color(0xFFD683AE), Color(0xFFE0B070)),
    Category("Rock", NafIcons.Bolt, Color(0xFFDB7F8F), Violet),
    Category("Santai", NafIcons.Spa, Lime, Green),
    Category("Fokus Belajar", NafIcons.School, Blue, Violet),
    Category("Lagu Tidur", NafIcons.Bedtime, Blue, Green),
    Category("Indie", NafIcons.Star, Sky, Violet),
    Category("Akustik", NafIcons.Spa, Amber, Lime),
    Category("Galau", NafIcons.Bedtime, Violet, Coral),
    Category("Olahraga", NafIcons.Bolt, Coral, Amber)
)

/** Petak kategori: muncul berurutan, ikon miring besar, membal saat ditekan. */
@Composable
private fun Categories(recent: List<String>, onPick: (String) -> Unit) {
    LazyVerticalGrid(
        GridCells.Fixed(2), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 200.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (recent.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("Pencarian terakhir", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(recent.size) { k -> GlassChip(recent[k], false) { onPick(recent[k]) } }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Jelajahi semua", color = Snow, fontSize = 20.sp, fontFamily = Display, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        }
        itemsIndexed(categories) { i, c ->
            val appear = remember { Animatable(0f) }
            LaunchedEffect(Unit) { appear.animateTo(1f, tween(320, delayMillis = i * 45)) }
            Box(
                Modifier.graphicsLayer { alpha = appear.value; val k = .85f + .15f * appear.value; scaleX = k; scaleY = k }
                    .jelly(24.dp) { onPick(c.name) }.height(104.dp)
                    .glass(24.dp, elevation = 4.dp)
                    .background(Brush.linearGradient(listOf(c.from.copy(.16f), c.to.copy(.05f))))
                    .dotPattern()
            ) {
                Icon(c.icon, null, Modifier.align(Alignment.TopEnd).offset(10.dp, (-6).dp).size(60.dp)
                    .graphicsLayer { rotationZ = 14f }, tint = c.from.copy(.30f))
                Text(c.name, color = Snow, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(14.dp))
            }
        }
    }
}

class SearchState {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<MediaItem>>(emptyList())
    var artists by mutableStateOf<List<com.nafwave.app.playback.ArtistHit>>(emptyList())
    var loading by mutableStateOf(false)
    var message by mutableStateOf("Cari lagu di YouTube Music.")
    var job: Job? = null
    val recent = mutableStateListOf<String>()
}

@Composable
fun SearchScreen(state: SearchState, player: PlayerState, onArtist: (String) -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    // Pencarian yang terpotong karena pindah tab tidak boleh meninggalkan spinner.
    DisposableEffect(Unit) { onDispose { state.job?.cancel(); state.loading = false } }

    fun search() {
        val q = state.query.trim()
        if (q.isEmpty()) return
        focus.clearFocus()
        state.recent.remove(q); state.recent.add(0, q)
        while (state.recent.size > 8) state.recent.removeAt(state.recent.size - 1)
        state.job?.cancel()
        state.loading = true
        state.results = emptyList()
        state.artists = emptyList()
        state.job = scope.launch {
            try {
                val artistJob = launch { state.artists = runCatching { YouTube.searchArtists(q) }.getOrDefault(emptyList()) }
                state.results = YouTube.search(q)
                artistJob.join()
                state.message = "Tidak ada hasil."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.message = "Pencarian gagal. Cek internet lalu coba lagi."
            }
            state.loading = false
        }
    }

    var focused by remember { mutableStateOf(false) }
    val glowColor by animateColorAsState(if (focused) Green else Color.Black, tween(300), label = "searchGlow")
    Column {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()
                .glass(32.dp, glow = glowColor, elevation = if (focused) 14.dp else 8.dp, sheen = false).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = state.query,
                onValueChange = { state.query = it },
                placeholder = { Text("Judul atau artis", color = Muted) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused }
            )
            Box(
                Modifier.size(48.dp).jelly(24.dp) { search() }.clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Green, Blue))),
                Alignment.Center
            ) { Icon(NafIcons.Search, "Cari", tint = Ink) }
        }
        if (state.results.isEmpty() && !state.loading && state.query.isBlank()) {
            Categories(state.recent.toList()) { state.query = it; search() }
        } else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 200.dp)) {
            item {
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PulseDot(Green, 6.dp)
                    Text("YouTube Music", fontSize = 22.sp, fontFamily = Display, color = Snow, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                }
            }
            when {
                state.loading -> item { LoadingDots() }
                state.results.isEmpty() -> item { GlassCard(Modifier.fillMaxWidth(), dots = true) { Text(state.message, color = Muted) } }
                else -> {
                    val top = state.results.first()
                    item(key = "top-result") {
                        Text("Hasil teratas", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                        Row(
                            Modifier.fillMaxWidth().jelly(24.dp) { player.play(state.results, 0) }
                                .glass(24.dp, glow = Green, elevation = 8.dp, sheen = false)
                                .background(Brush.linearGradient(listOf(Green.copy(.22f), Blue.copy(.10f)))).padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtImage(top.mediaMetadata.artworkUri, null, Modifier.size(88.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text(top.mediaMetadata.title?.toString().orEmpty(), color = Snow, fontSize = 19.sp, fontFamily = Display, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                                Text(top.mediaMetadata.artist?.toString().orEmpty(), color = Muted, fontSize = 14.sp, maxLines = 1)
                                RowListeners(top.mediaId)
                            }
                            Box(Modifier.size(46.dp).clip(CircleShape).background(Green), Alignment.Center) { Icon(NafIcons.PlayArrow, "Putar", tint = Ink) }
                        }
                    }
                    if (state.artists.isNotEmpty()) item(key = "artists") {
                        Text("Artis", color = Snow, fontSize = 18.sp, fontFamily = Display, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                            items(state.artists.size) { k ->
                                val hit = state.artists[k]
                                Column(Modifier.width(88.dp).jelly(16.dp) { onArtist(hit.name) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(78.dp).clip(CircleShape)) {
                                        Avatar(hit.name, 78.dp)
                                        hit.image?.let { ArtImage(it, hit.name, Modifier.fillMaxSize()) }
                                    }
                                    Text(hit.name, color = Snow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                                    if (hit.subscribers > 0) Text("${compact(hit.subscribers)} subscriber", color = Muted, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                    item(key = "songs-title") {
                        Text("Lagu", color = Snow, fontSize = 18.sp, fontFamily = Display, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    }
                    itemsIndexed(state.results.drop(1), key = { _, s -> s.mediaId }) { i, song ->
                        SongRow(song) { player.play(state.results, i + 1) }
                    }
                }
            }
        }
    }
}
