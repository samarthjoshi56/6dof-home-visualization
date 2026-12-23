package com.sixdof.home.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.sixdof.home.data.Scan
import com.sixdof.home.reconstruction.ReconstructionClient
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanGalleryScreen(
    scan: Scan,
    onBack: () -> Unit,
    onOpenModel: (File, File?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val existingModel = remember(scan.id) { File(scan.directory, "reconstructed-model.glb") }
    val existingCollision = remember(scan.id) { File(scan.directory, "collision.bin") }
    val photos = remember(scan.id) {
        File(scan.directory).listFiles()
            ?.filter { it.isFile && it.extension.equals("jpg", ignoreCase = true) }
            ?.sortedBy { it.name }
            .orEmpty()
    }
    var showReconstructionDialog by remember { mutableStateOf(false) }
    var serverUrl by remember { mutableStateOf(ReconstructionClient.savedBaseUrl(context)) }
    var email by remember { mutableStateOf(ReconstructionClient.savedEmail(context)) }
    var password by remember { mutableStateOf("") }
    var reconstructing by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var progressMessage by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan photos") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } }
            )
        }
    ) { padding ->
        if (photos.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                Text("No photos were found in this scan.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${photos.size} captured photos", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Create a textured 3D model from these photos. This step uses a remote COLMAP reconstruction server.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (existingModel.isFile && existingModel.length() > 1024) {
                            OutlinedButton(
                                onClick = { onOpenModel(existingModel, existingCollision.takeIf { it.isFile }) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Open generated 3D model") }
                        }
                        Button(
                            onClick = { showReconstructionDialog = true },
                            enabled = !reconstructing && photos.size >= 12,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (reconstructing) "Reconstructing…" else "Create 3D model")
                        }
                        if (photos.size < 12) {
                            Text("Capture at least 12 photos before reconstruction.", color = MaterialTheme.colorScheme.error)
                        }
                        if (reconstructing) {
                            LinearProgressIndicator(
                                progress = { progress / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("$progress% · $progressMessage", style = MaterialTheme.typography.bodySmall)
                        }
                        errorMessage?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                items(photos, key = { it.absolutePath }) { photo ->
                    ScanPhoto(photo)
                }
            }
        }
    }

    if (showReconstructionDialog) {
        AlertDialog(
            onDismissRequest = { if (!reconstructing) showReconstructionDialog = false },
            title = { Text("Create a 3D model") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter your HTTPS reconstruction server. The server runs COLMAP and returns a textured GLB.")
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("Server URL") },
                        placeholder = { Text("https://your-server.example.com") },
                        singleLine = true,
                        enabled = !reconstructing,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email") },
                        singleLine = true,
                        enabled = !reconstructing,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password (10+ characters)") },
                        singleLine = true,
                        enabled = !reconstructing,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Your password is not saved. The access token is used only for this reconstruction.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !reconstructing && serverUrl.startsWith("https://") &&
                        email.contains("@") && password.length >= 10,
                    onClick = {
                        showReconstructionDialog = false
                        reconstructing = true
                        progress = 0
                        progressMessage = "Starting"
                        errorMessage = null
                        scope.launch {
                            val result = runCatching {
                                ReconstructionClient.reconstruct(
                                    context = context,
                                    scanId = scan.id,
                                    scanDirectory = File(scan.directory),
                                    baseUrlInput = serverUrl,
                                    emailInput = email,
                                    passwordInput = password
                                ) { value, message ->
                                    scope.launch {
                                        progress = value
                                        progressMessage = message
                                    }
                                }
                            }
                            reconstructing = false
                            result.onSuccess { model ->
                                password = ""
                                onOpenModel(model.model, model.collision)
                            }.onFailure {
                                errorMessage = it.message ?: "3D reconstruction failed."
                            }
                        }
                    }
                ) { Text("Start reconstruction") }
            },
            dismissButton = {
                TextButton(onClick = { showReconstructionDialog = false }, enabled = !reconstructing) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ScanPhoto(file: File) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, file.absolutePath) {
        value = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val largest = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            val sample = (largest / 1400).coerceAtLeast(1)
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, options)?.asImageBitmap()
        }
    }

    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val imageBitmap = bitmap
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = file.name,
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    contentScale = ContentScale.Fit
                )
            } else {
                Text("Could not load ${file.name}", Modifier.padding(12.dp))
            }
            Text(file.name, style = MaterialTheme.typography.labelSmall)
        }
    }
}
