package com.sixdof.home.viewer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollisionMeshTest {
 @Test fun raycastFindsTriangleSurface(){
  val file=triangleFile()
  try{
   val mesh=CollisionMesh(file)
   val hit=mesh.raycast(.25f,.25f,1f,0f,0f,-1f)
   assertNotNull(hit)
   assertEquals(0f,hit!!.z,0.0001f)
  }finally{file.delete()}
 }
 @Test fun sphereCollisionDetectsWall(){
  val file=triangleFile()
  try{
   val mesh=CollisionMesh(file)
   assertTrue(mesh.intersects(.25f,.25f,.03f,.05f))
  }finally{file.delete()}
 }
 private fun triangleFile():File{
  val file=File.createTempFile("collision-test",".bin")
  val buffer=ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN)
  listOf(0f,0f,0f, 1f,0f,0f, 0f,1f,0f).forEach{buffer.putFloat(it)}
  file.writeBytes(buffer.array())
  return file
 }
}
