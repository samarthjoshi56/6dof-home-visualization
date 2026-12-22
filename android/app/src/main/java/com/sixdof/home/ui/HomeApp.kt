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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.sixdof.home.capture.CaptureScreen
import com.sixdof.home.data.Repository
import com.sixdof.home.network.AuthClient
import com.sixdof.home.network.ScanTransfer
import com.sixdof.home.viewer.ModelViewerScreen
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeApp(repo:Repository){
 val context=LocalContext.current
 val auth=remember{AuthClient(context)}
 var token by remember{mutableStateOf(auth.token())}
 var email by remember{mutableStateOf("")}
 var password by remember{mutableStateOf("")}
 var serverUrl by remember{mutableStateOf("https://your-api.example.com")}
 var authMessage by remember{mutableStateOf("")}
 var transferMessage by remember{mutableStateOf("")}
 var activeRoom by remember{mutableStateOf<String?>(null)}
 var modelFile by remember{mutableStateOf<File?>(null)}
 var collisionFile by remember{mutableStateOf<File?>(null)}
 var currentJobId by remember{mutableStateOf<String?>(null)}
 val houses by repo.dao.houses().collectAsState(initial=emptyList())
 var selected by remember{mutableStateOf<String?>(null)}
 var houseName by remember{mutableStateOf("")}
 var address by remember{mutableStateOf("")}
 var roomName by remember{mutableStateOf("")}
 val scope=rememberCoroutineScope()
 val openModel=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri:Uri?->
  if(uri!=null)scope.launch{runCatching{
   val dir=File(context.filesDir,"models").apply{mkdirs()}
   val file=File(dir,"import_"+System.currentTimeMillis()+".glb")
   context.contentResolver.openInputStream(uri)!!.use{input->file.outputStream().use{input.copyTo(it)}}
   modelFile=file;collisionFile=null;currentJobId=null
  }.onFailure{transferMessage=it.message?:"Could not import model"}}
 }
 if(modelFile!=null){
  key(modelFile!!.absolutePath){
  ModelViewerScreen(modelFile!!,collisionFile,{modelFile=null;collisionFile=null;currentJobId=null},
   onCalibrate=if(currentJobId!=null)({a,b,metres->
    scope.launch{
     transferMessage="Applying metric calibration"
     runCatching{ScanTransfer(context.filesDir).calibrate(currentJobId!!,serverUrl,token,a,b,metres)}
      .onSuccess{modelFile=it.model;collisionFile=it.collision;transferMessage="Metric scale calibrated"}
      .onFailure{transferMessage=it.message?:"Calibration failed"}
    }
   }) else null)
  }
  return
 }
 if(activeRoom!=null){CaptureScreen(activeRoom!!,repo,{activeRoom=null},{activeRoom=null});return}
 Scaffold(topBar={TopAppBar(title={Text("HomeCapture")})}){padding->
  Column(Modifier.fillMaxSize().padding(padding).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
   Text("HomeCapture",style=MaterialTheme.typography.headlineMedium)
   Text("Capture rooms, build textured 3D models and explore them in 6DOF.")
   OutlinedTextField(serverUrl,{serverUrl=it},label={Text("HTTPS reconstruction API")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(email,{email=it},label={Text("Email")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(password,{password=it},label={Text("Password (10+ characters)")},modifier=Modifier.fillMaxWidth(),visualTransformation=PasswordVisualTransformation())
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
    Button(onClick={scope.launch{runCatching{auth.authenticate(serverUrl,email,password,true)}.onSuccess{token=it;authMessage="Account created and signed in"}.onFailure{authMessage=it.message?:"Registration failed"}}}){Text("Create account")}
    OutlinedButton(onClick={scope.launch{runCatching{auth.authenticate(serverUrl,email,password,false)}.onSuccess{token=it;authMessage="Signed in"}.onFailure{authMessage=it.message?:"Login failed"}}}){Text("Sign in")}
    if(token.isNotBlank())TextButton(onClick={auth.logout();token="";authMessage="Signed out"}){Text("Sign out")}
   }
   Text(if(token.isNotBlank())"Authenticated" else "Sign in to upload and reconstruct",style=MaterialTheme.typography.bodySmall)
   if(authMessage.isNotBlank())Text(authMessage,style=MaterialTheme.typography.bodySmall)
   Divider()
   Text("Your houses",style=MaterialTheme.typography.titleLarge)
   OutlinedTextField(houseName,{houseName=it},label={Text("House name")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(address,{address=it},label={Text("Address (optional)")},modifier=Modifier.fillMaxWidth())
   Button(onClick={scope.launch{runCatching{repo.addHouse(houseName,address)}.onSuccess{houseName="";address=""}.onFailure{transferMessage=it.message?:"Could not create house"}}}){Text("Create house")}
   OutlinedButton(onClick={openModel.launch(arrayOf("model/gltf-binary","application/octet-stream"))},modifier=Modifier.fillMaxWidth()){Text("Open GLB model")}
   if(transferMessage.isNotBlank())Text(transferMessage,style=MaterialTheme.typography.bodySmall)
   LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)){
    items(houses,key={it.id}){house->
     ElevatedCard(Modifier.fillMaxWidth().clickable{selected=house.id}){
      Column(Modifier.padding(14.dp)){Text(house.name,style=MaterialTheme.typography.titleMedium);Text(house.address);Text("Tap to manage rooms")}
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
    scans.forEach{scan->
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
      Text(scan.frameCount.toString()+" photos")
      TextButton(enabled=token.isNotBlank(),onClick={
       scope.launch{
        transferMessage="Starting reconstruction"
        runCatching{
         ScanTransfer(context.filesDir).reconstruct(scan.id,File(scan.directory),serverUrl,token){message->transferMessage=message}
        }.onSuccess{files->modelFile=files.model;collisionFile=files.collision;currentJobId=files.jobId;selected=null}
         .onFailure{transferMessage=it.message?:"Reconstruction failed"}
       }
      }){Text("Reconstruct")}
     }
    }
   }
  }},confirmButton={TextButton(onClick={scope.launch{runCatching{repo.addRoom(houseId,roomName)}.onSuccess{roomName=""}.onFailure{transferMessage=it.message?:"Could not add room"}}}){Text("Add room")}},
  dismissButton={TextButton(onClick={selected=null}){Text("Close")}})
 }
}