package com.sixdof.home.data
import androidx.room.Entity
import androidx.room.PrimaryKey
@Entity(tableName="houses") data class House(@PrimaryKey val id:String,val name:String,val address:String,val createdAt:Long=System.currentTimeMillis())
@Entity(tableName="rooms") data class RoomItem(@PrimaryKey val id:String,val houseId:String,val name:String,val createdAt:Long=System.currentTimeMillis())
@Entity(tableName="scans") data class Scan(@PrimaryKey val id:String,val roomId:String,val directory:String,val frameCount:Int,val status:String="CAPTURED",val modelPath:String?=null)