package com.sixdof.home.capture
import android.content.Context
import android.hardware.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
class MotionRecorder(context:Context):SensorEventListener {
 private val manager=context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
 private val samples=JSONArray()
 private var file:File?=null
 private var active=false
 fun start(output:File) {
  file=output;active=true
  samples.put(JSONObject().put("clock","elapsedRealtimeNanos"))
  listOf(Sensor.TYPE_ACCELEROMETER,Sensor.TYPE_GYROSCOPE,Sensor.TYPE_ROTATION_VECTOR).forEach { type ->
   manager.getDefaultSensor(type)?.let { manager.registerListener(this,it,SensorManager.SENSOR_DELAY_GAME) }
  }
 }
 override fun onSensorChanged(event:SensorEvent) {
  if(!active)return
  val values=JSONArray();event.values.forEach{values.put(it.toDouble())}
  samples.put(JSONObject().put("type",event.sensor.type).put("timestampNanos",event.timestamp).put("values",values))
 }
 override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int)=Unit
 fun stop(){if(!active)return;manager.unregisterListener(this);file?.writeText(samples.toString());file=null;active=false}
}