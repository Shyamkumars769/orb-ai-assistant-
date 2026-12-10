package com.orb.assistant.ui.settings

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.orb.assistant.BuildConfig
import com.orb.assistant.brain.ApiEndpoint
import com.orb.assistant.brain.BrainRepository
import com.orb.assistant.brain.Provider
import com.orb.assistant.security.SecurityContext
import com.orb.assistant.security.app.AccessLevel
import com.orb.assistant.security.feature.FeatureGate
import com.orb.assistant.security.feature.Features
import com.orb.assistant.ui.BiometricAuth
import com.orb.assistant.ui.theme.BackgroundDark
import com.orb.assistant.ui.theme.OrbTheme
import com.orb.assistant.update.ApkInstaller
import com.orb.assistant.update.ReleaseInfo
import com.orb.assistant.update.SelfUpdater
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@AndroidEntryPoint
class SettingsActivity : FragmentActivity() {

    @Inject lateinit var security: SecurityContext
    @Inject lateinit var brainRepo: BrainRepository
    @Inject lateinit var updater: SelfUpdater

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OrbTheme {
                SettingsScreen(this, security, brainRepo, updater)
            }
        }
    }
}

private enum class SettingsTab(val label: String) {
    FEATURES("Features"), APPS("Apps"), KEYS("Keys"), VOICE("Voice"), SKILLS("Skills"), ABOUT("About")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    activity: FragmentActivity,
    security: SecurityContext,
    brainRepo: BrainRepository,
    updater: SelfUpdater
) {
    var selected by remember { mutableIntStateOf(0) }
    val tabs = SettingsTab.entries
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BackgroundDark,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = BackgroundDark) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selected == index,
                        onClick = { selected = index },
                        icon = { Text(tab.label.take(1)) },
                        label = { Text(tab.label) }
                    )
                }
            }
        },
        containerColor = BackgroundDark
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).background(BackgroundDark).padding(16.dp)
        ) {
            when (tabs[selected]) {
                SettingsTab.FEATURES -> FeaturesTab(activity, security)
                SettingsTab.APPS -> AppsTab(activity, security)
                SettingsTab.KEYS -> KeysTab(brainRepo)
                SettingsTab.VOICE -> InfoTab(
                    "Voice lock",
                    "Not available in this build. Speaker verification needs an on-device model that is not bundled, " +
                        "so nothing is enforced and no voice data is stored. Biometric / screen-lock confirmation is the active protection."
                )
                SettingsTab.SKILLS -> InfoTab(
                    "Skills",
                    "Generated skills are kept in memory only and run as placeholders: they do nothing yet and are gone after a restart. " +
                        "SHELL and HTTP skills are blocked unless shell.execute / api.call are enabled."
                )
                SettingsTab.ABOUT -> AboutTab(activity, updater)
            }
        }
    }
}

// ---------------------------------------------------------------- Features

@Composable
private fun FeaturesTab(activity: FragmentActivity, security: SecurityContext) {
    val states = remember {
        mutableStateMapOf<String, Boolean>().apply { putAll(security.featureStore.getAllStates()) }
    }
    fun refresh() { states.putAll(security.featureStore.getAllStates()) }

    fun toast(msg: String) = Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()

    fun change(id: String, enable: Boolean) {
        val gate = security.featureGate
        val decision = if (enable) gate.requestEnable(id) else gate.disable(id)
        when (decision) {
            is FeatureGate.Decision.Allowed -> refresh()
            is FeatureGate.Decision.Denied -> toast(decision.reason)
            is FeatureGate.Decision.RequiresBiometric -> BiometricAuth.authenticate(
                activity, "Confirm change", decision.reason,
                onSuccess = {
                    if (enable) gate.confirmEnableAfterBiometric(id) else { gate.onBiometricSuccess(); gate.disable(id) }
                    refresh()
                },
                onFailure = ::toast
            )
        }
    }

    LazyColumn {
        items(Features.ALL) { f ->
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(f.id, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "${f.category} · ${f.risk}${if (f.protective) " · protective" else ""} — ${f.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(checked = states[f.id] == true, onCheckedChange = { change(f.id, it) })
            }
        }
    }
}

// ---------------------------------------------------------------- Apps

private data class AppRow(val pkg: String, val label: String)

private fun AccessLevel.rank() = when (this) {
    AccessLevel.BLOCKED -> 0
    AccessLevel.READ_ONLY -> 1
    AccessLevel.CUSTOM -> 2
    AccessLevel.FULL -> 3
}

@Composable
private fun AppsTab(activity: FragmentActivity, security: SecurityContext) {
    val apps = remember {
        val pm = activity.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(launcher, 0)
            .map { AppRow(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }
    val levels = remember {
        mutableStateMapOf<String, AccessLevel>().apply {
            apps.forEach { put(it.pkg, security.appPolicyStore.getPolicy(it.pkg).accessLevel) }
        }
    }

    fun apply(app: AppRow, level: AccessLevel) {
        val old = security.appPolicyStore.getPolicy(app.pkg)
        fun commit() {
            security.appPolicyStore.setPolicy(old.copy(label = app.label, accessLevel = level))
            levels[app.pkg] = level
        }
        if (level.rank() > old.accessLevel.rank()) {
            BiometricAuth.authenticate(
                activity, "Allow more for ${app.label}", "Raising access needs confirmation",
                onSuccess = ::commit,
                onFailure = { Toast.makeText(activity, it, Toast.LENGTH_LONG).show() }
            )
        } else commit()
    }

    Text(
        "Blocked: Orb cannot read or touch the app. Read-only: read and open only. Full: everything you enabled. " +
            "Apps not listed by Orb default to Read-only.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    LazyColumn {
        items(apps) { app ->
            val current = levels[app.pkg] ?: AccessLevel.READ_ONLY
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                Text(app.label, color = MaterialTheme.colorScheme.onBackground)
                Text(app.pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(AccessLevel.BLOCKED to "Blocked", AccessLevel.READ_ONLY to "Read-only", AccessLevel.FULL to "Full")
                        .forEach { (lvl, name) ->
                            TextButton(onClick = { apply(app, lvl) }) { Text(if (current == lvl) "● $name" else name) }
                        }
                    if (current == AccessLevel.CUSTOM) Text("custom", modifier = Modifier.padding(top = 12.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Keys

@Composable
private fun KeysTab(repo: BrainRepository) {
    var version by remember { mutableIntStateOf(0) }
    var preset by remember { mutableIntStateOf(1) }
    var baseUrl by remember { mutableStateOf(BrainRepository.PRESETS[1].second) }
    var model by remember { mutableStateOf(BrainRepository.PRESETS[1].third) }
    var key by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val endpoints = remember(version) { repo.endpoints() }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Endpoints (tried in order)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        items(endpoints) { ep ->
            Column {
                Text("${ep.name} · ${ep.model}", color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "${ep.baseUrl} · key ${if (ep.apiKey.isBlank()) "none" else "saved"} · ${ep.health}${if (ep.enabled) "" else " · disabled"}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row {
                    TextButton(onClick = { repo.setEnabled(ep.id, !ep.enabled); version++ }) { Text(if (ep.enabled) "Disable" else "Enable") }
                    TextButton(onClick = { repo.remove(ep.id); version++ }) { Text("Remove") }
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Text("Add endpoint", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BrainRepository.PRESETS.forEachIndexed { i, (p, url, m) ->
                    TextButton(onClick = { preset = i; baseUrl = url; model = m }) {
                        Text(if (preset == i) "● ${p.name.lowercase()}" else p.name.lowercase())
                    }
                }
            }
            OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text("Base URL") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(model, { model = it }, label = { Text("Model") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                key, { key = it }, label = { Text("API key (stored encrypted)") },
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth()
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = {
                val provider = BrainRepository.PRESETS[preset].first
                val url = baseUrl.trim()
                error = when {
                    provider != Provider.LOCAL && !url.startsWith("https://") -> "Cloud endpoints must start with https://"
                    provider == Provider.LOCAL && !(url.startsWith("http://") || url.startsWith("https://")) -> "Enter a full URL"
                    model.isBlank() -> "Enter a model name"
                    provider != Provider.LOCAL && key.isBlank() -> "Enter an API key"
                    else -> null
                }
                if (error == null) {
                    repo.save(
                        ApiEndpoint(
                            id = UUID.randomUUID().toString(), name = provider.name.lowercase(), provider = provider,
                            baseUrl = url, apiKey = key.trim(), model = model.trim(),
                            priority = (endpoints.maxOfOrNull { it.priority } ?: 0) + 10
                        )
                    )
                    key = ""; version++
                }
            }) { Text("Save") }
        }
    }
}

// ---------------------------------------------------------------- About / update

@Composable
private fun AboutTab(activity: FragmentActivity, updater: SelfUpdater) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Version ${BuildConfig.VERSION_NAME}") }
    var release by remember { mutableStateOf<ReleaseInfo?>(null) }
    var readyPath by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Orb", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
        Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)

        OutlinedButton(enabled = !busy, onClick = {
            busy = true; readyPath = null; status = "Checking…"
            scope.launch {
                when (val s = updater.checkForUpdate()) {
                    is SelfUpdater.Step.Available -> { release = s.status.latest; status = s.status.message + "\n" + s.status.latest?.body?.take(400).orEmpty() }
                    is SelfUpdater.Step.UpToDate -> { release = null; status = s.status.message }
                    is SelfUpdater.Step.Failed -> { release = null; status = s.message }
                    else -> Unit
                }
                busy = false
            }
        }) { Text("Check for updates") }

        release?.let { r ->
            Button(enabled = !busy && readyPath == null, onClick = {
                busy = true; status = "Downloading…"
                scope.launch {
                    when (val s = updater.downloadUpdate(r) { p -> if (p.totalBytes > 0) status = "Downloading ${(p.fraction * 100).toInt()}%" }) {
                        is SelfUpdater.Step.Ready -> { readyPath = s.localPath; status = "Downloaded and checksum verified." }
                        is SelfUpdater.Step.Failed -> status = s.message
                        else -> Unit
                    }
                    busy = false
                }
            }) { Text("Download ${r.versionName}") }
        }

        readyPath?.let { path ->
            Button(onClick = {
                status = when (val res = ApkInstaller.install(activity, path)) {
                    is ApkInstaller.Result.Launched -> "Android will ask you to confirm the install."
                    is ApkInstaller.Result.NeedsPermission -> "Allow installs from Orb, then tap Install again."
                    is ApkInstaller.Result.Refused -> res.reason
                }
            }) { Text("Install (you confirm)") }
        }
    }
}

@Composable
private fun InfoTab(title: String, body: String) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
}
