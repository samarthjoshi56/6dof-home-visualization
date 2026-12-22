package com.sixdof.home.ui
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sixdof.home.capture.CaptureScreen
import com.sixdof.home.data.Repository
import com.sixdof.home.viewer.ModelViewerScreen
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeApp(repo:Repository) {
 val context=LocalContext.current
 var activeRoom by remember{mutableStateOf<String?>(null)}
 var modelFile by remember{mutableStateOf<File?>(null)}
 val houses by repo.dao.houses().collectAsState(initial=emptyList())
 var selected by remember{mutableStateOf<String?>(null)}
 var houseName by remember{mutableStateOf("")};var address by remember{mutableStateOf("")};var roomName by remember{mutableStateOf("")}
 val scope=rememberCoroutineScope()
 val openModel=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri:Uri?->
  if(uri!=null) scope.launch {
   runCatching {
    val destination=File(context.filesDir,"models").apply{mkdirs()}
    val file=File(destination,"house_"+System.currentTimeMillis()+".glb")
    context.contentResolver.openInputStream(uri)!!.use{input->file.outputStream().use{input.copyTo(it)}}
    modelFile=file
   }.onFailure { }
  }
 }
 if(modelFile!=null){ModelViewerScreen(modelFile!!){modelFile=null};return}
 if(activeRoom!=null){CaptureScreen(activeRoom!!,repo,{activeRoom=null},{activeRoom=null});return}
 Scaffold(topBar={TopAppBar(title={Text("HomeCapture")})}){padding->
  Column(Modifier.fillMaxSize().padding(padding).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
   Text("Your houses",style=MaterialTheme.typography.headlineMedium)
   Text("Capture rooms and explore reconstructed spaces on your phone.")
   OutlinedTextField(houseName,{houseName=it},label={Text("House name")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(address,{address=it},label={Text("Address (optional)")},modifier=Modifier.fillMaxWidth())
   Button(onClick={scope.launch{runCatching{repo.addHouse(houseName,address)}.onSuccess{houseName="";address=""}}}){Text("Create house")}
   OutlinedButton(onClick={openModel.launch(arrayOf("model/gltf-binary","application/octet-stream"))},modifier=Modifier.fillMaxWidth()){Text("Open reconstructed GLB")}
   LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)){
    items(houses,key={it.id}){house->
     ElevatedCard(Modifier.fillMaxWidth().clickable{selected=house.id}){
      Column(Modifier.padding(16.dp)){Text(house.name,style=MaterialTheme.typography.titleLarge);Text(house.address);Text("Tap to manage rooms")}
     }
    }
   }
  }
 }
 selected?.let{houseId->
  val rooms by repo.dao.rooms(houseId).collectAsState(initial=emptyList())
  AlertDialog(onDismissRequest={selected=null},title={Text("House rooms")},text={Column{
   OutlinedTextField(roomName,{roomName=it},label={Text("Room name")})
   rooms.forEach{room->
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
     Text(room.name);TextButton(onClick={activeRoom=room.id;selected=null}){Text("Scan")}
    }
    val scans by repo.dao.scans(room.id).collectAsState(initial=emptyList())
    Text(scans.size.toString()+" saved scans",style=MaterialTheme.typography.bodySmall)
   }
  }},confirmButton={TextButton(onClick={scope.launch{runCatching{repo.addRoom(houseId,roomName)}.onSuccess{roomName=""}}}){Text("Add room")}},
  dismissButton={TextButton(onClick={selected=null}){Text("Close")}})
 }
}