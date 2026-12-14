package com.nafwave.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Friendship
import com.nafwave.app.playback.Message
import com.nafwave.app.playback.Person
import com.nafwave.app.playback.Social
import kotlinx.coroutines.delay

@Composable
fun FriendsScreen(
    onChat: (Person) -> Unit, onProfile: (Person) -> Unit, onPlaylist: (com.nafwave.app.playback.PlaylistInfo) -> Unit,
    onTogether: () -> Unit = {}, onGroups: () -> Unit = {}
) {
    if (!Social.configured) return Notice("Server belum diatur di build ini.")
    if (Social.userId == null) return Notice("Menyiapkan akunmu… pastikan internet aktif.")

    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var list by remember { mutableStateOf<List<Friendship>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Person>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var playlists by remember { mutableStateOf<List<com.nafwave.app.playback.PlaylistInfo>>(emptyList()) }
    LaunchedEffect(Unit) { task.run { list = Social.friendships(); playlists = Social.publicPlaylists() } }

    val known = list.map { it.person.id }.toSet()
    val incoming = list.filter { it.incoming && !it.accepted }
    val sent = list.filter { !it.incoming && !it.accepted }
    val friends = list.filter { it.accepted }

    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 200.dp)) {
        item {
            ActionTile("Profilku", "Streak, badge, dan recap", Icons.Rounded.AccountCircle, Green, Blue, Modifier.fillMaxWidth()) {
                onProfile(Person(Social.userId!!, "Profilku"))
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionTile("Dengar bersama", "Putar serempak", Icons.Rounded.Headphones, Violet, Color(0xFFFF6FB5), Modifier.weight(1f), onTogether)
                ActionTile("Grup", "Ngobrol ramai", Icons.Rounded.Forum, Lime, Green, Modifier.weight(1f), onGroups)
            }
            GlassField(
                query, { query = it.take(30); searched = false }, "Cari pengguna", Modifier.fillMaxWidth(),
                trailing = {
                    GlassButton("Cari", Modifier.padding(end = 6.dp), enabled = !task.busy && query.isNotBlank()) {
                        task.run { results = Social.searchUsers(query); searched = true }
                    }
                }
            )
            task.message?.let { Text(it, color = Green, modifier = Modifier.padding(top = 8.dp)) }
        }
        if (searched && results.isEmpty()) item { EmptyHint("Tidak ada pengguna.") }
        items(results, key = { "s" + it.id }) { p ->
            PersonRow(p.name, onClick = { onProfile(p) }) {
                if (p.id in known) Text("Sudah terhubung", color = Muted, fontSize = 12.sp)
                else GlassMini("Tambah", enabled = !task.busy) {
                    task.run { Social.addFriend(p.id); list = Social.friendships() }
                }
            }
        }
        if (incoming.isNotEmpty()) {
            item { SectionTitle("Permintaan masuk") }
            items(incoming, key = { "i" + it.id }) { f ->
                PersonRow(f.person.name) {
                    GlassMini("Terima", enabled = !task.busy) {
                        task.run { Social.acceptFriend(f.id); list = Social.friendships() }
                    }
                    GlassMini("Tolak", accent = Muted, enabled = !task.busy) {
                        task.run { Social.removeFriend(f.id); list = Social.friendships() }
                    }
                }
            }
        }
        if (sent.isNotEmpty()) {
            item { SectionTitle("Menunggu jawaban") }
            items(sent, key = { "o" + it.id }) { f ->
                PersonRow(f.person.name) {
                    GlassMini("Batalkan", accent = Muted, enabled = !task.busy) {
                        task.run { Social.removeFriend(f.id); list = Social.friendships() }
                    }
                }
            }
        }
        item { SectionTitle("Teman (${friends.size})") }
        if (friends.isEmpty()) item { EmptyHint("Belum ada teman. Cari nama pengguna di atas.") }
        items(friends, key = { "f" + it.id }) { f ->
            PersonRow(f.person.name, onClick = { onChat(f.person) }) {
                GlassMini("Profil") { onProfile(f.person) }
                GlassMini("Hapus", accent = Muted, enabled = !task.busy) {
                    task.run { Social.removeFriend(f.id); list = Social.friendships() }
                }
            }
        }
        item {
            SectionTitle("Playlist publik")
            if (playlists.isEmpty()) EmptyHint("Belum ada playlist publik.")
            PublicPlaylistRows(playlists, onPlaylist)
        }
    }
}

@Composable
private fun Notice(text: String) {
    EmptyHint(text, Modifier.padding(16.dp))
}

@Composable
private fun SectionTitle(text: String) {
    GlassSectionTitle(text, Green)
}

@Composable
private fun PersonRow(name: String, onClick: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit) {
    val base = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    Row(
        (if (onClick != null) base.jelly(22.dp, onClick = onClick) else base)
            .glass(22.dp, glow = Color.Black, elevation = 6.dp, sheen = false).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(name, 42.dp)
        Spacer(Modifier.width(12.dp))
        Text(name, color = Snow, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
fun ChatScreen(friend: Person, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var messages by remember { mutableStateOf<List<Message>>(emptyList()) }
    var loadFailed by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val state = rememberLazyListState()

    LaunchedEffect(friend.id) {
        while (true) {
            try {
                messages = Social.messages(friend.id)
                loadFailed = false
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                loadFailed = true
            }
            delay(3000)
        }
    }
    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) state.scrollToItem(messages.lastIndex)
    }

    Column(
        Modifier.fillMaxSize().livingEdges().driftingDots().pointerInput(Unit) { detectTapGestures {} }
            .statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        GlassTopBar(friend.name, onClose)
        if (loadFailed) Text("Gagal memuat pesan. Mencoba lagi...", color = Muted, fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 16.dp))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(messages, key = { it.id }) { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
                    Bubble(m.body, m.mine)
                }
            }
        }
        task.message?.let { Text(it, color = Green, modifier = Modifier.padding(horizontal = 16.dp)) }
        GlassField(
            text, { text = it.take(1000) }, "Tulis pesan", Modifier.padding(8.dp), singleLine = false, maxLines = 3,
            trailing = {
                GlassButton("Kirim", Modifier.padding(end = 6.dp), enabled = !task.busy && text.isNotBlank()) {
                    val body = text.trim()
                    task.run {
                        Social.send(friend.id, body)
                        text = ""
                        messages = Social.messages(friend.id)
                    }
                }
            }
        )
    }
}

@Composable
fun ProfileScreen(person: Person, onPlaylist: (com.nafwave.app.playback.PlaylistInfo) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var stats by remember { mutableStateOf<com.nafwave.app.playback.Stats?>(null) }
    var progress by remember { mutableStateOf<com.nafwave.app.playback.Progress?>(null) }
    var shared by remember { mutableStateOf<List<com.nafwave.app.playback.PlaylistInfo>>(emptyList()) }
    LaunchedEffect(person.id) {
        task.run { stats = Social.stats(person.id); progress = Social.progress(person.id); shared = Social.publicPlaylists(person.id) }
    }

    Column(
        Modifier.fillMaxSize().livingEdges().driftingDots().pointerInput(Unit) { detectTapGestures {} }
            .statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassBackButton(onClose)
            Avatar(person.name, 56.dp)
            Spacer(Modifier.width(12.dp))
            Text(person.name, color = Green, fontSize = 24.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        task.message?.let { Text(it, color = Green) }
        val s = stats
        if (s == null) {
            if (task.busy) Text("Memuat...", color = Muted)
        } else {
            Box(Modifier.stagger(0)) { StreakCard(s.streak) }
            Row(Modifier.stagger(1), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CountStat(s.friends, "Teman", Icons.Rounded.People, Blue, Modifier.weight(1f))
                CountStat(s.songs, "Lagu didengar", Icons.Rounded.MusicNote, Green, Modifier.weight(1f))
            }
            Row(Modifier.stagger(2), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CountStat(s.plays, "Total putar", Icons.Rounded.PlayArrow, Violet, Modifier.weight(1f))
                CountStat(s.ratings, "Rating diberi", Icons.Rounded.Star, Lime, Modifier.weight(1f))
            }
            if (shared.isNotEmpty()) {
                GlassSectionTitle("Playlist publik", Violet)
                PublicPlaylistRows(shared, onPlaylist)
            }
            progress?.let { BadgeList(s, it) }
            if (person.id == Social.userId) RecapSection()
        }
    }
}

private data class Badge(val name: String, val desc: String, val value: Int, val target: Int)

@Composable
private fun BadgeList(s: com.nafwave.app.playback.Stats, p: com.nafwave.app.playback.Progress) {
    val badges = listOf(
        Badge("Pendengar Baru", "Dengarkan lagu pertamamu", s.plays, 1),
        Badge("Rutin 7 Hari", "Dengar musik 7 hari beruntun", p.bestStreak, 7),
        Badge("Rutin 30 Hari", "Dengar musik 30 hari beruntun", p.bestStreak, 30),
        Badge("Setia", "Putar satu lagu 10 kali", p.topSong, 10),
        Badge("Sangat Setia", "Putar satu lagu 50 kali", p.topSong, 50),
        Badge("Kolektor", "Dengar 50 lagu berbeda", s.songs, 50),
        Badge("Kritikus", "Beri rating 10 lagu", s.ratings, 10),
        Badge("Komentator", "Tulis 10 komentar", p.comments, 10),
        Badge("Sosialita", "Punya 5 teman", s.friends, 5),
        Badge("Maraton", "Total 500 putaran", s.plays, 500)
    )
    GlassSectionTitle("Badge (${badges.count { it.value >= it.target }}/${badges.size})", Lime)
    badges.sortedByDescending { it.value >= it.target }.forEach { b ->
        BadgeRow(b.name, b.desc, b.value, b.target)
    }
}

@Composable
private fun RecapSection() {
    var yearly by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(java.time.LocalDate.now().withDayOfMonth(1)) }
    var recap by remember { mutableStateOf<com.nafwave.app.playback.Recap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val today = java.time.LocalDate.now()
    val from = if (yearly) anchor.withDayOfYear(1) else anchor
    val to = if (yearly) from.plusYears(1).minusDays(1) else from.plusMonths(1).minusDays(1)
    val label = if (yearly) "${from.year}" else
        from.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale("id", "ID")))

    LaunchedEffect(from, to) {
        recap = null
        error = null
        try {
            recap = Social.recap(from.toString(), to.toString())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Gagal memuat recap."
        }
    }

    GlassSectionTitle("Recap", Blue)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassChip("Bulanan", !yearly, Blue) { yearly = false }
        GlassChip("Tahunan", yearly, Blue) { yearly = true }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        GlassMini("‹") { anchor = if (yearly) anchor.minusYears(1) else anchor.minusMonths(1) }
        Text(label, color = Green, modifier = Modifier.weight(1f))
        GlassMini("›", enabled = to < today) { anchor = if (yearly) anchor.plusYears(1) else anchor.plusMonths(1) }
    }
    error?.let { Text(it, color = Green) }
    val r = recap
    if (r == null) {
        if (error == null) Text("Memuat...", color = Muted)
    } else if (r.plays == 0) {
        EmptyHint("Belum ada lagu yang didengar di periode ini.")
    } else GlassCard(Modifier.fillMaxWidth(), glow = Violet, dots = true) {
        Text("${r.plays} putaran · ${r.songs} lagu · ${r.days} hari aktif", color = Snow)
        Text("Lagu teratas", color = Muted, fontSize = 13.sp)
        r.topSongs.forEachIndexed { i, s ->
            Text("${i + 1}. ${s.label}${s.sub?.let { " – $it" } ?: ""} (${s.n}x)", color = Snow, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (r.topArtists.isNotEmpty()) {
            Text("Artis teratas", color = Muted, fontSize = 13.sp)
            r.topArtists.forEachIndexed { i, a -> Text("${i + 1}. ${a.label} (${a.n}x)", color = Snow) }
        }
    }
    Spacer(Modifier.height(24.dp))
}
