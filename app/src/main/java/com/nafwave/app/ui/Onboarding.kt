package com.nafwave.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nafwave.app.playback.Taste
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class Pick(val name: String, val image: String?)

private val fallbackGenres = listOf("Pop", "Rock", "Hip Hop", "R&B", "Dangdut", "Indie", "K-Pop", "EDM", "Jazz", "Metal")
private val fallbackArtists = listOf("Tulus", "Sheila On 7", "Hindia", "Mahalini", "Taylor Swift", "The Weeknd",
    "BTS", "Coldplay", "Bruno Mars", "OneRepublic", "Dewa 19", "Nadin Amizah")

/** Gambar genre dan artis dari API publik Deezer (tanpa kunci). Gagal = pakai daftar bawaan tanpa gambar. */
private suspend fun deezer(path: String, fallback: List<String>): List<Pick> = withContext(Dispatchers.IO) {
    runCatching {
        val data = JSONObject(java.net.URL("https://api.deezer.com/$path").readText()).getJSONArray("data")
        (0 until data.length()).map { data.getJSONObject(it) }
            .filter { it.optInt("id") != 0 }
            .map { Pick(it.getString("name"), it.optString("picture_medium").ifBlank { null }) }
    }.getOrNull()?.distinctBy { it.name }?.takeIf { it.isNotEmpty() } ?: fallback.map { Pick(it, null) }
}

private val SetSaver = listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toSet() })
private const val LAST = 7

@Composable
fun Onboarding() {
    val context = LocalContext.current
    var country by rememberSaveable { mutableStateOf("ID") }
    var language by rememberSaveable { mutableStateOf("English") }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf("") }
    var genres by rememberSaveable(stateSaver = SetSaver) { mutableStateOf(emptySet<String>()) }
    var artists by rememberSaveable(stateSaver = SetSaver) { mutableStateOf(emptySet<String>()) }
    var genreList by remember { mutableStateOf<List<Pick>?>(null) }
    var artistList by remember { mutableStateOf<List<Pick>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Pick>?>(null) }
    LaunchedEffect(Unit) { genreList = deezer("genre", fallbackGenres) }
    LaunchedEffect(Unit) { artistList = deezer("chart/0/artists?limit=45", fallbackArtists) }
    // Cari artis lain (tertunda 400 ms agar tidak membebani jaringan saat mengetik).
    LaunchedEffect(query) {
        if (query.isBlank()) { found = null; return@LaunchedEffect }
        kotlinx.coroutines.delay(400)
        found = deezer("search/artist?limit=30&q=" + java.net.URLEncoder.encode(query.trim(), "UTF-8"), emptyList())
            .takeIf { it.isNotEmpty() } ?: emptyList()
    }
    BackHandler(step > 0) { step-- }

    Column(
        Modifier.fillMaxSize().livingEdges().systemBarsPadding().imePadding().padding(20.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(step > 0) {
                Text("←", color = Snow, fontSize = 24.sp, modifier = Modifier.bounceClick { step-- }.padding(end = 14.dp))
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(LAST + 1) { i ->
                    val fill by animateFloatAsState(if (i <= step) 1f else 0f, tween(450), label = "seg")
                    Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color.White.copy(.14f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(Lime))
                    }
                }
            }
        }
        AnimatedContent(
            step, Modifier.weight(1f),
            transitionSpec = {
                val way = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(460, easing = FastOutSlowInEasing)) { it / 3 * way } +
                    fadeIn(tween(360, delayMillis = 90)) + scaleIn(tween(460), initialScale = .94f)) togetherWith
                    (slideOutHorizontally(tween(300)) { -it / 4 * way } + fadeOut(tween(180)) + scaleOut(tween(300), targetScale = .96f))
            },
            label = "step"
        ) { current ->
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                when (current) {
                    0 -> MadeInIndonesia()
                    1 -> CountryStep(country) { country = it; savePref(context, "app_country", it) }
                    2 -> LanguageStep(language) { language = it; savePref(context, "app_language", it); com.nafwave.app.playback.Tr.setLanguage(it, languageNames) }
                    3 -> Welcome()
                    4 -> Picker("Kamu suka genre apa?", genreList, genres, RoundedCornerShape(24.dp)) { genres = genres.toggle(it) }
                    5 -> {
                        // Artis hasil pencarian tampil lebih dulu, yang sudah dipilih tetap terlihat.
                        val base = artistList.orEmpty()
                        val shown = if (query.isBlank()) artistList
                            else ((base.filter { it.name in artists }) + found.orEmpty()).distinctBy { it.name }
                        Picker("Artis favoritmu?", shown, artists, CircleShape, search = query,
                            onSearch = { query = it.take(40) }) { artists = artists.toggle(it) }
                    }
                    6 -> {
                        Heading("Siapa namamu?")
                        Text("Dipakai sebagai nama penggunamu di komentar, chat, dan dengar bersama.", color = Muted, modifier = Modifier.fillMaxWidth())
                        NamePreview(name)
                        GlassField(name, { name = it.take(30) }, "Nama pengguna", Modifier.padding(top = 16.dp))
                    }
                    else -> Donate()
                }
            }
        }
        if (step in 4..5) GlassMini("Lewati", Modifier.align(Alignment.CenterHorizontally), accent = Muted) { step++ }
        NextButton(
            when (step) { 0 -> "Mulai"; LAST -> "Masuk ke NafWave"; else -> "Lanjut" },
            enabled = step != 6 || name.isNotBlank()
        ) { if (step < LAST) step++ else Taste.save(name.trim(), genres, artists) }
    }
}

/** Masuk bertahap: tiap elemen naik dan muncul bergiliran. */
@Composable
private fun Modifier.rise(order: Int): Modifier {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(order * 90L)
        a.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    return graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 28.dp.toPx() }
}

@Composable
private fun NextButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (enabled) Lime else Color.White.copy(.10f), label = "next")
    Row(
        Modifier.padding(top = 10.dp).fillMaxWidth().height(60.dp).bounceClick(enabled, onClick)
            .clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = if (enabled) Ink else Muted, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text("→", color = if (enabled) Ink else Muted, fontSize = 22.sp)
    }
}

@Composable
private fun NamePreview(name: String) {
    Row(
        Modifier.padding(top = 24.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(.07f)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(Lime), Alignment.Center) {
            Text(name.trim().take(1).uppercase().ifEmpty { "?" }, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Black)
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(name.trim().ifEmpty { "Namamu" }, color = Snow, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("Begini kamu terlihat oleh teman", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Vinyl(dim: androidx.compose.ui.unit.Dp) {
    val spin by rememberInfiniteTransition(label = "vinyl").animateFloat(
        0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "spin"
    )
    Box(Modifier.size(dim), Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = spin }) {
            val r = size.minDimension / 2
            drawCircle(Color(0xFF0B0D12), r)
            for (i in 0..9) drawCircle(Color.White.copy(.08f), r * (.42f + i * .058f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            drawArc(Color.White.copy(.09f), -50f, 40f, true)
            drawArc(Color.White.copy(.09f), 130f, 40f, true)
        }
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(com.nafwave.app.R.drawable.logo), "NafWave",
            Modifier.size(dim * .4f).graphicsLayer { rotationZ = spin }.clip(CircleShape),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
private fun Equalizer(modifier: Modifier) {
    val phase by rememberInfiniteTransition(label = "eq").animateFloat(
        0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "p"
    )
    androidx.compose.foundation.Canvas(modifier) {
        val step = size.width / 28
        for (i in 0 until 28) {
            val h = size.height * (.25f + .75f * kotlin.math.abs(kotlin.math.sin(phase + i * .55f)))
            drawRoundRect(Lime, androidx.compose.ui.geometry.Offset(i * step, size.height - h),
                androidx.compose.ui.geometry.Size(step * .55f, h),
                androidx.compose.ui.geometry.CornerRadius(step, step))
        }
    }
}

@Composable
private fun ColumnScope.Welcome() {
    Spacer(Modifier.weight(.6f))
    Equalizer(Modifier.fillMaxWidth().height(72.dp).rise(0))
    Heading("Selamat datang\ndi NafWave")
    Text("Jawab 3 pertanyaan singkat supaya beranda pas untukmu.", color = Muted, modifier = Modifier.fillMaxWidth().rise(1))
    Spacer(Modifier.height(20.dp))
    listOf(
        "Dengar bareng" to "Putar lagu yang sama bersama teman",
        "Lirik berjalan" to "Ikuti kata demi kata sambil mendengar",
        "Teman & chat" to "Ngobrol soal lagu di satu tempat"
    ).forEachIndexed { i, (title, desc) ->
        Row(
            Modifier.padding(bottom = 10.dp).fillMaxWidth().rise(i + 2).clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(.07f)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(5.dp).height(36.dp).clip(CircleShape).background(Lime))
            Column(Modifier.padding(start = 14.dp)) {
                Text(title, color = Snow, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(desc, color = Muted, fontSize = 13.sp)
            }
        }
    }
    Spacer(Modifier.weight(1f))
}

private fun Set<String>.toggle(value: String) = if (value in this) this - value else this + value

@Composable
private fun Heading(text: String) {
    Text(text, color = Snow, fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Black,
        modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 12.dp).rise(0))
}

@Composable
private fun ColumnScope.Picker(
    title: String, items: List<Pick>?, selected: Set<String>,
    shape: androidx.compose.ui.graphics.Shape, search: String? = null, onSearch: (String) -> Unit = {},
    onPick: (String) -> Unit
) {
    Heading(title)
    Text(if (selected.isEmpty()) "Boleh pilih beberapa" else "${selected.size} dipilih", color = Muted, modifier = Modifier.fillMaxWidth())
    if (search != null) GlassField(search, onSearch, "Cari artis lain…", Modifier.padding(top = 10.dp))
    if (items == null) {
        Box(Modifier.weight(1f), Alignment.Center) { LoadingDots() }
        return
    }
    if (items.isEmpty()) {
        Box(Modifier.weight(1f), Alignment.Center) { Text("Tidak ditemukan", color = Muted) }
        return
    }
    LazyVerticalGrid(
        GridCells.Fixed(3), Modifier.weight(1f), contentPadding = PaddingValues(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(items, key = { it.name }) { pick ->
            val on = pick.name in selected
            val scale by animateFloatAsState(if (on) .9f else 1f, spring(dampingRatio = .35f), label = "pick")
            Column(
                Modifier.graphicsLayer { scaleX = scale; scaleY = scale }.bounceClick { onPick(pick.name) },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)
                        .background(Brush.linearGradient(listOf(Green, Blue)))
                        .border(if (on) 3.dp else 0.dp, if (on) Lime else Color.Transparent, shape),
                    Alignment.Center
                ) {
                    ArtImage(pick.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    androidx.compose.animation.AnimatedVisibility(on, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Lime), Alignment.Center) {
                            Icon(NafIcons.Check, "Dipilih", tint = Ink)
                        }
                    }
                }
                Text(pick.name, color = if (on) Lime else Snow, fontSize = 13.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

private const val DONATION_NUMBER = "082125050890"

@Composable
private fun Donate() {
    val context = LocalContext.current
    Spacer(Modifier.height(24.dp))
    Heading("Dukung NafWave?")
    Text(
        "Donasi sepenuhnya sukarela. Kamu bisa langsung masuk tanpa berdonasi.\n\n" +
            "Tombol di bawah menyalin nomor lalu langsung membuka aplikasinya. " +
            "Pilih kirim/transfer, lalu tempel nomornya.",
        color = Muted, textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(20.dp))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(.08f))
            .bounceClick { copyNumber(context) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("+62 821-2505-0890", color = Snow, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text("Salin", color = Lime, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(16.dp))
    Wallet("GoPay", "gopay.co.id", Color(0xFF00AED6)) { open(context, "com.gojek.gopay", "com.gojek.app") }
    Spacer(Modifier.height(12.dp))
    Wallet("DANA", "dana.id", Color(0xFF118EEA)) { open(context, "id.dana") }
}

@Composable
private fun Wallet(label: String, domain: String, color: Color, onClick: () -> Unit) {
    Button(
        onClick, Modifier.fillMaxWidth().height(64.dp), shape = RoundedCornerShape(22.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)
    ) {
        AsyncImage(
            "https://www.google.com/s2/favicons?domain=$domain&sz=128", null,
            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)
        )
        Spacer(Modifier.width(14.dp))
        Text("Donasi lewat $label", fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

/** Menyalin nomor lalu membuka aplikasi dompet pertama yang terpasang, atau Play Store. */
private fun copyNumber(context: Context) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
        .setPrimaryClip(ClipData.newPlainText("Nomor donasi", DONATION_NUMBER))
    Toast.makeText(context, com.nafwave.app.playback.Tr.t("Nomor disalin: $DONATION_NUMBER"), Toast.LENGTH_LONG).show()
}

private fun open(context: Context, vararg packages: String) {
    copyNumber(context)
    val intent = packages.firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) }
        ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${packages.first()}"))
    runCatching { context.startActivity(intent) }
}

private fun savePref(c: Context, key: String, value: String) =
    c.getSharedPreferences("nafwave_ext", Context.MODE_PRIVATE).edit().putString(key, value).apply()

private fun flagOf(code: String) = code.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")

/** Bendera Indonesia yang berkibar: potongan vertikal merah-putih digeser mengikuti gelombang. */
@Composable
private fun WavingFlag(modifier: Modifier = Modifier) {
    val phase by rememberInfiniteTransition(label = "flag").animateFloat(
        0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "phase"
    )
    androidx.compose.foundation.Canvas(modifier) {
        val strips = 48
        val w = size.width / strips
        val h = size.height * 0.8f
        for (i in 0 until strips) {
            val dy = kotlin.math.sin(phase + i * 0.22f) * size.height * 0.06f
            val top = size.height * 0.1f + dy
            drawRect(Color(0xFFE70011), androidx.compose.ui.geometry.Offset(i * w, top), androidx.compose.ui.geometry.Size(w + 1f, h / 2))
            drawRect(Color.White, androidx.compose.ui.geometry.Offset(i * w, top + h / 2), androidx.compose.ui.geometry.Size(w + 1f, h / 2))
        }
    }
}

@Composable
private fun ColumnScope.MadeInIndonesia() {
    Spacer(Modifier.weight(.5f))
    Box(Modifier.fillMaxWidth().rise(0), Alignment.Center) { Vinyl(220.dp) }
    Spacer(Modifier.weight(1f))
    WavingFlag(Modifier.align(Alignment.Start).size(width = 60.dp, height = 40.dp).rise(2))
    Text("Dibuat di\nIndonesia.", color = Snow, fontSize = 46.sp, lineHeight = 50.sp, fontWeight = FontWeight.Black,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).rise(3))
    Text("Oleh satu orang: Nafis.", color = Lime, fontSize = 19.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 16.dp).rise(4))
}

@Composable
private fun ColumnScope.CountryStep(selected: String, onPick: (String) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val countries = remember {
        java.util.Locale.getISOCountries().map { it to java.util.Locale("", it).getDisplayCountry(java.util.Locale.ENGLISH) }
            .filter { it.second.isNotBlank() }.sortedBy { it.second }
    }
    val wave by rememberInfiniteTransition(label = "cw").animateFloat(
        -8f, 8f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "w"
    )
    Heading("Kamu berasal dari negara mana?")
    GlassField(q, { q = it.take(30) }, "Cari negara")
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f).padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(countries.filter { q.isBlank() || it.second.contains(q.trim(), true) }) { (code, name) ->
            val on = code == selected
            Column(
                Modifier.clip(RoundedCornerShape(18.dp))
                    .background(if (on) Lime.copy(alpha = .22f) else Color.White.copy(alpha = .06f))
                    .border(1.dp, if (on) Lime else Color.Transparent, RoundedCornerShape(18.dp))
                    .clickable { onPick(code) }.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(flagOf(code), fontSize = 34.sp, modifier = Modifier.graphicsLayer {
                    if (on) { rotationZ = wave; scaleX = 1.15f; scaleY = 1.15f }
                })
                Text(name, color = Snow, fontSize = 11.sp, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ColumnScope.LanguageStep(selected: String, onPick: (String) -> Unit) {
    Heading("Mau pakai bahasa apa?")
    Text("Bahasa bawaan: English", color = Muted, modifier = Modifier.fillMaxWidth())
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f).padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(languageNames) { name ->
            val on = name == selected
            Box(
                Modifier.clip(RoundedCornerShape(16.dp))
                    .background(if (on) Lime.copy(alpha = .22f) else Color.White.copy(alpha = .06f))
                    .border(1.dp, if (on) Lime else Color.Transparent, RoundedCornerShape(16.dp))
                    .clickable { onPick(name) }.padding(14.dp),
                contentAlignment = Alignment.Center
            ) { Text(name, color = Snow, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1) }
        }
    }
}
