package com.sixdof.home.data
import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.UUID
@Dao interface HomeDao {
 @Query("SELECT * FROM houses ORDER BY createdAt DESC") fun houses():Flow<List<House>>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putHouse(value:House)
 @Query("SELECT * FROM rooms WHERE houseId=:houseId ORDER BY createdAt") fun rooms(houseId:String):Flow<List<RoomItem>>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putRoom(value:RoomItem)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putScan(value:Scan)
 @Query("SELECT * FROM scans WHERE roomId=:roomId ORDER BY rowid DESC") fun scans(roomId:String):Flow<List<Scan>>
}
@Database(entities=[House::class,RoomItem::class,Scan::class],version=1,exportSchema=false)
abstract class HomeDatabase:RoomDatabase(){ abstract fun dao():HomeDao }
class Repository(context:Context) {
 val dao=Room.databaseBuilder(context,HomeDatabase::class.java,"homecapture.db").build().dao()
 val root=File(context.filesDir,"scans").apply{mkdirs()}
 suspend fun addHouse(name:String,address:String){require(name.isNotBlank());dao.putHouse(House(UUID.randomUUID().toString(),name.trim(),address.trim()))}
 suspend fun addRoom(houseId:String,name:String){require(name.isNotBlank());dao.putRoom(RoomItem(UUID.randomUUID().toString(),houseId,name.trim()))}
 fun scanDirectory(id:String)=File(root,id).apply{mkdirs()}
}