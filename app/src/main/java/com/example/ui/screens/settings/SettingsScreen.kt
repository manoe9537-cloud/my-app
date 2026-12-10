package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DeviceSessionEntity
import com.example.data.local.NotificationSoundOption
import com.example.data.local.ThemePreferencesStore
import com.example.data.local.UserEntity
import com.example.data.remote.RealtimeSignalingClient
import com.example.data.remote.SignalingConnectionState
import com.example.data.repository.AuthRepository
import com.example.ui.components.GlassCard
import com.example.ui.components.VibeAtmosphericBackground
import com.example.ui.theme.LocalVibeTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentUser: UserEntity,
    sessions: List<DeviceSessionEntity>,
    authRepository: AuthRepository,
    prefs: ThemePreferencesStore,
    signaling: RealtimeSignalingClient,
    onBack: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenSecretBloom: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onSignedOut: () -> Unit,
) {
    val vibe = LocalVibeTheme.current
    val scope = rememberCoroutineScope()
    val sound by prefs.notificationSound.collectAsStateWithLifecycle(initialValue = NotificationSoundOption.CRYSTAL_CHIME)
    val serverUrl by prefs.backendUrl.collectAsStateWithLifecycle(initialValue = "")
    val signalingState by signaling.connectionState.collectAsStateWithLifecycle()

    var showSoundsDialog by remember { mutableStateOf(false) }
    var showDevicesDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var serverInput by remember(serverUrl) { mutableStateOf(serverUrl) }
    var feedback by remember { mutableStateOf<String?>(null) }

    VibeAtmosphericBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = vibe.textPrimary)
                        }
                    },
                    title = { Text("Settings", style = MaterialTheme.typography.titleLarge, color = vibe.textPrimary) },
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (feedback != null) {
                    item {
                        GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(12.dp)) {
                            Text(feedback!!, color = vibe.accent, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                item {
                    SettingsRowCard(Icons.Default.Palette, "Appearance & Mood", "12 moods, RGB/HEX studio, wallpapers", onOpenAppearance)
                }
                item {
                    SettingsRowCard(Icons.Default.VisibilityOff, "Hidden Chats (Secret Bloom)", "Passcode, recovery codes & discreet trigger", onOpenSecretBloom, tag = "settings_secret_bloom")
                }
                item {
                    SettingsRowCard(Icons.Default.Notifications, "Notifications & Sound", "Current sound: ${sound.label}", { showSoundsDialog = true })
                }
                item {
                    SettingsRowCard(Icons.Default.Devices, "Devices & Active Sessions", "${sessions.count { !it.isRevoked }} active sessions", { showDevicesDialog = true })
                }
                item {
                    SettingsRowCard(Icons.Default.Download, "Account & Data Export", "Export profile & themes as JSON", {
                        scope.launch { showExportDialog = authRepository.exportAccountJson(currentUser.uid) }
                    })
                }
                item {
                    SettingsRowCard(Icons.Default.PrivacyTip, "Privacy & Security", "E2EE: ECDH P-256 + AES-256-GCM", {
                        feedback = "Private 1:1 messages & Secret Bloom vaults use AES-256-GCM. Group metadata & call logs are not E2EE."
                    })
                }
                item {
                    SettingsRowCard(Icons.AutoMirrored.Filled.HelpOutline, "Help & Support", "Security architecture & trigger guide", { showHelpDialog = true })
                }
                item {
                    SettingsRowCard(
                        icon = Icons.Default.AdminPanelSettings,
                        title = "Admin Panel",
                        subtitle = "Role-verified + TOTP MFA protected",
                        onClick = onOpenAdminPanel,
                        tag = "settings_admin_panel_entry",
                    )
                }

                // Optional live WebSocket server connection
                item {
                    GlassCard {
                        Text("Backend Sync & Signaling Server", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Status: ${signalingState::class.simpleName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = vibe.accent,
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = serverInput,
                            onValueChange = { serverInput = it },
                            label = { Text("Optional Backend URL (https://...)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                scope.launch {
                                    prefs.setBackendUrl(serverInput)
                                    signaling.connect(serverInput, currentUser.uid)
                                    feedback = if (serverInput.isBlank()) "Switched to offline-first local mode." else "Connecting to $serverInput"
                                }
                            }) { Text("Save & Connect") }
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    authRepository.signOut(currentUser.uid)
                                    onSignedOut()
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("settings_sign_out_button"),
                        ) { Text("Sign Out") }
                        Button(
                            onClick = { showDeleteConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E), contentColor = Color.White),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null)
                            Text(" Delete Account")
                        }
                    }
                }
            }
        }
    }

    if (showSoundsDialog) {
        AlertDialog(
            onDismissRequest = { showSoundsDialog = false },
            title = { Text("Notification Sound") },
            text = {
                Column {
                    NotificationSoundOption.entries.forEach { option ->
                        FilterChip(
                            selected = sound == option,
                            onClick = {
                                scope.launch { prefs.setNotificationSound(option) }
                                showSoundsDialog = false
                            },
                            label = { Text(option.label) },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSoundsDialog = false }) { Text("Close") } }
        )
    }

    if (showDevicesDialog) {
        AlertDialog(
            onDismissRequest = { showDevicesDialog = false },
            title = { Text("Active Device Sessions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sessions.forEach { s ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.deviceName, style = MaterialTheme.typography.labelLarge)
                                Text("${s.platform} • ${if (s.isRevoked) "Revoked" else "Active"}", style = MaterialTheme.typography.labelSmall)
                            }
                            if (!s.isRevoked) {
                                TextButton(onClick = { scope.launch { authRepository.revokeSession(s.sessionId) } }) {
                                    Text("Revoke", color = Color(0xFFF43F5E))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showDevicesDialog = false }) { Text("Done") } }
        )
    }

    showExportDialog?.let { json ->
        AlertDialog(
            onDismissRequest = { showExportDialog = null },
            title = { Text("Exported Account Data (JSON)") },
            text = { OutlinedTextField(value = json, onValueChange = {}, readOnly = true, maxLines = 10) },
            confirmButton = { Button(onClick = { showExportDialog = null }) { Text("Close") } }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Permanently Delete Account?") },
            text = { Text("This deletes your profile, identity keys, Secret Bloom config, custom themes, and messages permanently.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)),
                    onClick = {
                        scope.launch {
                            authRepository.deleteAccount(currentUser.uid)
                            showDeleteConfirm = false
                            onSignedOut()
                        }
                    }
                ) { Text("Delete Permanently") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text("ES Security & Help") },
            text = {
                Text(
                    "• E2EE: 1:1 chats use ECDH P-256 + AES-256-GCM.\n" +
                        "• Secret Bloom: Long-press the ES emblem (or configure your trigger in Hidden Chats).\n" +
                        "• Note: Screenshots or rooted devices can bypass app-level view restrictions; never assume endpoint invulnerability."
                )
            },
            confirmButton = { Button(onClick = { showHelpDialog = false }) { Text("Got It") } }
        )
    }
}

@Composable
private fun SettingsRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String? = null,
) {
    val vibe = LocalVibeTheme.current
    GlassCard(
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = vibe.accent)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = vibe.textSecondary)
            }
        }
    }
}
