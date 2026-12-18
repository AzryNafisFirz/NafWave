package com.nafwave.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nafwave.app.playback.Art
import com.nafwave.app.playback.Settings

/**
 * Gambar artis/album/lagu. Mode tidak hemat: sumber resolusi tertinggi, di-decode sebesar tampilan, kualitas penyaring tinggi.
 * Mode hemat: maksimal 256 px, RGB_565, tanpa animasi muncul.
 */
@Composable
fun ArtImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    hd: Boolean = false
) {
    val context = LocalContext.current
    val saver = Settings.saver || Settings.lowImages
    val request = remember(model, saver, hd) {
        val data: Any? = if (model is String || model is Uri) Art.url(model.toString(), saver, hd) else model
        ImageRequest.Builder(context).data(data)
            .crossfade(if (saver) 0 else 320)
            .apply {
                // Tidak hemat: tanpa size() eksplisit, Coil men-decode sebesar kotak tampilan (tetap tajam, tapi tidak
                // menyimpan bitmap 1200 px penuh untuk thumbnail kecil di memori).
                if (saver) { size(256); bitmapConfig(Bitmap.Config.RGB_565) }
            }
            .build()
    }
    AsyncImage(
        request, contentDescription, modifier, contentScale = contentScale,
        filterQuality = if (saver) FilterQuality.Low else FilterQuality.High
    )
}
