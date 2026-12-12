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
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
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

    var recognizing by remember { mutableStateOf(false) }
    if (recognizing) RecognizeDialog(player) { recognizing = false }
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
            IconButton(onClick = { recognizing = true }) { Icon(Icons.Rounded.Mic, "Kenali lagu", tint = Snow) }
            FilledIconButton(onClick = { search() }) { Icon(Icons.Rounded.Search, "Cari") }
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 200.dp)) {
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
