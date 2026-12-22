package com.sixdof.home.viewer
import kotlin.math.cos
import kotlin.math.sin
data class V3(val x:Float,val y:Float,val z:Float)
data class Pose6D(val position:V3,val yaw:Float=0f,val pitch:Float=0f,val roll:Float=0f)
class SixDofController(private val collision:CollisionMesh?=null){
 var pose=Pose6D(collision?.let{V3(it.startX,it.startY,it.startZ)}?:V3(0f,.45f,1.1f));private set
 fun rotate(dx:Float,dy:Float){pose=pose.copy(yaw=pose.yaw-dx*.004f,pitch=(pose.pitch-dy*.004f).coerceIn(-1.45f,1.45f))}
 fun roll(value:Float){pose=pose.copy(roll=pose.roll+value)}
 fun move(forward:Float,side:Float,vertical:Float){
  val p=pose.position;val yaw=pose.yaw
  val dx=sin(yaw)*forward*.08f+cos(yaw)*side*.08f
  val dy=vertical*.08f
  val dz=-cos(yaw)*forward*.08f+sin(yaw)*side*.08f
  val steps=maxOf(1,(maxOf(kotlin.math.abs(dx),kotlin.math.abs(dy),kotlin.math.abs(dz))/.02f).toInt())
  var accepted=p
  for(i in 1..steps){
   val t=i.toFloat()/steps
   val candidate=V3(p.x+dx*t,p.y+dy*t,p.z+dz*t)
   val c=collision
   if(c!=null){
    val radius=.07f
    if(candidate.x<c.minX+radius||candidate.x>c.maxX-radius||
       candidate.y<c.minY+radius||candidate.y>c.maxY-radius||
       candidate.z<c.minZ+radius||candidate.z>c.maxZ-radius)break
    if(c.intersects(candidate.x,candidate.y,candidate.z,radius))break
   }else if(candidate.x !in -1.15f..1.15f||candidate.y !in .08f..1.15f||candidate.z !in -1.15f..1.15f)break
   accepted=candidate
  }
  pose=pose.copy(position=accepted)
 }
 fun direction():V3{val c=cos(pose.pitch);return V3(sin(pose.yaw)*c,sin(pose.pitch),-cos(pose.yaw)*c)}
 fun up():V3{
  val yaw=pose.yaw;val pitch=pose.pitch;val roll=pose.roll
  val right=V3(cos(yaw),0f,sin(yaw));val base=V3(-sin(yaw)*sin(pitch),cos(pitch),cos(yaw)*sin(pitch))
  return V3(base.x*cos(roll)+right.x*sin(roll),base.y*cos(roll)+right.y*sin(roll),base.z*cos(roll)+right.z*sin(roll))
 }
}