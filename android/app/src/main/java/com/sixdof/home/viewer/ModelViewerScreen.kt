package com.sixdof.home.viewer
import android.view.Choreographer
import android.view.SurfaceView
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.filament.utils.ModelViewer
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.sqrt
import kotlin.math.tan
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun ModelViewerScreen(file:File,collisionFile:File?,onBack:()->Unit,onCalibrate:((V3,V3,Float)->Unit)?=null){
 val collision=remember(collisionFile){collisionFile?.takeIf{it.isFile}?.let{runCatching{CollisionMesh(it)}.getOrNull()}}
 val controller=remember(collision){SixDofController(collision)}
 var error by remember{mutableStateOf<String?>(null)}
 var renderer by remember{mutableStateOf<ModelViewer?>(null)}
 val disposed=remember(file.absolutePath){AtomicBoolean(false)}
 var calibrationMode by remember{mutableStateOf(false)}
 var pointA by remember{mutableStateOf<V3?>(null)}
 var pointB by remember{mutableStateOf<V3?>(null)}
 var distance by remember{mutableStateOf("1.0")}
 var calibrationMessage by remember{mutableStateOf("")}
 DisposableEffect(file.absolutePath){onDispose{disposed.set(true);renderer?.destroy()}}
 Column(Modifier.fillMaxSize()){
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
   TextButton(onClick=onBack){Text("Back")};Text("6DOF viewer",style=MaterialTheme.typography.titleMedium)
  }
  AndroidView(modifier=Modifier.weight(1f).fillMaxWidth()
   .pointerInput(Unit){detectDragGestures{change,drag->change.consume();controller.rotate(drag.x,drag.y)}}
   .pointerInput(calibrationMode,collision){
    detectTapGestures{offset->
     if(calibrationMode&&collision!=null){
      val p=controller.pose.position;val f=controller.direction();val u=controller.up()
      val rx=f.y*u.z-f.z*u.y;val ry=f.z*u.x-f.x*u.z;val rz=f.x*u.y-f.y*u.x
      fun norm(x:Float,y:Float,z:Float):V3{val n=sqrt(x*x+y*y+z*z).coerceAtLeast(1e-8f);return V3(x/n,y/n,z/n)}
      val right=norm(rx,ry,rz);val up=norm(right.y*f.z-right.z*f.y,right.z*f.x-right.x*f.z,right.x*f.y-right.y*f.x)
      val nx=2f*offset.x/size.width-1f;val ny=1f-2f*offset.y/size.height
      val aspect=size.width.toFloat()/size.height.coerceAtLeast(1)
      val t=tan(Math.toRadians(22.5).toFloat())
      val ray=norm(f.x+right.x*nx*t*aspect+up.x*ny*t,f.y+right.y*nx*t*aspect+up.y*ny*t,f.z+right.z*nx*t*aspect+up.z*ny*t)
      val hit=collision.raycast(p.x,p.y,p.z,ray.x,ray.y,ray.z)
      if(hit!=null){if(pointA==null||pointB!=null){pointA=hit;pointB=null;calibrationMessage="Point A selected"}else{pointB=hit;calibrationMessage="Point B selected. Enter the real distance."}}
      else calibrationMessage="No surface hit. Tap a visible reconstructed surface."
     }
    }
   },factory={context->
   SurfaceView(context).also{surface->
    val model=ModelViewer(surface,manipulator=null);renderer=model
    Thread({
     val bytes=runCatching {
      require(file.length()<=512L*1024L*1024L){"This GLB is larger than the 512 MB mobile viewer limit"}
      file.readBytes()
     }
     surface.post{
      if(!disposed.get()){
       bytes.onSuccess{data->runCatching{model.loadModelGlb(ByteBuffer.wrap(data))}.onFailure{error=it.message?:"Could not load GLB"}}
        .onFailure{error=it.message?:"Could not read GLB"}
      }
     }
    },"HomeCapture-GLB-loader").start()
    val choreographer=Choreographer.getInstance()
    val frame=object:Choreographer.FrameCallback{
     override fun doFrame(time:Long){
      val p=controller.pose.position;val d=controller.direction();val u=controller.up()
      model.camera.lookAt(p.x.toDouble(),p.y.toDouble(),p.z.toDouble(),(p.x+d.x).toDouble(),(p.y+d.y).toDouble(),(p.z+d.z).toDouble(),u.x.toDouble(),u.y.toDouble(),u.z.toDouble())
      model.render(time);choreographer.postFrameCallback(this)
     }
    }
    surface.holder.addCallback(object:android.view.SurfaceHolder.Callback{
     override fun surfaceCreated(holder:android.view.SurfaceHolder){choreographer.postFrameCallback(frame)}
     override fun surfaceChanged(holder:android.view.SurfaceHolder,format:Int,width:Int,height:Int)=Unit
     override fun surfaceDestroyed(holder:android.view.SurfaceHolder){choreographer.removeFrameCallback(frame)}
    })
   }
  })
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
   Button(onClick={controller.move(1f,0f,0f)}){Text("Forward")}
   Button(onClick={controller.move(-1f,0f,0f)}){Text("Back")}
   Button(onClick={controller.move(0f,-1f,0f)}){Text("Left")}
   Button(onClick={controller.move(0f,1f,0f)}){Text("Right")}
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
   Button(onClick={controller.move(0f,0f,1f)}){Text("Up")}
   Button(onClick={controller.move(0f,0f,-1f)}){Text("Down")}
   Button(onClick={controller.roll(-.12f)}){Text("Roll -")}
   Button(onClick={controller.roll(.12f)}){Text("Roll +")}
  }
  if(onCalibrate!=null&&collision!=null){
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
    TextButton(onClick={calibrationMode=!calibrationMode;pointA=null;pointB=null;calibrationMessage=if(calibrationMode)"Tap two points on the model" else ""}){Text(if(calibrationMode)"Exit calibration" else "Calibrate scale")}
    if(calibrationMode)Text("A: "+(if(pointA==null)"—" else "set")+"  B: "+(if(pointB==null)"—" else "set"))
   }
   if(calibrationMode){
    OutlinedTextField(distance,{distance=it},label={Text("Known distance (metres)")},modifier=Modifier.fillMaxWidth())
    Button(enabled=pointA!=null&&pointB!=null&&distance.toFloatOrNull()?.let{it>.05f}==true,onClick={
     onCalibrate(pointA!!,pointB!!,distance.toFloat());calibrationMessage="Applying scale calibration"
    },modifier=Modifier.fillMaxWidth()){Text("Apply metric scale")}
    Text(calibrationMessage,style=MaterialTheme.typography.bodySmall)
   }
  }
  Text(if(collision!=null)"Mesh collision active. Drag to rotate; movement stops at reconstructed surfaces." else "Collision mesh unavailable. Movement uses basic limits.",Modifier.padding(10.dp),style=MaterialTheme.typography.bodySmall)
  error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
 }
}