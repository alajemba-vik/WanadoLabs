package com.alajemba.wanadolabs

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.wanadolabs.App
import com.wanadolabs.data.AndroidApp
import com.wanadolabs.di.initKoin
import com.wanadolabs.navigation.IncomingLinks

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        // Pages are light paper (Ink.paper), so the system bars get dark icons. A lab, whose bench
        // is dark, switches them to light while it is open (LightSystemBarIcons).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        AndroidApp.context = applicationContext
        initKoin()
        // A share link (App Links) the app was opened by.
        intent?.dataString?.let(IncomingLinks::receive)

        setContent {
            App()
        }
    }

    /** A share link opened while the app runs: the activity is singleTask, so it lands here. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.dataString?.let(IncomingLinks::receive)
    }
}
