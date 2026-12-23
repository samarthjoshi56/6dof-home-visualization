package com.sixdof.home.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sixdof.home.capture.CaptureScreen
import com.sixdof.home.data.Repository
import com.sixdof.home.data.RoomItem
import com.sixdof.home.data.Scan
import com.sixdof.home.viewer.ModelViewerScreen
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeApp(repo: Repository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val houses by repo.dao.houses().collectAsState(initial = emptyList())
    var selectedHouseId by remember { mutableStateOf<String?>(null) }
    var activeRoomId by remember { mutableStateOf<String?>(null) }
    var modelFile by remember { mutableStateOf<File?>(null) }
    var collisionFile by remember { mutableStateOf<File?>(null) }
    var activeScan by remember { mutableStateOf<Scan?>(null) }
    var status by remember { mutableStateOf("") }
    var showHouseDialog by remember { mutableStateOf(false) }
    var showRoomDialog by remember { mutableStateOf(false) }
    var houseName by remember { mutableStateOf("") }
    var houseAddress by remember { mutableStateOf("") }
    var roomName by remember { mutableStateOf("") }
    val selectedHouse = houses.firstOrNull { it.id == selectedHouseId }

    val openModel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val imported = withContext(Dispatchers.IO) {
                        val directory = File(context.filesDir, "models").apply { mkdirs() }
                        val target = File(directory, "model_${System.currentTimeMillis()}.glb")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            target.outputStream().use { output -> input.copyTo(output) }
                        } ?: error("Cannot read the selected model")
                        require(target.length() > 1024) { "The selected GLB file is empty or invalid" }
                        target
                    }
                    modelFile = imported
                    collisionFile = null
                    status = "3D model imported"
                }.onFailure { status = it.message ?: "Could not import model" }
            }
        }
    }

    if (modelFile != null) {
        ModelViewerScreen(modelFile!!, collisionFile, onBack = { modelFile = null; collisionFile = null })
        return
    }
    if (activeScan != null) {
        ScanGalleryScreen(
            scan = activeScan!!,
            onBack = { activeScan = null },
            onOpenModel = { model, collision ->
                modelFile = model
                collisionFile = collision
                activeScan = null
            }
        )
        return
    }
    if (activeRoomId != null) {
        CaptureScreen(
            roomId = activeRoomId!!,
            repo = repo,
            onDone = { activeRoomId = null; status = "Scan saved on this phone" },
            onBack = { activeRoomId = null }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (selectedHouse == null) "HomeCapture" else selectedHouse.name) },
                navigationIcon = {
                    if (selectedHouse != null) {
                        TextButton(onClick = { selectedHouseId = null }) { Text("Back") }
                    }
                },
                actions = {
                    TextButton(onClick = { openModel.launch(arrayOf("model/gltf-binary", "application/octet-stream")) }) {
                        Text("Import 3D")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                if (selectedHouse == null) showHouseDialog = true else showRoomDialog = true
            }) { Text("+") }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (selectedHouse == null) {
                Text("Your spaces", style = MaterialTheme.typography.headlineMedium)
                Text("Create a house, add rooms, and capture each space. All scan data stays on this phone.")
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Start a new space", style = MaterialTheme.typography.titleLarge)
                        Text("Organise room captures in one place.")
                        Button(onClick = { showHouseDialog = true }) { Text("Add house") }
                    }
                }
                if (houses.isEmpty()) {
                    Text("No houses yet. Tap Add house to create your first space.")
                } else {
                    houses.forEach { house ->
                        ElevatedCard(
                            Modifier.fillMaxWidth().clickable { selectedHouseId = house.id }
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(house.name, style = MaterialTheme.typography.titleLarge)
                                if (house.address.isNotBlank()) Text(house.address, style = MaterialTheme.typography.bodyMedium)
                                Text("Open rooms", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            } else {
                Text("Rooms", style = MaterialTheme.typography.headlineMedium)
                Text("Capture each room from several overlapping viewpoints.")
                val rooms by repo.dao.rooms(selectedHouse.id).collectAsState(initial = emptyList())
                if (rooms.isEmpty()) {
                    Text("No rooms yet. Add a room to start capturing.")
                } else {
                    rooms.forEach { room ->
                        RoomCard(room = room, repo = repo, onScan = { activeRoomId = room.id }, onOpenScan = { activeScan = it })
                    }
                }
                OutlinedButton(onClick = { showRoomDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Add room")
                }
            }
            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
            Spacer(Modifier.height(72.dp))
        }
    }

    if (showHouseDialog) {
        AlertDialog(
            onDismissRequest = { showHouseDialog = false },
            title = { Text("Add house") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(houseName, { houseName = it }, label = { Text("House name") }, singleLine = true)
                    OutlinedTextField(houseAddress, { houseAddress = it }, label = { Text("Address (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = houseName.isNotBlank(), onClick = {
                    scope.launch {
                        runCatching { repo.addHouse(houseName, houseAddress) }
                            .onSuccess { houseName = ""; houseAddress = ""; showHouseDialog = false }
                            .onFailure { status = it.message ?: "Could not create house" }
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showHouseDialog = false }) { Text("Cancel") } }
        )
    }

    if (showRoomDialog && selectedHouse != null) {
        AlertDialog(
            onDismissRequest = { showRoomDialog = false },
            title = { Text("Add room") },
            text = {
                OutlinedTextField(roomName, { roomName = it }, label = { Text("Room name") }, singleLine = true)
            },
            confirmButton = {
                TextButton(enabled = roomName.isNotBlank(), onClick = {
                    scope.launch {
                        runCatching { repo.addRoom(selectedHouse.id, roomName) }
                            .onSuccess { roomName = ""; showRoomDialog = false }
                            .onFailure { status = it.message ?: "Could not create room" }
                    }
                }) { Text("Add room") }
            },
            dismissButton = { TextButton(onClick = { showRoomDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun RoomCard(room: RoomItem, repo: Repository, onScan: () -> Unit, onOpenScan: (Scan) -> Unit) {
    val scans by repo.dao.scans(room.id).collectAsState(initial = emptyList())
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(room.name, style = MaterialTheme.typography.titleLarge)
                    Text("${scans.size} saved scan(s)", style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = onScan) { Text("Scan room") }
            }
            scans.forEach { scan ->
                ScanRow(scan, onClick = { onOpenScan(scan) })
            }
        }
    }
}

@Composable
private fun ScanRow(scan: Scan, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${scan.frameCount} photos", style = MaterialTheme.typography.bodyMedium)
            Text("Saved on this phone", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
        Text("View photos", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}
