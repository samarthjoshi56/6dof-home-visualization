package com.sixdof.home.network
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AuthClient(context:Context){
 private val prefs=context.getSharedPreferences("homecapture_auth",Context.MODE_PRIVATE)
 private val client=OkHttpClient.Builder().callTimeout(30,TimeUnit.SECONDS).build()
 fun token():String=prefs.getString("access_token","")?:""
 private fun save(value:String){prefs.edit().putString("access_token",value).apply()}
 suspend fun authenticate(baseUrl:String,email:String,password:String,register:Boolean):String=withContext(Dispatchers.IO){
  val base=baseUrl.trim().trimEnd('/')
  require(base.startsWith("https://")){"Use an HTTPS API endpoint"}
  val payload=JSONObject().put("email",email.trim()).put("password",password)
  val body=payload.toString().toRequestBody("application/json".toMediaType())
  val request=Request.Builder().url(base+(if(register)"/auth/register" else "/auth/login")).post(body).build()
  val response=client.newCall(request).execute().use{r->
   val text=r.body?.string().orEmpty()
   check(r.isSuccessful){runCatching{JSONObject(text).optString("detail","Authentication failed")}.getOrDefault("Authentication failed")}
   JSONObject(text).getString("access_token")
  }
  save(response);response
 }
 fun logout(){prefs.edit().remove("access_token").apply()}
}