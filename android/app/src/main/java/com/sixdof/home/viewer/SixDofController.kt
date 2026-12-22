package com.sixdof.home.viewer
import kotlin.math.cos
import kotlin.math.sin
data class V3(val x:Float,val y:Float,val z:Float)
data class Pose6D(val position:V3,val yaw:Float=0f,val pitch:Float=0f,val roll:Float=0f)
class SixDofController {
 var pose=Pose6D(V3(0f,1.5f,3f));private set
 fun rotate(dx:Float,dy:Float){pose=pose.copy(yaw=pose.yaw-dx*.004f,pitch=(pose.pitch-dy*.004f).coerceIn(-1.45f,1.45f))}
 fun roll(value:Float){pose=pose.copy(roll=pose.roll+value)}
 fun move(forward:Float,side:Float,vertical:Float){
  val p=pose.position;val y=pose.yaw
  val x=p.x+sin(y)*forward*.12f+cos(y)*side*.12f
  val z=p.z-cos(y)*forward*.12f+sin(y)*side*.12f
  pose=pose.copy(position=V3(x.coerceIn(-20f,20f),(p.y+vertical*.12f).coerceIn(.15f,4f),z.coerceIn(-20f,20f)))
 }
 fun direction():V3 {val c=cos(pose.pitch);return V3(sin(pose.yaw)*c,sin(pose.pitch),-cos(pose.yaw)*c)}
 fun up():V3 {val r=pose.roll;return V3(sin(r),cos(r),0f)}
}