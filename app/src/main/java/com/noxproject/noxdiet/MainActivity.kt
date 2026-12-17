package com.noxproject.noxdiet

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.noxproject.noxdiet.ui.components.DeveloperCreditFooter
import com.noxproject.noxdiet.ui.theme.NoxColors
import com.noxproject.noxdiet.ui.theme.NoxDietTheme

/**
 * Single-activity host. Phase 1 shows a black launch screen with the credit footer so the
 * build, theme and footer can be verified on a device. Phase 4 replaces the body with the
 * NavHost (Onboarding, Home, History, Settings); Phase 6 adds the widget deep link handling.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Transparent system bars with light icons over pure black.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        setContent {
            NoxDietTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(NoxColors.Background)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(R.drawable.nox_logo),
                            contentDescription = null,
                            modifier = Modifier.size(160.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displayLarge,
                            color = NoxColors.Energy
                        )
                        Text(
                            text = stringResource(R.string.splash_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NoxColors.TextSecondary
                        )
                    }
                    DeveloperCreditFooter(modifier = Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
}
