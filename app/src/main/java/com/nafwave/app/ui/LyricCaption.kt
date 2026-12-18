package com.nafwave.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import com.nafwave.app.playback.Downloads
import com.nafwave.app.playback.LyricLine
import com.nafwave.app.playback.Lyrics
import com.nafwave.app.playback.Settings

/** Tahap 1: "Lirik di atas artwork". Baris lirik yang sedang dinyanyikan tampil di atas sampul pada layar pemutar. */
@Composable
fun LyricAboveArt(item: MediaItem, duration: Long, position: () -> Long, modifier: Modifier = Modifier) {
    val lines by produceState<List<LyricLine>?>(null, item.mediaId, duration > 0) {
        value = Downloads.lyrics(item.mediaId) ?: if (duration <= 0) null else try {
            Lyrics.load(item.mediaMetadata.title?.toString().orEmpty(), item.mediaMetadata.artist?.toString().orEmpty(), duration)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
    }
    val list = lines?.filter { it.timeMs >= 0 } ?: return
    if (list.isEmpty()) return
    val current by remember(list) {
        derivedStateOf {
            val i = list.indexOfLast { it.timeMs <= position() + Settings.lyricOffset }
            if (i >= 0) list[i].text else ""
        }
    }
    Box(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        AnimatedContent(current, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "lyricAbove") { t ->
            Text(
                t.ifBlank { "♪" }, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
