package com.frgorp.memories

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.frgorp.memories.data.firebase.GoogleSignInHelper
import com.frgorp.memories.ui.MemoriesApp

class MainActivity : ComponentActivity() {
    private val googleSignInHelper = GoogleSignInHelper()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as MemoriesApplication).container
        setContent {
            MemoriesApp(
                container = appContainer,
                onRequestGoogleIdToken = { webClientId ->
                    googleSignInHelper.requestGoogleIdToken(this@MainActivity, webClientId)
                },
            )
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            (application as? MemoriesApplication)?.container?.voiceRecognizer?.cancel()
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            val appContainer = (application as? MemoriesApplication)?.container
            appContainer?.audioPlayer?.stop()
            appContainer?.voiceRecognizer?.cancel()
        }
        super.onDestroy()
    }
}
