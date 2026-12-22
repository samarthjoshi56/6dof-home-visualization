package com.sixdof.home.viewer
import android.view.Choreographer
import android.view.SurfaceView
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.filament.utils.ModelViewer
import java.io.File
import java.nio.ByteBuffer

@Composable
fun ModelViewerScreen(file:File,collisionFile:File?,onBack:()->Unit){
 val collision=remember(collisionFile){collisionFile?.takeIf{it.isFile}?.let{runCatching{CollisionMesh(it)}.getOrNull()}}
 val controller=remember(collision){SixDofController(collision)}
 var error by remember{mutableStateOf<String?>(null)}
 var renderer by remember{mutableStateOf<ModelViewer?>(null)}
 DisposableEffect(Unit){onDispose{renderer?.destroy()}}
 Column(Modifier.fillMaxSize()){
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
   TextButton(onClick=onBack){Text("Back")};Text("6DOF viewer",style=MaterialTheme.typography.titleMedium)
  }
  AndroidView(Modifier.weight(1f).fillMaxWidth().pointerInput(Unit){
   detectDragGestures{change,drag->change.consume();controller.rotate(drag.x,drag.y)}
  },factory={context->
   SurfaceView(context).also{surface->
    val model=ModelViewer(surface);renderer=model
    surface.post{try{model.loadModelGlb(ByteBuffer.wrap(file.readBytes()))}catch(e:Exception){error=e.message?:"Could not load GLB"}}
    val choreographer=Choreographer.getInstance()
    val frame=object:Choreographer.FrameCallback{
     override fun doFrame(time:Long){
      val p=controller.pose.position;val d=controller.direction();val u=controller.up()
      model.camera.lookAt(p.x.toDouble(),p.y.toDouble(),p.z.toDouble(),
       (p.x+d.x).toDouble(),(p.y+d.y).toDouble(),(p.z+d.z).toDouble(),u.x.toDouble(),u.y.toDouble(),u.z.toDouble())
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
  Text(if(collision!=null)"Drag to rotate. Movement stops at reconstructed mesh surfaces." else "Collision mesh unavailable. Movement uses navigation limits.",Modifier.padding(12.dp),style=MaterialTheme.typography.bodySmall)
  error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
 }
}