package dev.jewel.voicetotext

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import dev.jewel.voicetotext.ui.MainScreen
import dev.jewel.voicetotext.ui.theme.VoiceToTextTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VoiceToTextTheme {
                MainScreen(viewModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Android silences the microphone of an app in the background.
        if (!isChangingConfigurations) viewModel.stopRecording()
    }
}
