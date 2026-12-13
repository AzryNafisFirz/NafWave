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
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
            OutlinedButton(onClick = { onProfile(Person(Social.userId!!, "Profilku")) }, Modifier.fillMaxWidth()) {
                Text("Profilku")
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onTogether, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)) { Text("Dengar bersama") }
                Button(onClick = onGroups, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)) { Text("Grup") }
            }
            OutlinedTextField(
                query, { query = it.take(30); searched = false }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Cari pengguna") },
                trailingIcon = {
                    TextButton(enabled = !task.busy && query.isNotBlank(), onClick = {
                        task.run { results = Social.searchUsers(query); searched = true }
                    }) { Text("Cari") }
                }
            )
            task.message?.let { Text(it, color = Green, modifier = Modifier.padding(top = 8.dp)) }
        }
        if (searched && results.isEmpty()) item { Text("Tidak ada pengguna.", color = Muted, modifier = Modifier.padding(top = 8.dp)) }
        items(results, key = { "s" + it.id }) { p ->
            PersonRow(p.name, onClick = { onProfile(p) }) {
                if (p.id in known) Text("Sudah terhubung", color = Muted, fontSize = 12.sp)
                else TextButton(enabled = !task.busy, onClick = {
                    task.run { Social.addFriend(p.id); list = Social.friendships() }
                }) { Text("Tambah") }
            }
        }
        if (incoming.isNotEmpty()) {
            item { SectionTitle("Permintaan masuk") }
            items(incoming, key = { "i" + it.id }) { f ->
                PersonRow(f.person.name) {
                    TextButton(enabled = !task.busy, onClick = {
                        task.run { Social.acceptFriend(f.id); list = Social.friendships() }
                    }) { Text("Terima") }
                    TextButton(enabled = !task.busy, onClick = {
                        task.run { Social.removeFriend(f.id); list = Social.friendships() }
                    }) { Text("Tolak", color = Muted) }
                }
            }
        }
        if (sent.isNotEmpty()) {
            item { SectionTitle("Menunggu jawaban") }
            items(sent, key = { "o" + it.id }) { f ->
                PersonRow(f.person.name) {
                    TextButton(enabled = !task.busy, onClick = {
                        task.run { Social.removeFriend(f.id); list = Social.friendships() }
                    }) { Text("Batalkan", color = Muted) }
                }
            }
        }
        item { SectionTitle("Teman (${friends.size})") }
        if (friends.isEmpty()) item { Text("Belum ada teman. Cari nama pengguna di atas.", color = Muted) }
        items(friends, key = { "f" + it.id }) { f ->
            PersonRow(f.person.name, onClick = { onChat(f.person) }) {
                TextButton(onClick = { onProfile(f.person) }) { Text("Profil") }
                TextButton(enabled = !task.busy, onClick = {
                    task.run { Social.removeFriend(f.id); list = Social.friendships() }
                }) { Text("Hapus", color = Muted) }
            }
        }
        item {
            SectionTitle("Playlist publik")
            if (playlists.isEmpty()) Text("Belum ada playlist publik.", color = Muted)
            PublicPlaylistRows(playlists, onPlaylist)
        }
    }
}

@Composable
private fun Notice(text: String) {
    Text(text, color = Muted, modifier = Modifier.padding(16.dp))
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Snow, fontSize = 18.sp, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
}

@Composable
private fun PersonRow(name: String, onClick: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, color = Snow, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        Modifier.fillMaxSize().background(Ink).pointerInput(Unit) { detectTapGestures {} }
            .statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.ArrowBack, "Kembali", tint = Snow) }
            Text(friend.name, color = Green, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (loadFailed) Text("Gagal memuat pesan. Mencoba lagi...", color = Muted, fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 16.dp))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(messages, key = { it.id }) { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
                    Text(
                        m.body, color = if (m.mine) Ink else Snow,
                        modifier = Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (m.mine) Green else Blue.copy(.25f)).padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
        task.message?.let { Text(it, color = Green, modifier = Modifier.padding(horizontal = 16.dp)) }
        OutlinedTextField(
            text, { text = it.take(1000) }, Modifier.fillMaxWidth().padding(8.dp), label = { Text("Pesan") }, maxLines = 3,
            trailingIcon = {
                TextButton(enabled = !task.busy && text.isNotBlank(), onClick = {
                    val body = text.trim()
                    task.run {
                        Social.send(friend.id, body)
                        text = ""
                        messages = Social.messages(friend.id)
                    }
                }) { Text("Kirim") }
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
        Modifier.fillMaxSize().background(Ink).pointerInput(Unit) { detectTapGestures {} }
            .statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.ArrowBack, "Kembali", tint = Snow) }
            Text(person.name, color = Green, fontSize = 24.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        task.message?.let { Text(it, color = Green) }
        val s = stats
        if (s == null) {
            if (task.busy) Text("Memuat...", color = Muted)
        } else {
            StatCard("${s.streak} hari", "Streak mendengar", Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("${s.friends}", "Teman", Modifier.weight(1f))
                StatCard("${s.songs}", "Lagu didengar", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("${s.plays}", "Total putar", Modifier.weight(1f))
                StatCard("${s.ratings}", "Rating diberi", Modifier.weight(1f))
            }
            if (shared.isNotEmpty()) {
                Text("Playlist publik", color = Snow, fontSize = 18.sp)
                PublicPlaylistRows(shared, onPlaylist)
            }
            progress?.let { BadgeList(s, it) }
            if (person.id == Social.userId) RecapSection()
        }
    }
}

@Composable
private fun StatCard(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(Green.copy(.10f)).padding(16.dp)) {
        Text(value, color = Green, fontSize = 28.sp)
        Text(label, color = Muted, fontSize = 13.sp)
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
    Text("Badge (${badges.count { it.value >= it.target }}/${badges.size})", color = Snow, fontSize = 18.sp)
    badges.sortedByDescending { it.value >= it.target }.forEach { b ->
        val done = b.value >= b.target
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(if (done) Green.copy(.14f) else Snow.copy(.05f)).padding(12.dp)
        ) {
            Text(b.name, color = if (done) Green else Muted, fontSize = 16.sp)
            Text(if (done) b.desc else "${b.desc} · ${b.value}/${b.target}", color = Muted, fontSize = 12.sp)
        }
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

    Text("Recap", color = Snow, fontSize = 18.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (yearly) Button(onClick = {}) { Text("Tahunan") } else OutlinedButton(onClick = { yearly = true }) { Text("Tahunan") }
        if (!yearly) Button(onClick = {}) { Text("Bulanan") } else OutlinedButton(onClick = { yearly = false }) { Text("Bulanan") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { anchor = if (yearly) anchor.minusYears(1) else anchor.minusMonths(1) }) { Text("‹") }
        Text(label, color = Green, modifier = Modifier.weight(1f))
        TextButton(enabled = to < today, onClick = { anchor = if (yearly) anchor.plusYears(1) else anchor.plusMonths(1) }) { Text("›") }
    }
    error?.let { Text(it, color = Green) }
    val r = recap
    if (r == null) {
        if (error == null) Text("Memuat...", color = Muted)
    } else if (r.plays == 0) {
        Text("Belum ada lagu yang didengar di periode ini.", color = Muted)
    } else {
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
