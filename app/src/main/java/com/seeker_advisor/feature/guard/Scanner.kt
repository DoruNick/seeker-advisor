package com.seeker_advisor.feature.guard

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*

@Composable
fun Scanner(onMint: (String) -> Unit) {
    var failed by remember { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { image ->
        if (image != null) {
            val pixels = IntArray(image.width * image.height)
            image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            val mint = decodeMint(image.width, image.height, pixels)
            failed = mint == null
            onMint(mint.orEmpty())
        }
    }
    OutlinedButton(onClick = {
        try { camera.launch(null) }
        catch (_: android.content.ActivityNotFoundException) { failed = true }
    }) { Text("Scan mint QR") }
    if (failed) Text("Could not read a plain mint address. Try again or paste it.")
}
