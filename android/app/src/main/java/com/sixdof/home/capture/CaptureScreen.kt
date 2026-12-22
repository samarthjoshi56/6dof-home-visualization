package com.sixdof.home.capture
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.ActivityCompat
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.sixdof.home.data.Repository
import com.sixdof.home.data.Scan
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
@Composable
fun CaptureScreen(roomId:String,repo:Repository,onDone:()->Unit,onBack:()->Unit) {
 val context=LocalContext.current;val owner=LocalLifecycleOwner.current;val scope=rememberCoroutineScope()
 var allowed by remember{mutableStateOf(ContextCompat.checkSelfPermission(context,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)}
 var permanentlyDenied by remember{mutableStateOf(false)}
 var camera by remember{mutableStateOf<ImageCapture?>(null)};var count by remember{mutableIntStateOf(0)}
 var message by remember{mutableStateOf("Capture every wall with 60–80% overlap. Move slowly.")}
 val id=remember{UUID.randomUUID().toString()};val folder=remember{repo.scanDirectory(id)};val motion=remember{MotionRecorder(context)}
 val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
  allowed=granted
  val activity=context as? Activity
  permanentlyDenied=!granted&&activity!=null&&!ActivityCompat.shouldShowRequestPermissionRationale(activity,Manifest.permission.CAMERA)
 }
 LaunchedEffect(Unit){if(!allowed)request.launch(Manifest.permission.CAMERA)}
 DisposableEffect(Unit){onDispose{motion.stop()}}
 Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){TextButton(onClick=onBack){Text("Back")};Text("Room capture");Text("$count frames")}
  if(allowed){
   AndroidView(modifier=Modifier.weight(1f).fillMaxWidth(),factory={ctx->
    val view=PreviewView(ctx);val future=ProcessCameraProvider.getInstance(ctx)
    future.addListener({
     val provider=future.get()
     val preview=Preview.Builder().build().also{it.surfaceProvider=view.surfaceProvider}
     val imageCapture=ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
     camera=imageCapture
     provider.unbindAll();provider.bindToLifecycle(owner,CameraSelector.DEFAULT_BACK_CAMERA,preview,imageCapture)
     motion.start(File(folder,"motion.json"))
    },ContextCompat.getMainExecutor(ctx));view
   })
   Text(message,style=MaterialTheme.typography.bodySmall)
   Button(onClick={
    val useCase=camera?:return@Button
    val image=File(folder,"frame_"+count.toString().padStart(5,'0')+".jpg")
    useCase.takePicture(ImageCapture.OutputFileOptions.Builder(image).build(),ContextCompat.getMainExecutor(context),object:ImageCapture.OnImageSavedCallback{
     override fun onImageSaved(result:ImageCapture.OutputFileResults){count++;message="Frame saved. Capture the next overlapping view."}
     override fun onError(error:ImageCaptureException){message="Camera error: "+error.message}
    })
   },modifier=Modifier.fillMaxWidth()){Text("Capture photo")}
   Button(onClick={
    if(count<12){message="Capture at least 12 images before saving.";return@Button}
    motion.stop();scope.launch{repo.dao.putScan(Scan(id,roomId,folder.absolutePath,count));onDone()}
   },modifier=Modifier.fillMaxWidth()){Text("Save scan")}
  }else{
   Text("Camera access is required to scan a room.")
   Button(onClick={
    if(permanentlyDenied){
     val intent=Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",context.packageName,null))
     context.startActivity(intent)
    }else request.launch(Manifest.permission.CAMERA)
   }){Text(if(permanentlyDenied)"Open app settings" else "Grant camera permission")}
  }
 }
}