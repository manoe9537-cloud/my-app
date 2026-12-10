package com.example.ui.screens.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.repository.AuthRepository
import com.example.ui.components.GlassCard
import com.example.ui.components.VibeAtmosphericBackground
import com.example.ui.theme.LocalVibeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    authRepository: AuthRepository,
    onAuthenticated: () -> Unit,
) {
    val vibe = LocalVibeTheme.current
    val scope = rememberCoroutineScope()
    val savedBackendUrl by authRepository.backendUrlFlow.collectAsStateWithLifecycle(initialValue = "")

    var isRegisterMode by remember { mutableStateOf(true) }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var otpDispatch by remember { mutableStateOf<AuthRepository.OtpDispatchResult?>(null) }
    var resendCooldownSec by remember { mutableIntStateOf(0) }
    var showServerConfig by remember { mutableStateOf(false) }
    var serverUrlInput by remember(savedBackendUrl) { mutableStateOf(savedBackendUrl) }
    var isLoading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resendCooldownSec) {
        if (resendCooldownSec > 0) {
            delay(1000L)
            resendCooldownSec -= 1
        }
    }

    fun sendCode() {
        isLoading = true
        errorText = null
        scope.launch {
            if (showServerConfig) {
                authRepository.saveBackendUrl(serverUrlInput)
            }
            authRepository.requestEmailOtp(
                email = email,
                isRegister = isRegisterMode,
                username = username,
                displayName = displayName,
            ).onSuccess { result ->
                otpDispatch = result
                otpCode = ""
                resendCooldownSec = 30
            }.onFailure {
                errorText = it.message ?: "Unable to send verification code"
            }
            isLoading = false
        }
    }

    VibeAtmosphericBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_vibechat_logo),
                    contentDescription = "ES Logo",
                    modifier = Modifier
                        .size(92.dp)
                        .clip(CircleShape),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "ES",
                        style = MaterialTheme.typography.displaySmall,
                        color = vibe.textPrimary,
                    )
                    Text(
                        text = "Your Chats. Your Mood. Your World.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = vibe.accent,
                        textAlign = TextAlign.Center,
                    )
                }

                GlassCard(cornerRadius = 26.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = isRegisterMode,
                            onClick = {
                                isRegisterMode = true
                                otpDispatch = null
                                otpCode = ""
                                errorText = null
                            },
                            label = { Text("Create Account") },
                            modifier = Modifier.weight(1f).testTag("auth_mode_register"),
                        )
                        FilterChip(
                            selected = !isRegisterMode,
                            onClick = {
                                isRegisterMode = false
                                otpDispatch = null
                                otpCode = ""
                                errorText = null
                            },
                            label = { Text("Sign In") },
                            modifier = Modifier.weight(1f).testTag("auth_mode_login"),
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    AnimatedVisibility(visible = isRegisterMode && otpDispatch == null) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it },
                                label = { Text("Unique Username") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_username_input"),
                            )
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { displayName = it },
                                label = { Text("Display Name") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_display_name_input"),
                            )
                        }
                    }

                    if (isRegisterMode && otpDispatch == null) {
                        Spacer(Modifier.height(10.dp))
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        enabled = otpDispatch == null,
                        label = { Text("Gmail / Email Address") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = vibe.accent) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_email_input"),
                    )

                    if (otpDispatch != null) {
                        val dispatch = otpDispatch!!
                        Spacer(Modifier.height(12.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(vibe.accent.copy(alpha = 0.12f))
                                .border(1.dp, vibe.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Default.MarkEmailRead, contentDescription = null, tint = vibe.accent, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (dispatch.deliveredVia == "GMAIL_SMTP") {
                                        "Code sent to ${dispatch.targetEmail}"
                                    } else {
                                        "Local Preview Mode (No SMTP Server)"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = vibe.textPrimary,
                                )
                            }
                            Text(
                                text = dispatch.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = vibe.textSecondary,
                            )
                            if (dispatch.previewCode != null) {
                                Text(
                                    text = "Verification Code: ${dispatch.previewCode}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = vibe.accent,
                                    modifier = Modifier.testTag("auth_preview_otp_text"),
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                            label = { Text("6-Digit Gmail Verification Code") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_otp_input"),
                        )

                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            TextButton(
                                onClick = {
                                    otpDispatch = null
                                    otpCode = ""
                                    errorText = null
                                }
                            ) {
                                Text("Change Gmail")
                            }
                            TextButton(
                                enabled = resendCooldownSec == 0 && !isLoading,
                                onClick = { sendCode() },
                            ) {
                                Text(
                                    if (resendCooldownSec > 0) "Resend (${resendCooldownSec}s)" else "Resend Code"
                                )
                            }
                        }
                    }

                    if (errorText != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = errorText!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    if (otpDispatch == null) {
                        Button(
                            onClick = { sendCode() },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = vibe.button, contentColor = vibe.onButton),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("auth_send_otp_button"),
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = vibe.onButton, strokeWidth = 2.dp)
                            } else {
                                Text("Send Verification Code to Gmail")
                            }
                        }
                    } else {
                        Button(
                            onClick = {
                                isLoading = true
                                errorText = null
                                scope.launch {
                                    authRepository.verifyEmailOtp(
                                        email = email,
                                        code = otpCode,
                                        isRegister = isRegisterMode,
                                        username = username,
                                        displayName = displayName,
                                    ).onSuccess {
                                        onAuthenticated()
                                    }.onFailure {
                                        errorText = it.message ?: "Verification failed"
                                    }
                                    isLoading = false
                                }
                            },
                            enabled = !isLoading && otpCode.length == 6,
                            colors = ButtonDefaults.buttonColors(containerColor = vibe.button, contentColor = vibe.onButton),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("auth_submit_button"),
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = vibe.onButton, strokeWidth = 2.dp)
                            } else {
                                Text(if (isRegisterMode) "Verify Code & Create Account" else "Verify Code & Sign In")
                            }
                        }
                    }

                    AnimatedVisibility(visible = showServerConfig) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = serverUrlInput,
                                onValueChange = { serverUrlInput = it },
                                label = { Text("SMTP Mail Backend URL (https://...)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        authRepository.saveBackendUrl(serverUrlInput)
                                        showServerConfig = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Save Server URL")
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = vibe.accent, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Passwordless Gmail OTP • ECDH P-256 E2EE",
                                style = MaterialTheme.typography.labelSmall,
                                color = vibe.textSecondary,
                            )
                        }
                        TextButton(onClick = { showServerConfig = !showServerConfig }) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text(" Mail Server", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
