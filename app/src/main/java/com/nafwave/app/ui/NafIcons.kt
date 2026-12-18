package com.nafwave.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Set ikon khas NafWave: garis bulat tebal 2 dengan ujung membulat, ruang kosong rapat ke tepi
 * (jarak ke teks jadi dekat), dan satu titik aksen kecil di banyak ikon. Satu warna, jadi tetap bisa diwarnai.
 */
private fun icon(name: String, strokes: List<String> = emptyList(), fills: List<String> = emptyList(), width: Float = 2f): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        strokes.forEach {
            addPath(
                addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
            )
        }
        fills.forEach {
            addPath(
                addPathNodes(it), fill = SolidColor(Color.Black), stroke = SolidColor(Color.Black), strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
            )
        }
    }.build()

private fun dot(x: Float, y: Float, r: Float = 1.3f) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0 $r $r 0 1 0 ${-2 * r} 0z"

object NafIcons {
    val Home by lazy { icon("home", listOf("M3.5 11.2 12 4l8.5 7.2", "M6 10v8.5c0 .8.6 1.5 1.5 1.5h9c.9 0 1.5-.7 1.5-1.5V10"), listOf(dot(12f, 15f))) }
    val Search by lazy { icon("search", listOf("M10.5 4a6.5 6.5 0 1 0 0 13 6.5 6.5 0 0 0 0-13z", "M15.5 15.5 20 20"), listOf(dot(10.5f, 10.5f, 1.1f))) }
    val LibraryMusic by lazy {
        icon("library", listOf("M5 5h14a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", "M13.5 15V8.5l3 .8"), listOf(dot(11.7f, 15.2f, 1.7f)))
    }
    val People by lazy {
        icon("people", listOf("M9 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6z", "M3.5 19c0-2.8 2.5-4.5 5.5-4.5s5.5 1.7 5.5 4.5", "M16 10.5a2.5 2.5 0 1 0 0-5", "M17.5 14.6c2 .4 3 1.8 3 4.4"))
    }
    val Settings by lazy {
        icon(
            "settings",
            listOf("M4 7h8", "M16 7h4", "M14 5a2 2 0 1 0 0 4 2 2 0 0 0 0-4z", "M4 12h2", "M10 12h10", "M8 10a2 2 0 1 0 0 4 2 2 0 0 0 0-4z",
                "M4 17h10", "M18 17h2", "M16 15a2 2 0 1 0 0 4 2 2 0 0 0 0-4z")
        )
    }
    val PlayArrow by lazy { icon("play", fills = listOf("M8 5.8v12.4c0 .8.9 1.3 1.6.8l9.4-6.2c.6-.4.6-1.2 0-1.6L9.6 5c-.7-.5-1.6 0-1.6.8z")) }
    val Pause by lazy {
        icon("pause", fills = listOf("M8 5h2c.5 0 .8.4.8.8v12.4c0 .4-.3.8-.8.8H8c-.5 0-.8-.4-.8-.8V5.8c0-.4.3-.8.8-.8z", "M14 5h2c.5 0 .8.4.8.8v12.4c0 .4-.3.8-.8.8h-2c-.5 0-.8-.4-.8-.8V5.8c0-.4.3-.8.8-.8z"))
    }
    val SkipNext by lazy { icon("next", listOf("M18.5 6.5v11"), listOf("M5.8 6.4v11.2c0 .8.9 1.2 1.5.8l7.6-5.6c.5-.4.5-1.1 0-1.5L7.3 5.6c-.6-.4-1.5 0-1.5.8z")) }
    val SkipPrevious by lazy { icon("prev", listOf("M5.5 6.5v11"), listOf("M18.2 6.4v11.2c0 .8-.9 1.2-1.5.8l-7.6-5.6c-.5-.4-.5-1.1 0-1.5l7.6-5.7c.6-.4 1.5 0 1.5.8z")) }
    val Shuffle by lazy {
        icon("shuffle", listOf("M4 7h3.5c1.5 0 2.7.7 3.6 1.9l2 2.7c.9 1.2 2.1 1.9 3.6 1.9H20", "M4 17h3.5c1.5 0 2.7-.7 3.6-1.9", "M14 8.5c.8-.9 1.8-1.5 3.1-1.5H20", "M17.5 4.5 20 7l-2.5 2.5", "M17.5 14.5 20 17l-2.5 2.5"))
    }
    val Repeat by lazy { icon("repeat", listOf("M5 11v-1a3 3 0 0 1 3-3h11", "M16.5 4.5 19 7l-2.5 2.5", "M19 13v1a3 3 0 0 1-3 3H5", "M7.5 14.5 5 17l2.5 2.5")) }
    val RepeatOne by lazy { icon("repeat1", listOf("M5 11v-1a3 3 0 0 1 3-3h11", "M16.5 4.5 19 7l-2.5 2.5", "M19 13v1a3 3 0 0 1-3 3H5", "M7.5 14.5 5 17l2.5 2.5", "M11 11l1.4-1v5")) }
    val Favorite by lazy { icon("heart", fills = listOf("M12 19.8s-7.3-4.5-7.3-10A4.2 4.2 0 0 1 12 7.2a4.2 4.2 0 0 1 7.3 2.6c0 5.5-7.3 10-7.3 10z")) }
    val Star by lazy { icon("star", fills = listOf("M12 3.8l2.5 5.2 5.7.8-4.1 4 1 5.7-5.1-2.7-5.1 2.7 1-5.7-4.1-4 5.7-.8z")) }
    val StarBorder by lazy { icon("starOutline", listOf("M12 3.8l2.5 5.2 5.7.8-4.1 4 1 5.7-5.1-2.7-5.1 2.7 1-5.7-4.1-4 5.7-.8z")) }
    val MusicNote by lazy { icon("note", listOf("M9.5 17V6l8-2v11"), listOf(dot(7.3f, 17.4f, 2.2f), dot(15.8f, 15.4f, 2.2f))) }
    val QueueMusic by lazy { icon("queue", listOf("M4 7h10", "M4 12h10", "M4 17h5", "M18.5 16V6.5l2.5 1"), listOf(dot(16.6f, 16.3f, 1.8f))) }
    val ChevronRight by lazy { icon("chevR", listOf("M9.5 5.5 16 12l-6.5 6.5")) }
    val KeyboardArrowDown by lazy { icon("chevD", listOf("M5.5 9.5 12 16l6.5-6.5")) }
    val ArrowBack by lazy { icon("back", listOf("M19 12H5.5", "M11.5 5.5 5 12l6.5 6.5")) }
    val Bedtime by lazy { icon("moon", listOf("M19.5 14.5A8 8 0 0 1 9.5 4.5a8 8 0 1 0 10 10z"), listOf(dot(16.5f, 6.8f, 1f))) }
    val Send by lazy { icon("send", listOf("M20.5 4 3.5 10.8l6.3 2.4 2.4 6.3z", "M9.8 13.2 20.5 4")) }
    val Lock by lazy {
        icon("lock", listOf("M6.5 10.5h11c.6 0 1 .4 1 1V19c0 .6-.4 1-1 1h-11c-.6 0-1-.4-1-1v-7.5c0-.6.4-1 1-1z", "M8.5 10.5V8a3.5 3.5 0 0 1 7 0v2.5"), listOf(dot(12f, 15.2f)))
    }
    val Chat by lazy {
        icon("chat", listOf("M5 5h14a1.5 1.5 0 0 1 1.5 1.5v9A1.5 1.5 0 0 1 19 17h-8l-4.5 3.5V17H5a1.5 1.5 0 0 1-1.5-1.5v-9A1.5 1.5 0 0 1 5 5z"),
            listOf(dot(8.5f, 11f, 1f), dot(12f, 11f, 1f), dot(15.5f, 11f, 1f)))
    }
    val Forum by lazy {
        icon("forum", listOf("M5 5h14a1.5 1.5 0 0 1 1.5 1.5v9A1.5 1.5 0 0 1 19 17h-8l-4.5 3.5V17H5a1.5 1.5 0 0 1-1.5-1.5v-9A1.5 1.5 0 0 1 5 5z", "M8 9.5h8", "M8 12.5h5"))
    }
    val Download by lazy { icon("download", listOf("M12 4v10.5", "M7.5 10.5 12 15l4.5-4.5", "M5 19.5h14")) }
    val Close by lazy { icon("close", listOf("M6 6l12 12", "M18 6 6 18")) }
    val Bolt by lazy { icon("bolt", fills = listOf("M13.5 3.5 6 13h5l-1 7.5 8-9.7h-5z")) }
    val ThumbUp by lazy {
        icon("like", listOf("M8 10.5v9H5.5c-.6 0-1-.4-1-1v-7c0-.6.4-1 1-1z"), listOf("M8 10.5l3-6c1.4 0 2.3 1.2 2 2.5l-.4 2.5H18c1 0 1.7.9 1.5 1.9l-1.2 6.3c-.2 1-1 1.8-2 1.8H8z"))
    }
    val ThumbUpOffAlt by lazy {
        icon("likeOutline", listOf("M8 10.5v9H5.5c-.6 0-1-.4-1-1v-7c0-.6.4-1 1-1z", "M8 10.5l3-6c1.4 0 2.3 1.2 2 2.5l-.4 2.5H18c1 0 1.7.9 1.5 1.9l-1.2 6.3c-.2 1-1 1.8-2 1.8H8z"))
    }
    val Storage by lazy {
        icon(
            "storage",
            listOf("M6 4.5h12a1.5 1.5 0 0 1 1.5 1.5v1.5A1.5 1.5 0 0 1 18 9H6A1.5 1.5 0 0 1 4.5 7.5V6A1.5 1.5 0 0 1 6 4.5z",
                "M6 10.5h12a1.5 1.5 0 0 1 1.5 1.5v1.5a1.5 1.5 0 0 1-1.5 1.5H6A1.5 1.5 0 0 1 4.5 13.5V12A1.5 1.5 0 0 1 6 10.5z",
                "M6 16.5h12a1.5 1.5 0 0 1 1.5 1.5v1.5A1.5 1.5 0 0 1 18 21H6a1.5 1.5 0 0 1-1.5-1.5V18A1.5 1.5 0 0 1 6 16.5z"),
            listOf(dot(8f, 6.75f, .8f), dot(8f, 12.75f, .8f), dot(8f, 18.75f, .8f))
        )
    }
    val Speed by lazy { icon("speed", listOf("M4.5 17a8 8 0 1 1 15 0", "M12 13l4-4"), listOf(dot(12f, 13f, 1.5f))) }
    val Spa by lazy {
        icon("leaf", listOf("M12 20c-4.5 0-7.5-3-7.5-7.5C9 12.5 12 15 12 20z", "M12 20c4.5 0 7.5-3 7.5-7.5-4.5 0-7.5 2.5-7.5 7.5z", "M12 14c-2-1.5-2.5-5 0-9 2.5 4 2 7.5 0 9z"))
    }
    val School by lazy { icon("cap", listOf("M12 5 2.5 10 12 15l9.5-5z", "M6.5 12.5v4c0 1 2.5 2.5 5.5 2.5s5.5-1.5 5.5-2.5v-4", "M21.5 10v5")) }
    val Refresh by lazy { icon("refresh", listOf("M19 12a7 7 0 1 1-2.1-5", "M19 4.5V8h-3.5")) }
    val PlayCircle by lazy {
        icon("playCircle", listOf("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17z"), listOf("M10.3 8.9v6.2c0 .5.5.8.9.5l4.6-3.1c.4-.3.4-.8 0-1.1l-4.6-3.1c-.4-.3-.9 0-.9.5z"))
    }
    val Person by lazy { icon("person", listOf("M12 4.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7z", "M5 20c0-3.6 3.1-6 7-6s7 2.4 7 6")) }
    val AccountCircle by lazy {
        icon("account", listOf("M12 2.5a9.5 9.5 0 1 0 0 19 9.5 9.5 0 0 0 0-19z", "M12 7.5a2.8 2.8 0 1 0 0 5.6 2.8 2.8 0 0 0 0-5.6z", "M6.8 18.3c1-2 3-3 5.2-3s4.2 1 5.2 3"))
    }
    val Palette by lazy {
        icon("palette", listOf("M12 3.5c-4.7 0-8.5 3.5-8.5 8s3.8 8.5 8 8.5c1.5 0 2-1 1.5-2s0-2 1.5-2H17c2.2 0 3.5-1.5 3.5-3.7C20.5 7 16.8 3.5 12 3.5z"),
            listOf(dot(8f, 10.5f, 1.1f), dot(12f, 7.8f, 1.1f), dot(16f, 10.5f, 1.1f)))
    }
    val OpenInFull by lazy { icon("expand", listOf("M14 4h6v6", "M10 20H4v-6", "M20 4l-6.5 6.5", "M4 20l6.5-6.5")) }
    val CloseFullscreen by lazy { icon("collapse", listOf("M20 10h-6V4", "M4 14h6v6", "M14 10l6-6", "M10 14l-6 6")) }
    val MoreVert by lazy { icon("more", fills = listOf(dot(12f, 5.5f, 1.6f), dot(12f, 12f, 1.6f), dot(12f, 18.5f, 1.6f))) }
    val Mic by lazy { icon("mic", listOf("M12 3.5a3 3 0 0 0-3 3v5.5a3 3 0 0 0 6 0V6.5a3 3 0 0 0-3-3z", "M5.5 11.5a6.5 6.5 0 0 0 13 0", "M12 18v2.5")) }
    val LocalFireDepartment by lazy {
        icon("fire", listOf("M12 20.5c-3.6 0-6-2.4-6-5.6 0-2.4 1.4-3.8 2.6-5.4C9.5 8.4 10 6.5 10 4.5c3.4 1.5 6 4.8 6 8.4 0 .6-.1 1.1-.3 1.6 1.6-.2 2.3-1.3 2.5-2.1.6.9.8 1.9.8 2.6 0 3.2-2.4 5.5-7 5.5z"),
            listOf(dot(12f, 16f, 1.4f)))
    }
    val History by lazy { icon("history", listOf("M4 12a8 8 0 1 0 2.5-5.8", "M4 4.5v4h4", "M12 8v4.2l2.8 1.8")) }
    val Headphones by lazy {
        icon("headphones", listOf("M4 15v-3a8 8 0 0 1 16 0v3"), listOf("M4.5 14h2.5v5.5H6a1.5 1.5 0 0 1-1.5-1.5z", "M19.5 14H17v5.5h1a1.5 1.5 0 0 0 1.5-1.5z"))
    }
    val GraphicEq by lazy { icon("wave", listOf("M4 10v4", "M8 6v12", "M12 3.5v17", "M16 7v10", "M20 10v4"), width = 2.2f) }
    val Equalizer by lazy { icon("eq", listOf("M6 20v-8", "M12 20V5", "M18 20v-5"), listOf(dot(6f, 9.6f, 1.5f), dot(12f, 2.6f, 1.2f), dot(18f, 12.6f, 1.5f)), width = 2.4f) }
    val EmojiEvents by lazy {
        icon("trophy", listOf("M8 4.5h8v5.5a4 4 0 0 1-8 0z", "M8 6H4.5c0 3 1.2 4.3 3.5 4.5", "M16 6h3.5c0 3-1.2 4.3-3.5 4.5", "M12 14v3.5", "M8.5 20h7", "M10 17.5h4"))
    }
    val Eco by lazy { icon("eco", listOf("M5 19c0-8 5-13.5 14-14 0 9-5 14-13 14z", "M5 19 13 11")) }
    val Delete by lazy {
        icon("trash", listOf("M4.5 7h15", "M9.5 7V5a1 1 0 0 1 1-1h3a1 1 0 0 1 1 1v2", "M6.5 7l.8 12c.1.6.5 1 1.1 1h7.2c.6 0 1-.4 1.1-1l.8-12", "M10 11v6", "M14 11v6"))
    }
    val Check by lazy { icon("check", listOf("M5 12.5 10 17.5 19 7")) }
    val Celebration by lazy { icon("party", listOf("M4 20l4-11 7 7z", "M13 5v2", "M17.5 8.5 19 7", "M19.5 13h2", "M15 9l1.5-1.5")) }
    val AutoAwesome by lazy {
        icon("sparkle", fills = listOf("M10 4l1.6 4.4L16 10l-4.4 1.6L10 16l-1.6-4.4L4 10l4.4-1.6z", "M18 14l.8 2.2L21 17l-2.2.8L18 20l-.8-2.2L15 17l2.2-.8z"))
    }
    val Reply by lazy { icon("reply", listOf("M9.5 6 4 11.5 9.5 17", "M4 11.5h9a6.5 6.5 0 0 1 6.5 6.5v.5")) }
    val Copy by lazy { icon("copy", listOf("M9.5 9h9a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1h-9a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1z", "M15.5 9V5.5a1 1 0 0 0-1-1h-9a1 1 0 0 0-1 1v9a1 1 0 0 0 1 1H8.5")) }
    val Edit by lazy { icon("edit", listOf("M4.5 19.5h3.8L19 8.8a2.1 2.1 0 0 0-3-3L5.3 16.5z", "M14 7.8l3 3")) }
    val Add by lazy { icon("add", listOf("M12 5v14", "M5 12h14")) }
    val PlaylistAdd by lazy { icon("playlist_add", listOf("M4 7h10", "M4 12h7", "M4 17h7", "M17 12v7", "M13.5 15.5h7")) }
}
