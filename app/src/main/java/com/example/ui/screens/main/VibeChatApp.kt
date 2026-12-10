package com.example.ui.screens.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.DarkModePreference
import com.example.data.local.SecretBloomTriggerMode
import com.example.data.local.UserEntity
import com.example.data.repository.CallLifecycleState
import com.example.di.AppContainer
import com.example.ui.components.VibeAtmosphericBackground
import com.example.ui.components.VibeLoadingState
import com.example.ui.screens.admin.AdminPanelScreen
import com.example.ui.screens.auth.AuthScreen
import com.example.ui.screens.calls.ActiveCallOverlay
import com.example.ui.screens.calls.CallsScreen
import com.example.ui.screens.chats.ChatDetailScreen
import com.example.ui.screens.chats.ChatsScreen
import com.example.ui.screens.personalization.AppearanceMoodScreen
import com.example.ui.screens.secretbloom.SecretBloomScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.social.ContactsScreen
import com.example.ui.screens.social.DiscoverScreen
import com.example.ui.screens.social.ProfileScreen
import com.example.ui.screens.social.StoriesScreen
import com.example.ui.theme.LocalVibeTheme
import com.example.ui.theme.VibeChatTheme

private enum class TopTab(val route: String, val label: String, val icon: ImageVector) {
    CHATS("tab_chats", "Chats", Icons.Default.ChatBubble),
    CONTACTS("tab_contacts", "Contacts", Icons.Default.Contacts),
    DISCOVER("tab_discover", "Discover", Icons.Default.Explore),
    STORIES("tab_stories", "Stories", Icons.Default.AutoAwesome),
    CALLS("tab_calls", "Calls", Icons.Default.Call),
    PROFILE("tab_profile", "Profile", Icons.Default.Person),
}

@Composable
fun VibeChatRoot(container: AppContainer) {
    LaunchedEffect(Unit) {
        container.seedManager.ensureBuiltInDataSeeded()
    }

    val activeUserId by container.authRepository.activeUserIdFlow
        .collectAsStateWithLifecycle(initialValue = null)
    val activeThemeId by container.themeRepository.activeThemeId
        .collectAsStateWithLifecycle(initialValue = "mood_calm_dark")
    val darkModePref by container.themeRepository.darkModePreference
        .collectAsStateWithLifecycle(initialValue = DarkModePreference.SYSTEM)

    val themes by container.themeRepository.observeThemes(activeUserId ?: "system")
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val activePreset = remember(themes, activeThemeId) {
        themes.firstOrNull { it.id == activeThemeId } ?: themes.firstOrNull()
    }

    VibeChatTheme(activePreset = activePreset, darkModePreference = darkModePref) {
        val uid = activeUserId
        if (uid == null) {
            AuthScreen(
                authRepository = container.authRepository,
                onAuthenticated = {},
            )
        } else {
            key(uid) {
                AuthenticatedWorkspace(
                    uid = uid,
                    container = container,
                    themes = themes,
                    activeThemeId = activeThemeId,
                    darkModePreference = darkModePref,
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    uid: String,
    container: AppContainer,
    themes: List<com.example.data.local.ThemePresetEntity>,
    activeThemeId: String,
    darkModePreference: DarkModePreference,
) {
    val currentUserState by container.authRepository.observeUser(uid)
        .collectAsStateWithLifecycle(initialValue = null)

    val user: UserEntity? = currentUserState
    if (user == null) {
        VibeAtmosphericBackground { VibeLoadingState() }
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TopTab.CHATS.route

    val conversations by container.messagingRepository.observeNormalConversations(archived = false)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val archivedConversations by container.messagingRepository.observeNormalConversations(archived = true)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val contacts by container.socialRepository.observeContacts(uid)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val stories by container.socialRepository.observeActiveStories()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val callLogs by container.socialRepository.observeCallLogs()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val reminders by container.socialRepository.observeReminders(uid)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val sessions by container.authRepository.observeSessions(uid)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val triggerMode by container.secretBloomRepository.triggerModeFlow
        .collectAsStateWithLifecycle(initialValue = SecretBloomTriggerMode.LONG_PRESS_BRAND)
    val callState by container.callEngine.callState.collectAsStateWithLifecycle()

    val isTopTab = TopTab.entries.any { it.route == currentRoute }
    val vibe = LocalVibeTheme.current

    Box(modifier = Modifier.fillMaxSize()) {
        VibeAtmosphericBackground {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 680.dp && isTopTab

                Row(modifier = Modifier.fillMaxSize()) {
                    if (useRail) {
                        NavigationRail(containerColor = vibe.navBar.copy(alpha = 0.92f)) {
                            TopTab.entries.forEach { tab ->
                                NavigationRailItem(
                                    selected = currentRoute == tab.route,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(TopTab.CHATS.route) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }

                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.navigationBars,
                        bottomBar = {
                            if (isTopTab && !useRail) {
                                NavigationBar(
                                    containerColor = vibe.navBar.copy(alpha = 0.94f),
                                ) {
                                    TopTab.entries.forEach { tab ->
                                        NavigationBarItem(
                                            selected = currentRoute == tab.route,
                                            onClick = {
                                                navController.navigate(tab.route) {
                                                    popUpTo(TopTab.CHATS.route) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                                            label = { Text(tab.label, maxLines = 1) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = vibe.accent,
                                                selectedTextColor = vibe.accent,
                                                indicatorColor = vibe.accent.copy(alpha = 0.16f),
                                                unselectedIconColor = vibe.textSecondary,
                                                unselectedTextColor = vibe.textSecondary,
                                            ),
                                            modifier = Modifier.testTag("nav_${tab.route}"),
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        NavHost(
                            navController = navController,
                            startDestination = TopTab.CHATS.route,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .then(if (isTopTab) Modifier.statusBarsPadding() else Modifier),
                        ) {
                            composable(TopTab.CHATS.route) {
                                ChatsScreen(
                                    conversations = conversations,
                                    archivedConversations = archivedConversations,
                                    triggerMode = triggerMode,
                                    messagingRepository = container.messagingRepository,
                                    onOpenConversation = { cid -> navController.navigate("chat_detail/$cid") },
                                    onOpenAppearance = { navController.navigate("appearance") },
                                    onTriggerSecretBloom = { navController.navigate("secret_bloom") },
                                )
                            }
                            composable(TopTab.CONTACTS.route) {
                                ContactsScreen(
                                    currentUser = user,
                                    contacts = contacts,
                                    socialRepository = container.socialRepository,
                                    messagingRepository = container.messagingRepository,
                                    onOpenConversation = { cid -> navController.navigate("chat_detail/$cid") },
                                    onStartCall = { pId, pName, type -> container.callEngine.startOutgoingCall(pId, pName, type) },
                                )
                            }
                            composable(TopTab.DISCOVER.route) {
                                DiscoverScreen(
                                    currentUser = user,
                                    contacts = contacts,
                                    reminders = reminders,
                                    messagingRepository = container.messagingRepository,
                                    socialRepository = container.socialRepository,
                                    onOpenConversation = { cid -> navController.navigate("chat_detail/$cid") },
                                    onOpenAppearance = { navController.navigate("appearance") },
                                )
                            }
                            composable(TopTab.STORIES.route) {
                                StoriesScreen(
                                    currentUser = user,
                                    stories = stories,
                                    socialRepository = container.socialRepository,
                                )
                            }
                            composable(TopTab.CALLS.route) {
                                CallsScreen(
                                    callLogs = callLogs,
                                    contacts = contacts,
                                    onStartCall = { pId, pName, type -> container.callEngine.startOutgoingCall(pId, pName, type) },
                                    onSimulateIncomingCall = { pId, pName, type -> container.callEngine.triggerIncomingCallPreview(pId, pName, type) },
                                )
                            }
                            composable(TopTab.PROFILE.route) {
                                ProfileScreen(
                                    currentUser = user,
                                    authRepository = container.authRepository,
                                    crypto = container.crypto,
                                    onOpenSettings = { navController.navigate("settings") },
                                    onOpenAppearance = { navController.navigate("appearance") },
                                )
                            }
                            composable("chat_detail/{conversationId}") { entry ->
                                val cid = entry.arguments?.getString("conversationId") ?: return@composable
                                ChatDetailScreen(
                                    conversationId = cid,
                                    currentUser = user,
                                    allConversations = conversations,
                                    contacts = contacts,
                                    themes = themes,
                                    darkModePreference = darkModePreference,
                                    messagingRepository = container.messagingRepository,
                                    secretBloomRepository = container.secretBloomRepository,
                                    onBack = { navController.popBackStack() },
                                    onStartCall = { pId, pName, type -> container.callEngine.startOutgoingCall(pId, pName, type) },
                                    onCustomizeChatTheme = { chatId -> navController.navigate("appearance?chatId=$chatId") },
                                )
                            }
                            composable("appearance") {
                                AppearanceMoodScreen(
                                    currentUserId = uid,
                                    themes = themes,
                                    activeThemeId = activeThemeId,
                                    darkModePreference = darkModePreference,
                                    themeRepository = container.themeRepository,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable("appearance?chatId={chatId}") { entry ->
                                val chatId = entry.arguments?.getString("chatId")
                                AppearanceMoodScreen(
                                    currentUserId = uid,
                                    themes = themes,
                                    activeThemeId = activeThemeId,
                                    darkModePreference = darkModePreference,
                                    themeRepository = container.themeRepository,
                                    onBack = { navController.popBackStack() },
                                    conversationIdToCustomize = chatId,
                                )
                            }
                            composable("secret_bloom") {
                                SecretBloomScreen(
                                    currentUserId = uid,
                                    secretBloomRepository = container.secretBloomRepository,
                                    messagingRepository = container.messagingRepository,
                                    normalConversations = conversations,
                                    onBack = { navController.popBackStack() },
                                    onOpenConversation = { cid -> navController.navigate("chat_detail/$cid") },
                                )
                            }
                            composable("settings") {
                                SettingsScreen(
                                    currentUser = user,
                                    sessions = sessions,
                                    authRepository = container.authRepository,
                                    prefs = container.prefs,
                                    signaling = container.signaling,
                                    onBack = { navController.popBackStack() },
                                    onOpenAppearance = { navController.navigate("appearance") },
                                    onOpenSecretBloom = { navController.navigate("secret_bloom") },
                                    onOpenAdminPanel = { navController.navigate("admin_panel") },
                                    onSignedOut = {},
                                )
                            }
                            composable("admin_panel") {
                                AdminPanelScreen(
                                    currentUser = user,
                                    adminRepository = container.adminRepository,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (callState.lifecycle != CallLifecycleState.IDLE) {
            ActiveCallOverlay(state = callState, callEngine = container.callEngine)
        }
    }
}
