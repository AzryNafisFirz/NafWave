package com.nafwave.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.Tab
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import coil.compose.AsyncImage
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.nafwave.app.playback.HomeCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.nafwave.app.playback.Album
import com.nafwave.app.playback.Library
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.Social
import com.nafwave.app.playback.Taste
import com.nafwave.app.playback.YouTube
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** [fromUsers] menandai asal data agar labelnya jujur. */
private data class Shelf(val songs: List<MediaItem>, val fromUsers: Boolean = false)

private data class Mix(val name: String, val query: String)

/** Disimpan selama proses hidup agar pindah tab tidak memuat ulang. */
private val cache = mutableStateMapOf<String, Shelf>()

/** Rak yang sudah diperbarui dari jaringan pada sesi ini; sisanya masih dari cache disk. */
private val fresh = HashSet<String>()

/** Kartu yang sudah pernah muncul tidak dianimasikan ulang saat digulir kembali (lebih ringan, tidak "loncat"). */
private val shown = HashSet<String>()

private suspend fun safeSearch(query: String) = runCatching { YouTube.search(query) }.getOrDefault(emptyList())

private suspend fun forYou(): Shelf = coroutineScope {
    val seeds = Taste.artists.shuffled().take(3) + Taste.genres.shuffled().take(2).map { "lagu $it terbaik" }
    val lists = seeds.ifEmpty { listOf("lagu hits Indonesia") }.map { async { safeSearch(it).take(8) } }.awaitAll()
    // Diselang-seling supaya tidak menumpuk satu artis.
    val mixed = (0 until 8).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }.distinctBy { it.mediaId }
    Shelf(mixed)
}

private suspend fun popular(days: Int, fallback: String): Shelf {
    val own = if (Social.userId != null) runCatching { Social.popular(days) }.getOrDefault(emptyList()) else emptyList()
    return if (own.size >= 5) Shelf(own, true) else Shelf(safeSearch(fallback))
}

@Composable
fun HomeScreen(player: PlayerState) {
    var attempt by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Mix?>(null) }
    suspend fun fill(key: String, load: suspend () -> Shelf) {
        if (key in fresh && cache[key] != null) return
        load().let {
            if (it.songs.isNotEmpty()) {
                cache[key] = it
                fresh += key
                HomeCache.save(key, it.songs, it.fromUsers)
            }
        }
    }
    val refresh: () -> Unit = { fresh.clear(); attempt++ }
    var loading by remember { mutableStateOf(true) }
    // Tampilkan cache disk dulu agar beranda langsung terisi.
    LaunchedEffect(Unit) {
        if (cache.isEmpty()) {
            val saved = withContext(Dispatchers.IO) {
                listOf("you", "week", "month").mapNotNull { k -> HomeCache.load(k)?.let { k to Shelf(it.first, it.second) } }
            }
            saved.forEach { (k, v) -> if (cache[k] == null) cache[k] = v }
        }
    }
    LaunchedEffect(attempt, Social.userId) {
        loading = true
        coroutineScope {
            val a = async { fill("you") { forYou() } }
            val b = async { fill("week") { popular(7, "lagu viral minggu ini") } }
            val c = async { fill("month") { popular(30, "lagu hits bulan ini") } }
            awaitAll(a, b, c)
        }
        loading = false
    }
    val mixes = remember(Taste.artists, Taste.genres) {
        (Taste.artists.take(6).map { Mix("Mix $it", "$it lagu terbaik") } +
            Taste.genres.take(6).map { Mix("$it Pilihan", "lagu $it terbaik") } +
            listOf(Mix("Baru Dirilis", "lagu rilis terbaru 2026"), Mix("Throwback", "lagu nostalgia 2000an"),
                Mix("Santai Sore", "lagu santai sore"), Mix("Semangat Pagi", "lagu semangat pagi"),
                Mix("Fokus Belajar", "musik fokus belajar"), Mix("Teman Tidur", "lagu pengantar tidur tenang"))).distinctBy { it.name }
    }

    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var album by remember { mutableStateOf<Album?>(null) }
    LaunchedEffect(attempt) {
        albums = runCatching { YouTube.albums(Taste.artists.randomOrNull() ?: "album Indonesia terbaik") }.getOrDefault(emptyList())
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 200.dp)) {
        item { SectionTitle("Untukmu", "Dari genre dan artis pilihanmu") }
        item { SongRail("you", cache["you"], loading, player, refresh) }
        cache["you"]?.let { you ->
            item {
                Row(Modifier.padding(start = 16.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ player.play(you.songs, 0) }, colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)) { Text("Putar semua") }
                    OutlinedButton({ player.play(you.songs.shuffled(), 0) }) { Text("Acak", color = Snow) }
                    TextButton(refresh) { Text("Segarkan", color = Muted) }
                }
            }
        }
        item { SectionTitle("Populer minggu ini", origin(cache["week"])) }
        item { SongRail("week", cache["week"], loading, player, refresh) }
        item { SectionTitle("Populer bulan ini", origin(cache["month"])) }
        item { SongRail("month", cache["month"], loading, player, refresh) }
        item { SectionTitle("Playlist otomatis NafWave", "Ketuk untuk membuka") }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(mixes, key = { _, m -> m.name }) { i, mix ->
                    val colors = listOf(Green, Blue, Color(0xFFD58CFF), Lime)
                    Box(
                        Modifier.appear("mix:${mix.name}", i).size(150.dp).clip(RoundedCornerShape(26.dp))
                            .background(Brush.linearGradient(listOf(colors[i % 4], colors[(i + 1) % 4])))
                            .bounceClick { open = mix }.padding(16.dp),
                        Alignment.BottomStart
                    ) { Text(mix.name, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold) }
                }
            }
        }
        if (albums.isNotEmpty()) {
            item { SectionTitle("Album pilihan", "Buka untuk memutar dan mengulas") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(albums, key = { _, a -> a.url }) { i, item ->
                        Column(Modifier.appear("album:${item.url}", i).width(140.dp).bounceClick { album = item }) {
                            AsyncImage(item.image, null, Modifier.size(140.dp).clip(RoundedCornerShape(22.dp)),
                                contentScale = ContentScale.Crop)
                            Text(item.name, color = Snow, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.artist, color = Muted, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
        if (Library.history.isNotEmpty()) {
            item { SectionTitle("Terakhir diputar", null) }
            item { SongRail("history", Shelf(Library.history.take(20)), false, player) {} }
        }
    }
    open?.let { mix ->
        CollectionSheet(mix.name, "mix:${mix.name}", player, { safeSearch(mix.query) }) { open = null }
    }
    album?.let { a ->
        CollectionSheet(a.name, "album:${a.url}", player, {
            runCatching { YouTube.albumSongs(a.url) }.getOrDefault(emptyList())
        }) { album = null }
    }
}

private fun origin(shelf: Shelf?) =
    if (shelf?.fromUsers == true) "Paling banyak didengar pengguna NafWave" else "Pilihan dari YouTube Music"

@Composable
private fun SectionTitle(title: String, sub: String?) {
    Column(Modifier.padding(start = 16.dp, top = 22.dp, bottom = 10.dp)) {
        Text(title, color = Snow, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (sub != null) Text(sub, color = Muted, fontSize = 12.sp)
    }
}

/** Kartu muncul berurutan: naik sambil memudar masuk, hanya saat pertama kali tampil. */
@Composable
private fun Modifier.appear(key: String, index: Int): Modifier {
    val first = remember(key) { shown.add(key) }
    val a = remember(key) { Animatable(if (first) 0f else 1f) }
    if (first) LaunchedEffect(key) { a.animateTo(1f, tween(360, delayMillis = index.coerceAtMost(5) * 50)) }
    return graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 36.dp.toPx() }
}

/** Kerangka pemuatan: satu animasi untuk semua kartu, digambar langsung (tanpa recomposition). */
@Composable
private fun SkeletonRow() {
    val x by rememberInfiniteTransition(label = "skeleton").animateFloat(
        -1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "x"
    )
    Box(
        Modifier.fillMaxWidth().height(190.dp).drawWithCache {
            val card = 140.dp.toPx(); val gap = 12.dp.toPx(); val pad = 16.dp.toPx()
            onDrawBehind {
                val start = x * size.width
                val brush = Brush.horizontalGradient(
                    listOf(Color(0x14FFFFFF), Color(0x3DFFFFFF), Color(0x14FFFFFF)), startX = start, endX = start + size.width * .6f
                )
                for (i in 0..3) {
                    val left = pad + i * (card + gap)
                    drawRoundRect(brush, Offset(left, 0f), Size(card, card), CornerRadius(22.dp.toPx()))
                    drawRoundRect(brush, Offset(left, card + 10.dp.toPx()), Size(card * .8f, 12.dp.toPx()), CornerRadius(6.dp.toPx()))
                }
            }
        }
    )
}

@Composable
private fun SongRail(id: String, shelf: Shelf?, loading: Boolean, player: PlayerState, onRetry: () -> Unit) {
    if (shelf == null) {
        if (loading) SkeletonRow()
        else Box(Modifier.fillMaxWidth().height(190.dp), Alignment.Center) {
            TextButton(onRetry) { Text("Gagal memuat. Coba lagi") }
        }
        return
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(shelf.songs, key = { _, s -> s.mediaId }) { i, song ->
            Column(Modifier.appear("$id:${song.mediaId}", i).width(140.dp).bounceClick { player.play(shelf.songs, i) }) {
                AsyncImage(
                    song.mediaMetadata.artworkUri, null,
                    Modifier.size(140.dp).clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(Green, Blue))),
                    contentScale = ContentScale.Crop
                )
                Text(song.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                Text(song.mediaMetadata.artist?.toString().orEmpty(), color = Muted, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CollectionSheet(
    title: String, key: String, player: PlayerState, load: suspend () -> List<MediaItem>, onClose: () -> Unit
) {
    var songs by remember(key) { mutableStateOf<List<MediaItem>?>(null) }
    var tab by remember(key) { mutableIntStateOf(0) }
    LaunchedEffect(key) { songs = load() }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Color(0xF2101522)) {
        Column(Modifier.fillMaxHeight(.9f)) {
            Text(title, color = Snow, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp))
            TabRow(tab, containerColor = Color.Transparent) {
                listOf("Lagu", "Ulasan").forEachIndexed { i, name -> Tab(tab == i, { tab = i }, text = { Text(name) }) }
            }
            val list = songs
            when {
                tab == 1 -> Box(Modifier.padding(horizontal = 16.dp)) { CommentsView(key) }
                list == null -> Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) {
                    CircularProgressIndicator(color = Lime)
                }
                else -> LazyColumn(contentPadding = PaddingValues(16.dp)) {
                    songList(list, player, "Tidak bisa memuat. Cek internet.")
                }
            }
        }
    }
}
