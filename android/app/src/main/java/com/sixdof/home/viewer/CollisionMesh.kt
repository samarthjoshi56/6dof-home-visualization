package com.sixdof.home.viewer
import java.io.File
import kotlin.math.max
import kotlin.math.min

class CollisionMesh(file:File){
 private val data=file.readBytes()
 private val count=data.size/36
 private val values=FloatArray(data.size/4){i->java.nio.ByteBuffer.wrap(data,i*4,4).order(java.nio.ByteOrder.LITTLE_ENDIAN).float}
 val minX:Float;val minY:Float;val minZ:Float
 val maxX:Float;val maxY:Float;val maxZ:Float
 val startX:Float;val startY:Float;val startZ:Float
 init{
  require(count>0){"Collision file is empty"}
  var lx=Float.POSITIVE_INFINITY;var ly=lx;var lz=lx
  var hx=Float.NEGATIVE_INFINITY;var hy=hx;var hz=hx
  for(v in values.indices step 3){val x=values[v];val y=values[v+1];val z=values[v+2];lx=min(lx,x);ly=min(ly,y);lz=min(lz,z);hx=max(hx,x);hy=max(hy,y);hz=max(hz,z)}
  minX=lx;minY=ly;minZ=lz;maxX=hx;maxY=hy;maxZ=hz
  startX=(lx+hx)*.5f;startY=(ly+.45f).coerceAtMost(hy-.15f);startZ=(lz+hz)*.5f
 }
 fun raycast(ox:Float,oy:Float,oz:Float,dx:Float,dy:Float,dz:Float):V3?{
  var nearest=Float.POSITIVE_INFINITY
  var result:V3?=null
  for(i in 0 until count){
   val o=i*9
   val ax=values[o];val ay=values[o+1];val az=values[o+2]
   val e1x=values[o+3]-ax;val e1y=values[o+4]-ay;val e1z=values[o+5]-az
   val e2x=values[o+6]-ax;val e2y=values[o+7]-ay;val e2z=values[o+8]-az
   val hx=dy*e2z-dz*e2y;val hy=dz*e2x-dx*e2z;val hz=dx*e2y-dy*e2x
   val det=e1x*hx+e1y*hy+e1z*hz
   if(kotlin.math.abs(det)<1e-7f)continue
   val inv=1f/det;val sx=ox-ax;val sy=oy-ay;val sz=oz-az
   val u=(sx*hx+sy*hy+sz*hz)*inv
   if(u<0f||u>1f)continue
   val qx=sy*e1z-sz*e1y;val qy=sz*e1x-sx*e1z;val qz=sx*e1y-sy*e1x
   val v=(dx*qx+dy*qy+dz*qz)*inv
   if(v<0f||u+v>1f)continue
   val t=(e2x*qx+e2y*qy+e2z*qz)*inv
   if(t>0.05f&&t<nearest){nearest=t;result=V3(ox+dx*t,oy+dy*t,oz+dz*t)}
  }
  return result
 }
 fun intersects(x:Float,y:Float,z:Float,r:Float):Boolean{
  val rr=r*r
  for(i in 0 until count){
   val o=i*9
   val ax=values[o];val ay=values[o+1];val az=values[o+2]
   val bx=values[o+3];val by=values[o+4];val bz=values[o+5]
   val cx=values[o+6];val cy=values[o+7];val cz=values[o+8]
   if(x<min(ax,min(bx,cx))-r||x>max(ax,max(bx,cx))+r||y<min(ay,min(by,cy))-r||y>max(ay,max(by,cy))+r||z<min(az,min(bz,cz))-r||z>max(az,max(bz,cz))+r)continue
   if(distanceSquared(x,y,z,ax,ay,az,bx,by,bz,cx,cy,cz)<rr)return true
  }
  return false
 }
 private fun distanceSquared(px:Float,py:Float,pz:Float,ax:Float,ay:Float,az:Float,bx:Float,by:Float,bz:Float,cx:Float,cy:Float,cz:Float):Float{
  val abx=bx-ax;val aby=by-ay;val abz=bz-az;val acx=cx-ax;val acy=cy-ay;val acz=cz-az
  val apx=px-ax;val apy=py-ay;val apz=pz-az
  val d1=abx*apx+aby*apy+abz*apz;val d2=acx*apx+acy*apy+acz*apz
  if(d1<=0f&&d2<=0f)return apx*apx+apy*apy+apz*apz
  val bpx=px-bx;val bpy=py-by;val bpz=pz-bz
  val d3=abx*bpx+aby*bpy+abz*bpz;val d4=acx*bpx+acy*bpy+acz*bpz
  if(d3>=0f&&d4<=d3)return bpx*bpx+bpy*bpy+bpz*bpz
  val vc=d1*d4-d3*d2
  if(vc<=0f&&d1>=0f&&d3<=0f){val v=d1/(d1-d3);val qx=ax+v*abx;val qy=ay+v*aby;val qz=az+v*abz;return sq(px-qx)+sq(py-qy)+sq(pz-qz)}
  val cpx=px-cx;val cpy=py-cy;val cpz=pz-cz
  val d5=abx*cpx+aby*cpy+abz*cpz;val d6=acx*cpx+acy*cpy+acz*cpz
  if(d6>=0f&&d5<=d6)return cpx*cpx+cpy*cpy+cpz*cpz
  val vb=d5*d2-d1*d6
  if(vb<=0f&&d2>=0f&&d6<=0f){val w=d2/(d2-d6);val qx=ax+w*acx;val qy=ay+w*acy;val qz=az+w*acz;return sq(px-qx)+sq(py-qy)+sq(pz-qz)}
  val va=d3*d6-d5*d4
  if(va<=0f&&(d4-d3)>=0f&&(d5-d6)>=0f){val w=(d4-d3)/((d4-d3)+(d5-d6));val qx=bx+w*(cx-bx);val qy=by+w*(cy-by);val qz=bz+w*(cz-bz);return sq(px-qx)+sq(py-qy)+sq(pz-qz)}
  val denom=1f/(va+vb+vc);val v=vb*denom;val w=vc*denom
  val qx=ax+abx*v+acx*w;val qy=ay+aby*v+acy*w;val qz=az+abz*v+acz*w
  return sq(px-qx)+sq(py-qy)+sq(pz-qz)
 }
 private fun sq(v:Float)=v*v
}