package com.dekidea.cyon

import android.Manifest
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.dekidea.cyon.player.PlaybackService
import com.dekidea.cyon.ui.CyonApp
import com.dekidea.cyon.ui.theme.CyonTheme
import com.google.common.util.concurrent.ListenableFuture

class MainActivity : ComponentActivity() {

    private var mediaController: ListenableFuture<MediaController>? = null

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* playback works either way */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        // HearAct launch screen (iOS LaunchScreen-HearAct), then Theme.CYON
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CyonApplication).container
        setContent {
            CyonTheme { CyonApp(container) }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onStart() {
        super.onStart()
        // Binding a controller starts the session service, which shows the playback
        // notification and keeps audio going in the background.
        mediaController = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java)))
            .buildAsync()
    }

    override fun onStop() {
        mediaController?.let { MediaController.releaseFuture(it) }
        mediaController = null
        super.onStop()
    }
}
