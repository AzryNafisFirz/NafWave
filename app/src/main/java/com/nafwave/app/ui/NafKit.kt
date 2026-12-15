package com.nafwave.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------------------------------------
// Komponen dasar tahap 4 (Profil, Koleksi, Cari, Teman). Semuanya memakai nafPanel dan WaveMark,
// jadi satu bahasa visual dengan Beranda dan sheet, dan tidak bergantung pada mesin kaca.
// ---------------------------------------------------------------------------------------------

/** Tombol pil NafWave. [primary] = gradien hijau-biru berisi teks gelap; selain itu kaca tipis bertepi aksen. */
@Composable
fun NafButton(
    text: String, modifier: Modifier = Modifier, accent: Color = Green, primary: Boolean = false,
    enabled: Boolean = true, onClick: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val fill = when {
        !enabled -> Modifier.background(Color.White.copy(.05f))
        primary -> Modifier.background(Brush.linearGradient(listOf(accent, lerp(accent, Blue, .55f))))
        else -> Modifier.background(Brush.linearGradient(listOf(accent.copy(.20f), accent.copy(.07f))))
    }
    val edge = when {
        !enabled -> Color.White.copy(.08f)
        primary -> Color.White.copy(.45f)
        else -> accent.copy(.45f)
    }
    Box(
        modifier.jelly(22.dp, enabled, onClick).clip(shape).then(fill).border(1.dp, edge, shape)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        Alignment.Center
    ) {
        Text(
            text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1,
            color = when { !enabled -> Muted.copy(.6f); primary -> Ink; else -> accent }
        )
    }
}

/** Tombol kecil untuk aksi di dalam baris. */
@Composable
fun NafMini(text: String, modifier: Modifier = Modifier, accent: Color = Green, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.padding(start = 6.dp).jelly(14.dp, enabled, onClick).clip(shape)
            .background(accent.copy(if (enabled) .16f else .05f))
            .border(1.dp, accent.copy(if (enabled) .40f else .10f), shape)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        Alignment.Center
    ) { Text(text, color = if (enabled) accent else Muted.copy(.6f), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1) }
}

/** Tab / chip pilihan. Yang terpilih berisi gradien; sisanya hanya garis tipis. */
@Composable
fun NafTab(label: String, selected: Boolean, accent: Color = Green, icon: ImageVector? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val text by animateColorAsState(if (selected) Ink else Snow, tween(240), label = "nafTabText")
    Row(
        Modifier.jelly(20.dp, onClick = onClick).clip(shape)
            .background(
                if (selected) Brush.linearGradient(listOf(accent, lerp(accent, Blue, .5f)))
                else Brush.linearGradient(listOf(Color.White.copy(.08f), Color.White.copy(.02f)))
            )
            .border(1.dp, if (selected) Color.White.copy(.40f) else Color.White.copy(.13f), shape)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(17.dp), tint = text)
        Text(label, color = text, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp,
            modifier = Modifier.padding(start = if (icon != null) 6.dp else 0.dp), maxLines = 1)
    }
}

/** Judul bagian: gelombang kecil di depan, bukan batang dan titik berdenyut. */
@Composable
fun NafSection(text: String, accent: Color = Green, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        WaveMark(width = 26.dp, from = accent, to = Blue)
        Text(text, color = Snow, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 10.dp))
    }
}

/** Keterangan kosong: panel gelap dengan gelombang di atas teks. */
@Composable
fun NafHint(text: String, modifier: Modifier = Modifier, accent: Color = Blue) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 6.dp).nafPanel(22.dp, accent, .6f).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WaveMark(width = 34.dp, from = accent, to = Green)
        Text(text, color = Muted, fontSize = 14.sp)
    }
}

/** Baris umum: lencana ikon, judul, keterangan, lalu aksi di kanan. */
@Composable
fun NafListRow(
    title: String, sub: String?, accent: Color = Violet, icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val base = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    Row(
        (if (onClick != null) base.jelly(22.dp, onClick = onClick) else base).nafPanel(22.dp, accent, .55f).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) leading() else if (icon != null) NafBadge(icon, accent, Blue, 46.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = Snow, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** Deretan angka di profil: satu panel, angka besar bergradien, garis tipis pemisah. */
@Composable
fun NafStatStrip(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().nafPanel(26.dp, Blue, .7f).padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { i, (value, label) ->
            if (i > 0) Box(Modifier.width(1.dp).height(30.dp).background(Color.White.copy(.12f)))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, color = Snow, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                Text(label, color = Muted, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

/** Panel judul besar (kepala daftar, hasil teratas). */
@Composable
fun NafHero(accent: Color = Green, corner: Dp = 26.dp, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().nafPanel(corner, accent, 1f).padding(18.dp), content = content)
}

/** Pengganti AlertDialog bawaan: panel NafWave dengan gelombang, judul besar, dan tombol di kanan bawah. */
@Composable
fun NafAlert(
    onDismiss: () -> Unit, title: String, text: @Composable () -> Unit,
    confirm: @Composable () -> Unit, dismiss: (@Composable () -> Unit)? = null
) {
    GlassDialog(onDismiss) {
        DialogTitle(title)
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Snow) { text() }
        DialogActions {
            dismiss?.invoke()
            confirm()
        }
    }
}
