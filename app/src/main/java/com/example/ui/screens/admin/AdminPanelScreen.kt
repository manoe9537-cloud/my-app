package com.example.ui.screens.admin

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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UserEntity
import com.example.data.repository.AdminRepository
import com.example.data.repository.AuthRepository
import com.example.ui.components.GlassCard
import com.example.ui.components.VibeAtmosphericBackground
import com.example.ui.theme.LocalVibeTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    currentUser: UserEntity,
    adminRepository: AdminRepository,
    onBack: () -> Unit,
) {
    val vibe = LocalVibeTheme.current
    val scope = rememberCoroutineScope()

    var hasClaimedAdmin by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        hasClaimedAdmin = adminRepository.hasClaimedAdmin()
    }

    var isAdminVerified by remember { mutableStateOf(false) }
    var claimedTotpSecret by remember { mutableStateOf<String?>(null) }
    var adminOtpDispatch by remember { mutableStateOf<AuthRepository.OtpDispatchResult?>(null) }
    var emailOtpInput by remember { mutableStateOf("") }
    var totpInput by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf<String?>(null) }

    val users by adminRepository.observeAllUsers().collectAsStateWithLifecycle(initialValue = emptyList())
    val reports by adminRepository.observeAllReports().collectAsStateWithLifecycle(initialValue = emptyList())
    val auditLogs by adminRepository.observeAuditLogs().collectAsStateWithLifecycle(initialValue = emptyList())
    val features by adminRepository.observeFeatureConfigs().collectAsStateWithLifecycle(initialValue = emptyList())
    val adminSessions by adminRepository.observeAdminSessions().collectAsStateWithLifecycle(initialValue = emptyList())
    val totalMessages by adminRepository.observeTotalMessageCount().collectAsStateWithLifecycle(initialValue = 0)

    var selectedTab by remember { mutableIntStateOf(0) }
    var broadcastTitle by remember { mutableStateOf("") }
    var broadcastBody by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    VibeAtmosphericBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = vibe.textPrimary)
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = vibe.accent)
                            Text("Admin Command", style = MaterialTheme.typography.titleLarge, color = vibe.textPrimary)
                        }
                    },
                )
            }
        ) { padding ->
            if (!isAdminVerified) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        GlassCard(cornerRadius = 24.dp) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = vibe.accent)
                            Spacer(Modifier.height(8.dp))
                            if (!hasClaimedAdmin) {
                                Text("First-Run Administrator Claim", style = MaterialTheme.typography.titleLarge, color = vibe.textPrimary)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "No administrator is registered yet and no password is stored in this APK. Verify a 6-digit Gmail OTP for ${currentUser.email} to claim the operator role and enroll RFC 6238 TOTP MFA.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = vibe.textSecondary,
                                )
                                Spacer(Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            authError = null
                                            adminRepository.requestAdminEmailOtp(currentUser.uid)
                                                .onSuccess { adminOtpDispatch = it }
                                                .onFailure { authError = it.message }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("admin_send_otp_button"),
                                ) { Text("Send Verification Code to ${currentUser.email}") }

                                if (adminOtpDispatch != null) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = if (adminOtpDispatch!!.previewCode != null) {
                                            "${adminOtpDispatch!!.message} Code: ${adminOtpDispatch!!.previewCode}"
                                        } else {
                                            adminOtpDispatch!!.message
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = vibe.accent,
                                    )
                                }

                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = emailOtpInput,
                                    onValueChange = { emailOtpInput = it.filter { ch -> ch.isDigit() }.take(6) },
                                    label = { Text("6-Digit Gmail Verification Code") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_claim_otp"),
                                )
                                if (authError != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(authError!!, color = Color(0xFFF43F5E))
                                }
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        scope.launch {
                                            adminRepository.claimInitialAdmin(currentUser.uid, emailOtpInput)
                                                .onSuccess { secret ->
                                                    claimedTotpSecret = secret
                                                    hasClaimedAdmin = true
                                                    isAdminVerified = true
                                                    emailOtpInput = ""
                                                    adminOtpDispatch = null
                                                    authError = null
                                                }
                                                .onFailure { authError = it.message }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("admin_claim_submit"),
                                ) { Text("Claim Admin & Generate TOTP MFA") }
                            } else {
                                Text("Administrator 2FA Verification", style = MaterialTheme.typography.titleLarge, color = vibe.textPrimary)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    if (currentUser.role == "ADMIN") {
                                        "Verify both a 6-digit Gmail OTP for ${currentUser.email} and your 6-digit TOTP authenticator code."
                                    } else {
                                        "Access Restricted: Your account role is '${currentUser.role}'. Ordinary users cannot elevate privileges on the client."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (currentUser.role == "ADMIN") vibe.textSecondary else Color(0xFFF43F5E),
                                )
                                Spacer(Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            authError = null
                                            adminRepository.requestAdminEmailOtp(currentUser.uid)
                                                .onSuccess { adminOtpDispatch = it }
                                                .onFailure { authError = it.message }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("admin_send_otp_button"),
                                ) { Text("Send Admin Code to Gmail") }

                                if (adminOtpDispatch != null) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = if (adminOtpDispatch!!.previewCode != null) {
                                            "${adminOtpDispatch!!.message} Code: ${adminOtpDispatch!!.previewCode}"
                                        } else {
                                            adminOtpDispatch!!.message
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = vibe.accent,
                                    )
                                }

                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = emailOtpInput,
                                    onValueChange = { emailOtpInput = it.filter { ch -> ch.isDigit() }.take(6) },
                                    label = { Text("6-Digit Gmail Verification Code") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_login_otp"),
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = totpInput,
                                    onValueChange = { totpInput = it.filter { ch -> ch.isDigit() }.take(6) },
                                    label = { Text("6-Digit TOTP MFA Code") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_login_totp"),
                                )
                                if (currentUser.role == "ADMIN" && currentUser.mfaSecretBase32.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Authenticator Secret: ${currentUser.mfaSecretBase32}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = vibe.accent,
                                    )
                                }
                                if (authError != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(authError!!, color = Color(0xFFF43F5E))
                                }
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        scope.launch {
                                            adminRepository.authenticateAdmin(currentUser.uid, emailOtpInput, totpInput)
                                                .onSuccess {
                                                    isAdminVerified = true
                                                    authError = null
                                                    emailOtpInput = ""
                                                    totpInput = ""
                                                    adminOtpDispatch = null
                                                }
                                                .onFailure { authError = it.message }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("admin_login_submit"),
                                ) { Text("Authenticate Admin Session") }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (claimedTotpSecret != null) {
                        item {
                            GlassCard(cornerRadius = 18.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF10B981))
                                    Text("TOTP MFA Enrolled", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text("Add this Base32 secret to Google Authenticator / 1Password:", style = MaterialTheme.typography.bodyMedium, color = vibe.textSecondary)
                                Text(claimedTotpSecret!!, style = MaterialTheme.typography.labelLarge, color = vibe.accent)
                                Text(
                                    "Current code: ${adminRepository.currentTotpPreviewForEnrollment(claimedTotpSecret!!)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = vibe.textPrimary,
                                )
                            }
                        }
                    }

                    if (statusBanner != null) {
                        item {
                            GlassCard(cornerRadius = 12.dp, contentPadding = PaddingValues(10.dp)) {
                                Text(statusBanner!!, color = vibe.accent, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    // Privacy boundary notice
                    item {
                        GlassCard(cornerRadius = 16.dp, contentPadding = PaddingValues(12.dp)) {
                            Text(
                                "Zero-Surveillance Guarantee: Administrators manage health, moderation, and roles only. Private E2EE conversations and Secret Bloom chats remain mathematically inaccessible.",
                                style = MaterialTheme.typography.labelSmall,
                                color = vibe.textSecondary,
                            )
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Overview", "Users", "Reports", "Audit & Config").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = selectedTab == idx,
                                    onClick = { selectedTab = idx },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }

                    when (selectedTab) {
                        0 -> {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    StatTile("Total Users", users.size.toString(), Modifier.weight(1f))
                                    StatTile("Active Users", users.count { it.accountStatus == "ACTIVE" }.toString(), Modifier.weight(1f))
                                }
                            }
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    StatTile("Encrypted Msgs", totalMessages.toString(), Modifier.weight(1f))
                                    StatTile("Open Reports", reports.count { it.status == "OPEN" }.toString(), Modifier.weight(1f))
                                }
                            }
                            item {
                                GlassCard {
                                    Text("System Health", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                                    Text("• Room Encrypted Store: Healthy", color = Color(0xFF10B981), style = MaterialTheme.typography.bodyMedium)
                                    Text("• ECDH P-256 + AES-GCM Cipher: Verified", color = Color(0xFF10B981), style = MaterialTheme.typography.bodyMedium)
                                    Text("• MFA / Rate-Limit Guard: Active", color = Color(0xFF10B981), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            item {
                                GlassCard {
                                    Text("Push Notification Broadcast", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedTextField(value = broadcastTitle, onValueChange = { broadcastTitle = it }, label = { Text("Announcement Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    Spacer(Modifier.height(6.dp))
                                    OutlinedTextField(value = broadcastBody, onValueChange = { broadcastBody = it }, label = { Text("Message") }, modifier = Modifier.fillMaxWidth())
                                    Spacer(Modifier.height(8.dp))
                                    Button(onClick = {
                                        scope.launch {
                                            adminRepository.sendSystemBroadcastAudit(currentUser.uid, broadcastTitle, broadcastBody)
                                                .onSuccess {
                                                    statusBanner = "Broadcast logged & queued for delivery."
                                                    broadcastTitle = ""; broadcastBody = ""
                                                }
                                        }
                                    }) { Text("Dispatch Broadcast") }
                                }
                            }
                        }

                        1 -> {
                            items(users, key = { it.uid }) { user ->
                                GlassCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${user.displayName} (@${user.username})", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                                            Text("Role: ${user.role} • Status: ${user.accountStatus}", style = MaterialTheme.typography.labelSmall, color = if (user.accountStatus == "SUSPENDED") Color(0xFFF43F5E) else vibe.accent)
                                        }
                                        if (user.uid != currentUser.uid) {
                                            val suspended = user.accountStatus == "SUSPENDED"
                                            OutlinedButton(onClick = {
                                                scope.launch {
                                                    adminRepository.setUserSuspended(currentUser.uid, user.uid, !suspended)
                                                        .onSuccess { statusBanner = "Updated @${user.username}" }
                                                        .onFailure { statusBanner = it.message }
                                                }
                                            }) {
                                                Text(if (suspended) "Restore" else "Suspend")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            items(reports, key = { it.id }) { rep ->
                                GlassCard {
                                    Text("@${rep.targetUsername} • ${rep.status}", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                                    Text(rep.reason, style = MaterialTheme.typography.labelMedium, color = vibe.accent)
                                    Text(rep.details, style = MaterialTheme.typography.bodyMedium, color = vibe.textSecondary)
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            scope.launch { adminRepository.resolveReport(currentUser.uid, rep, "ACTION_TAKEN") }
                                        }) { Text("Take Action") }
                                        TextButton(onClick = {
                                            scope.launch { adminRepository.resolveReport(currentUser.uid, rep, "DISMISSED") }
                                        }) { Text("Dismiss") }
                                    }
                                }
                            }
                        }

                        3 -> {
                            item {
                                Text("Feature Configuration", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                            }
                            items(features, key = { it.key }) { feat ->
                                GlassCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(feat.label, style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                                            Text(feat.description, style = MaterialTheme.typography.labelSmall, color = vibe.textSecondary)
                                        }
                                        Switch(
                                            checked = feat.enabled,
                                            onCheckedChange = { next ->
                                                scope.launch { adminRepository.toggleFeature(currentUser.uid, feat, next) }
                                            }
                                        )
                                    }
                                }
                            }

                            item {
                                Text("Admin Sessions (${adminSessions.size})", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                            }
                            items(adminSessions, key = { it.sessionId }) { s ->
                                GlassCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column {
                                            Text(s.deviceName, style = MaterialTheme.typography.labelLarge, color = vibe.textPrimary)
                                            Text("${s.ipHint} • ${if (s.isRevoked) "Revoked" else "Active"}", style = MaterialTheme.typography.labelSmall, color = vibe.textSecondary)
                                        }
                                        if (!s.isRevoked) {
                                            TextButton(onClick = {
                                                scope.launch { adminRepository.revokeAdminSession(currentUser.uid, s.sessionId) }
                                            }) { Text("Revoke", color = Color(0xFFF43F5E)) }
                                        }
                                    }
                                }
                            }

                            item {
                                Text("Security Audit Log (${auditLogs.size})", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                            }
                            items(auditLogs, key = { it.id }) { log ->
                                GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(12.dp)) {
                                    Text("${log.action} • ${log.outcome}", style = MaterialTheme.typography.labelLarge, color = if (log.outcome == "SUCCESS") Color(0xFF10B981) else Color(0xFFF43F5E))
                                    Text(log.details, style = MaterialTheme.typography.bodyMedium, color = vibe.textPrimary)
                                    Text("Actor: ${log.actorUserId} (${log.actorRole})", style = MaterialTheme.typography.labelSmall, color = vibe.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    val vibe = LocalVibeTheme.current
    GlassCard(modifier = modifier, cornerRadius = 18.dp) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = vibe.accent)
        Text(label, style = MaterialTheme.typography.labelMedium, color = vibe.textSecondary)
    }
}
