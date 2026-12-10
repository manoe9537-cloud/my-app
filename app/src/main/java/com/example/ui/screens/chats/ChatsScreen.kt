package com.example.ui.screens.chats

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.SecretBloomTriggerMode
import com.example.data.repository.MessagingRepository
import com.example.ui.components.GlassCard
import com.example.ui.components.VibeAvatar
import com.example.ui.components.VibeEmptyState
import com.example.ui.theme.LocalVibeTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatsScreen(
    conversations: List<ConversationEntity>,
    archivedConversations: List<ConversationEntity>,
    triggerMode: SecretBloomTriggerMode,
    messagingRepository: MessagingRepository,
    onOpenConversation: (String) -> Unit,
    onOpenAppearance: () -> Unit,
    onTriggerSecretBloom: () -> Unit,
) {
    val vibe = LocalVibeTheme.current
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var messageSearchResults by remember { mutableStateOf<List<MessageEntity>>(emptyList()) }
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    val sourceList = if (showArchived) archivedConversations else conversations
    val filtered = remember(sourceList, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) sourceList
        else sourceList.filter {
            it.title.lowercase().contains(q) || it.lastMessagePreview.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        // Header with discreet Secret Bloom trigger (never shows flower openly!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_vibechat_logo),
                    contentDescription = "ES Emblem",
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = {},
                            onLongClick = {
                                if (triggerMode == SecretBloomTriggerMode.LONG_PRESS_BRAND) {
                                    onTriggerSecretBloom()
                                }
                            }
                        )
                        .testTag("vibechat_brand_emblem"),
                )
                Column(
                    modifier = Modifier.clickable {
                        if (triggerMode == SecretBloomTriggerMode.TRIPLE_TAP_TITLE) {
                            val now = System.currentTimeMillis()
                            tapCount = if (now - lastTapMs < 700L) tapCount + 1 else 1
                            lastTapMs = now
                            if (tapCount >= 3) {
                                tapCount = 0
                                onTriggerSecretBloom()
                            }
                        }
                    }
                ) {
                    Text("ES", style = MaterialTheme.typography.headlineSmall, color = vibe.textPrimary)
                    Text("${vibe.moodKey} Mood • E2EE", style = MaterialTheme.typography.labelSmall, color = vibe.accent)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenAppearance, modifier = Modifier.testTag("chats_appearance_button")) {
                    Icon(Icons.Default.Palette, contentDescription = "Appearance & Mood", tint = vibe.accent)
                }
                IconButton(onClick = { showArchived = !showArchived }) {
                    Icon(
                        if (showArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                        contentDescription = "Toggle Archived",
                        tint = vibe.textSecondary,
                    )
                }
            }
        }

        // Search bar (supports #bloom keyword trigger if configured)
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { q ->
                searchQuery = q
                if (triggerMode == SecretBloomTriggerMode.SEARCH_KEYWORD && q.trim().equals("#bloom", ignoreCase = true)) {
                    searchQuery = ""
                    onTriggerSecretBloom()
                } else if (q.trim().length >= 2) {
                    scope.launch {
                        messageSearchResults = messagingRepository.searchNormalMessages(q)
                    }
                } else {
                    messageSearchResults = emptyList()
                }
            },
            placeholder = { Text("Search chats & encrypted messages...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = vibe.textSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chats_search_input"),
        )

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !showArchived,
                onClick = { showArchived = false },
                label = { Text("Inbox (${conversations.size})") },
            )
            FilterChip(
                selected = showArchived,
                onClick = { showArchived = true },
                label = { Text("Archived (${archivedConversations.size})") },
            )
        }

        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty() && messageSearchResults.isEmpty()) {
            VibeEmptyState(
                icon = Icons.Default.ChatBubbleOutline,
                title = if (showArchived) "No archived chats" else "Start a conversation",
                subtitle = "Head to Contacts or Discover to connect with friends via encrypted messaging.",
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.id }) { conv ->
                    ConversationRowCard(
                        conversation = conv,
                        onClick = { onOpenConversation(conv.id) },
                    )
                }

                if (messageSearchResults.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Matching Messages (${messageSearchResults.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = vibe.accent,
                        )
                    }
                    items(messageSearchResults, key = { "search_${it.id}" }) { msg ->
                        GlassCard(
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(12.dp),
                            onClick = { onOpenConversation(msg.conversationId) },
                        ) {
                            Text(msg.senderName, style = MaterialTheme.typography.labelMedium, color = vibe.accent)
                            Text(
                                msg.plainPreviewCache,
                                style = MaterialTheme.typography.bodyMedium,
                                color = vibe.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRowCard(
    conversation: ConversationEntity,
    onClick: () -> Unit,
) {
    val vibe = LocalVibeTheme.current
    val timeText = remember(conversation.lastMessageAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(conversation.lastMessageAt))
    }

    GlassCard(
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("conversation_card_${conversation.id}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VibeAvatar(
                name = conversation.title,
                colorHex = conversation.avatarColorHex,
                size = 52.dp,
                isOnline = !conversation.isGroup && conversation.peerPresenceText.contains("Online"),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = conversation.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = vibe.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (conversation.isE2eeEnabled) {
                            Icon(Icons.Default.Lock, contentDescription = "E2EE", tint = vibe.accent, modifier = Modifier.size(13.dp))
                        }
                        if (conversation.isMuted) {
                            Icon(Icons.Default.NotificationsOff, contentDescription = "Muted", tint = vibe.textSecondary, modifier = Modifier.size(13.dp))
                        }
                    }
                    Text(timeText, style = MaterialTheme.typography.labelSmall, color = vibe.textSecondary)
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (conversation.peerIsTyping) "Typing..." else conversation.lastMessagePreview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (conversation.peerIsTyping) vibe.accent else vibe.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (conversation.unreadCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = vibe.accent,
                        ) {
                            Text(
                                text = conversation.unreadCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = com.example.data.repository.ThemeRepository.accessibleOnColor(vibe.accent),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
