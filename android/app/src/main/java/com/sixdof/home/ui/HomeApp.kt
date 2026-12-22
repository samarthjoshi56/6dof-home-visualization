package com.sixdof.home.ui
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sixdof.home.capture.CaptureScreen
import com.sixdof.home.data.Repository
import kotlinx.coroutines.launch
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeApp(repo:Repository) {
 var activeRoom by remember{mutableStateOf<String?>(null)}
 val houses by repo.dao.houses().collectAsState(initial=emptyList())
 var selected by remember{mutableStateOf<String?>(null)}
 var houseName by remember{mutableStateOf("")};var address by remember{mutableStateOf("")};var roomName by remember{mutableStateOf("")}
 val scope=rememberCoroutineScope()
 if(activeRoom!=null){CaptureScreen(activeRoom!!,repo,{activeRoom=null},{activeRoom=null});return}
 Scaffold(topBar={TopAppBar(title={Text("HomeCapture")})}){padding->
  Column(Modifier.fillMaxSize().padding(padding).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
   Text("Your houses",style=MaterialTheme.typography.headlineMedium)
   OutlinedTextField(houseName,{houseName=it},label={Text("House name")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(address,{address=it},label={Text("Address (optional)")},modifier=Modifier.fillMaxWidth())
   Button(onClick={scope.launch{repo.addHouse(houseName,address);houseName="";address=""}}){Text("Create house")}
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
  }},confirmButton={TextButton(onClick={scope.launch{repo.addRoom(houseId,roomName);roomName=""}}){Text("Add room")}},
  dismissButton={TextButton(onClick={selected=null}){Text("Close")}})
 }
}