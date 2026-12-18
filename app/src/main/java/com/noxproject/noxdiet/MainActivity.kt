package com.noxproject.noxdiet

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import android.os.SystemClock
import androidx.compose.runtime.CompositionLocalProvider
import com.noxproject.noxdiet.security.AppLock
import com.noxproject.noxdiet.security.LocalLockState
import com.noxproject.noxdiet.security.LockState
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
import com.noxproject.noxdiet.ui.theme.NoxThemes
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import com.noxproject.noxdiet.ui.theme.NoxDietTheme

/**
 * Single-activity host for the whole app. The deep link noxdiet://log?mode=voice (used by the
 * widget's mic button) raises [voiceTrigger], which Home turns into "start listening".
 */
class MainActivity : FragmentActivity() {

    private lateinit var lockState: LockState
    private var backgroundedAt = 0L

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
        lockState = LockState(this)
        setContent {
            // Apply the saved theme before the first frame draws it (it takes a moment to load).
            val themeId by container.preferences.settings.map { it.themeId }.collectAsStateWithLifecycle(initialValue = "midnight")
            val target = NoxThemes.byId(themeId)
            if (NoxColors.palette !== target) NoxColors.palette = target
            NoxDietTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(NoxColors.Background)
                        .statusBarsPadding()
                ) {
                    CompositionLocalProvider(LocalLockState provides lockState) {
                        NoxApp(container = container, voiceTrigger = voiceTrigger)
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        backgroundedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        // Ask again after a real absence, but not after a quick trip to the camera or a picker.
        if (backgroundedAt != 0L && AppLock.shouldRelock(SystemClock.elapsedRealtime() - backgroundedAt)) {
            lockState.unlocked = false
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
