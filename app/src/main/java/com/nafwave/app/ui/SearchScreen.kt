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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
    Category("Pop Indonesia", Icons.Rounded.Star, Green, Blue),
    Category("Dangdut", Icons.Rounded.Celebration, Color(0xFFFFB45C), Color(0xFFFF6F7D)),
    Category("Hip Hop", Icons.Rounded.Mic, Violet, Color(0xFFFF6FB5)),
    Category("K-Pop", Icons.Rounded.Favorite, Color(0xFFFF6FB5), Color(0xFFFFB45C)),
    Category("Rock", Icons.Rounded.Bolt, Color(0xFFFF6F7D), Violet),
    Category("Santai", Icons.Rounded.Spa, Lime, Green),
    Category("Fokus Belajar", Icons.Rounded.School, Blue, Violet),
    Category("Lagu Tidur", Icons.Rounded.Bedtime, Blue, Green)
)

/** Petak kategori: muncul berurutan, ikon miring besar, membal saat ditekan. */
@Composable
private fun Categories(recent: List<String>, onPick: (String) -> Unit) {
    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        0f, 6.2831855f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "b"
    )
    LazyVerticalGrid(
        GridCells.Fixed(2), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 200.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (recent.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("Pencarian terakhir", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(recent.size) { k -> GlassChip(recent[k], false) { onPick(recent[k]) } }
                }
            }
        }
        itemsIndexed(categories) { i, c ->
            val appear = remember { Animatable(0f) }
            LaunchedEffect(Unit) { appear.animateTo(1f, tween(320, delayMillis = i * 45)) }
            Box(
                Modifier.graphicsLayer { alpha = appear.value; val k = .85f + .15f * appear.value; scaleX = k; scaleY = k }
                    .jelly(24.dp) { onPick(c.name) }.height(104.dp)
                    .glass(24.dp, glow = c.from, elevation = 10.dp)
                    .background(Brush.linearGradient(listOf(c.from.copy(.88f), c.to.copy(.88f))))
                    .dotPattern()
            ) {
                Icon(c.icon, null, Modifier.align(Alignment.TopEnd).offset(10.dp, (-6).dp).size(76.dp)
                    .graphicsLayer { rotationZ = 18f + 4f * sin(bob + i); translationY = 5.dp.toPx() * sin(bob * 1f + i * 1.3f) }, tint = Color.White.copy(.45f))
                Text(c.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(14.dp))
            }
        }
    }
}

class SearchState {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<MediaItem>>(emptyList())
    var loading by mutableStateOf(false)
    var message by mutableStateOf("Cari lagu di YouTube Music.")
    var job: Job? = null
    val recent = mutableStateListOf<String>()
}

@Composable
fun SearchScreen(state: SearchState, player: PlayerState) {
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
        state.job = scope.launch {
            try {
                state.results = YouTube.search(q)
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
            ) { Icon(Icons.Rounded.Search, "Cari", tint = Ink) }
        }
        if (state.results.isEmpty() && !state.loading && state.query.isBlank()) {
            Categories(state.recent.toList()) { state.query = it; search() }
        } else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 200.dp)) {
            item {
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PulseDot(Green, 6.dp)
                    Text("YouTube Music", fontSize = 22.sp, color = Snow, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                }
            }
            when {
                state.loading -> item { LoadingDots() }
                state.results.isEmpty() -> item { GlassCard(Modifier.fillMaxWidth(), dots = true) { Text(state.message, color = Muted) } }
                else -> itemsIndexed(state.results, key = { _, s -> s.mediaId }) { i, song ->
                    SongRow(song) { player.play(state.results, i) }
                }
            }
        }
    }
}
