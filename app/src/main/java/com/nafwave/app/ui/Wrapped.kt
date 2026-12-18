package com.nafwave.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import com.nafwave.app.playback.PlayLog
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.Tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val fire = Color(0xFFE0B070)

private fun milestone(days: Int): Pair<String, Int> {
    val steps = listOf(1 to "Lilin", 3 to "Obor", 7 to "Api unggun", 14 to "Mercusuar", 30 to "Matahari")
    val next = steps.firstOrNull { it.first > days }
    return if (next == null) "Matahari" to 0 else next.second to (next.first - days)
}

/** Kartu streak di Beranda: api, jumlah hari beruntun, dan target lencana berikutnya. */
@Composable
fun HomeStreakCard(days: Int, animate: Boolean, longest: Int = 0, musicDays: Int = 0, onClick: () -> Unit) {
    val pulse = if (animate) rememberInfiniteTransition(label = "homefire").animateFloat(
        .92f, 1.1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "homepulse"
    ).value else 1f
    val (nextName, left) = milestone(days)
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().jelly(26.dp, onClick = onClick)
            .nafPanel(26.dp, fire, .7f).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            NafIcons.LocalFireDepartment, null,
            Modifier.size(64.dp).graphicsLayer { scaleX = pulse; scaleY = pulse },
            tint = if (days > 0) fire else Muted.copy(.5f)
        )
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("$days", color = Snow, fontSize = 34.sp, fontWeight = FontWeight.Black)
            Text(Tr.t("hari beruntun"), color = Snow, fontWeight = FontWeight.SemiBold)
            Text(
                if (days == 0) Tr.t("Dengarkan satu lagu untuk menyalakan api pertamamu.")
                else if (left > 0) "$left " + Tr.t("hari lagi menuju") + " $nextName"
                else Tr.t("Api terbesar sudah menyala. Pertahankan!"),
                color = Muted, fontSize = 13.sp
            )
            if (musicDays > 0) Text(
                Tr.t("Terpanjang") + " $longest · " + Tr.t("Hari bermusik") + " $musicDays",
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)
            )
        }
        Icon(NafIcons.ChevronRight, null, tint = Muted)
    }
}

private val dayLetter = mapOf(
    java.time.DayOfWeek.MONDAY to "S", java.time.DayOfWeek.TUESDAY to "S", java.time.DayOfWeek.WEDNESDAY to "R",
    java.time.DayOfWeek.THURSDAY to "K", java.time.DayOfWeek.FRIDAY to "J", java.time.DayOfWeek.SATURDAY to "S",
    java.time.DayOfWeek.SUNDAY to "M"
)

/** Tujuh batang waktu mendengar, hari ini di paling kanan. */
@Composable
fun WeekBars(days: List<Pair<java.time.LocalDate, Long>>) {
    val max = (days.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
    Column(Modifier.fillMaxWidth().nafPanel(22.dp, Green, .5f).padding(14.dp)) {
        Text(Tr.t("Pekan ini"), color = Snow, fontWeight = FontWeight.Bold)
        val total = days.sumOf { it.second }
        Text(
            if (total == 0L) Tr.t("Belum ada musik pekan ini.") else formatListen(total),
            color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp)
        )
        Row(Modifier.fillMaxWidth().height(80.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            days.forEach { (d, ms) ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Box(
                        Modifier.fillMaxWidth().height((52f * ms / max).coerceAtLeast(4f).dp).clip(RoundedCornerShape(6.dp))
                            .background(if (ms > 0) Green else Snow.copy(.12f))
                    )
                    Text(dayLetter[d.dayOfWeek].orEmpty(), color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

/** "Selera kamu": lagu yang sudah akrab, yang baru, atau campuran keduanya bergantian. */
@Composable
fun TasteMix(familiar: List<MediaItem>, fresh: List<MediaItem>, player: PlayerState) {
    var tab by remember { mutableIntStateOf(1) }
    val mixed = remember(familiar, fresh) {
        (0 until maxOf(familiar.size, fresh.size)).flatMap { i -> listOfNotNull(familiar.getOrNull(i), fresh.getOrNull(i)) }
            .distinctBy { it.mediaId }
    }
    val lists = listOf(familiar, mixed, fresh)
    val names = listOf("Akrab", "Campur", "Baru")
    val titles = listOf("Lagu yang sudah akrab", "Akrab dan baru, bergantian", "Lagu baru untukmu")
    val list = lists[tab]
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { i, n ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .background(if (i == tab) Snow else Snow.copy(.08f))
                        .jelly(18.dp) { tab = i }.padding(12.dp)
                ) {
                    Text(Tr.t(n), color = if (i == tab) Ink else Snow, fontWeight = FontWeight.Bold)
                    Text(
                        if (lists[i].isEmpty()) Tr.t("Belum ada") else "${lists[i].size} " + Tr.t("lagu"),
                        color = if (i == tab) Ink.copy(.7f) else Muted, fontSize = 12.sp
                    )
                }
            }
        }
        Column(Modifier.fillMaxWidth().nafPanel(24.dp, Blue, .5f).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Tr.t(titles[tab]), color = Snow, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("${list.size} " + Tr.t("lagu"), color = Muted, fontSize = 13.sp)
                }
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(Snow)
                        .jelly(23.dp, enabled = list.isNotEmpty()) { player.play(list, 0) },
                    Alignment.Center
                ) { Icon(NafIcons.PlayArrow, null, tint = Ink) }
            }
            list.take(3).forEachIndexed { i, song -> SongRow(song) { player.play(list, i) } }
        }
    }
}

/** Banner Wrapped di Beranda (tampil di bulan Desember). */
@Composable
fun WrappedBanner(year: Int, onClick: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().jelly(24.dp, onClick = onClick)
            .background(Brush.linearGradient(listOf(Color(0xFF6B5BA8), Color(0xFF3E4A8F))), RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(.2f)), Alignment.Center) {
            Text("${year % 100}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Wrapped $year " + Tr.t("sudah tiba"), color = Color.White, fontWeight = FontWeight.Bold)
            Text(Tr.t("Lihat tahun musikmu dan bagikan."), color = Color.White.copy(.8f), fontSize = 13.sp)
        }
        Icon(NafIcons.ChevronRight, null, tint = Color.White)
    }
}

private data class WrappedData(
    val year: Int, val plays: Int, val ms: Long, val peakHour: Int, val peakPlays: Int, val hours: List<Int>,
    val artists: Int, val songs: Int, val albums: Int,
    val topSongs: List<Pair<PlayLog.Entry, Int>>, val topArtists: List<Pair<String, Int>>
)

private fun buildWrapped(entries: List<PlayLog.Entry>, ms: Long, year: Int): WrappedData {
    val zone = java.time.ZoneId.systemDefault()
    val hours = IntArray(24)
    entries.forEach { hours[java.time.Instant.ofEpochMilli(it.at).atZone(zone).hour]++ }
    val peak = hours.indices.maxByOrNull { hours[it] } ?: 0
    return WrappedData(
        year, entries.size, ms, peak, hours[peak], hours.toList(),
        entries.map { it.artist }.filter { it.isNotBlank() }.toSet().size,
        entries.map { it.id }.toSet().size,
        entries.mapNotNull { it.album }.toSet().size,
        PlayLog.top(entries, 0L, 5),
        entries.filter { it.artist.isNotBlank() }.groupBy { it.artist }.map { it.key to it.value.size }
            .sortedByDescending { it.second }.take(5)
    )
}

private val slideColors = listOf(
    Color(0xFF3B2F6B) to Color(0xFF8E7BD1), Color(0xFF4A3A7E) to Color(0xFFA08BE0), Color(0xFF2F3E7A) to Color(0xFF7C93E0),
    Color(0xFF5B3A7A) to Color(0xFFC08BD6), Color(0xFF2E4A6B) to Color(0xFF7FB4D6), Color(0xFF5E3D6B) to Color(0xFFD69BB0),
    Color(0xFF3B2F6B) to Color(0xFFE0B8F0)
)

@Composable
private fun Big(text: String) = Text(text, color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)

@Composable
private fun Label(text: String) = Text(text, color = Color.White.copy(.85f), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)

@Composable
private fun Chip(text: String) = Text(
    text, color = Color(0xFF2A2250), fontWeight = FontWeight.Bold, fontSize = 15.sp,
    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(.85f)).padding(horizontal = 14.dp, vertical = 8.dp)
)

/** Wrapped tahunan: geser antar halaman; dihitung dari catatan pemutaran di perangkat. */
@Composable
fun WrappedScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val year = java.time.LocalDate.now().year
    var data by remember { mutableStateOf<WrappedData?>(null) }
    LaunchedEffect(Unit) {
        data = withContext(Dispatchers.IO) {
            val from = java.time.LocalDate.of(year, 1, 1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            buildWrapped(PlayLog.load(ctx).filter { it.at >= from }, PlayLog.timeSince(ctx, from), year)
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val d = data
        if (d == null) {
            Box(Modifier.fillMaxSize().background(slideColors[0].first), Alignment.Center) { LoadingDots() }
            return@Dialog
        }
        val pages = if (d.plays == 0) 1 else 7
        val pager = rememberPagerState { pages }
        Box(Modifier.fillMaxSize()) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                val (c1, c2) = slideColors[page % slideColors.size]
                Column(
                    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c1, c2))).statusBarsPadding().navigationBarsPadding()
                        .padding(horizontal = 28.dp, vertical = 72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    when {
                        d.plays == 0 -> {
                            Big("Wrapped ${d.year}")
                            Spacer(Modifier.height(16.dp))
                            Label(Tr.t("Belum ada data tahun ini. Putar beberapa lagu dulu, lalu buka lagi."))
                        }
                        page == 0 -> {
                            Big("Wrapped ${d.year}")
                            Spacer(Modifier.height(16.dp))
                            Label(Tr.t("Tahun musikmu di NafWave"))
                            Spacer(Modifier.height(24.dp))
                            Text(Tr.t("Geser untuk mulai"), color = Color.White.copy(.7f))
                        }
                        page == 1 -> {
                            Label(Tr.t("Kamu mendengarkan selama"))
                            Spacer(Modifier.height(12.dp))
                            Big(String.format(java.util.Locale.getDefault(), "%,d", d.ms / 60_000))
                            Label(Tr.t("menit"))
                            Spacer(Modifier.height(16.dp))
                            Chip(formatListen(d.ms))
                            Spacer(Modifier.height(20.dp))
                            Text(
                                Tr.t("Berdasarkan pemutaran yang tercatat di perangkat ini."),
                                color = Color.White.copy(.7f), fontSize = 13.sp, textAlign = TextAlign.Center
                            )
                        }
                        page == 2 -> {
                            Label(Tr.t("Jam puncakmu"))
                            Spacer(Modifier.height(8.dp))
                            Big(String.format("%02d.00", d.peakHour))
                            Spacer(Modifier.height(12.dp))
                            Chip("${d.peakPlays} " + Tr.t("pemutaran"))
                            Spacer(Modifier.height(24.dp))
                            val top = (d.hours.maxOrNull() ?: 1).coerceAtLeast(1)
                            Row(Modifier.fillMaxWidth().height(110.dp), verticalAlignment = Alignment.Bottom) {
                                d.hours.forEach { h ->
                                    Box(
                                        Modifier.weight(1f).padding(horizontal = 1.dp).fillMaxHeight(h.toFloat() / top).heightIn(min = 3.dp)
                                            .clip(RoundedCornerShape(3.dp)).background(Color.White.copy(if (h == top) 1f else .55f))
                                    )
                                }
                            }
                        }
                        page == 3 -> {
                            Label(Tr.t("Campuran artismu"))
                            Spacer(Modifier.height(8.dp))
                            Big("${d.artists} " + Tr.t("artis"))
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Chip("${d.songs} " + Tr.t("lagu"))
                                if (d.albums > 0) Chip("${d.albums} album")
                            }
                        }
                        page == 4 -> {
                            Label(Tr.t("Lagu teratasmu"))
                            Spacer(Modifier.height(16.dp))
                            d.topSongs.forEachIndexed { i, (e, n) ->
                                Text("${i + 1}. ${e.title}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text("${e.artist} · $n×", color = Color.White.copy(.75f), fontSize = 14.sp, maxLines = 1)
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                        page == 5 -> {
                            Label(Tr.t("Artis teratasmu"))
                            Spacer(Modifier.height(16.dp))
                            d.topArtists.forEachIndexed { i, (name, n) ->
                                Text("${i + 1}. $name", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text("$n " + Tr.t("pemutaran"), color = Color.White.copy(.75f), fontSize = 14.sp)
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                        else -> {
                            Label(Tr.t("Tahun musikmu"))
                            Spacer(Modifier.height(8.dp))
                            Big("Wrapped ${d.year}")
                            Spacer(Modifier.height(16.dp))
                            Big(String.format(java.util.Locale.getDefault(), "%,d", d.plays))
                            Label(Tr.t("pemutaran"))
                            d.topArtists.firstOrNull()?.let {
                                Spacer(Modifier.height(14.dp))
                                Chip(it.first)
                            }
                            Spacer(Modifier.height(28.dp))
                            NafButton(Tr.t("Bagikan ringkasanmu"), primary = true) {
                                val text = buildString {
                                    append("Wrapped ${d.year} NafWave: ${d.plays} pemutaran, ${formatListen(d.ms)}.")
                                    d.topArtists.firstOrNull()?.let { append(" Artis teratas: ${it.first}.") }
                                    d.topSongs.firstOrNull()?.let { append(" Lagu teratas: ${it.first.title}.") }
                                }
                                val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                                    .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                                ctx.startActivity(
                                    android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(pages) { i ->
                        Box(
                            Modifier.weight(1f).height(4.dp).clip(CircleShape)
                                .background(Color.White.copy(if (i <= pager.currentPage) .95f else .3f))
                        )
                    }
                }
                IconButton(onClick = onClose) { Icon(NafIcons.Close, Tr.t("Tutup"), tint = Color.White) }
            }
        }
    }
}
