package app.pawnbook.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.util.UUID

fun photoDir(context: Context): File = File(context.filesDir, "photos").apply { mkdirs() }
fun photoFile(context: Context, name: String): File = File(photoDir(context), name)

/**
 * Returns a lambda that launches the system camera. The captured photo is downscaled (max 1600px, JPEG 82)
 * to keep backups small, and [onCaptured] receives the stored file name.
 */
@Composable
fun rememberCamera(onCaptured: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val name = pending
        pending = null
        if (ok && name != null) {
            val f = photoFile(context, name)
            if (f.exists() && f.length() > 0) {
                shrinkInPlace(f)
                onCaptured(name)
            }
        } else if (name != null) photoFile(context, name).delete()
    }
    return {
        val name = "IMG_${UUID.randomUUID().toString().take(12)}.jpg"
        val file = photoFile(context, name)
        pending = name
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        launcher.launch(uri)
    }
}

private fun shrinkInPlace(file: File, maxSide: Int = 1600) {
    try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxSide * 2 || bounds.outHeight / sample > maxSide * 2) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
        val rotation = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val scale = minOf(1f, maxSide.toFloat() / maxOf(bmp.width, bmp.height))
        val m = Matrix().apply { postScale(scale, scale); postRotate(rotation) }
        val out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 82, it) }
    } catch (_: Exception) {
        // Keep the original if anything goes wrong.
    }
}
