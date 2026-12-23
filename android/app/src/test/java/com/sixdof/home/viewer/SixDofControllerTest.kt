package com.sixdof.home.viewer
import org.junit.Assert.assertTrue
import org.junit.Test
class SixDofControllerTest {
 @Test fun translationRemainsInsideNavigationEnvelope(){
  val controller=SixDofController()
  repeat(100){controller.move(1f,1f,1f)}
  assertTrue(controller.pose.position.x<=1.15f)
  assertTrue(controller.pose.position.y<=1.15f)
  assertTrue(controller.pose.position.z>=-1.15f)
 }
 @Test fun pitchIsClamped(){
  val controller=SixDofController()
  controller.rotate(0f,100000f)
  assertTrue(controller.pose.pitch>=-1.45f)
 }
}
