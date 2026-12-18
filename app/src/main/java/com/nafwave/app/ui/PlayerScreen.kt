package com.nafwave.app.ui

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.nafwave.app.playback.Blocklist
import com.nafwave.app.playback.Library
import com.nafwave.app.playback.Downloads
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

private enum class Panel { LYRICS, COVER, COMMENTS, VIDEO }

private val Glass = Color.White.copy(alpha = .10f)

@Composable
fun PlayerScreen(item: MediaItem, player: PlayerState, onArtist: (String) -> Unit = {}, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val position = remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var adding by remember { mutableStateOf(false) }
    var askDownload by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(0) } // 1 = equalizer, 2 = gaya lirik, 3 = antrean, 4 = poster
    var panel by remember { mutableStateOf(Panel.LYRICS) }
    var shuffle by remember { mutableStateOf(player.controller?.shuffleModeEnabled == true) }
    var repeat by remember { mutableIntStateOf(player.controller?.repeatMode ?: Player.REPEAT_MODE_OFF) }

    // Video hanya diminta selama panel video terbuka; keluar dari panel mengembalikan ke audio saja.
    LaunchedEffect(panel) {
        if (panel == Panel.VIDEO) { if (Settings.videoQuality == 0) Settings.updateVideoQuality(360); player.reload() }
        else if (Settings.videoQuality > 0) { Settings.updateVideoQuality(0); player.reload() }
    }

    // Aksen mengikuti rona sampul; berpindah halus saat lagu ganti.
    var seed by remember { mutableStateOf(Lime) }
    LaunchedEffect(item.mediaId, ThemePrefs.playerAccentCover) { seed = if (ThemePrefs.playerAccentCover) (artAccent(context, item.mediaMetadata.artworkUri) ?: Lime) else Lime }
    val accent by animateColorAsState(seed, tween(600), label = "accent")
    val big = if (LocalConfiguration.current.screenHeightDp >= 740) 96.dp else 76.dp
    val liked = Library.isFavorite(item)

    LaunchedEffect(item.mediaId, player.playing) {
        var lastPoll = 0L
        while (true) {
            if (player.playing) {
                // Posisi dibaca sekitar 30 kali per detik: 1 piksel gagang seekbar butuh jauh lebih lama dari itu,
                // dan gelombang di seekbar tetap berjalan di setiap frame lewat fasenya sendiri.
                withFrameNanos { now ->
                    if (now - lastPoll >= 30_000_000L) {
                        lastPoll = now
                        position.longValue = player.controller?.currentPosition ?: 0L
                        duration = player.controller?.duration?.coerceAtLeast(0L) ?: 0L
                    }
                }
            } else {
                position.longValue = player.controller?.currentPosition ?: 0L
                duration = player.controller?.duration?.coerceAtLeast(0L) ?: 0L
                delay(250)
            }
        }
    }

    CompositionLocalProvider(LocalAccent provides accent) {
        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures {} } // jangan tembus ke layar di bawah
        ) {
            Backdrop(item, accent)
            Column(
                Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Key(NafIcons.KeyboardArrowDown, "Tutup", Modifier.size(46.dp), CircleShape, dark = true, onClick = onClose)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("SEDANG DIPUTAR", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            androidx.compose.foundation.Image(
                                androidx.compose.ui.res.painterResource(com.nafwave.app.R.drawable.logo), "NafWave",
                                Modifier.size(15.dp).clip(RoundedCornerShape(4.dp))
                            )
                            Text("NafWave", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        }
                    }
                    if (panel == Panel.COMMENTS) {
                        Key(NafIcons.Forum, "Tutup komentar", Modifier.size(46.dp), CircleShape, active = true) {
                            panel = Panel.LYRICS
                        }
                    } else {
                        MenuKey(
                            Modifier.size(46.dp), CircleShape, dark = true,
                            items = listOf(
                                NafMenuItem("Komentar dan rating", NafIcons.Forum) { panel = Panel.COMMENTS },
                                NafMenuItem(if (liked) "Hapus dari favorit" else "Tambah ke favorit", NafIcons.Favorite, checked = liked) { Library.toggleFavorite(item) },
                                NafMenuItem("Tambah ke playlist", NafIcons.PlaylistAdd) { adding = true },
                                NafMenuItem("Putar berikutnya", NafIcons.QueueMusic) { player.playNext(item) },
                                NafMenuItem("Tambah ke akhir antrean", NafIcons.QueueMusic) { player.addToQueue(item) },
                                NafMenuItem("Mulai radio", NafIcons.PlayCircle) { player.startRadio(item) },
                                NafMenuItem("Bagikan", NafIcons.OpenInFull) {
                                    val text = (item.mediaMetadata.title?.toString().orEmpty() + " - " + item.mediaMetadata.artist?.toString().orEmpty()).trim(' ', '-') +
                                        item.mediaId.takeIf { it.startsWith("http") }?.let { "\n" + com.nafwave.app.playback.ShareLinks.forSong(context, it) }.orEmpty()
                                    context.startActivity(android.content.Intent.createChooser(
                                        android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), null))
                                },
                                NafMenuItem("Blokir lagu ini", NafIcons.Lock, danger = true) { Blocklist.blockSong(item); player.next() }
                            ) + (item.mediaMetadata.artist?.toString()?.takeIf { it.isNotBlank() }?.let { a ->
                                listOf(NafMenuItem("Blokir artis ini", NafIcons.Lock, danger = true) { Blocklist.blockArtist(a); player.next() })
                            } ?: emptyList()) + (if (Downloads.canDownload(item)) {
                                if (Downloads.isDownloaded(item)) listOf(
                                    NafMenuItem("Lengkapi lirik dan gambar unduhan", NafIcons.Download) { Downloads.complete(item) },
                                    NafMenuItem("Hapus unduhan", NafIcons.Delete, danger = true) { Downloads.remove(item) }
                                ) else listOf(
                                    NafMenuItem("Unduh untuk offline", NafIcons.Download) { if (Settings.askDownloadQuality) askDownload = true else Downloads.download(item) }
                                )
                            } else emptyList())
                        )
                    }
                }
                KeepScreenOn(panel == Panel.LYRICS)
                AnimatedContent(
                    panel, Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        (fadeIn(tween(260)) + scaleIn(initialScale = .92f)) togetherWith fadeOut(tween(160))
                    },
                    contentAlignment = Alignment.Center, label = "panel"
                ) { shown ->
                    Box(Modifier.fillMaxSize(), Alignment.Center) {
                        when (shown) {
                            Panel.LYRICS -> LyricsView(item, duration, { position.longValue }) { player.controller?.seekTo(it) }
                            Panel.COVER -> {
                                val above = rememberBoolPref("lyrics_above_art", false)
                                Box(Modifier.fillMaxSize(), Alignment.Center) {
                                    VinylStage(item, player.playing, player::toggle, player::next, player::previous)
                                    if (above.value) LyricAboveArt(item, duration, { position.longValue }, Modifier.align(Alignment.BottomCenter))
                                }
                            }
                            Panel.COMMENTS -> CommentsView(item.mediaId)
                            Panel.VIDEO -> VideoPanel(item, player) { panel = Panel.COVER }
                        }
                    }
                }
                if (panel != Panel.COMMENTS) {
                    Text(item.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow, fontSize = 22.sp,
                        fontWeight = FontWeight.Bold, maxLines = if (ThemePrefs.multilineTitle) 3 else 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 10.dp).swipeSongs(player::next, player::previous))
                    Text(item.mediaMetadata.artist?.toString() ?: "Artis tidak diketahui", color = Muted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = item.mediaMetadata.artist != null && item.mediaId.startsWith("http")) {
                            onArtist(item.mediaMetadata.artist.toString())
                        })
                    SongListeners(item.mediaId)
                    Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(11.dp)) {
                        Key(
                            if (panel == Panel.LYRICS) NafIcons.CloseFullscreen else NafIcons.OpenInFull,
                            "Ganti tampilan", Modifier.size(width = 55.dp, height = 50.dp), RoundedCornerShape(16.dp)
                        ) { panel = if (panel == Panel.LYRICS) Panel.COVER else Panel.LYRICS }
                        Key(
                            NafIcons.Favorite, if (liked) "Hapus dari favorit" else "Tambah ke favorit",
                            Modifier.size(width = 55.dp, height = 50.dp), RoundedCornerShape(16.dp), active = liked
                        ) { Library.toggleFavorite(item) }
                    }
                    WaveSeekBar({ position.longValue }, duration, player.playing) { player.controller?.seekTo(it) }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        Arrangement.spacedBy(14.dp), Alignment.CenterVertically
                    ) {
                        SideKey(NafIcons.SkipPrevious, "Sebelumnya", big, player::previous)
                        PlayPill(player.playing, big, Modifier.weight(1f), player::toggle)
                        SideKey(NafIcons.SkipNext, "Berikutnya", big, player::next)
                    }
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
                        val cell = Modifier.weight(1f).height(56.dp)
                        val round = RoundedCornerShape(26.dp)
                        Key(NafIcons.QueueMusic, "Selanjutnya", cell, round, active = sheet == 3) { sheet = 3 }
                        SleepButton(cell, round)
                        Key(NafIcons.Shuffle, "Acak", cell, round, active = shuffle) {
                            shuffle = !shuffle
                            player.controller?.shuffleModeEnabled = shuffle
                        }
                        Key(NafIcons.Chat, "Lirik", cell, round, active = panel == Panel.LYRICS) {
                            panel = if (panel == Panel.LYRICS) Panel.COVER else Panel.LYRICS
                        }
                        Key(
                            if (repeat == Player.REPEAT_MODE_ONE) NafIcons.RepeatOne else NafIcons.Repeat,
                            "Ulangi", cell, round, active = repeat != Player.REPEAT_MODE_OFF
                        ) {
                            repeat = (repeat + 1) % 3
                            player.controller?.repeatMode = repeat
                        }
                        MenuKey(
                            cell, round,
                            above = true,
                            items = listOf(
                                NafMenuItem("Mode video", NafIcons.PlayCircle, checked = panel == Panel.VIDEO) { if (item.mediaId.startsWith("http")) panel = Panel.VIDEO },
                                NafMenuItem("Atur suara", NafIcons.Speed) { sheet = 5 },
                                NafMenuItem("Equalizer", NafIcons.Equalizer) { sheet = 1 },
                                NafMenuItem("Gaya lirik", NafIcons.Chat) { sheet = 2; panel = Panel.LYRICS },
                                NafMenuItem("Mode ambient", NafIcons.PlayCircle, checked = ThemePrefs.ambient) { ThemePrefs.setAmbient(context, !ThemePrefs.ambient) },
                                NafMenuItem("Layar kunci", NafIcons.Lock) { LockScreenState.open = true },
                                NafMenuItem("Buat poster lagu", NafIcons.OpenInFull) { sheet = 4 },
                                NafMenuItem("Tambah ke playlist", NafIcons.PlaylistAdd) { adding = true }
                            )
                        )
                    }
                    if (player.error) Text("Gagal memutar. Cek internet (atau setelan Wi-Fi saja) lalu tekan putar lagi.\n" + com.nafwave.app.playback.PlayError.detail, color = Muted, fontSize = 11.sp, maxLines = 9)
                }
            }
        }
        if (sheet == 5) SoundSheet({ sheet = 0 }) { sheet = 1 }
        if (sheet == 1) EqualizerSheet { sheet = 0 }
        if (sheet == 2) LyricStyleSheet { sheet = 0 }
        if (sheet == 3) QueueSheet(player) { sheet = 0 }
        if (sheet == 4) PosterSheet(item, accent, player.queue) { sheet = 0 }
        if (adding) AddToPlaylistDialog(item) { adding = false }
        if (askDownload) DownloadQualityDialog(item) { askDownload = false }
    }
}

/**
 * Warna aksen dari sampul: rona rata-rata (berbobot kejenuhan dan kecerahan, jadi piksel gelap/abu-abu
 * hampir tak berpengaruh) dibuat pastel. Null untuk sampul hitam-putih atau bila gagal dimuat.
 */
private suspend fun artAccent(context: Context, art: Any?): Color? = withContext(Dispatchers.Default) {
    if (art == null) return@withContext null
    val request = ImageRequest.Builder(context).data(art).size(32).allowHardware(false).build()
    val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
        ?: return@withContext null
    val hsv = FloatArray(3)
    var x = 0.0
    var y = 0.0
    var weight = 0.0
    for (px in 0 until bitmap.width) for (py in 0 until bitmap.height) {
        android.graphics.Color.colorToHSV(bitmap.getPixel(px, py), hsv)
        val vivid = (hsv[1] * hsv[2]).toDouble()
        val w = vivid * vivid
        val rad = Math.toRadians(hsv[0].toDouble())
        x += cos(rad) * w
        y += sin(rad) * w
        weight += w
    }
    if (weight < .5) return@withContext null
    val hue = ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, .35f, .98f)))
}

/**
 * Sampul dimuat sangat kecil lalu diperbesar, sehingga tampak buram di semua versi Android
 * tanpa biaya blur per frame. Di atasnya gradien bergerak.
 */
@Composable
private fun Backdrop(item: MediaItem, accent: Color) {
    val context = LocalContext.current
    // Mode ambient: sampul membesar dan bergeser pelan; hanya berjalan saat mode menyala.
    val drift = if (ThemePrefs.ambient) {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "ambient")
        t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(16000, easing = androidx.compose.animation.core.LinearEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "drift").value
    } else 0f
    Box(Modifier.fillMaxSize().background(Ink)) {
        AsyncImage(
            remember(item.mediaId) {
                ImageRequest.Builder(context).data(item.mediaMetadata.artworkUri).size(24).crossfade(500).build()
            },
            null, Modifier.fillMaxSize().graphicsLayer {
                val amb = ThemePrefs.ambient
                val sc = if (amb) 1.35f + .25f * drift else 1.2f
                scaleX = sc; scaleY = sc
                if (amb) { translationX = (drift - .5f) * 90f; translationY = (.5f - drift) * 60f }
                alpha = if (amb) .95f else if (ThemePrefs.playerBackdrop) .6f else 0f
            },
            contentScale = ContentScale.Crop, filterQuality = FilterQuality.High
        )
        Box(Modifier.fillMaxSize().livingEdges(background = Color.Transparent, strength = .16f, tint = accent).then(if (ThemePrefs.playerDots) Modifier.driftingDots(accent) else Modifier))
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(if (ThemePrefs.ambient) listOf(Ink.copy(.05f), Ink.copy(.2f), Ink.copy(.78f)) else listOf(Ink.copy(.2f), Ink.copy(.35f), Ink.copy(.85f)))
        ))
    }
}

/** Skala memantul saat ditekan. */
@Composable
private fun Modifier.press(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) .84f else 1f, spring(dampingRatio = .4f, stiffness = 500f), label = "press"
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Tombol kaca dengan efek tekan. [dark] = bulat gelap seperti tombol tutup/menu di bilah atas. */
@Composable
private fun Key(
    icon: ImageVector, label: String, modifier: Modifier, shape: Shape,
    active: Boolean = false, dark: Boolean = false, onClick: () -> Unit
) {
    val accent = LocalAccent.current
    val source = remember { MutableInteractionSource() }
    val solid = ThemePrefs.keyStyle == "solid"
    val rest = if (dark) tone(accent, .58f, .10f) else if (solid) Color.White.copy(alpha = .06f) else Glass
    val fill by animateColorAsState(if (active) accent else rest, label = "fill")
    val tint by animateColorAsState(if (active) Ink else Snow, label = "tint")
    Box(
        modifier.press(source).clip(shape).background(fill)
            .border(1.dp, Color.White.copy(if (solid) 0f else .14f), shape)
            .clickable(source, null, onClick = onClick),
        Alignment.Center
    ) { Icon(icon, label, Modifier.size(24.dp), tint = tint) }
}

@Composable
private fun MenuKey(modifier: Modifier, shape: Shape, dark: Boolean = false, above: Boolean = false, items: List<NafMenuItem>) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Key(NafIcons.MoreVert, "Menu lainnya", Modifier.fillMaxSize(), shape, dark = dark, active = open) { open = true }
        NafMenu(open, { open = false }, items, above)
    }
}

/** Tombol sebelumnya/berikutnya: persegi bulat dengan gradien gelap berona aksen. */
@Composable
private fun SideKey(icon: ImageVector, label: String, height: Dp, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(34.dp)
    Box(
        Modifier.width(if (height >= 90.dp) 81.dp else 64.dp).height(height).press(source).clip(shape)
            .background(Brush.verticalGradient(listOf(tone(accent, .47f, .35f), tone(accent, .43f, .16f))))
            .border(1.dp, Color.White.copy(.10f), shape)
            .clickable(source, null, onClick = onClick),
        Alignment.Center
    ) { Icon(icon, label, Modifier.size(34.dp), tint = Snow) }
}

@Composable
private fun PlayPill(playing: Boolean, height: Dp, modifier: Modifier, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val source = remember { MutableInteractionSource() }
    val corner by animateDpAsState(if (playing) 40.dp else 36.dp, label = "corner")
    val shape = RoundedCornerShape(corner)
    Box(
        modifier.height(height).press(source)
            .shadow(18.dp, shape, ambientColor = accent, spotColor = accent)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(tone(accent, .23f, 1f), tone(accent, .35f, .99f))))
            .clickable(source, null, onClick = onClick),
        Alignment.Center
    ) {
        AnimatedContent(playing, label = "play") { on ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (on) NafIcons.Pause else NafIcons.PlayArrow, if (on) "Jeda" else "Putar", Modifier.size(46.dp), tint = Ink)
            }
        }
    }
}

@Composable
private fun SleepButton(modifier: Modifier, shape: Shape) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Key(NafIcons.Bedtime, "Timer tidur", Modifier.fillMaxSize(), shape, active = Settings.sleepMinutes > 0) {
            open = true
        }
        NafMenu(
            open, { open = false }, above = true,
            items = listOf(0, 15, 30, 45, 60).map { minutes ->
                NafMenuItem(
                    if (minutes == 0) "Matikan timer" else "$minutes menit", NafIcons.Bedtime,
                    checked = Settings.sleepMinutes == minutes
                ) { Settings.sleep(minutes) }
            }
        )
    }
}

@Composable
private fun SongListeners(id: String) = RowListeners(id)
