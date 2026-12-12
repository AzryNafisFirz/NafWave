package com.nafwave.app.playback

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

suspend fun loadLocalSongs(context: Context): List<MediaItem> = withContext(Dispatchers.IO) {
    val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val cols = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST)
    buildList {
        context.contentResolver.query(
            base, cols, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE"
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val meta = MediaMetadata.Builder()
                    .setTitle(c.getString(1))
                    .setArtist(c.getString(2))
                    .build()
                add(
                    MediaItem.Builder()
                        .setMediaId(id.toString())
                        .setUri(ContentUris.withAppendedId(base, id))
                        .setMediaMetadata(meta)
                        .build()
                )
            }
        }
    }
}
