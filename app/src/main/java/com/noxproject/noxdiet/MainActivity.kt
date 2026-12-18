package com.noxproject.noxdiet

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.noxproject.noxdiet.ui.NoxApp
import com.noxproject.noxdiet.ui.theme.NoxColors
import com.noxproject.noxdiet.ui.theme.NoxDietTheme

/**
 * Single-activity host for the whole app. The deep link noxdiet://log?mode=voice (used by the
 * widget's mic button) raises [voiceTrigger], which Home turns into "start listening".
 */
class MainActivity : ComponentActivity() {

    private var voiceTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Transparent system bars with light icons over pure black.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        if (savedInstanceState == null) handleIntent(intent)

        val container = noxContainer()
        setContent {
            NoxDietTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(NoxColors.Background)
                        .statusBarsPadding()
                ) {
                    NoxApp(container = container, voiceTrigger = voiceTrigger)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme == "noxdiet" && uri.host == "log" && uri.getQueryParameter("mode") == "voice") {
            voiceTrigger += 1
        }
    }
}
