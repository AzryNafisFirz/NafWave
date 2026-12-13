package com.nafwave.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.nafwave.app.playback.Group
import com.nafwave.app.playback.GroupMsg
import com.nafwave.app.playback.Person
import com.nafwave.app.playback.PlayerState
import com.nafwave.app.playback.Room
import com.nafwave.app.playback.Social
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val screenModifier = Modifier.fillMaxSize().background(Ink)
    .pointerInput(Unit) { detectTapGestures {} }.statusBarsPadding().navigationBarsPadding().imePadding()

@Composable
private fun TopBar(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Kembali", tint = Snow) }
        Text(title, Modifier.weight(1f), color = Green, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

/**
 * Panel chat untuk grup dan ruang. Polling hanya berjalan saat layar tampil (lifecycle STARTED), jadi hemat baterai
 * dan data; gagal jaringan memperlambat polling jadi 6 detik.
 */
@Composable
internal fun ChatPanel(modifier: Modifier, load: suspend (Long) -> List<GroupMsg>, send: suspend (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var msgs by remember { mutableStateOf<List<GroupMsg>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val state = rememberLazyListState()
    val owner = LocalLifecycleOwner.current
    val latestLoad by rememberUpdatedState(load)
    LaunchedEffect(Unit) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                try {
                    val fresh = latestLoad(msgs.lastOrNull()?.id ?: 0L)
                    if (fresh.isNotEmpty()) msgs = (msgs + fresh).distinctBy { it.id }
                    failed = false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed = true
                }
                delay(if (failed) 6000 else 2500)
            }
        }
    }
    LaunchedEffect(msgs.lastOrNull()?.id) { if (msgs.isNotEmpty()) state.scrollToItem(msgs.lastIndex) }

    Column(modifier) {
        if (failed) Text("Gagal memuat pesan. Mencoba lagi...", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(msgs, key = { it.id }) { m ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
                    if (!m.mine) Text(m.sender, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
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
            text, { text = it.take(500) }, Modifier.fillMaxWidth().padding(8.dp), label = { Text("Pesan") }, maxLines = 3,
            shape = RoundedCornerShape(20.dp),
            trailingIcon = {
                IconButton(enabled = !task.busy && text.isNotBlank(), onClick = {
                    val body = text.trim()
                    task.run {
                        send(body)
                        text = ""
                        val fresh = load(msgs.lastOrNull()?.id ?: 0L)
                        if (fresh.isNotEmpty()) msgs = (msgs + fresh).distinctBy { it.id }
                    }
                }) { Icon(Icons.Rounded.Send, "Kirim", tint = Lime) }
            }
        )
    }
}

// ---------------------------------------------------------------- Dengar bersama

@Composable
fun TogetherScreen(player: PlayerState, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    val context = LocalContext.current
    var code by rememberSaveable { mutableStateOf<String?>(null) }
    var host by rememberSaveable { mutableStateOf(false) }
    var entry by rememberSaveable { mutableStateOf("") }
    var room by remember { mutableStateOf<Room?>(null) }
    var gone by remember { mutableStateOf(false) }

    fun leave() {
        val c = code
        // Fire-and-forget: tetap jalan walau layar sudah ditutup.
        if (c != null && host) CoroutineScope(Dispatchers.IO).launch { runCatching { Social.roomClose(c) } }
        code = null; host = false; room = null; gone = false
    }
    val exit = { leave(); onClose() }
    BackHandler(onBack = exit)

    // Host: kirim lagu, status putar, dan posisi. Hanya saat berubah/diseek, ditambah detak tiap ~6 detik.
    LaunchedEffect(code, host) {
        val c = code ?: return@LaunchedEffect
        if (!host) return@LaunchedEffect
        var lastId: String? = null
        var lastPlaying = false
        var lastPos = 0L
        var lastAt = 0L
        var tick = 0
        while (true) {
            val item = player.current
            val ctrl = player.controller
            if (item != null && ctrl != null && item.mediaId.startsWith("http")) {
                val playing = player.playing
                val pos = ctrl.currentPosition
                val now = SystemClock.elapsedRealtime()
                val expected = lastPos + if (lastPlaying) now - lastAt else 0L
                if (item.mediaId != lastId || playing != lastPlaying || abs(pos - expected) > 1500 || tick % 3 == 0) {
                    runCatching { Social.roomUpdate(c, item, playing, pos) }
                    lastId = item.mediaId; lastPlaying = playing; lastPos = pos; lastAt = now
                }
            }
            tick++
            delay(2000)
        }
    }

    // Tamu: ikuti host. Posisi target = posisi host + umur data + setengah RTT; seek hanya bila meleset > 2 detik.
    LaunchedEffect(code, host) {
        val c = code ?: return@LaunchedEffect
        if (host) return@LaunchedEffect
        while (true) {
            val t0 = SystemClock.elapsedRealtime()
            val result = runCatching { Social.roomState(c) }
            val rtt = SystemClock.elapsedRealtime() - t0
            result.onSuccess { r ->
                gone = r == null
                room = r ?: room
                val ctrl = player.controller
                val id = r?.songId
                if (r != null && ctrl != null && id != null) {
                    val target = r.positionMs + if (r.playing) r.ageMs + rtt / 2 else 0L
                    if (player.current?.mediaId != id) {
                        val item = MediaItem.Builder().setMediaId(id).setUri(id).setMediaMetadata(
                            MediaMetadata.Builder().setTitle(r.title).setArtist(r.artist)
                                .setArtworkUri(r.art?.let(Uri::parse)).build()
                        ).build()
                        ctrl.setMediaItem(item, target)
                        ctrl.prepare()
                        if (r.playing) ctrl.play() else ctrl.pause()
                    } else {
                        if (r.playing != ctrl.isPlaying) { if (r.playing) { ctrl.prepare(); ctrl.play() } else ctrl.pause() }
                        if (abs(ctrl.currentPosition - target) > 2000) ctrl.seekTo(target)
                    }
                }
            }
            delay(2000)
        }
    }

    Column(screenModifier) {
        TopBar("Dengar bersama", exit) { if (code != null) TextButton(onClick = { leave() }) { Text(if (host) "Tutup ruang" else "Keluar") } }
        val c = code
        if (c == null) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Putar lagu yang sama, di waktu yang sama, lalu ngobrol di ruang yang sama.", color = Muted)
                Button(
                    enabled = !task.busy, onClick = { task.run { code = Social.createRoom(); host = true } },
                    modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)
                ) { Text("Buat ruang baru", fontWeight = FontWeight.Bold) }
                Text("atau gabung dengan kode", color = Muted)
                OutlinedTextField(
                    entry, { entry = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(6) }, Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("Kode ruang (6 karakter)") }, shape = RoundedCornerShape(20.dp)
                )
                OutlinedButton(
                    enabled = !task.busy && entry.length == 6, onClick = {
                        task.run {
                            if (Social.roomState(entry) == null) throw IllegalStateException("Ruang tidak ditemukan atau sudah ditutup")
                            code = entry; host = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(20.dp)
                ) { Text("Gabung") }
                task.message?.let { Text(it, color = Green) }
            }
        } else {
            Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x14FFFFFF)).padding(16.dp)) {
                Text("Kode ruang", color = Muted, fontSize = 12.sp)
                Text(c, color = Lime, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 8.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { copyText(context, c) }) { Text("Salin") }
                    TextButton(onClick = { shareText(context, "Dengar bareng aku di NafWave! Kode ruang: $c") }) { Text("Bagikan") }
                }
                val r = room
                Text(
                    when {
                        host -> "Kamu host. Lagu YouTube yang kamu putar ikut terdengar oleh semua yang bergabung."
                        gone -> "Host menutup ruang ini."
                        r?.title != null -> "Mendengarkan ${r.title} — ${r.artist.orEmpty()} (host: ${r.host})"
                        else -> "Menunggu host memutar lagu…"
                    },
                    color = Snow, fontSize = 13.sp
                )
            }
            ChatPanel(Modifier.weight(1f).padding(top = 8.dp), { Social.roomChat(c, it) }, { Social.roomSend(c, it) })
        }
    }
}

private fun copyText(context: Context, text: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Kode", text))
    Toast.makeText(context, "Kode disalin", Toast.LENGTH_SHORT).show()
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(intent, "Bagikan kode").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

// ---------------------------------------------------------------- Grup

@Composable
fun GroupsScreen(onClose: () -> Unit) {
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var openName by rememberSaveable { mutableStateOf("") }
    var openMine by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var groups by remember { mutableStateOf<List<Group>?>(null) }
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(refresh) { task.run { groups = Social.groups() } }
    BackHandler { if (openId != null) { openId = null; refresh++ } else onClose() }

    val id = openId
    if (id != null) {
        GroupChat(Group(id, openName, openMine, 0), onBack = { openId = null; refresh++ })
        return
    }
    Column(screenModifier) {
        TopBar("Grup", onClose) { TextButton(onClick = { creating = true }) { Text("Buat grup") } }
        task.message?.let { Text(it, color = Green, modifier = Modifier.padding(horizontal = 16.dp)) }
        val list = groups
        when {
            list == null -> Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) { CircularProgressIndicator(color = Lime) }
            list.isEmpty() -> Text("Belum ada grup. Buat grup dan ajak temanmu.", color = Muted, modifier = Modifier.padding(20.dp))
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.id }) { g ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x14FFFFFF))
                            .bounceClick { openId = g.id; openName = g.name; openMine = g.mine }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(g.name, Modifier.weight(1f), color = Snow, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${g.count} anggota", color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
    if (creating) CreateGroupDialog(onDismiss = { creating = false }, onCreated = { creating = false; refresh++ })
}

@Composable
private fun CreateGroupDialog(onDismiss: () -> Unit, onCreated: () -> Unit) {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var name by remember { mutableStateOf("") }
    var friends by remember { mutableStateOf<List<Person>?>(null) }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(Unit) { task.run { friends = Social.friendships().filter { it.accepted }.map { it.person } } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Grup baru") },
        text = {
            Column {
                OutlinedTextField(name, { name = it.take(40) }, singleLine = true, label = { Text("Nama grup") })
                Text("Pilih teman", color = Muted, modifier = Modifier.padding(top = 12.dp))
                val list = friends
                when {
                    list == null -> CircularProgressIndicator(color = Lime)
                    list.isEmpty() -> Text("Belum punya teman. Tambah teman di tab Teman dulu.", color = Muted)
                    else -> LazyColumn(Modifier.heightIn(max = 240.dp)) {
                        items(list, key = { it.id }) { p ->
                            Row(Modifier.fillMaxWidth().bounceClick { picked = if (p.id in picked) picked - p.id else picked + p.id },
                                verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(p.id in picked, null)
                                Text(p.name, color = Snow, modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp))
                            }
                        }
                    }
                }
                task.message?.let { Text(it, color = Green) }
            }
        },
        confirmButton = {
            TextButton(enabled = !task.busy && name.isNotBlank(), onClick = {
                task.run { Social.createGroup(name.trim(), picked); onCreated() }
            }) { Text("Buat") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun GroupChat(group: Group, onBack: () -> Unit) {
    var showMembers by remember { mutableStateOf(false) }
    Column(screenModifier) {
        TopBar(group.name, onBack) { TextButton(onClick = { showMembers = true }) { Text("Anggota") } }
        ChatPanel(Modifier.weight(1f), { Social.groupMessages(group.id, it) }, { Social.sendGroup(group.id, it) })
    }
    if (showMembers) MembersDialog(group, onDismiss = { showMembers = false }, onLeft = onBack)
}

@Composable
private fun MembersDialog(group: Group, onDismiss: () -> Unit, onLeft: () -> Unit) {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var members by remember { mutableStateOf<List<Person>>(emptyList()) }
    var friends by remember { mutableStateOf<List<Person>>(emptyList()) }
    suspend fun reload() {
        members = Social.groupMembers(group.id)
        if (group.mine) friends = Social.friendships().filter { it.accepted }.map { it.person }
    }
    LaunchedEffect(Unit) { task.run { reload() } }
    val inGroup = members.map { it.id }.toSet()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Anggota (${members.size})") },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(members, key = { "m" + it.id }) { p ->
                    Text(if (p.id == Social.userId) "${p.name} (kamu)" else p.name, color = Snow, modifier = Modifier.padding(vertical = 6.dp))
                }
                val addable = friends.filter { it.id !in inGroup }
                if (addable.isNotEmpty()) {
                    item { Text("Tambah teman", color = Muted, modifier = Modifier.padding(top = 12.dp)) }
                    items(addable, key = { "a" + it.id }) { p ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(p.name, Modifier.weight(1f), color = Snow)
                            TextButton(enabled = !task.busy, onClick = { task.run { Social.addGroupMember(group.id, p.id); reload() } }) { Text("Tambah") }
                        }
                    }
                }
                task.message?.let { item { Text(it, color = Green) } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
        dismissButton = {
            TextButton(enabled = !task.busy, onClick = { task.run { Social.leaveGroup(group.id); onLeft() } }) { Text("Keluar grup") }
        }
    )
}
