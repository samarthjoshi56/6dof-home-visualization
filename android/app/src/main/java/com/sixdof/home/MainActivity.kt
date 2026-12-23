package com.sixdof.home

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import com.sixdof.home.data.Repository
import com.sixdof.home.ui.HomeApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = Repository(applicationContext)
        setContent {
            val stableRepository = remember { repository }
            MaterialTheme {
                HomeApp(stableRepository)
            }
        }
    }
}
