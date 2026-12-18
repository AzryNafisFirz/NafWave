package com.nafwave.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nafwave.app.playback.Group
import com.nafwave.app.playback.Person
import com.nafwave.app.playback.Social
import androidx.compose.material3.Text as Raw // nama orang tidak ikut diterjemahkan

/** Info grup: daftar anggota, tambah teman (pemilik), dan keluar grup. Menggantikan dialog anggota lama. */
@Composable
internal fun GroupInfoSheet(group: Group, onClose: () -> Unit, onLeft: () -> Unit, onCount: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val task = remember { Task(scope) }
    var members by remember { mutableStateOf<List<Person>>(emptyList()) }
    var friends by remember { mutableStateOf<List<Person>>(emptyList()) }
    var confirmLeave by remember { mutableStateOf(false) }
    suspend fun reload() {
        members = Social.groupMembers(group.id)
        onCount(members.size)
        if (group.mine) friends = Social.friendships().filter { it.accepted }.map { it.person }
    }
    LaunchedEffect(Unit) { task.run { reload() } }
    val inGroup = members.map { it.id }.toSet()
    val addable = friends.filter { it.id !in inGroup }

    NafSheet(title = group.name, onClose = onClose, subtitle = if (members.isEmpty()) null else "${members.size} anggota") {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            item { NafSection("Anggota", modifier = Modifier.padding(top = 2.dp)) }
            if (members.isEmpty()) item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { LoadingDots() } }
            items(members, key = { "m" + it.id }) { p ->
                val me = p.id == Social.userId
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.name, 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Raw(p.name, Modifier.weight(1f), color = Snow, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (me) Text(
                        "kamu", color = Green, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(CircleShape).background(Green.copy(.14f)).border(1.dp, Green.copy(.35f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            if (addable.isNotEmpty()) {
                item { NafSection("Tambah teman") }
                items(addable, key = { "a" + it.id }) { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.name, 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Raw(p.name, Modifier.weight(1f), color = Snow, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        NafMini("Tambah", enabled = !task.busy) { task.run { Social.addGroupMember(group.id, p.id); reload() } }
                    }
                }
            }
            task.message?.let { item { Text(it, color = Amber, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) } }
        }
        Box(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 22.dp), Alignment.Center) {
            NafButton(
                if (confirmLeave) "Yakin keluar?" else "Keluar grup", accent = Color(0xFFFF8E8E), primary = confirmLeave, enabled = !task.busy
            ) {
                if (!confirmLeave) confirmLeave = true else task.run { Social.leaveGroup(group.id); onLeft() }
            }
        }
    }
}
