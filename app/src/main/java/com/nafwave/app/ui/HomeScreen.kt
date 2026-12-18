package com.nafwave.app.ui

import androidx.compose.animation.core.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import kotlin.math.abs
import kotlin.math.sin
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalContext
import com.nafwave.app.playback.Downloads
import com.nafwave.app.playback.HomeHidden
import com.nafwave.app.playback.PlayLog
import com.nafwave.app.playback.Tr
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

/** Rak tanpa lagu yang disembunyikan pengguna dari Beranda. */
private fun visibleShelf(key: String): Shelf? = cache[key]?.let { s ->
    val kept = s.songs.filter { !HomeHidden.isHidden(it.mediaId) && !com.nafwave.app.playback.Blocklist.isBlocked(it) }
    if (kept.isEmpty()) s else Shelf(kept, s.fromUsers)
}

private val moodChips = listOf(
    "Tidur" to "lagu pengantar tidur tenang", "Senang" to "lagu bahagia ceria", "Mengisi energi" to "lagu semangat energik",
    "Bersantai" to "lagu santai chill", "Fokus" to "musik fokus belajar", "Romantis" to "lagu romantis", "Galau" to "lagu galau sedih"
)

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
    val showQuick = rememberBoolPref("feed_quick", true).value
    val showMood = rememberBoolPref("feed_mood", true).value
    val showWeek = rememberBoolPref("feed_week", true).value
    val showArtists = rememberBoolPref("feed_artists", true).value
    val showMonth = rememberBoolPref("feed_month", true).value
    val showAlbums = rememberBoolPref("feed_albums", true).value
    val showHistory = rememberBoolPref("feed_history", true).value
    val showSpeed = rememberBoolPref("feed_speed", true).value
    val showMix = rememberBoolPref("feed_mix", true).value
    val showChips = rememberBoolPref("feed_chips", true).value
    val showStreak = rememberBoolPref("feed_streak", true).value
    val streakAnim = rememberBoolPref("streak_anim", true).value
    val showTaste = rememberBoolPref("feed_taste", true).value
    val showWrapped = rememberBoolPref("feed_wrapped", true).value
    var wrapped by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    var stats by remember { mutableStateOf(false) }
    var plays by remember { mutableStateOf<List<PlayLog.Entry>>(emptyList()) }
    var hideTarget by remember { mutableStateOf<MediaItem?>(null) }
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

    LaunchedEffect(attempt) { plays = withContext(Dispatchers.IO) { PlayLog.load(ctx) } }
    val speed = remember(plays, Library.history, Library.favorites, HomeHidden.items, com.nafwave.app.playback.Blocklist.songs, com.nafwave.app.playback.Blocklist.artists) {
        val top = PlayLog.top(plays, System.currentTimeMillis() - 30 * 86_400_000L, 12).map { it.first.toItem() }
        (top + Library.history + Library.favorites).distinctBy { it.mediaId }.filter { !HomeHidden.isHidden(it.mediaId) && !com.nafwave.app.playback.Blocklist.isBlocked(it) }.take(7)
    }
    val streak = remember(plays) { PlayLog.streak(plays) }
    val familiar = remember(plays, Library.history, Library.favorites, HomeHidden.items, com.nafwave.app.playback.Blocklist.songs, com.nafwave.app.playback.Blocklist.artists) {
        val top = PlayLog.top(plays, 0L, 30).map { it.first.toItem() }
        (top + Library.history + Library.favorites).distinctBy { it.mediaId }.filter { !HomeHidden.isHidden(it.mediaId) && !com.nafwave.app.playback.Blocklist.isBlocked(it) }.take(30)
    }
    val mixSongs = remember(plays, attempt, HomeHidden.items, com.nafwave.app.playback.Blocklist.songs, com.nafwave.app.playback.Blocklist.artists) {
        val top = PlayLog.top(plays, System.currentTimeMillis() - 30 * 86_400_000L, 30).map { it.first.toItem() }
        (top + Library.favorites).distinctBy { it.mediaId }.filter { !HomeHidden.isHidden(it.mediaId) && !com.nafwave.app.playback.Blocklist.isBlocked(it) }
            .shuffled(java.util.Random(attempt.toLong())).take(20)
    }

    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var album by remember { mutableStateOf<Album?>(null) }
    LaunchedEffect(attempt) {
        albums = runCatching { YouTube.albums(Taste.artists.randomOrNull() ?: "album Indonesia terbaik") }.getOrDefault(emptyList())
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 200.dp)) {
        item {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleShelf("you")?.let { you ->
                    Pill("Putar semua", NafIcons.PlayArrow, true, Modifier.weight(1.35f)) { player.play(you.songs, 0) }
                    Pill("Acak", NafIcons.Shuffle, false, Modifier.weight(.9f)) { player.play(you.songs.shuffled(), 0) }
                }
                Pill("Segarkan", NafIcons.Refresh, false, Modifier.weight(1.1f), refresh)
            }
        }
        if (showStreak) item { HomeStreakCard(streak, streakAnim, PlayLog.longestStreak(plays), PlayLog.musicDays(plays)) { stats = true } }
        if (showWrapped && java.time.LocalDate.now().monthValue == 12) item {
            WrappedBanner(java.time.LocalDate.now().year) { wrapped = true }
        }
        if (showChips) item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NafTab("Statistik", false, Green, NafIcons.GraphicEq) { stats = true }
                moodChips.forEach { (label, query) -> NafTab(label, false) { open = Mix(label, query) } }
            }
        }
        if (showSpeed) {
            item { SectionTitle("Speed dial", "Ketuk untuk memutar, tahan untuk menyembunyikan") }
            item { SpeedDial(speed, player, onHide = { hideTarget = it }) }
            if (showMix && mixSongs.size >= 4) {
                item { SectionTitle("Mix lagu", "Dari lagu yang sering kamu putar") }
                item { SongRail("mix", Shelf(mixSongs), false, player) {} }
            }
        }
        if (showTaste) {
            val known = familiar.map { it.mediaId }.toSet()
            val fresh = visibleShelf("you")?.songs.orEmpty().filter { it.mediaId !in known }.take(30)
            if (familiar.isNotEmpty() || fresh.isNotEmpty()) {
                item { SectionTitle("Selera kamu", "Dari lagu yang kamu putar") }
                item { TasteMix(familiar, fresh, player) }
            }
        }
        val quick = (Library.history + Library.favorites).distinctBy { it.mediaId }.take(6)
        if (showQuick && !showSpeed && quick.size >= 2) item { QuickPicks(quick, player) }
        item { SectionTitle("Untukmu", "Geser kartunya, ketuk untuk memutar") }
        item {
            val you = visibleShelf("you")
            if (you == null) SongRail("you", null, loading, player, refresh) else HeroCarousel(you.songs, player)
        }
        if (showMood) item { SectionTitle("Suasana hati", "Pilih sesuai perasaanmu") }
        if (showMood) item { MoodGrid(mixes) { open = it } }
        if (showWeek) item { SectionTitle("Populer minggu ini", origin(visibleShelf("week"))) }
        if (showWeek) item {
            val week = visibleShelf("week")
            if (week == null) SongRail("week", null, loading, player, refresh) else Chart(week.songs, player)
        }
        if (showArtists && Taste.artists.isNotEmpty()) {
            item { SectionTitle("Artis favoritmu", null) }
            item { ArtistBubbles(Taste.artists.toList()) { open = Mix("Mix $it", "$it lagu terbaik") } }
        }
        if (showMonth) item { SectionTitle("Populer bulan ini", origin(visibleShelf("month"))) }
        if (showMonth) item { SongRail("month", visibleShelf("month"), loading, player, refresh) }
        if (showAlbums && albums.isNotEmpty()) {
            item { SectionTitle("Album pilihan", "Piringannya berputar, buka untuk mengulas") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    itemsIndexed(albums, key = { _, a -> a.url }) { i, item ->
                        VinylAlbum(item, Modifier.appear("album:${item.url}", i)) { album = item }
                    }
                }
            }
        }
        if (showHistory && Library.history.isNotEmpty()) {
            item { SectionTitle("Terakhir diputar", null) }
            item { SongRail("history", Shelf(Library.history.take(20)), false, player) {} }
        }
    }
    open?.let { mix ->
        CollectionSheet(mix.name, "mix:${mix.name}", player, { safeSearch(mix.query) }) { open = null }
    }
    if (stats) StatsScreen(player) { stats = false }
    if (wrapped) WrappedScreen { wrapped = false }
    hideTarget?.let { t ->
        AlertDialog(
            onDismissRequest = { hideTarget = null },
            title = { Text(Tr.t("Sembunyikan dari Beranda?")) },
            text = { Text(t.mediaMetadata.title?.toString().orEmpty()) },
            confirmButton = { TextButton(onClick = { HomeHidden.hide(t); hideTarget = null }) { Text(Tr.t("Sembunyikan")) } },
            dismissButton = { TextButton(onClick = { hideTarget = null }) { Text(Tr.t("Batal")) } }
        )
    }
    album?.let { a ->
        CollectionSheet(a.name, "album:${a.url}", player, {
            runCatching { YouTube.albumSongs(a.url) }.getOrDefault(emptyList())
        }) { album = null }
    }
}

/** Kartu besar 3D: miring, mengecil, dan sampul bergeser (paralaks) mengikuti geseran. */
@Composable
private fun HeroCarousel(songs: List<MediaItem>, player: PlayerState) {
    val pager = rememberPagerState { songs.size }
    Column {
    HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 44.dp), pageSpacing = 12.dp) { i ->
        val song = songs[i]
        fun offset() = ((pager.currentPage - i) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
        Box(
            Modifier.fillMaxWidth().aspectRatio(.92f)
                .graphicsLayer {
                    val o = offset()
                    val k = 1f - .12f * abs(o)
                    scaleX = k; scaleY = k; rotationY = o * 24f; alpha = 1f - .35f * abs(o)
                    cameraDistance = 12f * density
                }
                .jelly(32.dp) { player.play(songs, i) }
                .clip(RoundedCornerShape(32.dp))
                .background(Brush.linearGradient(listOf(Blue, Violet)))
        ) {
            ArtImage(
                song.mediaMetadata.artworkUri, null,
                Modifier.fillMaxSize().graphicsLayer { scaleX = 1.2f; scaleY = 1.2f; translationX = offset() * size.width * .1f },
                contentScale = ContentScale.Crop
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.45f to Color.Transparent, 1f to Ink.copy(.92f))))
            Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp)
                    .glass(24.dp, lite = true, elevation = 0.dp, sheen = false).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(song.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow, fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(song.mediaMetadata.artist?.toString().orEmpty(), color = Snow.copy(.7f), maxLines = 1)
                    RowListeners(song.mediaId)
                }
                Box(Modifier.padding(start = 12.dp).size(52.dp).clip(CircleShape).background(Green), Alignment.Center) {
                    if (player.current?.mediaId == song.mediaId && player.playing) Bars(Ink)
                    else Icon(NafIcons.PlayArrow, "Putar", tint = Ink, modifier = Modifier.size(30.dp))
                }
            }
            Box(Modifier.fillMaxSize().border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.6f), Color.Transparent, Color.White.copy(.2f))), RoundedCornerShape(32.dp)))
        }
    }
    PagerDots(songs.size, pager.currentPage, Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp))
    }
}

/** Batang ekualiser untuk lagu yang sedang diputar; hanya digambar ulang, tanpa recomposition. */
@Composable
private fun Bars(color: Color) {
    val phase = rememberInfiniteTransition(label = "bars").animateFloat(
        0f, 6.2831855f, infiniteRepeatable(tween(700, easing = LinearEasing)), label = "p"
    )
    Canvas(Modifier.size(22.dp)) {
        val w = size.width / 7f
        for (i in 0..3) {
            val h = size.height * (.3f + .7f * abs(sin(phase.value + i * 1.3f)))
            drawRoundRect(color, Offset(i * 2 * w, size.height - h), Size(w, h), CornerRadius(w / 2))
        }
    }
}

@Composable
private fun Pill(label: String, icon: ImageVector, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val content = if (filled) Ink else Snow
    Row(
        modifier.jelly(22.dp, onClick = onClick)
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (filled) Brush.horizontalGradient(listOf(Green, Blue))
                else Brush.linearGradient(listOf(Color.White.copy(.10f), Color.White.copy(.03f)))
            )
            .border(1.dp, if (filled) Color.White.copy(.40f) else Color.White.copy(.16f), RoundedCornerShape(22.dp))
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = content, modifier = Modifier.size(18.dp))
        Text(label, color = content, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 4.dp))
    }
}

/** Titik halaman: titik aktif memanjang jadi kapsul dengan pegas. */
@Composable
private fun PagerDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    val n = minOf(count, 8)
    val active = if (count <= 8) current else current * n / count
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        repeat(n) { i ->
            val w by animateDpAsState(if (i == active) 22.dp else 6.dp, spring(.55f, 380f), label = "dotW")
            val c by animateColorAsState(if (i == active) Green else Color.White.copy(.25f), label = "dotC")
            Box(Modifier.width(w).height(6.dp).clip(CircleShape).background(c))
        }
    }
}

/** Kartu suasana dua baris, bergeser menyamping, dengan lingkaran hias. */
@Composable
private fun MoodGrid(mixes: List<Mix>, onOpen: (Mix) -> Unit) {
    val colors = listOf(Green to Blue, Blue to Violet, Violet to Color(0xFFD683AE), Color(0xFFE0B070) to Color(0xFFDB7F8F), Lime to Green)
    LazyHorizontalGrid(
        GridCells.Fixed(2), Modifier.height(210.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        gridItemsIndexed(mixes, key = { _, m -> m.name }) { i, mix ->
            val (from, to) = colors[i % colors.size]
            Box(
                Modifier.width(164.dp).fillMaxHeight().jelly(22.dp) { onOpen(mix) }
                    .glass(22.dp, glow = from, elevation = 8.dp)
                    .background(Brush.linearGradient(listOf(from.copy(.34f), to.copy(.12f))))
                    .dotPattern()
                    .drawBehind {
                        drawCircle(from.copy(.18f), size.height * .55f, Offset(size.width * .95f, size.height * .1f))
                        drawCircle(to.copy(.12f), size.height * .35f, Offset(size.width * .7f, size.height))
                    }
                    .padding(14.dp),
                Alignment.BottomStart
            ) { Text(mix.name, color = Snow, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2) }
        }
    }
}

/** Tangga lagu bernomor, per halaman berisi empat lagu. */
@Composable
private fun Chart(songs: List<MediaItem>, player: PlayerState) {
    val pages = remember(songs) { songs.take(20).chunked(4) }
    val pager = rememberPagerState { pages.size }
    HorizontalPager(pager, contentPadding = PaddingValues(start = 16.dp, end = 40.dp), pageSpacing = 12.dp,
        verticalAlignment = Alignment.Top) { page ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            pages[page].forEachIndexed { row, song ->
                val index = page * 4 + row
                val active = player.current?.mediaId == song.mediaId
                val bg by animateColorAsState(if (active) Green.copy(.18f) else Color.White.copy(.06f), label = "row")
                Row(
                    Modifier.fillMaxWidth().jelly(18.dp) { player.play(songs, index) }
                        .glass(18.dp, glow = if (active) Green else Color.Black, elevation = if (active) 8.dp else 0.dp, sheen = false)
                        .background(bg).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${index + 1}", color = if (index < 3) Green else Muted, fontSize = 22.sp,
                        fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.width(36.dp))
                    ArtImage(song.mediaMetadata.artworkUri, null, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(song.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Text(song.mediaMetadata.artist?.toString().orEmpty(), color = Muted, fontSize = 13.sp, maxLines = 1)
                        RowListeners(song.mediaId)
                    }
                    if (active && player.playing) Bars(Green)
                }
            }
        }
    }
}

@Composable
private fun ArtistBubbles(names: List<String>, onOpen: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        itemsIndexed(names, key = { _, n -> n }) { i, name ->
            Column(Modifier.appear("artist:$name", i).width(86.dp).bounceClick { onOpen(name) },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(82.dp).glass(41.dp, glow = Blue, elevation = 8.dp, sheen = false).border(2.dp, Brush.sweepGradient(listOf(Green, Blue, Violet, Green)), CircleShape)
                        .padding(6.dp).clip(CircleShape).background(Color.White.copy(.08f)),
                    Alignment.Center
                ) { ArtistAvatar(name, 70.dp) }
                Text(name, color = Snow, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Sampul album dengan piringan hitam yang mengintip dan berputar. */
@Composable
private fun VinylAlbum(item: Album, modifier: Modifier, onClick: () -> Unit) {
    val spin = rememberInfiniteTransition(label = "vinyl").animateFloat(
        0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "spin"
    )
    Column(modifier.width(172.dp).bounceClick(onClick = onClick)) {
        Box(Modifier.size(172.dp, 140.dp)) {
            Canvas(Modifier.align(Alignment.CenterEnd).size(124.dp).graphicsLayer { rotationZ = spin.value }) {
                drawCircle(Color(0xFF11141C))
                for (k in 1..4) drawCircle(Color.White.copy(.09f), size.width / 2 * (1f - k * .12f), style = Stroke(1.dp.toPx()))
                drawCircle(Green, size.width * .14f)
                drawArc(Color.White.copy(.22f), 200f, 50f, false, style = Stroke(5.dp.toPx()))
            }
            ArtImage(item.image, null, Modifier.size(140.dp).shadow(14.dp, RoundedCornerShape(18.dp), spotColor = Green.copy(.85f)).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
        }
        Text(item.name, color = Snow, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(item.artist, color = Muted, fontSize = 13.sp, maxLines = 1)
    }
}

private fun origin(shelf: Shelf?) =
    if (shelf?.fromUsers == true) "Paling banyak didengar pengguna NafWave" else "Pilihan dari YouTube Music"

@Composable
private fun SectionTitle(title: String, sub: String?) {
    Row(Modifier.padding(start = 16.dp, top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(if (sub != null) 36.dp else 24.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Green, Blue))))
        Column(Modifier.padding(start = 10.dp)) {
            Text(title, color = Snow, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (sub != null) Text(sub, color = Muted, fontSize = 13.sp)
        }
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
            Column(Modifier.appear("$id:${song.mediaId}", i).width(140.dp).jelly(22.dp) { player.play(shelf.songs, i) }) {
                ArtImage(
                    song.mediaMetadata.artworkUri, null,
                    Modifier.size(140.dp).shadow(10.dp, RoundedCornerShape(22.dp), spotColor = Color.Black).clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(Green, Blue))),
                    contentScale = ContentScale.Crop
                )
                Text(song.mediaMetadata.title?.toString() ?: "Tanpa judul", color = Snow, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                Text(song.mediaMetadata.artist?.toString().orEmpty(), color = Muted, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                RowListeners(song.mediaId)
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
    NafSheet(title, onClose) {
        Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Lagu", "Ulasan").forEachIndexed { i, name -> NafTab(name, tab == i, Green) { tab = i } }
        }
        val list = songs
        Box(Modifier.fillMaxHeight(.78f)) {
            when {
                tab == 1 -> CommentsView(key)
                list == null -> Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) { LoadingDots() }
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                    songList(list, player, "Tidak bisa memuat. Cek internet.")
                }
            }
        }
    }
}

/** Pintasan dua kolom ala Spotify: lagu yang paling sering kamu buka, satu ketukan untuk memutar. */
/** Petak 3x3: Diunduh, tujuh lagu favoritmu, dan tombol acak. Tahan lagu untuk menyembunyikannya dari Beranda. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpeedDial(songs: List<MediaItem>, player: PlayerState, onHide: (MediaItem) -> Unit) {
    val ctx = LocalContext.current
    val brand = Brush.linearGradient(listOf(Green, Blue))
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in 0 until 3) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in 0 until 3) {
                val idx = r * 3 + c
                val shape = RoundedCornerShape(18.dp)
                Box(Modifier.weight(1f).aspectRatio(1f)) {
                    when {
                        idx == 0 -> Box(
                            Modifier.fillMaxSize().clip(shape).background(brand).clickable {
                                if (Downloads.items.isNotEmpty()) player.play(Downloads.items, 0)
                                else android.widget.Toast.makeText(ctx, Tr.t("Belum ada unduhan."), android.widget.Toast.LENGTH_SHORT).show()
                            },
                            Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(NafIcons.Download, null, tint = Ink, modifier = Modifier.size(30.dp))
                                Text(Tr.t("Diunduh"), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        idx == 8 -> Box(
                            Modifier.fillMaxSize().clip(shape).background(Color.White.copy(.10f)).clickable {
                                if (songs.isNotEmpty()) player.play(songs.shuffled(), 0)
                            },
                            Alignment.Center
                        ) { Icon(NafIcons.Shuffle, Tr.t("Acak"), tint = Snow, modifier = Modifier.size(30.dp)) }
                        else -> songs.getOrNull(idx - 1)?.let { song ->
                            Box(
                                Modifier.fillMaxSize().clip(shape).background(brand)
                                    .combinedClickable(onClick = { player.play(songs, idx - 1) }, onLongClick = { onHide(song) })
                            ) {
                                ArtImage(song.mediaMetadata.artworkUri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                Box(
                                    Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(.72f))))
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text(song.mediaMetadata.title?.toString().orEmpty(), color = Color.White, fontSize = 11.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Box(
                                    Modifier.align(Alignment.Center).size(30.dp).clip(CircleShape).background(Color.Black.copy(.45f)),
                                    Alignment.Center
                                ) { Icon(NafIcons.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPicks(songs: List<MediaItem>, player: PlayerState) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        songs.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { col, song ->
                    val active = player.current?.mediaId == song.mediaId
                    Row(
                        Modifier.weight(1f).height(60.dp).jelly(18.dp) { player.play(songs, row * 2 + col) }
                            .nafPanel(18.dp, if (active) Green else Blue, if (active) 1f else .5f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtImage(song.mediaMetadata.artworkUri, null, Modifier.size(60.dp), contentScale = ContentScale.Crop)
                        Text(song.mediaMetadata.title?.toString().orEmpty(), color = if (active) Green else Snow, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                        if (active && player.playing) Box(Modifier.padding(end = 10.dp)) { Bars(Green) }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
