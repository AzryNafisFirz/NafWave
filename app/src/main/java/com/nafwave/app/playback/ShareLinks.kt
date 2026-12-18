package com.nafwave.app.playback

import android.content.Context

/** Tautan bagikan lagu (tahap 11, mirip "Song links" Metrolist): YouTube, YouTube Music, atau song.link. */
object ShareLinks {
    const val YOUTUBE = "youtube"
    const val YTMUSIC = "ytmusic"
    const val SONGLINK = "songlink"

    fun mode(context: Context): String =
        context.applicationContext.getSharedPreferences("nafwave_ext", Context.MODE_PRIVATE).getString("share_link", YTMUSIC) ?: YTMUSIC

    private fun videoId(url: String): String? =
        Regex("(?:v=|youtu\\.be/)([A-Za-z0-9_-]{11})").find(url)?.groupValues?.get(1)

    /** Mengembalikan tautan sesuai pilihan; bila bukan tautan YouTube, dikembalikan apa adanya. */
    fun forSong(context: Context, mediaId: String): String {
        val id = videoId(mediaId) ?: return mediaId
        return when (mode(context)) {
            SONGLINK -> "https://song.link/y/$id"
            YOUTUBE -> "https://www.youtube.com/watch?v=$id"
            else -> "https://music.youtube.com/watch?v=$id"
        }
    }
}
