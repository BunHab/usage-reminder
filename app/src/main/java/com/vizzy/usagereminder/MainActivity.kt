package com.vizzy.usagereminder

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.vizzy.usagereminder.ui.AppRoot
import com.vizzy.usagereminder.ui.theme.UsageReminderTheme

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        AppGraph.ensureInit(applicationContext)
        AppGraph.appInForeground = true
    }

    override fun onStop() {
        AppGraph.appInForeground = false
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.ensureInit(applicationContext)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            UsageReminderTheme {
                AppRoot()
            }
        }
    }
}
