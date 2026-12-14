package com.nafwave.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.animation.core.Animatable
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
private fun Categories(onPick: (String) -> Unit) {
    LazyVerticalGrid(
        GridCells.Fixed(2), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 200.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(categories) { i, c ->
            val appear = remember { Animatable(0f) }
            LaunchedEffect(Unit) { appear.animateTo(1f, tween(320, delayMillis = i * 45)) }
            Box(
                Modifier.graphicsLayer { alpha = appear.value; val k = .85f + .15f * appear.value; scaleX = k; scaleY = k }
                    .bounceClick { onPick(c.name) }.height(104.dp).clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(c.from, c.to)))
            ) {
                Icon(c.icon, null, Modifier.align(Alignment.TopEnd).offset(10.dp, (-6).dp).size(76.dp)
                    .graphicsLayer { rotationZ = 18f }, tint = Color.White.copy(.4f))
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

    Column {
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(CircleShape).background(Color.White.copy(alpha = .08f))
                .border(1.dp, Color.White.copy(alpha = .22f), CircleShape).padding(6.dp),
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
                modifier = Modifier.weight(1f)
            )
            FilledIconButton(onClick = { search() }) { Icon(Icons.Rounded.Search, "Cari") }
        }
        if (state.results.isEmpty() && !state.loading && state.query.isBlank()) {
            Categories { state.query = it; search() }
        } else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 200.dp)) {
            item { Text("YouTube Music", fontSize = 22.sp, color = Snow, modifier = Modifier.padding(vertical = 8.dp)) }
            when {
                state.loading -> item { CircularProgressIndicator() }
                state.results.isEmpty() -> item { Text(state.message, color = Muted) }
                else -> itemsIndexed(state.results, key = { _, s -> s.mediaId }) { i, song ->
                    SongRow(song) { player.play(state.results, i) }
                }
            }
        }
    }
}
