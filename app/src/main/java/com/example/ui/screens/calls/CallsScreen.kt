package com.example.ui.screens.calls

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.CallLogEntity
import com.example.data.local.UserEntity
import com.example.data.repository.ActiveCallState
import com.example.data.repository.CallEngine
import com.example.data.repository.CallLifecycleState
import com.example.data.repository.CallMediaType
import com.example.ui.components.GlassCard
import com.example.ui.components.VibeAvatar
import com.example.ui.components.VibeEmptyState
import com.example.ui.theme.LocalVibeTheme

@Composable
fun CallsScreen(
    callLogs: List<CallLogEntity>,
    contacts: List<UserEntity>,
    onStartCall: (peerId: String, peerName: String, type: CallMediaType) -> Unit,
    onSimulateIncomingCall: (peerId: String, peerName: String, type: CallMediaType) -> Unit,
) {
    val vibe = LocalVibeTheme.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Calls", style = MaterialTheme.typography.headlineSmall, color = vibe.textPrimary)
                Text("WebRTC DTLS-SRTP Audio & Video", style = MaterialTheme.typography.labelSmall, color = vibe.accent)
            }
            val firstPeer = contacts.firstOrNull()
            if (firstPeer != null) {
                TextButton(onClick = { onSimulateIncomingCall(firstPeer.uid, firstPeer.displayName, CallMediaType.VIDEO) }) {
                    Text("Test Ring")
                }
            }
        }

        if (contacts.isNotEmpty()) {
            GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(12.dp)) {
                Text("Quick Call", style = MaterialTheme.typography.labelLarge, color = vibe.textSecondary)
                Spacer(Modifier.height(8.dp))
                contacts.take(3).forEach { contact ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            VibeAvatar(name = contact.displayName, colorHex = contact.avatarColorHex, size = 38.dp, isOnline = contact.isOnline)
                            Text(contact.displayName, style = MaterialTheme.typography.bodyLarge, color = vibe.textPrimary)
                        }
                        Row {
                            IconButton(onClick = { onStartCall(contact.uid, contact.displayName, CallMediaType.AUDIO) }) {
                                Icon(Icons.Default.Call, contentDescription = "Audio call", tint = vibe.accent)
                            }
                            IconButton(onClick = { onStartCall(contact.uid, contact.displayName, CallMediaType.VIDEO) }) {
                                Icon(Icons.Default.Videocam, contentDescription = "Video call", tint = vibe.accent)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Text("Recent Calls", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
        Spacer(Modifier.height(8.dp))

        if (callLogs.isEmpty()) {
            VibeEmptyState(
                icon = Icons.Default.Call,
                title = "No recent calls",
                subtitle = "Start an encrypted voice or video call with any contact.",
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(callLogs, key = { it.id }) { log ->
                    GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(log.peerName, style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                                Text(
                                    "${log.callType} • ${log.direction} • ${log.durationSeconds}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (log.status == "REJECTED" || log.status == "MISSED") Color(0xFFF43F5E) else vibe.textSecondary,
                                )
                            }
                            IconButton(onClick = {
                                onStartCall(
                                    log.peerId,
                                    log.peerName,
                                    if (log.callType == "VIDEO") CallMediaType.VIDEO else CallMediaType.AUDIO,
                                )
                            }) {
                                Icon(
                                    if (log.callType == "VIDEO") Icons.Default.Videocam else Icons.Default.Call,
                                    contentDescription = "Call again",
                                    tint = vibe.accent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ActiveCallOverlay(
    state: ActiveCallState,
    callEngine: CallEngine,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val vibe = LocalVibeTheme.current

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasAudioPerm = results[Manifest.permission.RECORD_AUDIO] ?: hasAudioPerm
        hasCameraPerm = results[Manifest.permission.CAMERA] ?: hasCameraPerm
    }

    LaunchedEffect(state.callId) {
        val toRequest = buildList {
            if (!hasAudioPerm) add(Manifest.permission.RECORD_AUDIO)
            if (state.callType == CallMediaType.VIDEO && !hasCameraPerm) add(Manifest.permission.CAMERA)
        }
        if (toRequest.isNotEmpty()) {
            permLauncher.launch(toRequest.toTypedArray())
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060914))
            .systemBarsPadding(),
    ) {
        if (state.callType == CallMediaType.VIDEO && state.isCameraEnabled && hasCameraPerm) {
            val previewView = remember { PreviewView(context) }
            LaunchedEffect(state.useFrontCamera, state.isCameraEnabled) {
                val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                cameraProviderFuture.addListener({
                    runCatching {
                        val provider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val selector = if (state.useFrontCamera) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, selector, preview)
                    }
                }, ContextCompat.getMainExecutor(context))
            }
            DisposableEffect(Unit) {
                onDispose {
                    runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
                }
            }
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                ) {
                    Text(
                        text = state.iceStatusText,
                        color = if (state.lifecycle == CallLifecycleState.FAILED) Color(0xFFF43F5E) else Color(0xFF34D399),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(24.dp))
                VibeAvatar(name = state.peerName, colorHex = "#6366F1", size = 96.dp)
                Spacer(Modifier.height(14.dp))
                Text(state.peerName, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Spacer(Modifier.height(6.dp))
                val subtitle = when (state.lifecycle) {
                    CallLifecycleState.OUTGOING_RINGING -> "Calling..."
                    CallLifecycleState.INCOMING_RINGING -> "Incoming ${state.callType.name.lowercase()} call"
                    CallLifecycleState.CONNECTING_ICE -> "Establishing encrypted media..."
                    CallLifecycleState.CONNECTED -> "%02d:%02d".format(state.durationSeconds / 60, state.durationSeconds % 60)
                    CallLifecycleState.FAILED -> state.errorMessage ?: "Connection failed"
                    else -> "Ended"
                }
                Text(subtitle, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.85f))
                if (!hasAudioPerm) {
                    Text("Microphone permission required for call audio", color = Color(0xFFFBBF24), style = MaterialTheme.typography.labelSmall)
                }
            }

            if (state.lifecycle == CallLifecycleState.INCOMING_RINGING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFF43F5E),
                        modifier = Modifier.size(68.dp),
                    ) {
                        IconButton(onClick = { callEngine.rejectIncomingCall() }, modifier = Modifier.testTag("call_reject_button")) {
                            Icon(Icons.Default.CallEnd, contentDescription = "Reject Call", tint = Color.White)
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF10B981),
                        modifier = Modifier.size(68.dp),
                    ) {
                        IconButton(onClick = { callEngine.acceptIncomingCall() }, modifier = Modifier.testTag("call_accept_button")) {
                            Icon(Icons.Default.Call, contentDescription = "Accept Call", tint = Color.White)
                        }
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (state.lifecycle == CallLifecycleState.FAILED) {
                        Button(
                            onClick = { callEngine.startOutgoingCall(state.peerId, state.peerName, state.callType) },
                            colors = ButtonDefaults.buttonColors(containerColor = vibe.accent),
                        ) {
                            Text("Reconnect Call")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { callEngine.toggleMute() }) {
                            Icon(
                                if (state.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = "Mute",
                                tint = if (state.isMuted) Color(0xFFF43F5E) else Color.White,
                            )
                        }
                        IconButton(onClick = { callEngine.toggleSpeaker() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Speaker",
                                tint = if (state.isSpeakerOn) vibe.accent else Color.White,
                            )
                        }
                        if (state.callType == CallMediaType.VIDEO) {
                            IconButton(onClick = { callEngine.toggleCamera() }) {
                                Icon(
                                    if (state.isCameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                    contentDescription = "Camera",
                                    tint = if (state.isCameraEnabled) Color.White else Color(0xFFF43F5E),
                                )
                            }
                            IconButton(onClick = { callEngine.switchCamera() }) {
                                Icon(Icons.Default.Cameraswitch, contentDescription = "Switch Camera", tint = Color.White)
                            }
                        }
                        IconButton(onClick = { callEngine.simulateNetworkDrop() }) {
                            Icon(Icons.Default.WifiOff, contentDescription = "Test Network Drop", tint = Color.White.copy(alpha = 0.65f))
                        }
                        Surface(shape = CircleShape, color = Color(0xFFF43F5E), modifier = Modifier.size(54.dp)) {
                            IconButton(onClick = { callEngine.endCall() }, modifier = Modifier.testTag("call_end_button")) {
                                Icon(Icons.Default.CallEnd, contentDescription = "End Call", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
