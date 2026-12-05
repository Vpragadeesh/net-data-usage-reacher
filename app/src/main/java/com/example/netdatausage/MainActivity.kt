package com.example.netdatausage

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.netdatausage.data.Preferences
import com.example.netdatausage.engine.SourceHealth
import com.example.netdatausage.ui.AppRoot
import com.example.netdatausage.ui.NetTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Preferences.init(applicationContext)
        SourceHealth.refresh(applicationContext)
        setContent {
            NetTheme { AppRoot() }
        }
    }
}
