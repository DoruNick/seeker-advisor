package com.seeker_advisor.feature.guard

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import java.io.File

class MintPhotoProvider : FileProvider()

private fun scanPhoto(file: File): String? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 2560)
        options.inSampleSize *= 2
    val image = BitmapFactory.decodeFile(file.path, options) ?: return null
    val w = image.width
    val h = image.height
    val pixels = IntArray(w * h)
    try {
        image.getPixels(pixels, 0, w, 0, 0, w, h)
    } finally {
        image.recycle()
    }
    return decodeMint(w, h, pixels)
}

@Composable
fun Scanner(onMint: (String) -> Unit) {
    val context = LocalContext.current
    val directory = File(context.cacheDir, "mint-camera")
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val photo = pending?.let { File(directory, it) }
        pending = null
        if (!ok) {
            photo?.delete()
        } else if (photo != null) {
            reading = true
            scope.launch {
                try {
                    val mint = withContext(Dispatchers.IO) { scanPhoto(photo) }
                    failed = mint == null
                    if (mint != null) onMint(mint)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed = true
                } finally {
                    photo.delete()
                    reading = false
                }
            }
        }
    }
    OutlinedButton(enabled = !reading && pending == null, onClick = {
        failed = false
        try {
            directory.mkdirs()
            val photo = File.createTempFile("mint-", ".jpg", directory)
            pending = photo.name
            camera.launch(FileProvider.getUriForFile(context, context.packageName + ".qr", photo))
        } catch (_: Exception) {
            pending?.let { File(directory, it).delete() }
            pending = null
            failed = true
        }
    }) { Text(if (reading) "Reading QR…" else "Scan mint QR") }
    if (failed) Text("Could not read a plain mint address. Center the full QR in focus or paste the mint.")
}
