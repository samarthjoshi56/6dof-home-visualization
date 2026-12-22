package com.sixdof.home.network

import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ScanTransfer(private val appFiles:File) {
 private val client=OkHttpClient.Builder().connectTimeout(30,TimeUnit.SECONDS).readTimeout(30,TimeUnit.MINUTES).build()
 suspend fun reconstruct(scanId:String,scanDirectory:File,baseUrl:String,onProgress:(String)->Unit):File=withContext(Dispatchers.IO){
  val base=baseUrl.trim().trimEnd('/')
  require(base.startsWith("https://")){"Use an HTTPS backend URL. Cleartext HTTP is disabled for app security."}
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
  val request=Request.Builder().url(base+"/v1/reconstructions").post(body).build()
  val job=client.newCall(request).execute().use{response->
   check(response.isSuccessful){"Upload failed: HTTP "+response.code}
   JSONObject(response.body!!.string()).getString("job_id")
  }
  var completed=false
  var attempts=0
  while(attempts<720 && !completed){
   delay(5000);attempts++
   val statusRequest=Request.Builder().url(base+"/v1/reconstructions/"+job).get().build()
   val status=client.newCall(statusRequest).execute().use{response->
    check(response.isSuccessful){"Status request failed: HTTP "+response.code}
    JSONObject(response.body!!.string())
   }
   onProgress(status.optString("message",status.optString("stage","Processing"))+" ("+status.optInt("progress")+"%)")
   when(status.getString("status")){
    "complete"->completed=true
    "failed"->error(status.optString("error","Reconstruction failed"))
   }
  }
  check(completed){"Reconstruction timed out. Check the backend job."}
  val model=File(appFiles,scanId+".glb")
  val download=Request.Builder().url(base+"/v1/reconstructions/"+job+"/model").get().build()
  client.newCall(download).execute().use{response->
   check(response.isSuccessful){"Model download failed: HTTP "+response.code}
   model.outputStream().use{response.body!!.byteStream().copyTo(it)}
  }
  check(model.length()>1024){"Downloaded GLB is invalid"}
  zip.delete()
  model
 }
}