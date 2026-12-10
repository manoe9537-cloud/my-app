package com.example.ui.screens.chats

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.ConversationEntity
import com.example.data.local.DarkModePreference
import com.example.data.local.MessageEntity
import com.example.data.local.ThemePresetEntity
import com.example.data.local.UserEntity
import com.example.data.repository.CallMediaType
import com.example.data.repository.MessagingRepository
import com.example.data.repository.SecretBloomRepository
import com.example.ui.components.GlassCard
import com.example.ui.components.VibeAtmosphericBackground
import com.example.ui.components.VibeAvatar
import com.example.ui.theme.LocalVibeTheme
import com.example.ui.theme.VibeChatTheme
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    conversationId: String,
    currentUser: UserEntity,
    allConversations: List<ConversationEntity>,
    contacts: List<UserEntity>,
    themes: List<ThemePresetEntity>,
    darkModePreference: DarkModePreference,
    messagingRepository: MessagingRepository,
    secretBloomRepository: SecretBloomRepository,
    onBack: () -> Unit,
    onStartCall: (peerId: String, peerName: String, type: CallMediaType) -> Unit,
    onCustomizeChatTheme: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val conversation by messagingRepository.observeConversation(conversationId)
        .collectAsStateWithLifecycle(initialValue = null)

    var pageLimit by remember { mutableIntStateOf(30) }
    val messages by messagingRepository.observeMessagesPaged(conversationId, pageLimit)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(conversationId) {
        messagingRepository.clearUnread(conversationId)
        messagingRepository.sweepExpiredMessages()
    }

    val customChatTheme = remember(conversation?.customThemeId, themes) {
        themes.firstOrNull { it.id == conversation?.customThemeId }
    }

    val chatContent: @Composable () -> Unit = {
        val vibe = LocalVibeTheme.current
        var composerText by remember { mutableStateOf("") }
        var replyTarget by remember { mutableStateOf<MessageEntity?>(null) }
        var editTarget by remember { mutableStateOf<MessageEntity?>(null) }
        var actionTarget by remember { mutableStateOf<MessageEntity?>(null) }
        var forwardTarget by remember { mutableStateOf<MessageEntity?>(null) }
        var showMenu by remember { mutableStateOf(false) }
        var showAttachmentBar by remember { mutableStateOf(false) }
        var showStickerBar by remember { mutableStateOf(false) }
        var showContactShareDialog by remember { mutableStateOf(false) }
        var showTimerDialog by remember { mutableStateOf(false) }
        var showReportDialog by remember { mutableStateOf(false) }
        var feedbackBanner by remember { mutableStateOf<String?>(null) }

        // Voice Recorder state
        var isRecording by remember { mutableStateOf(false) }
        var recordingStartMs by remember { mutableLongStateOf(0L) }
        var recorder: MediaRecorder? by remember { mutableStateOf(null) }
        var audioFilePath by remember { mutableStateOf<String?>(null) }

        DisposableEffect(Unit) {
            onDispose {
                runCatching { recorder?.stop(); recorder?.release() }
            }
        }

        fun beginVoiceRecord() {
            val outFile = File(context.cacheDir, "vibe_voice_${System.currentTimeMillis()}.m4a")
            audioFilePath = outFile.absolutePath
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            runCatching {
                mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mr.setOutputFile(outFile.absolutePath)
                mr.prepare()
                mr.start()
                recorder = mr
                recordingStartMs = System.currentTimeMillis()
                isRecording = true
            }.onFailure {
                feedbackBanner = "Microphone unavailable on this device."
            }
        }

        val audioPermLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) beginVoiceRecord()
            else feedbackBanner = "Microphone permission is required for voice notes."
        }

        // Zero-permission Photo Picker (Play Policy compliant)
        val photoPicker = rememberLauncherForActivityResult(
            ActivityResultContracts.PickVisualMedia()
        ) { uri: Uri? ->
            if (uri != null) {
                val mime = context.contentResolver.getType(uri).orEmpty()
                val type = if (mime.startsWith("video")) "VIDEO" else "IMAGE"
                scope.launch {
                    messagingRepository.sendMessage(
                        conversationId = conversationId,
                        senderId = currentUser.uid,
                        senderName = currentUser.displayName,
                        body = if (type == "VIDEO") "Shared a video clip" else "Shared a photo",
                        messageType = type,
                        mediaUri = uri.toString(),
                        mediaLabel = uri.lastPathSegment ?: type,
                    )
                }
            }
        }

        // Zero-permission Document Picker via SAF
        val docPicker = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            if (uri != null) {
                scope.launch {
                    messagingRepository.sendMessage(
                        conversationId = conversationId,
                        senderId = currentUser.uid,
                        senderName = currentUser.displayName,
                        body = "Shared document: ${uri.lastPathSegment ?: "Attachment"}",
                        messageType = "DOCUMENT",
                        mediaUri = uri.toString(),
                        mediaLabel = uri.lastPathSegment ?: "Document",
                    )
                }
            }
        }

        val conv = conversation
        val peerId = conv?.participantIdsCsv?.split(",")?.firstOrNull { it.isNotBlank() && it != currentUser.uid } ?: "peer"

        VibeAtmosphericBackground {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = vibe.navBar.copy(alpha = 0.85f)),
                        navigationIcon = {
                            IconButton(onClick = onBack, modifier = Modifier.testTag("chat_detail_back")) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = vibe.textPrimary)
                            }
                        },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                VibeAvatar(
                                    name = conv?.title ?: "Chat",
                                    colorHex = conv?.avatarColorHex ?: "#3B82F6",
                                    size = 38.dp,
                                    isOnline = conv?.peerPresenceText?.contains("Online") == true,
                                )
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(conv?.title ?: "Chat", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (conv?.isE2eeEnabled == true) {
                                            Icon(Icons.Default.Lock, contentDescription = "E2EE", tint = vibe.accent, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            append(conv?.peerPresenceText ?: "Encrypted")
                                            if ((conv?.disappearingSeconds ?: 0L) > 0L) append(" • ⏱ ${conv?.disappearingSeconds}s")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = vibe.textSecondary,
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = { onStartCall(peerId, conv?.title ?: "Contact", CallMediaType.AUDIO) }) {
                                Icon(Icons.Default.Call, contentDescription = "Voice Call", tint = vibe.accent)
                            }
                            IconButton(onClick = { onStartCall(peerId, conv?.title ?: "Contact", CallMediaType.VIDEO) }) {
                                Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = vibe.accent)
                            }
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Chat Options", tint = vibe.textPrimary)
                                }
                                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Customize Chat Theme") },
                                        onClick = { showMenu = false; onCustomizeChatTheme(conversationId) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (conv?.isMuted == true) "Unmute Chat" else "Mute Chat") },
                                        onClick = {
                                            showMenu = false
                                            scope.launch { messagingRepository.setMuted(conversationId, conv?.isMuted != true) }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (conv?.isArchived == true) "Unarchive" else "Archive Chat") },
                                        onClick = {
                                            showMenu = false
                                            scope.launch { messagingRepository.setArchived(conversationId, conv?.isArchived != true) }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Disappearing Messages") },
                                        onClick = { showMenu = false; showTimerDialog = true },
                                    )
                                    if (conv?.isHiddenInBloom == true) {
                                        DropdownMenuItem(
                                            text = { Text("Move Back to Normal Inbox") },
                                            onClick = {
                                                showMenu = false
                                                scope.launch {
                                                    secretBloomRepository.restoreConversationToInbox(conversationId)
                                                    feedbackBanner = "Moved back to normal inbox."
                                                }
                                            },
                                        )
                                    } else {
                                        DropdownMenuItem(
                                            text = { Text("Move to Secret Bloom") },
                                            onClick = {
                                                showMenu = false
                                                scope.launch {
                                                    secretBloomRepository.moveConversationToBloom(currentUser.uid, conversationId)
                                                        .onSuccess { onBack() }
                                                        .onFailure { feedbackBanner = it.message }
                                                }
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Block & Report User") },
                                        onClick = { showMenu = false; showReportDialog = true },
                                    )
                                }
                            }
                        },
                    )
                },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(vibe.navBar.copy(alpha = 0.92f))
                            .imePadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        AnimatedVisibility(visible = replyTarget != null || editTarget != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(vibe.accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (editTarget != null) "Editing message" else "Replying to ${replyTarget?.senderName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = vibe.accent,
                                    )
                                    Text(
                                        (editTarget ?: replyTarget)?.plainPreviewCache.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = vibe.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { replyTarget = null; editTarget = null; composerText = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Cancel", tint = vibe.textSecondary)
                                }
                            }
                        }

                        AnimatedVisibility(visible = showStickerBar) {
                            LazyRow(
                                modifier = Modifier.padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(listOf("🐧❤️", "🌸✨", "🔥🚀", "🎧🌙", "💎🖤", "🌈🫶")) { sticker ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = vibe.glassSurface,
                                        modifier = Modifier.clickable {
                                            showStickerBar = false
                                            scope.launch {
                                                messagingRepository.sendMessage(
                                                    conversationId = conversationId,
                                                    senderId = currentUser.uid,
                                                    senderName = currentUser.displayName,
                                                    body = sticker,
                                                    messageType = "STICKER",
                                                )
                                            }
                                        }
                                    ) {
                                        Text(sticker, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = showAttachmentBar) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                TextButton(onClick = {
                                    showAttachmentBar = false
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                }) {
                                    Icon(Icons.Default.Image, contentDescription = null, tint = vibe.accent)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Photo/Video")
                                }
                                TextButton(onClick = {
                                    showAttachmentBar = false
                                    docPicker.launch(arrayOf("*/*"))
                                }) {
                                    Icon(Icons.Default.AttachFile, contentDescription = null, tint = vibe.accent)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Document")
                                }
                                TextButton(onClick = {
                                    showAttachmentBar = false
                                    showContactShareDialog = true
                                }) {
                                    Text("👤 Contact")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            IconButton(onClick = { showAttachmentBar = !showAttachmentBar; showStickerBar = false }) {
                                Icon(Icons.Default.AttachFile, contentDescription = "Attach", tint = vibe.textSecondary)
                            }
                            IconButton(onClick = { showStickerBar = !showStickerBar; showAttachmentBar = false }) {
                                Icon(Icons.Default.EmojiEmotions, contentDescription = "Stickers", tint = vibe.textSecondary)
                            }
                            OutlinedTextField(
                                value = composerText,
                                onValueChange = { composerText = it },
                                placeholder = { Text("Encrypted message...") },
                                maxLines = 4,
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_message_input"),
                            )
                            if (composerText.isBlank()) {
                                IconButton(
                                    onClick = {
                                        if (!isRecording) {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) beginVoiceRecord()
                                            else audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        } else {
                                            val dur = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(1000L)
                                            runCatching { recorder?.stop(); recorder?.release() }
                                            recorder = null
                                            isRecording = false
                                            scope.launch {
                                                messagingRepository.sendMessage(
                                                    conversationId = conversationId,
                                                    senderId = currentUser.uid,
                                                    senderName = currentUser.displayName,
                                                    body = "Voice message (${dur / 1000}s)",
                                                    messageType = "VOICE",
                                                    mediaUri = audioFilePath,
                                                    durationMs = dur,
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("voice_record_button"),
                                ) {
                                    Icon(
                                        if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                                        contentDescription = if (isRecording) "Stop Voice" else "Record Voice",
                                        tint = if (isRecording) Color(0xFFF43F5E) else vibe.accent,
                                    )
                                }
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = vibe.button,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val bodyToSend = composerText
                                            val rTarget = replyTarget
                                            val eTarget = editTarget
                                            composerText = ""
                                            replyTarget = null
                                            editTarget = null
                                            scope.launch {
                                                if (eTarget != null) {
                                                    messagingRepository.editMessage(eTarget.id, currentUser.uid, bodyToSend)
                                                } else {
                                                    messagingRepository.sendMessage(
                                                        conversationId = conversationId,
                                                        senderId = currentUser.uid,
                                                        senderName = currentUser.displayName,
                                                        body = bodyToSend,
                                                        replyToMessageId = rTarget?.id,
                                                        replyPreview = rTarget?.plainPreviewCache,
                                                    )
                                                }
                                            }
                                        }
                                        .testTag("chat_send_button"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = vibe.onButton)
                                    }
                                }
                            }
                        }
                    }
                }
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 14.dp),
                ) {
                    if (feedbackBanner != null) {
                        GlassCard(cornerRadius = 12.dp, contentPadding = PaddingValues(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                            Text(feedbackBanner!!, color = vibe.accent, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    val pinnedMsg = messages.firstOrNull { it.isPinned && !it.isDeleted }
                    if (pinnedMsg != null) {
                        GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.PushPin, contentDescription = null, tint = vibe.accent, modifier = Modifier.size(16.dp))
                                Text(
                                    "Pinned: ${pinnedMsg.plainPreviewCache}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = vibe.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        reverseLayout = true,
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            val isMine = msg.senderId == currentUser.uid
                            var decryptedBody by remember(msg.id, msg.ciphertextBase64, msg.isDeleted) {
                                mutableStateOf(msg.plainPreviewCache)
                            }
                            LaunchedEffect(msg.id, msg.ciphertextBase64, msg.isDeleted) {
                                decryptedBody = messagingRepository.decryptMessageBody(msg, currentUser.uid)
                            }

                            MessageBubbleItem(
                                message = msg,
                                decryptedText = decryptedBody,
                                isMine = isMine,
                                onLongPress = { actionTarget = msg },
                                onReactionClick = { emoji ->
                                    scope.launch { messagingRepository.toggleReaction(msg.id, emoji) }
                                },
                            )
                        }
                        if (messages.size >= pageLimit) {
                            item {
                                TextButton(
                                    onClick = { pageLimit += 30 },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Load earlier encrypted messages")
                                }
                            }
                        }
                    }
                }
            }
        }

        actionTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { actionTarget = null },
                title = { Text("Message Actions") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("❤️", "🔥", "😂", "✨", "👍").forEach { emoji ->
                                Surface(
                                    shape = CircleShape,
                                    color = vibe.accent.copy(alpha = 0.15f),
                                    modifier = Modifier.clickable {
                                        scope.launch { messagingRepository.toggleReaction(target.id, emoji) }
                                        actionTarget = null
                                    }
                                ) {
                                    Text(emoji, modifier = Modifier.padding(10.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = { replyTarget = target; actionTarget = null }) { Text("Reply") }
                        if (target.senderId == currentUser.uid && !target.isDeleted) {
                            TextButton(onClick = {
                                editTarget = target
                                composerText = target.plainPreviewCache
                                actionTarget = null
                            }) { Text("Edit Message") }
                        }
                        TextButton(onClick = {
                            scope.launch { messagingRepository.togglePinMessage(conversationId, target.id) }
                            actionTarget = null
                        }) { Text(if (target.isPinned) "Unpin Message" else "Pin Message") }
                        TextButton(onClick = {
                            forwardTarget = target
                            actionTarget = null
                        }) { Text("Forward Message") }
                        TextButton(onClick = {
                            scope.launch {
                                messagingRepository.deleteMessage(target.id, currentUser.uid)
                                    .onFailure { feedbackBanner = it.message }
                            }
                            actionTarget = null
                        }) { Text("Delete", color = Color(0xFFF43F5E)) }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { actionTarget = null }) { Text("Close") } }
            )
        }

        forwardTarget?.let { src ->
            AlertDialog(
                onDismissRequest = { forwardTarget = null },
                title = { Text("Forward To Conversation") },
                text = {
                    Column {
                        allConversations.filter { it.id != conversationId }.forEach { targetConv ->
                            TextButton(onClick = {
                                scope.launch {
                                    messagingRepository.forwardMessage(src, targetConv.id, currentUser.uid, currentUser.displayName)
                                    feedbackBanner = "Forwarded to ${targetConv.title}"
                                }
                                forwardTarget = null
                            }) { Text(targetConv.title) }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { forwardTarget = null }) { Text("Cancel") } }
            )
        }

        if (showContactShareDialog) {
            AlertDialog(
                onDismissRequest = { showContactShareDialog = false },
                title = { Text("Share Contact Card") },
                text = {
                    Column {
                        contacts.forEach { c ->
                            TextButton(onClick = {
                                scope.launch {
                                    messagingRepository.sendMessage(
                                        conversationId = conversationId,
                                        senderId = currentUser.uid,
                                        senderName = currentUser.displayName,
                                        body = "@${c.username} • ${c.displayName}",
                                        messageType = "CONTACT",
                                        mediaLabel = c.displayName,
                                    )
                                }
                                showContactShareDialog = false
                            }) { Text("${c.displayName} (@${c.username})") }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { showContactShareDialog = false }) { Text("Cancel") } }
            )
        }

        if (showTimerDialog) {
            AlertDialog(
                onDismissRequest = { showTimerDialog = false },
                title = { Text("Disappearing Messages") },
                text = {
                    Column {
                        listOf(0L to "Off", 30L to "30 seconds", 300L to "5 minutes", 86400L to "24 hours").forEach { (sec, label) ->
                            TextButton(onClick = {
                                scope.launch {
                                    messagingRepository.setDisappearingTimer(conversationId, sec)
                                    feedbackBanner = "Disappearing timer: $label"
                                }
                                showTimerDialog = false
                            }) { Text(label) }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { showTimerDialog = false }) { Text("Cancel") } }
            )
        }

        if (showReportDialog) {
            var reason by remember { mutableStateOf("Harassment or spam") }
            AlertDialog(
                onDismissRequest = { showReportDialog = false },
                title = { Text("Block & Report Contact") },
                text = {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch {
                            messagingRepository.setContactBlocked(peerId, true)
                            messagingRepository.reportUser(
                                reporterId = currentUser.uid,
                                targetUid = peerId,
                                targetUsername = conv?.title ?: peerId,
                                reason = reason,
                                details = "Reported from conversation $conversationId",
                            )
                            feedbackBanner = "User blocked and abuse report submitted."
                        }
                        showReportDialog = false
                    }) { Text("Block & Report", color = Color(0xFFF43F5E)) }
                },
                dismissButton = { TextButton(onClick = { showReportDialog = false }) { Text("Cancel") } }
            )
        }
    }

    if (customChatTheme != null) {
        VibeChatTheme(activePreset = customChatTheme, darkModePreference = darkModePreference) {
            chatContent()
        }
    } else {
        chatContent()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleItem(
    message: MessageEntity,
    decryptedText: String,
    isMine: Boolean,
    onLongPress: () -> Unit,
    onReactionClick: (String) -> Unit,
) {
    val vibe = LocalVibeTheme.current
    val bubbleBg = if (isMine) vibe.bubbleSent else vibe.bubbleReceived
    val bubbleFg = if (isMine) vibe.onBubbleSent else vibe.onBubbleReceived
    val shape = if (isMine) RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
    val timeText = remember(message.createdAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.createdAt))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 296.dp)
                .clip(shape)
                .combinedClickable(onClick = {}, onLongClick = onLongPress),
            shape = shape,
            color = if (message.isDeleted) bubbleBg.copy(alpha = 0.45f) else bubbleBg,
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (!isMine) {
                    Text(message.senderName, style = MaterialTheme.typography.labelSmall, color = vibe.accent, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                }
                if (!message.replyPreview.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(bubbleFg.copy(alpha = 0.12f))
                            .padding(6.dp)
                    ) {
                        Text(message.replyPreview, style = MaterialTheme.typography.labelSmall, color = bubbleFg.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (message.messageType == "IMAGE" && !message.mediaUri.isNullOrBlank()) {
                    AsyncImage(
                        model = message.mediaUri,
                        contentDescription = "Shared photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    text = decryptedText,
                    style = if (message.messageType == "STICKER") MaterialTheme.typography.displaySmall else MaterialTheme.typography.bodyLarge,
                    color = bubbleFg,
                )
                if (!message.linkTitle.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(bubbleFg.copy(alpha = 0.12f))
                            .padding(8.dp)
                    ) {
                        Text(message.linkTitle, style = MaterialTheme.typography.labelSmall, color = bubbleFg)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (message.isEdited) Text("edited", style = MaterialTheme.typography.labelSmall, color = bubbleFg.copy(alpha = 0.7f))
                    Text(timeText, style = MaterialTheme.typography.labelSmall, color = bubbleFg.copy(alpha = 0.7f))
                    if (isMine) {
                        val ticks = when (message.deliveryStatus) {
                            "READ" -> "✓✓"
                            "DELIVERED" -> "✓✓"
                            else -> "✓"
                        }
                        Text(ticks, style = MaterialTheme.typography.labelSmall, color = bubbleFg.copy(alpha = 0.85f))
                    }
                }
            }
        }

        if (message.reactionsCsv.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                message.reactionsCsv.split(",").forEach { token ->
                    val parts = token.split(":")
                    if (parts.size == 2) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = vibe.glassSurface,
                            modifier = Modifier.clickable { onReactionClick(parts[0]) }
                        ) {
                            Text("${parts[0]} ${parts[1]}", style = MaterialTheme.typography.labelSmall, color = vibe.textPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                }
            }
        }
    }
}
