package com.nafwave.app.ui

import com.nafwave.app.playback.PublicGroup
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
import com.nafwave.app.playback.RoomSuggestion
import com.nafwave.app.playback.YouTube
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
        IconButton(onClick = onBack) { Icon(NafIcons.ArrowBack, "Kembali", tint = Snow) }
        Text(title, Modifier.weight(1f), color = Green, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

/**
 * Panel chat untuk grup dan ruang. Polling hanya berjalan saat layar tampil (lifecycle STARTED), jadi hemat baterai
 * dan data; gagal jaringan memperlambat polling jadi 6 detik.
 */
@Composable
internal fun ChatPanel(modifier: Modifier, load: suspend (Long) -> List<GroupMsg>, send: suspend (String) -> Unit, delete: (suspend (Long) -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var msgs by remember { mutableStateOf<List<GroupMsg>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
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

    ChatThread(
        modifier, msgs.map { ChatItem(it.id, it.mine, it.sender, it.body, it.at) }, failed, task.message, task.busy, 500,
        onSend = { body, done -> task.run { send(body); done() } },
        onDelete = delete?.let { d -> { id: Long -> task.run { d(id); msgs = msgs.filterNot { it.id == id } } } }
    )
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
    var auto by rememberSaveable { mutableStateOf(false) }
    var pending by remember { mutableStateOf<List<RoomSuggestion>>(emptyList()) }
    var suggestOpen by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var autoJoin by rememberSaveable { mutableStateOf(true) }
    var joinStatus by rememberSaveable { mutableStateOf("approved") }
    var joinPending by remember { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }

    fun leave() {
        auto = false; pending = emptyList(); suggestOpen = false; note = null
        autoJoin = true; joinStatus = "approved"; joinPending = emptyList()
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

    // Host: masukkan saran yang sudah disetujui ke antrean dan perbarui daftar saran yang menunggu.
    LaunchedEffect(code, host) {
        val c = code ?: return@LaunchedEffect
        if (!host) return@LaunchedEffect
        while (true) {
            runCatching { Social.roomTakeApproved(c) }.getOrNull()?.forEach { sg ->
                player.addToQueue(sg.toMediaItem())
            }
            runCatching { Social.roomSuggestionsPending(c) }.getOrNull()?.let { pending = it }
            runCatching { Social.roomJoinPending(c) }.getOrNull()?.let { joinPending = it }
            delay(3000)
        }
    }

    // Tamu: tunggu keputusan host bila persetujuan otomatis mati.
    LaunchedEffect(code, host, joinStatus) {
        val c = code ?: return@LaunchedEffect
        if (host || joinStatus != "pending") return@LaunchedEffect
        while (true) {
            val st = runCatching { Social.roomJoinStatus(c) }.getOrNull()
            if (st == "approved" || st == "rejected") { joinStatus = st; break }
            delay(2000)
        }
    }

    // Tamu: ikuti host. Posisi target = posisi host + umur data + setengah RTT; seek hanya bila meleset > 2 detik.
    LaunchedEffect(code, host, joinStatus) {
        val c = code ?: return@LaunchedEffect
        if (host || joinStatus != "approved") return@LaunchedEffect
        while (true) {
            val t0 = SystemClock.elapsedRealtime()
            val result = runCatching { Social.roomState(c) }
            val rtt = SystemClock.elapsedRealtime() - t0
            result.onSuccess { r ->
                gone = r == null
                room = r ?: room
                val ctrl = player.controller
                val id = r?.songId
                if (r != null && ctrl != null && id != null && followHost(context)) {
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
        TopBar("Dengar bersama", exit) { if (code != null) NafMini(if (host) "Tutup ruang" else "Keluar", accent = Coral) { leave() } }
        val c = code
        if (c == null) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Putar lagu yang sama, di waktu yang sama, lalu ngobrol di ruang yang sama.", color = Muted)
                GlassButton("Buat ruang baru", Modifier.fillMaxWidth().height(56.dp), enabled = !task.busy, accent = Lime) {
                    task.run { code = Social.createRoom(); host = true }
                }
                Text("atau gabung dengan kode", color = Muted)
                GlassField(entry, { entry = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(6) }, "Kode ruang (6 karakter)")
                GlassButton("Gabung", Modifier.fillMaxWidth().height(52.dp), enabled = !task.busy && entry.length == 6, accent = Blue) {
                    task.run {
                        val st = Social.roomJoin(entry)
                        if (st == "rejected") throw IllegalStateException("Host menolak permintaan masuk kamu ke ruang ini")
                        joinStatus = st; code = entry; host = false
                    }
                }
                task.message?.let { Text(it, color = Green) }
            }
        } else {
            Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x14FFFFFF)).padding(16.dp)) {
                Text("Kode ruang", color = Muted, fontSize = 13.sp)
                CodeBoxes(c)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NafMini("Salin") { copyText(context, c) }
                    NafMini("Bagikan") { shareText(context, "Dengar bareng aku di NafWave! Kode ruang: $c") }
                }
                val r = room
                Text(
                    when {
                        !host && joinStatus == "pending" -> "Permintaan masuk terkirim. Menunggu host menyetujui…"
                        !host && joinStatus == "rejected" -> "Host menolak permintaan masuk kamu."
                        host -> "Kamu host. Lagu YouTube yang kamu putar ikut terdengar oleh semua yang bergabung."
                        gone -> "Host menutup ruang ini."
                        r?.title != null -> "Mendengarkan ${r.title} — ${r.artist.orEmpty()} (host: ${r.host})"
                        else -> "Menunggu host memutar lagu…"
                    },
                    color = Snow, fontSize = 13.sp
                )
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (host) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Setujui otomatis permintaan bergabung", color = Snow, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Mati: orang baru menunggu Terima darimu. Yang kamu tolak diblokir dari ruang ini.", color = Muted, fontSize = 12.sp)
                        }
                        GlassSwitch(autoJoin) { on ->
                            autoJoin = on
                            scope.launch { runCatching { Social.roomSetAutoJoin(c, on) }.onFailure { autoJoin = !on; note = "Gagal mengubah. Cek internet." } }
                        }
                    }
                    joinPending.forEach { (id, name) ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x14FFFFFF)).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("$name ingin bergabung", color = Snow, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            NafMini("Terima") {
                                joinPending = joinPending.filter { it.first != id }
                                scope.launch { runCatching { Social.roomJoinDecide(id, true) } }
                            }
                            NafMini("Tolak", accent = Coral) {
                                joinPending = joinPending.filter { it.first != id }
                                scope.launch { runCatching { Social.roomJoinDecide(id, false) } }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Setujui otomatis saran lagu", color = Snow, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Saran dari pendengar langsung masuk antrean tanpa menunggu kamu.", color = Muted, fontSize = 12.sp)
                        }
                        GlassSwitch(auto) { on ->
                            auto = on
                            scope.launch { runCatching { Social.roomSetAuto(c, on) }.onFailure { auto = !on; note = "Gagal mengubah. Cek internet." } }
                        }
                    }
                    pending.forEach { sg ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x14FFFFFF)).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(sg.title ?: "Lagu", color = Snow, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                                Text("${sg.artist.orEmpty()} · disarankan ${sg.from}", color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                            }
                            NafMini("Terima") {
                                pending = pending.filter { it.id != sg.id }
                                scope.launch { runCatching { Social.roomDecide(sg.id, true) } }
                            }
                            NafMini("Tolak", accent = Coral) {
                                pending = pending.filter { it.id != sg.id }
                                scope.launch { runCatching { Social.roomDecide(sg.id, false) } }
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (host || joinStatus == "approved") NafMini("Sarankan lagu") { suggestOpen = true }
                    note?.let { Text(it, color = Green, fontSize = 12.sp, modifier = Modifier.weight(1f)) }
                }
            }
            if (suggestOpen) SuggestDialog(c, onDismiss = { suggestOpen = false }) { note = it; suggestOpen = false }
            if (host || joinStatus == "approved") ChatPanel(Modifier.weight(1f).padding(top = 8.dp), { Social.roomChat(c, it) }, { Social.roomSend(c, it) })
            else Spacer(Modifier.weight(1f))
        }
    }
}

private fun copyText(context: Context, text: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Kode", text))
    Toast.makeText(context, com.nafwave.app.playback.Tr.t("Kode disalin"), Toast.LENGTH_SHORT).show()
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(intent, com.nafwave.app.playback.Tr.t("Bagikan kode")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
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
    var explore by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(refresh) { task.run { groups = Social.groups() } }
    BackHandler { if (openId != null) { openId = null; refresh++ } else onClose() }

    val id = openId
    if (id != null) {
        GroupChat(Group(id, openName, openMine, 0), onBack = { openId = null; refresh++ })
        return
    }
    Column(screenModifier) {
        TopBar("Grup", onClose) { NafMini("Buat grup") { creating = true } }
        task.message?.let { Text(it, color = Green, modifier = Modifier.padding(horizontal = 16.dp)) }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Grup saya", on = !explore) { explore = false; refresh++ }
            Chip("Jelajahi publik", on = explore) { explore = true }
        }
        val list = groups
        when {
            explore -> ExploreGroups { openId = it.id; openName = it.name; openMine = false; explore = false; refresh++ }
            list == null -> Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) { LoadingDots() }
            list.isEmpty() -> NafEmptyState("Belum ada grup. Buat grup dan ajak temanmu.", icon = NafIcons.People)
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.id }) { g ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x14FFFFFF))
                            .bounceClick { openId = g.id; openName = g.name; openMine = g.mine }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(g.name, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(g.name, color = Snow, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (g.isPublic) "🌐 Publik" else "🔒 Pribadi", color = Muted, fontSize = 12.sp)
                        }
                        Text("${g.count} anggota", color = Muted, fontSize = 13.sp)
                    }
                }
            }
        }
    }
    if (creating) CreateGroupDialog(onDismiss = { creating = false }, onCreated = { creating = false; refresh++ })
}

@Composable
private fun ExploreGroups(onOpen: (PublicGroup) -> Unit) {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var q by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<PublicGroup>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(q) {
        delay(350)
        try { found = Social.publicGroups(q.trim()); failed = false }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { failed = true }
    }
    Column(Modifier.padding(horizontal = 16.dp)) {
        GlassField(q, { q = it.take(40) }, "Cari grup publik")
        if (failed) Text("Gagal memuat. Cek internet atau masuk dulu.", color = Muted)
        task.message?.let { Text(it, color = Green) }
        val list = found
        if (list == null && !failed) LoadingDots()
        else if (list?.isEmpty() == true) NafEmptyState("Belum ada grup publik. Buat yang pertama.", icon = NafIcons.Forum)
        LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list.orEmpty(), key = { it.id }) { g ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x14FFFFFF)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Avatar(g.name, 44.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(g.name, color = Snow, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (g.desc.isNotBlank()) Text(g.desc, color = Muted, fontSize = 12.sp, maxLines = 2)
                        Text("${g.members} anggota", color = Muted, fontSize = 12.sp)
                    }
                    Chip(if (g.joined) "Buka" else "Gabung", on = !g.joined) {
                        task.run { if (!g.joined) Social.joinGroup(g.id); onOpen(g) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateGroupDialog(onDismiss: () -> Unit, onCreated: () -> Unit) {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var name by remember { mutableStateOf("") }
    var friends by remember { mutableStateOf<List<Person>?>(null) }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var public by remember { mutableStateOf(false) }
    var desc by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { task.run { friends = Social.friendships().filter { it.accepted }.map { it.person } } }
    NafAlert(
        onDismiss = onDismiss,
        title = "Grup baru",
        text = {
            Column {
                GlassField(name, { name = it.take(40) }, "Nama grup", lite = true)
                Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("🔒 Pribadi", on = !public) { public = false }
                    Chip("🌐 Publik", on = public) { public = true }
                }
                Text(if (public) "Siapa saja bisa menemukan dan bergabung." else "Hanya teman yang kamu tambahkan.", color = Muted, fontSize = 12.sp)
                if (public) GlassField(desc, { desc = it.take(160) }, "Deskripsi singkat", lite = true)
                Text("Pilih teman", color = Muted, modifier = Modifier.padding(top = 12.dp))
                val list = friends
                when {
                    list == null -> LoadingDots()
                    list.isEmpty() -> Text("Belum punya teman. Tambah teman di tab Teman dulu.", color = Muted)
                    else -> LazyColumn(Modifier.heightIn(max = 240.dp)) {
                        items(list, key = { it.id }) { p ->
                            Row(Modifier.fillMaxWidth().bounceClick { picked = if (p.id in picked) picked - p.id else picked + p.id },
                                verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(p.id in picked, null, colors = CheckboxDefaults.colors(checkedColor = Green, uncheckedColor = Muted, checkmarkColor = Ink))
                                Text(p.name, color = Snow, modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp))
                            }
                        }
                    }
                }
                task.message?.let { Text(it, color = Green) }
            }
        },
        confirm = {
            NafMini("Buat", enabled = !task.busy && name.isNotBlank()) {
                task.run { Social.createGroup(name.trim(), picked, public, desc.trim()); onCreated() }
            }
        },
        dismiss = { NafMini("Batal", accent = Muted) { onDismiss() } }
    )
}

@Composable
private fun GroupChat(group: Group, onBack: () -> Unit) {
    var showMembers by remember { mutableStateOf(false) }
    Column(screenModifier) {
        TopBar(group.name, onBack) { NafMini("Anggota") { showMembers = true } }
        ChatPanel(Modifier.weight(1f), { Social.groupMessages(group.id, it) }, { Social.sendGroup(group.id, it) }, { Social.deleteMessage(it, true) })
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
    NafAlert(
        onDismiss = onDismiss,
        title = "Anggota (${members.size})",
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
                            NafMini("Tambah", enabled = !task.busy) { task.run { Social.addGroupMember(group.id, p.id); reload() } }
                        }
                    }
                }
                task.message?.let { item { Text(it, color = Green) } }
            }
        },
        confirm = { NafMini("Tutup") { onDismiss() } },
        dismiss = {
            NafMini("Keluar grup", enabled = !task.busy) { task.run { Social.leaveGroup(group.id); onLeft() } }
        }
    )
}

private fun RoomSuggestion.toMediaItem(): MediaItem = MediaItem.Builder().setMediaId(songId).setUri(songId).setMediaMetadata(
    MediaMetadata.Builder().setTitle(title).setArtist(artist).setArtworkUri(art?.let(Uri::parse)).build()
).build()

/** Cari lagu YouTube lalu sarankan ke ruang. Host menerima/menolak, atau langsung masuk bila persetujuan otomatis menyala. */
@Composable
private fun SuggestDialog(code: String, onDismiss: () -> Unit, onSent: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MediaItem>?>(null) }
    NafAlert(
        onDismiss = onDismiss,
        title = "Sarankan lagu",
        text = {
            Column {
                GlassField(query, { query = it.take(80) }, "Cari judul atau artis", lite = true)
                NafMini("Cari", enabled = !task.busy && query.isNotBlank()) {
                    task.run { results = YouTube.search(query.trim()).take(8) }
                }
                task.message?.let { Text(it, color = Green, fontSize = 12.sp) }
                val list = results
                when {
                    task.busy && list == null -> LoadingDots()
                    list != null && list.isEmpty() -> Text("Tidak ada hasil.", color = Muted)
                    list != null -> LazyColumn(Modifier.heightIn(max = 260.dp).padding(top = 8.dp)) {
                        items(list, key = { it.mediaId }) { item ->
                            Column(Modifier.fillMaxWidth().bounceClick {
                                task.run {
                                    val st = Social.roomSuggest(code, item)
                                    onSent(if (st == "approved") "Lagu masuk antrean host." else "Saran terkirim, menunggu host.")
                                }
                            }.padding(vertical = 8.dp)) {
                                Text(item.mediaMetadata.title?.toString().orEmpty(), color = Snow, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                                Text(item.mediaMetadata.artist?.toString().orEmpty(), color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        },
        confirm = {},
        dismiss = { NafMini("Tutup", accent = Muted) { onDismiss() } }
    )
}
