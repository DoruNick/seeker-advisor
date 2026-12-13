package com.seeker_advisor.feature.guard

import com.seeker_advisor.tr
import com.seeker_advisor.LocalSession
import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun Scanner(onMint: (String) -> Unit) {
    val context = LocalContext.current
    var scanning by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        denied = !it
        scanning = it
    }
    OutlinedButton(onClick = {
        denied = false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED) scanning = true
        else permission.launch(Manifest.permission.CAMERA)
    }) { Text(tr("Scan mint QR","Scanează codul QR")) }
    if (denied) Text(tr("Allow camera access in app settings or paste the mint.","Permite accesul la cameră sau introdu adresa."))
    if (scanning) {
        Dialog(onDismissRequest = { scanning = false }) {
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("Scan mint QR","Scanează codul QR"), color = Color(guard.accent))
                    CameraFeed(Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(0.8f)) {
                        if (scanning) {
                            scanning = false
                            onMint(it)
                        }
                    }
                    TextButton(onClick = { scanning = false }) { Text(tr("Cancel","Anulează")) }
                }
            }
        }
    }
}

@Composable
private fun CameraFeed(modifier: Modifier, onMint: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val s = LocalSession.current
    val deliver by rememberUpdatedState(onMint)
    var status by remember { mutableStateOf(s.tr("Starting camera…","Se deschide camera…")) }
    val preview = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    AndroidView(factory = { preview }, modifier = modifier)
    Text(status)
    DisposableEffect(preview, owner) {
        val active = AtomicBoolean(true)
        val executor = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val decoder = FrameDecoder()
        val unavailable = s.tr("Camera unavailable. Retry or paste the mint.","Camera nu este disponibilă. Reîncearcă sau introdu adresa.")
        val controller = LifecycleCameraController(context)
        var lastFrame = 0L
        try {
            controller.cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            controller.imageAnalysisResolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(Size(1280, 960),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
            controller.setImageAnalysisAnalyzer(executor) { frame ->
                try {
                    val now = SystemClock.elapsedRealtime()
                    if (!active.get() || now - lastFrame < 150) return@setImageAnalysisAnalyzer
                    lastFrame = now
                    val plane = frame.planes.first()
                    val crop = frame.cropRect
                    val result = decoder.read(plane.buffer, plane.rowStride, plane.pixelStride,
                        crop.left, crop.top, crop.width(), crop.height())
                    main.execute {
                        if (active.get() && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                            when (result) {
                                is ScanResult.Mint -> if (active.getAndSet(false)) deliver(result.address)
                                ScanResult.Invalid -> status = s.tr("QR detected. Use a plain Solana mint, without a link.","Cod detectat. Folosește doar adresa mint Solana, fără link.")
                                ScanResult.Searching -> status = s.tr("Scanning… Center the full QR. Tap to focus.","Centrează codul complet. Atinge pentru focalizare.")
                            }
                        }
                    }
                } catch (_: RuntimeException) {
                    main.execute { if (active.get()) status = unavailable }
                } finally {
                    frame.close()
                }
            }
            preview.controller = controller
            controller.bindToLifecycle(owner)
            val ready = controller.initializationFuture
            ready.addListener({
                if (active.get() && runCatching { ready.get() }.isFailure) status = unavailable
            }, main)
        } catch (_: RuntimeException) {
            status = unavailable
        }
        onDispose {
            active.set(false)
            controller.clearImageAnalysisAnalyzer()
            preview.controller = null
            controller.unbind()
            executor.shutdown()
        }
    }
}
