package com.orb.assistant

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import com.orb.assistant.ui.BiometricAuth
import com.orb.assistant.ui.ball.BallOverlayService
import com.orb.assistant.ui.chat.ChatViewModel
import com.orb.assistant.ui.onboarding.OnboardingActivity
import com.orb.assistant.ui.settings.SettingsActivity
import com.orb.assistant.ui.theme.BackgroundDark
import com.orb.assistant.ui.theme.OrbTheme
import com.orb.assistant.security.SecurityContext
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var security: SecurityContext

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("orb_prefs", MODE_PRIVATE)
        if (!prefs.getBoolean("onboarding_done", false)) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }

        setContent {
            OrbTheme {
                val vm: ChatViewModel = hiltViewModel()
                ChatScreen(
                    vm = vm,
                    onOpenSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
                    onStartOrb = ::startOrbService,
                    onStopOrb = { stopService(Intent(this, BallOverlayService::class.java)) },
                    onUnlock = ::unlockSensitiveFeatures
                )
            }
        }
    }

    private fun unlockSensitiveFeatures() {
        BiometricAuth.authenticate(
            activity = this,
            title = "Unlock Orb",
            subtitle = "Allows screen reading and actions for 2 minutes",
            onSuccess = {
                // Held in memory only and expires on its own; never persisted.
                security.featureGate.onBiometricSuccess()
                Toast.makeText(this, "Unlocked for 2 minutes", Toast.LENGTH_SHORT).show()
            },
            onFailure = { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
        )
    }

    private fun startOrbService() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
            return
        }
        runCatching {
            ContextCompat.startForegroundService(this, Intent(this, BallOverlayService::class.java))
        }.onFailure {
            Toast.makeText(this, "Could not start the orb: ${it.message}", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun ChatScreen(
    vm: ChatViewModel,
    onOpenSettings: () -> Unit,
    onStartOrb: () -> Unit,
    onStopOrb: () -> Unit,
    onUnlock: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(vm.messages.size) {
        if (vm.messages.isNotEmpty()) listState.animateScrollToItem(vm.messages.lastIndex)
    }

    Column(
        modifier = Modifier.fillMaxSize().background(BackgroundDark).padding(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = onStartOrb) { Text("Orb on") }
            OutlinedButton(onClick = onStopOrb) { Text("Off") }
            OutlinedButton(onClick = onUnlock) { Text("Unlock") }
            OutlinedButton(onClick = onOpenSettings) { Text("Settings") }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (vm.messages.isEmpty()) {
                item {
                    Text(
                        "Ask Orb something. Add an API key or local model in Settings first.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(vm.messages) { m ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (m.fromUser) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    Text(
                        text = m.text,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .widthIn(max = 300.dp)
                            .background(
                                if (m.fromUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(10.dp)
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message") },
                enabled = !vm.busy
            )
            Spacer(Modifier.padding(4.dp))
            Button(
                onClick = { vm.send(input); input = "" },
                enabled = !vm.busy && input.isNotBlank()
            ) { Text(if (vm.busy) "…" else "Send") }
        }
    }

    vm.pending?.let { p ->
        AlertDialog(
            onDismissRequest = { vm.resolveConfirmation(false) },
            title = { Text("Allow this action?") },
            text = { Text("${p.call.name} ${p.call.arguments}\n\n${p.why}") },
            confirmButton = { TextButton(onClick = { vm.resolveConfirmation(true) }) { Text("Allow") } },
            dismissButton = { TextButton(onClick = { vm.resolveConfirmation(false) }) { Text("Deny") } }
        )
    }
}
