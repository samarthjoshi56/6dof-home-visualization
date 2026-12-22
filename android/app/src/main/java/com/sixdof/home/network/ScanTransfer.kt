package com.sixdof.home.network
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ReconstructionFiles(val model:File,val collision:File,val jobId:String)
class ScanTransfer(private val appFiles:File){
 private val client=OkHttpClient.Builder().connectTimeout(30,TimeUnit.SECONDS).readTimeout(30,TimeUnit.MINUTES).build()
 suspend fun reconstruct(scanId:String,scanDirectory:File,baseUrl:String,token:String,onProgress:(String)->Unit):ReconstructionFiles=withContext(Dispatchers.IO){
  val base=baseUrl.trim().trimEnd('/')
  require(base.startsWith("https://")){"Use an HTTPS backend URL."}
  require(token.isNotBlank()){"Sign in before reconstruction."}
  val zip=File(appFiles,scanId+".zip")
  ZipOutputStream(zip.outputStream().buffered()).use{out->
   scanDirectory.listFiles()?.filter{it.isFile}?.forEach{file->
    val entry=if(file.extension.lowercase()=="json")"motion.json" else "images/"+file.name
    out.putNextEntry(ZipEntry(entry));file.inputStream().use{it.copyTo(out)};out.closeEntry()
   }
  }
  onProgress("Uploading scan")
  val body=MultipartBody.Builder().setType(MultipartBody.FORM)
   .addFormDataPart("scan_id",scanId)
   .addFormDataPart("archive",zip.name,zip.asRequestBody("application/zip".toMediaType())).build()
  val jobRequest=Request.Builder().url(base+"/v1/reconstructions").header("Authorization","Bearer "+token).post(body).build()
  val job=client.newCall(jobRequest).execute().use{response->
   val text=response.body?.string().orEmpty()
   check(response.isSuccessful){"Upload failed: "+text}
   JSONObject(text).getString("job_id")
  }
  var completed=false;var attempts=0
  while(attempts<720&&!completed){
   delay(5000);attempts++
   val request=Request.Builder().url(base+"/v1/reconstructions/"+job).header("Authorization","Bearer "+token).get().build()
   val status=client.newCall(request).execute().use{response->
    val text=response.body?.string().orEmpty()
    check(response.isSuccessful){"Status request failed: "+text}
    JSONObject(text)
   }
   onProgress(status.optString("message","Processing")+" ("+status.optInt("progress")+"%)")
   when(status.getString("status")){"complete"->completed=true;"failed"->error(status.optString("error","Reconstruction failed"))}
  }
  check(completed){"Reconstruction timed out. The job remains on the server and can be checked later."}
  fun download(suffix:String,target:File){
   val req=Request.Builder().url(base+"/v1/reconstructions/"+job+"/"+suffix).header("Authorization","Bearer "+token).get().build()
   client.newCall(req).execute().use{response->
    check(response.isSuccessful){"Download "+suffix+" failed: HTTP "+response.code}
    target.outputStream().use{response.body!!.byteStream().copyTo(it)}
   }
  }
  val model=File(appFiles,scanId+".glb");val collision=File(appFiles,scanId+".collision.bin")
  download("model",model);download("collision",collision)
  check(model.length()>1024){"Downloaded GLB is invalid"}
  check(collision.length()>=36){"Downloaded collision mesh is invalid"}
  zip.delete()
  ReconstructionFiles(model,collision,job)
 }

 suspend fun calibrate(jobId:String,baseUrl:String,token:String,pointA:com.sixdof.home.viewer.V3,pointB:com.sixdof.home.viewer.V3,knownDistanceM:Float):ReconstructionFiles=withContext(Dispatchers.IO){
  require(knownDistanceM>0.05f){"Enter a valid measured distance in metres"}
  val base=baseUrl.trim().trimEnd('/')
  val payload=JSONObject().put("point_a",org.json.JSONArray().put(pointA.x).put(pointA.y).put(pointA.z))
   .put("point_b",org.json.JSONArray().put(pointB.x).put(pointB.y).put(pointB.z))
   .put("known_distance_m",knownDistanceM)
  val request=Request.Builder().url(base+"/v1/reconstructions/"+jobId+"/calibrate")
   .header("Authorization","Bearer "+token).post(payload.toString().toRequestBody("application/json".toMediaType())).build()
  client.newCall(request).execute().use{response->
   val text=response.body?.string().orEmpty()
   check(response.isSuccessful){"Scale calibration failed: "+text}
  }
  fun fetch(path:String,target:File){
   val req=Request.Builder().url(base+"/v1/reconstructions/"+jobId+"/"+path).header("Authorization","Bearer "+token).get().build()
   client.newCall(req).execute().use{response->
    check(response.isSuccessful){"Could not refresh "+path}
    target.outputStream().use{response.body!!.byteStream().copyTo(it)}
   }
  }
  val suffix=System.currentTimeMillis().toString()
  val model=File(appFiles,jobId+"_calibrated_"+suffix+".glb")
  val collision=File(appFiles,jobId+"_calibrated_"+suffix+".collision.bin")
  fetch("model",model);fetch("collision",collision)
  ReconstructionFiles(model,collision,jobId)
 }
}
