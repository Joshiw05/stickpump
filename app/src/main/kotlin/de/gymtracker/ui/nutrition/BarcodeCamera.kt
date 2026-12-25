package de.gymtracker.ui.nutrition

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import de.gymtracker.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/** Liest EAN- und UPC-Codes aus dem Helligkeitskanal eines Kamerabilds. */
internal class BarcodeDecoder {
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A),
                DecodeHintType.TRY_HARDER to true,
            ),
        )
    }

    /** Findet waagerechte und senkrechte Codes, egal wie Handy oder Packung gehalten werden. */
    fun decode(luma: ByteArray, rowStride: Int, width: Int, height: Int): String? {
        read(PlanarYUVLuminanceSource(luma, rowStride, height, 0, 0, width, height, false))?.let { return it }
        // ZXing sucht in diesem Bildformat nur waagerecht, deshalb ein zweiter Versuch mit gedrehtem Bild.
        val turned = ByteArray(width * height)
        for (y in 0 until height) for (x in 0 until width) turned[x * height + (height - 1 - y)] = luma[y * rowStride + x]
        return read(PlanarYUVLuminanceSource(turned, height, width, 0, 0, height, width, false))
    }

    private fun read(source: LuminanceSource): String? = try {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: NotFoundException) {
        null
    } finally {
        reader.reset()
    }
}

/** Kamera für den Scan. Ohne Erlaubnis erscheint [denied] mit einer Funktion, die die Einstellungen der App öffnet. */
@Composable
internal fun BarcodeCamera(active: Boolean, onCode: suspend (String) -> Unit, denied: @Composable (openSettings: () -> Unit) -> Unit) {
    val context = LocalContext.current
    fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(allowed()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    // Rückkehr aus den Systemeinstellungen
    LifecycleResumeEffect(Unit) {
        granted = allowed()
        onPauseOrDispose { }
    }
    if (granted) {
        CameraView(active, onCode)
        ScanFrame()
    } else denied { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
}

@Composable
private fun CameraView(active: Boolean, onCode: suspend (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val isActive by rememberUpdatedState(active)
    val report by rememberUpdatedState(onCode)
    val controller = remember { LifecycleCameraController(context) }

    DisposableEffect(controller, owner) {
        val executor = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val decoder = BarcodeDecoder()
        var busy = false // nur auf dem Haupt-Thread
        controller.cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        controller.imageAnalysisResolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
        controller.setImageAnalysisAnalyzer(executor, ImageAnalysis.Analyzer { image ->
            val code = image.use {
                val plane = it.planes[0]
                val luma = ByteArray(plane.buffer.remaining()).also(plane.buffer::get)
                decoder.decode(luma, plane.rowStride, it.width, it.height)
            }
            if (code != null) main.execute {
                if (isActive && !busy) {
                    busy = true
                    scope.launch { try { report(code) } finally { busy = false } }
                }
            }
        })
        controller.bindToLifecycle(owner)
        onDispose {
            controller.unbind()
            executor.shutdown()
        }
    }
    var hasFlash by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    LaunchedEffect(controller) {
        controller.initializationFuture.addListener(
            { hasFlash = runCatching { controller.cameraInfo?.hasFlashUnit() == true }.getOrDefault(false) },
            ContextCompat.getMainExecutor(context),
        )
    }
    LaunchedEffect(torch, hasFlash) { if (hasFlash) runCatching { controller.enableTorch(torch) } }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { PreviewView(it).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; this.controller = controller } },
            modifier = Modifier.fillMaxSize(),
        )
        // Die Lampe geht mit der Kamera aus, auch wenn man den Scan verlässt.
        if (hasFlash) TorchButton(torch, { torch = !torch }, Modifier.align(Alignment.BottomCenter))
    }
}

/** Ein Knopf unten in der Mitte des Kamerabilds. Ein Tipp schaltet die Lampe, der Zustand steht in der Beschriftung für TalkBack. */
@Composable
internal fun TorchButton(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalIconButton(onClick = onToggle, modifier = modifier.navigationBarsPadding().padding(24.dp).size(56.dp)) {
        Icon(
            if (on) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
            contentDescription = if (on) tr("Taschenlampe ausschalten", "Turn flashlight off") else tr("Taschenlampe einschalten", "Turn flashlight on"),
        )
    }
}
