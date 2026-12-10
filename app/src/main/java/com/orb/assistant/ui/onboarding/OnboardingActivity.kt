package com.orb.assistant.ui.onboarding

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.orb.assistant.MainActivity
import com.orb.assistant.ui.settings.SettingsActivity
import com.orb.assistant.ui.theme.BackgroundDark
import com.orb.assistant.ui.theme.OrbTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class OnboardingActivity : ComponentActivity() {

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* continue regardless; user can grant later */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OrbTheme {
                OnboardingScreen(
                    onRequestMic = {
                        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                            != PackageManager.PERMISSION_GRANTED
                        ) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onRequestOverlay = {
                        if (!Settings.canDrawOverlays(this)) {
                            startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:$packageName")
                                )
                            )
                        }
                    },
                    onRequestAccessibility = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onOpenApiKeys = {
                        startActivity(Intent(this, SettingsActivity::class.java))
                    },
                    onFinish = {
                        getSharedPreferences("orb_prefs", MODE_PRIVATE)
                            .edit()
                            .putBoolean("onboarding_done", true)
                            .apply()
                        startActivity(Intent(this, MainActivity::class.java))
                        finish()
                    }
                )
            }
        }
    }
}

private data class Step(
    val title: String,
    val description: String,
    val actionLabel: String
)

@Composable
private fun OnboardingScreen(
    onRequestMic: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onFinish: () -> Unit
) {
    val steps = listOf(
        Step("Welcome to Orb", "Your private AI assistant that runs on your device.", "Continue"),
        Step("Microphone", "Orb needs the microphone to hear your voice commands.", "Grant"),
        Step("Display over other apps", "Allows the floating orb to stay on top of other apps.", "Grant"),
        Step("Accessibility", "Lets Orb read the screen and act only where you allow.", "Enable"),
        Step("API keys", "Add your model keys or point Orb at a local model.", "Configure"),
        Step("You're ready", "Tap the floating orb whenever you need help.", "Get Started")
    )

    var index by remember { mutableIntStateOf(0) }
    val step = steps[index]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Step ${index + 1} of ${steps.size}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = step.title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = step.description,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = {
                when (index) {
                    1 -> onRequestMic()
                    2 -> onRequestOverlay()
                    3 -> onRequestAccessibility()
                    4 -> onOpenApiKeys()
                }
                if (index >= steps.lastIndex) {
                    onFinish()
                } else {
                    index++
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(step.actionLabel)
        }
    }
}
