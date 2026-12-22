package com.sixdof.home
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import com.sixdof.home.data.Repository
import com.sixdof.home.ui.HomeApp
class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  setContent { MaterialTheme { HomeApp(Repository(applicationContext)) } }
 }
}