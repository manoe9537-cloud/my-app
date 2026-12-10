package com.example.ui.screens.social

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ReminderEntity
import com.example.data.local.StoryEntity
import com.example.data.local.UserEntity
import com.example.data.repository.AuthRepository
import com.example.data.repository.CallMediaType
import com.example.data.repository.MessagingRepository
import com.example.data.repository.SocialRepository
import com.example.data.repository.ThemeRepository
import com.example.security.CryptoManager
import com.example.ui.components.GlassCard
import com.example.ui.components.VibeAvatar
import com.example.ui.components.VibeEmptyState
import com.example.ui.components.VibeQrCodeCard
import com.example.ui.theme.LocalVibeTheme
import kotlinx.coroutines.launch

@Composable
fun ContactsScreen(
    currentUser: UserEntity,
    contacts: List<UserEntity>,
    socialRepository: SocialRepository,
    messagingRepository: MessagingRepository,
    onOpenConversation: (String) -> Unit,
    onStartCall: (String, String, CallMediaType) -> Unit,
) {
    val vibe = LocalVibeTheme.current
    val scope = rememberCoroutineScope()
    var showAddDialog by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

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
                Text("Contacts", style = MaterialTheme.typography.headlineSmall, color = vibe.textPrimary)
                Text("${contacts.count { it.isFavoriteContact }} Favorites • ${contacts.size} People", style = MaterialTheme.typography.labelSmall, color = vibe.accent)
            }
            Row {
                IconButton(onClick = { showQrDialog = true }, modifier = Modifier.testTag("contacts_qr_button")) {
                    Icon(Icons.Default.QrCode2, contentDescription = "Share QR Profile", tint = vibe.accent)
                }
                IconButton(onClick = { showAddDialog = true }, modifier = Modifier.testTag("contacts_add_button")) {
                    Icon(Icons.Default.PersonAdd, contentDescription = "Add Contact", tint = vibe.textPrimary)
                }
            }
        }

        if (feedback != null) {
            GlassCard(cornerRadius = 12.dp, contentPadding = PaddingValues(10.dp)) {
                Text(feedback!!, color = vibe.accent, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(8.dp))
        }

        if (contacts.isEmpty()) {
            VibeEmptyState(
                icon = Icons.Default.PersonAdd,
                title = "No contacts yet",
                subtitle = "Add friends by @username or share your QR profile card.",
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(contacts, key = { it.uid }) { contact ->
                    GlassCard(cornerRadius = 20.dp, contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VibeAvatar(
                                name = contact.displayName,
                                colorHex = contact.avatarColorHex,
                                size = 48.dp,
                                isOnline = contact.isOnline && contact.onlineVisible,
                                badgeEmoji = contact.moodEmoji,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.displayName, style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                                Text("@${contact.username} • ${contact.moodText}", style = MaterialTheme.typography.labelSmall, color = vibe.accent)
                                if (contact.isBlocked) {
                                    Text("Blocked", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF43F5E))
                                }
                            }
                            IconButton(onClick = { scope.launch { socialRepository.toggleFavoriteContact(contact) } }) {
                                Icon(
                                    if (contact.isFavoriteContact) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (contact.isFavoriteContact) Color(0xFFFBBF24) else vibe.textSecondary,
                                )
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    messagingRepository.createOrOpenDirectChat(currentUser.uid, contact.uid)
                                        .onSuccess { onOpenConversation(it.id) }
                                }
                            }) {
                                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Message", tint = vibe.accent)
                            }
                            IconButton(onClick = { onStartCall(contact.uid, contact.displayName, CallMediaType.VIDEO) }) {
                                Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = vibe.textPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var handle by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Contact") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = handle, onValueChange = { handle = it }, label = { Text("Username (@handle)") }, singleLine = true)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        socialRepository.addContactByUsername(handle, name)
                            .onSuccess { feedback = "Added @${it.username} to contacts." }
                            .onFailure { feedback = it.message }
                        showAddDialog = false
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }

    if (showQrDialog) {
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            title = { Text("Share Profile QR") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    VibeQrCodeCard(
                        payload = "vibechat://connect/${currentUser.username}?pk=${currentUser.publicKeyBase64.take(24)}",
                        username = currentUser.username,
                    )
                }
            },
            confirmButton = { Button(onClick = { showQrDialog = false }) { Text("Done") } }
        )
    }
}

@Composable
fun DiscoverScreen(
    currentUser: UserEntity,
    contacts: List<UserEntity>,
    reminders: List<ReminderEntity>,
    messagingRepository: MessagingRepository,
    socialRepository: SocialRepository,
    onOpenConversation: (String) -> Unit,
    onOpenAppearance: () -> Unit,
) {
    val vibe = LocalVibeTheme.current
    val scope = rememberCoroutineScope()
    var showCreateGroup by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Discover", style = MaterialTheme.typography.headlineSmall, color = vibe.textPrimary)
                    Text("Communities, Groups & Mood Spaces", style = MaterialTheme.typography.labelSmall, color = vibe.accent)
                }
                Button(
                    onClick = { showCreateGroup = true },
                    colors = ButtonDefaults.buttonColors(containerColor = vibe.button, contentColor = vibe.onButton),
                    modifier = Modifier.testTag("discover_create_group_button"),
                ) {
                    Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Group")
                }
            }
        }

        item {
            GlassCard(
                cornerRadius = 22.dp,
                onClick = onOpenAppearance,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = CircleShape, color = vibe.accent.copy(alpha = 0.2f), modifier = Modifier.size(46.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = vibe.accent)
                        }
                    }
                    Column {
                        Text("Mood Studio • 12 Curated Vibes", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                        Text("Craft custom RGB gradients, wallpapers & per-chat themes", style = MaterialTheme.typography.bodyMedium, color = vibe.textSecondary)
                    }
                }
            }
        }

        item {
            Text("Vibe Communities", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
        }

        val communities = listOf(
            Triple("Design Collective", "Custom UI themes, glassmorphism & color theory", "#6366F1"),
            Triple("Midnight Synth Club", "Lo-fi focus sessions & spatial audio sharing", "#06B6D4"),
            Triple("Privacy & Crypto Guild", "Zero-trust security, E2EE & open standards", "#10B981"),
        )
        items(communities) { (title, desc, colorHex) ->
            GlassCard(
                onClick = {
                    scope.launch {
                        messagingRepository.createGroupChat(currentUser.uid, title, contacts.take(2).map { it.uid })
                            .onSuccess { onOpenConversation(it.id) }
                    }
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    VibeAvatar(name = title, colorHex = colorHex, size = 46.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                        Text(desc, style = MaterialTheme.typography.bodyMedium, color = vibe.textSecondary)
                    }
                    Text("Join", style = MaterialTheme.typography.labelLarge, color = vibe.accent)
                }
            }
        }

        if (reminders.isNotEmpty()) {
            item {
                Text("Message Reminders", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
            }
            items(reminders.filter { !it.isCompleted }, key = { it.id }) { rem ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(rem.note, style = MaterialTheme.typography.bodyMedium, color = vibe.textPrimary, modifier = Modifier.weight(1f))
                        TextButton(onClick = { scope.launch { socialRepository.markReminderCompleted(rem.id) } }) {
                            Text("Done")
                        }
                    }
                }
            }
        }
    }

    if (showCreateGroup) {
        var groupTitle by remember { mutableStateOf("") }
        var selectedIds by remember { mutableStateOf(setOf<String>()) }
        AlertDialog(
            onDismissRequest = { showCreateGroup = false },
            title = { Text("Create Encrypted Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = groupTitle, onValueChange = { groupTitle = it }, label = { Text("Group Name") }, singleLine = true)
                    Text("Select Members (You will be Group Owner):", style = MaterialTheme.typography.labelMedium)
                    contacts.forEach { contact ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (contact.uid in selectedIds) selectedIds - contact.uid else selectedIds + contact.uid
                                }
                        ) {
                            Checkbox(checked = contact.uid in selectedIds, onCheckedChange = {
                                selectedIds = if (contact.uid in selectedIds) selectedIds - contact.uid else selectedIds + contact.uid
                            })
                            Text(contact.displayName)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        messagingRepository.createGroupChat(currentUser.uid, groupTitle, selectedIds.toList())
                            .onSuccess {
                                showCreateGroup = false
                                onOpenConversation(it.id)
                            }
                    }
                }) { Text("Create Group") }
            },
            dismissButton = { TextButton(onClick = { showCreateGroup = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun StoriesScreen(
    currentUser: UserEntity,
    stories: List<StoryEntity>,
    socialRepository: SocialRepository,
) {
    val vibe = LocalVibeTheme.current
    val scope = rememberCoroutineScope()
    var showCreateStory by remember { mutableStateOf(false) }
    var viewingStory by remember { mutableStateOf<StoryEntity?>(null) }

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
                Text("Stories", style = MaterialTheme.typography.headlineSmall, color = vibe.textPrimary)
                Text("24-hour Mood Moments", style = MaterialTheme.typography.labelSmall, color = vibe.accent)
            }
            Button(
                onClick = { showCreateStory = true },
                colors = ButtonDefaults.buttonColors(containerColor = vibe.button, contentColor = vibe.onButton),
                modifier = Modifier.testTag("stories_add_button"),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Post Vibe")
            }
        }

        if (stories.isEmpty()) {
            VibeEmptyState(
                icon = Icons.Default.AutoAwesome,
                title = "No active stories",
                subtitle = "Share your current mood and gradient status for 24 hours.",
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(stories, key = { it.id }) { story ->
                    val c1 = ThemeRepository.parseColorSafe(story.backgroundHex)
                    val c2 = ThemeRepository.parseColorSafe(story.gradientEndHex)
                    val fg = ThemeRepository.accessibleOnColor(c1)
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, vibe.glassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewingStory = story
                                scope.launch { socialRepository.markStoryViewed(story, currentUser.uid) }
                            },
                    ) {
                        Column(
                            modifier = Modifier
                                .background(Brush.linearGradient(listOf(c1, c2)))
                                .padding(18.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    VibeAvatar(name = story.authorName, colorHex = story.gradientEndHex, size = 40.dp)
                                    Column {
                                        Text(story.authorName, style = MaterialTheme.typography.titleMedium, color = fg)
                                        Text("@${story.authorUsername}", style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.75f))
                                    }
                                }
                                Surface(shape = RoundedCornerShape(12.dp), color = Color.Black.copy(alpha = 0.25f)) {
                                    Text(story.moodTag, style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(story.caption, style = MaterialTheme.typography.bodyLarge, color = fg)
                            Spacer(Modifier.height(8.dp))
                            val views = story.viewedByCsv.split(",").filter { it.isNotBlank() }.size
                            Text("$views views • Expires in 24h", style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.75f))
                        }
                    }
                }
            }
        }
    }

    if (showCreateStory) {
        var caption by remember { mutableStateOf("") }
        var mood by remember { mutableStateOf("✨ Vibing") }
        AlertDialog(
            onDismissRequest = { showCreateStory = false },
            title = { Text("Publish 24h Mood Story") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = caption, onValueChange = { caption = it }, label = { Text("What's your mood?") }, maxLines = 3)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("✨ Vibing", "🌸 Dreamy", "🎧 Focus", "🔥 Hyped", "🌿 Calm")) { m ->
                            FilterChip(selected = mood == m, onClick = { mood = m }, label = { Text(m) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        socialRepository.publishStory(
                            author = currentUser,
                            caption = caption,
                            moodTag = mood,
                            bgHex = "#1E1B4B",
                            gradientEndHex = "#EC4899",
                        )
                        showCreateStory = false
                    }
                }) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { showCreateStory = false }) { Text("Cancel") } }
        )
    }

    viewingStory?.let { s ->
        AlertDialog(
            onDismissRequest = { viewingStory = null },
            title = { Text("${s.authorName} • ${s.moodTag}") },
            text = { Text(s.caption, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { Button(onClick = { viewingStory = null }) { Text("Close") } }
        )
    }
}

@Composable
fun ProfileScreen(
    currentUser: UserEntity,
    authRepository: AuthRepository,
    crypto: CryptoManager,
    onOpenSettings: () -> Unit,
    onOpenAppearance: () -> Unit,
) {
    val vibe = LocalVibeTheme.current
    val scope = rememberCoroutineScope()
    var displayName by remember(currentUser.uid) { mutableStateOf(currentUser.displayName) }
    var bio by remember(currentUser.uid) { mutableStateOf(currentUser.bio) }
    var moodEmoji by remember(currentUser.uid) { mutableStateOf(currentUser.moodEmoji) }
    var moodText by remember(currentUser.uid) { mutableStateOf(currentUser.moodText) }
    var onlineVisible by remember(currentUser.uid) { mutableStateOf(currentUser.onlineVisible) }
    var showQr by remember { mutableStateOf(false) }
    var showSafetyDialog by remember { mutableStateOf(false) }
    var savedBanner by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Profile", style = MaterialTheme.typography.headlineSmall, color = vibe.textPrimary)
                Row {
                    IconButton(onClick = { showQr = true }) {
                        Icon(Icons.Default.QrCode2, contentDescription = "My QR Code", tint = vibe.accent)
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("profile_settings_button")) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = vibe.textPrimary)
                    }
                }
            }
        }

        item {
            GlassCard(cornerRadius = 24.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    VibeAvatar(
                        name = currentUser.displayName,
                        colorHex = currentUser.avatarColorHex,
                        size = 64.dp,
                        isOnline = onlineVisible,
                        badgeEmoji = moodEmoji,
                    )
                    Column {
                        Text(currentUser.displayName, style = MaterialTheme.typography.titleLarge, color = vibe.textPrimary)
                        Text("@${currentUser.username} • ${currentUser.role}", style = MaterialTheme.typography.labelMedium, color = vibe.accent)
                        Text(currentUser.email, style = MaterialTheme.typography.labelSmall, color = vibe.textSecondary)
                    }
                }
            }
        }

        item {
            GlassCard {
                Text("Edit Profile & Mood Status", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Custom Bio") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = moodEmoji, onValueChange = { moodEmoji = it }, label = { Text("Emoji") }, singleLine = true, modifier = Modifier.width(88.dp))
                    OutlinedTextField(value = moodText, onValueChange = { moodText = it }, label = { Text("Mood Status") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Show Online Presence", color = vibe.textPrimary)
                    Switch(checked = onlineVisible, onCheckedChange = { onlineVisible = it })
                }
                if (savedBanner != null) {
                    Text(savedBanner!!, color = vibe.accent, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        scope.launch {
                            authRepository.updateProfile(currentUser.uid, displayName, bio, moodEmoji, moodText, onlineVisible)
                                .onSuccess { savedBanner = "Profile updated!" }
                                .onFailure { savedBanner = it.message }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = vibe.button, contentColor = vibe.onButton),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save Profile") }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onOpenAppearance, modifier = Modifier.weight(1f)) {
                    Text("Mood & Themes")
                }
                OutlinedButton(onClick = { showSafetyDialog = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("E2EE Keys")
                }
            }
        }
    }

    if (showQr) {
        AlertDialog(
            onDismissRequest = { showQr = false },
            title = { Text("My ES QR") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    VibeQrCodeCard(
                        payload = "vibechat://connect/${currentUser.username}?pk=${currentUser.publicKeyBase64.take(24)}",
                        username = currentUser.username,
                    )
                }
            },
            confirmButton = { Button(onClick = { showQr = false }) { Text("Close") } }
        )
    }

    if (showSafetyDialog) {
        val safety = remember(currentUser.publicKeyBase64) {
            crypto.computeSafetyNumber(currentUser.publicKeyBase64, currentUser.publicKeyBase64)
        }
        AlertDialog(
            onDismissRequest = { showSafetyDialog = false },
            title = { Text("ECDH P-256 Identity Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your public key fingerprint (SHA-256):", style = MaterialTheme.typography.labelMedium)
                    Text(safety, style = MaterialTheme.typography.labelLarge)
                    Text("Messages are encrypted with AES-256-GCM before persistence.", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { Button(onClick = { showSafetyDialog = false }) { Text("Done") } }
        )
    }
}
