package com.bl4ckswordsman.nightjar

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.bl4ckswordsman.nightjar.security.DeviceCredentialAuthenticator
import com.bl4ckswordsman.nightjar.ui.screen.HomeScreen
import com.bl4ckswordsman.nightjar.ui.theme.NightjarTheme
import com.bl4ckswordsman.nightjar.viewmodel.TimerViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val timerViewModel: TimerViewModel by viewModels()

    @Inject
    lateinit var deviceAuthenticator: DeviceCredentialAuthenticator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NightjarTheme {
                HomeScreen(
                    viewModel = timerViewModel,
                    onNavigateToSettings = {
                        startActivity(Intent(this, SettingsActivity::class.java))
                    },
                    modifier = Modifier.fillMaxSize(),
                    deviceAuthenticator = deviceAuthenticator,
                )
            }
        }
    }
}