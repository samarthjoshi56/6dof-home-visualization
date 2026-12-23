package com.sixdof.home.capture

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sixdof.home.data.Repository
import com.sixdof.home.data.Scan
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@Composable
fun CaptureScreen(roomId: String, repo: Repository, onDone: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<ImageCapture?>(null) }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val id = rememberSaveable { UUID.randomUUID().toString() }
    val folder = remember(id) { repo.scanDirectory(id) }
    var count by rememberSaveable(id) { mutableIntStateOf(folder.listFiles()?.count { it.isFile && it.extension.equals("jpg", true) } ?: 0) }
    var capturing by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Walk around the full room. Aim for 40–80 photos with 60–80% overlap. Avoid blur and reflective surfaces.") }
    val motion = remember { MotionRecorder(context) }

    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        val activity = context as? Activity
        permanentlyDenied = !granted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    }

    LaunchedEffect(Unit) {
        if (!allowed) request.launch(Manifest.permission.CAMERA)
    }

    DisposableEffect(Unit) {
        onDispose {
            motion.stop()
            provider?.unbindAll()
            camera = null
            if (!saved) folder.deleteRecursively()
        }
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("Cancel") }
            Text("Room scan", style = MaterialTheme.typography.titleMedium)
            Text("$count photos")
        }

        if (allowed) {
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    PreviewView(ctx).also { view ->
                        view.scaleType = PreviewView.ScaleType.FILL_CENTER
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            runCatching {
                                val cameraProvider = future.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = view.surfaceProvider
                                }
                                val imageCapture = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                    .setJpegQuality(95)
                                    .build()
                                cameraProvider.unbindAll()
                                cameraProvider.bindToLifecycle(
                                    owner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    imageCapture
                                )
                                provider = cameraProvider
                                camera = imageCapture
                                motion.start(File(folder, "motion.json"))
                                message = "Camera ready. Aim for 40–80 photos and keep 60–80% overlap."
                            }.onFailure {
                                message = "Could not start camera: ${it.message ?: "unknown error"}"
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                    }
                }
            )

            Text(message, style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(
                progress = { (count / 12f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                if (count < 12) "${12 - count} more photos required to save this scan" else "Minimum photo count reached",
                style = MaterialTheme.typography.labelMedium
            )

            Button(
                enabled = camera != null && !capturing,
                onClick = {
                    val useCase = camera ?: return@Button
                    capturing = true
                    val image = File(folder, "frame_${count.toString().padStart(5, '0')}.jpg")
                    useCase.takePicture(
                        ImageCapture.OutputFileOptions.Builder(image).build(),
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                                count++
                                capturing = false
                                message = "Photo saved. Turn slowly and capture the next overlapping view."
                            }

                            override fun onError(error: ImageCaptureException) {
                                capturing = false
                                message = "Photo failed: ${error.message ?: "camera error"}. Try again."
                                image.delete()
                            }
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (capturing) "Saving photo…" else "Capture photo")
            }

            Button(
                enabled = count >= 12 && !capturing,
                onClick = {
                    motion.stop()
                    scope.launch {
                        runCatching {
                            repo.dao.putScan(Scan(id, roomId, folder.absolutePath, count))
                        }.onSuccess {
                            saved = true
                            onDone()
                        }.onFailure {
                            message = "Could not save scan: ${it.message ?: "storage error"}"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save scan") }
        } else {
            Text("Camera access is required to capture a room.")
            Button(
                onClick = {
                    if (permanentlyDenied) {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                        context.startActivity(intent)
                    } else {
                        request.launch(Manifest.permission.CAMERA)
                    }
                }
            ) {
                Text(if (permanentlyDenied) "Open app settings" else "Grant camera permission")
            }
        }
    }
}
