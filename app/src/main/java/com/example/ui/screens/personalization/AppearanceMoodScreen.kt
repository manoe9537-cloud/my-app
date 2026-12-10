package com.example.ui.screens.personalization

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.local.DarkModePreference
import com.example.data.local.ThemePresetEntity
import com.example.data.repository.ThemeRepository
import com.example.ui.components.GlassCard
import com.example.ui.components.RgbHexColorPickerDialog
import com.example.ui.components.VibeAtmosphericBackground
import com.example.ui.theme.LocalVibeTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceMoodScreen(
    currentUserId: String,
    themes: List<ThemePresetEntity>,
    activeThemeId: String,
    darkModePreference: DarkModePreference,
    themeRepository: ThemeRepository,
    onBack: () -> Unit,
    conversationIdToCustomize: String? = null,
) {
    val vibe = LocalVibeTheme.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val activePreset = themes.firstOrNull { it.id == activeThemeId } ?: themes.firstOrNull()

    var themeName by remember(activePreset?.id) {
        mutableStateOf(
            if (activePreset?.isBuiltIn == true) "${activePreset.moodKey} Custom"
            else activePreset?.name ?: "My Vibe"
        )
    }
    var moodKey by remember(activePreset?.id) { mutableStateOf(activePreset?.moodKey ?: "Calm") }
    var isDark by remember(activePreset?.id) { mutableStateOf(activePreset?.isDark ?: true) }
    var bgHex by remember(activePreset?.id) { mutableStateOf(activePreset?.backgroundHex ?: "#0B1120") }
    var bgEndHex by remember(activePreset?.id) { mutableStateOf(activePreset?.gradientEndHex ?: "#172554") }
    var angleDeg by remember(activePreset?.id) { mutableIntStateOf(activePreset?.gradientAngleDeg ?: 135) }
    var sentHex by remember(activePreset?.id) { mutableStateOf(activePreset?.bubbleSentHex ?: "#3B82F6") }
    var recvHex by remember(activePreset?.id) { mutableStateOf(activePreset?.bubbleReceivedHex ?: "#1E293B") }
    var accentHex by remember(activePreset?.id) { mutableStateOf(activePreset?.accentHex ?: "#60A5FA") }
    var txt1Hex by remember(activePreset?.id) { mutableStateOf(activePreset?.textPrimaryHex ?: "#F8FAFC") }
    var navHex by remember(activePreset?.id) { mutableStateOf(activePreset?.navBarHex ?: "#090E1A") }
    var btnHex by remember(activePreset?.id) { mutableStateOf(activePreset?.buttonHex ?: "#3B82F6") }
    var wallpaper by remember(activePreset?.id) { mutableStateOf(activePreset?.wallpaperPattern ?: "AURORA_MIST") }

    var activePickerTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showShareDialog by remember { mutableStateOf<String?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ThemePresetEntity?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    VibeAtmosphericBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("appearance_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = vibe.textPrimary)
                        }
                    },
                    title = {
                        Column {
                            Text(
                                if (conversationIdToCustomize != null) "Chat Theme Studio" else "Appearance & Mood",
                                style = MaterialTheme.typography.titleLarge,
                                color = vibe.textPrimary,
                            )
                            Text("12 Moods • Full RGB/HEX • Unlimited Presets", style = MaterialTheme.typography.labelMedium, color = vibe.textSecondary)
                        }
                    },
                    actions = {
                        IconButton(onClick = { showImportDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Import preset", tint = vibe.accent)
                        }
                        IconButton(onClick = {
                            scope.launch {
                                themeRepository.resetToDefault()
                                statusBanner = "Reset to Calm Midnight default."
                            }
                        }) {
                            Icon(Icons.Default.RestartAlt, contentDescription = "Reset theme", tint = vibe.textPrimary)
                        }
                    },
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (statusBanner != null) {
                    item {
                        GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(12.dp)) {
                            Text(statusBanner!!, color = vibe.accent, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                // Live Preview Card
                item {
                    val previewBg = ThemeRepository.parseColorSafe(bgHex)
                    val previewEnd = ThemeRepository.parseColorSafe(bgEndHex)
                    val previewSent = ThemeRepository.parseColorSafe(sentHex)
                    val previewRecv = ThemeRepository.parseColorSafe(recvHex)
                    val previewTxt1 = ThemeRepository.parseColorSafe(txt1Hex)
                    val previewBtn = ThemeRepository.parseColorSafe(btnHex)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(previewBg, previewEnd)))
                            .border(1.dp, vibe.glassBorder, RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("LIVE PREVIEW • $moodKey", style = MaterialTheme.typography.labelSmall, color = previewTxt1.copy(alpha = 0.75f))
                            Text(wallpaper, style = MaterialTheme.typography.labelSmall, color = ThemeRepository.parseColorSafe(accentHex))
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                                .background(previewRecv)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                "This theme updates instantly across your entire world ✨",
                                color = ThemeRepository.accessibleOnColor(previewRecv),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.End)
                                .clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp))
                                .background(previewSent)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                "Saved privately to my account!",
                                color = ThemeRepository.accessibleOnColor(previewSent),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(previewBtn)
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text("Button", color = ThemeRepository.accessibleOnColor(previewBtn), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // Light / Dark Mode Switcher
                item {
                    GlassCard {
                        Text("Display Mode", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DarkModePreference.entries.forEach { mode ->
                                FilterChip(
                                    selected = darkModePreference == mode,
                                    onClick = { scope.launch { themeRepository.setDarkModePreference(mode) } },
                                    label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                )
                            }
                        }
                    }
                }

                // 12 Mood Presets
                item {
                    Text("12 Mood Presets", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(themes.filter { it.isBuiltIn }, key = { it.id }) { preset ->
                            val selected = preset.id == activeThemeId
                            val pBg = ThemeRepository.parseColorSafe(preset.backgroundHex)
                            val pEnd = ThemeRepository.parseColorSafe(preset.gradientEndHex)
                            val pAccent = ThemeRepository.parseColorSafe(preset.accentHex)
                            Surface(
                                modifier = Modifier
                                    .width(124.dp)
                                    .clickable {
                                        scope.launch {
                                            if (conversationIdToCustomize != null) {
                                                themeRepository.assignConversationTheme(conversationIdToCustomize, preset.id)
                                                statusBanner = "Applied '${preset.name}' to this chat."
                                            } else {
                                                themeRepository.applyTheme(preset.id)
                                                statusBanner = "Applied ${preset.moodKey} mood."
                                            }
                                        }
                                    },
                                shape = RoundedCornerShape(18.dp),
                                color = Color.Transparent,
                                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) vibe.accent else vibe.glassBorder),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .background(Brush.linearGradient(listOf(pBg, pEnd)))
                                        .padding(12.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(pAccent)
                                        )
                                        if (selected) {
                                            Icon(Icons.Default.Check, contentDescription = "Selected", tint = pAccent, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(preset.moodKey, color = ThemeRepository.accessibleOnColor(pBg), style = MaterialTheme.typography.labelLarge)
                                    Text(preset.name, color = ThemeRepository.accessibleOnColor(pBg).copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Custom Theme Editor (RGB/HEX + Gradient + Wallpaper)
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Palette, contentDescription = null, tint = vibe.accent)
                            Text("Custom Theme & Gradient Studio", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = themeName,
                            onValueChange = { themeName = it },
                            label = { Text("Theme Name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_theme_name_input"),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Dark Base Palette", color = vibe.textPrimary, style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = isDark, onCheckedChange = { isDark = it })
                        }
                        Spacer(Modifier.height(8.dp))

                        val swatches = listOf(
                            Triple("Background Start", "bg", bgHex),
                            Triple("Gradient End", "bgEnd", bgEndHex),
                            Triple("Sent Bubble", "sent", sentHex),
                            Triple("Received Bubble", "recv", recvHex),
                            Triple("Accent Glow", "accent", accentHex),
                            Triple("Primary Text", "txt1", txt1Hex),
                            Triple("Navigation Bar", "nav", navHex),
                            Triple("Buttons", "btn", btnHex),
                        )
                        swatches.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEach { (label, key, hex) ->
                                    val c = ThemeRepository.parseColorSafe(hex)
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { activePickerTarget = key to hex },
                                        shape = RoundedCornerShape(14.dp),
                                        color = vibe.glassSurface,
                                        border = BorderStroke(1.dp, vibe.glassBorder),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(c)
                                                    .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                                            )
                                            Column {
                                                Text(label, style = MaterialTheme.typography.labelSmall, color = vibe.textPrimary, maxLines = 1)
                                                Text(hex, style = MaterialTheme.typography.labelSmall, color = vibe.textSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("Gradient Angle: ${angleDeg}°", style = MaterialTheme.typography.labelMedium, color = vibe.textSecondary)
                        Slider(
                            value = angleDeg.toFloat(),
                            onValueChange = { angleDeg = it.toInt() },
                            valueRange = 0f..360f,
                        )

                        Text("Chat Wallpaper Pattern", style = MaterialTheme.typography.labelMedium, color = vibe.textSecondary)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf("AURORA_MIST", "CONSTELLATION", "SILK_WAVES", "BOTANICAL", "SOLID").forEach { pattern ->
                                FilterChip(
                                    selected = wallpaper == pattern,
                                    onClick = { wallpaper = pattern },
                                    label = { Text(pattern.replace("_", " ")) },
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    val res = themeRepository.saveCustomTheme(
                                        userId = currentUserId,
                                        existingId = null,
                                        name = themeName,
                                        moodKey = moodKey,
                                        isDark = isDark,
                                        backgroundHex = bgHex,
                                        gradientEndHex = bgEndHex,
                                        gradientAngleDeg = angleDeg,
                                        bubbleSentHex = sentHex,
                                        bubbleReceivedHex = recvHex,
                                        accentHex = accentHex,
                                        textPrimaryHex = txt1Hex,
                                        textSecondaryHex = if (isDark) "#94A3B8" else "#475569",
                                        navBarHex = navHex,
                                        buttonHex = btnHex,
                                        wallpaperPattern = wallpaper,
                                    )
                                    res.onSuccess { saved ->
                                        if (conversationIdToCustomize != null) {
                                            themeRepository.assignConversationTheme(conversationIdToCustomize, saved.id)
                                        }
                                        statusBanner = "Saved & applied '${saved.name}'!"
                                    }.onFailure {
                                        statusBanner = it.message
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_custom_theme_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = vibe.button, contentColor = vibe.onButton),
                        ) {
                            Text("Save & Apply Custom Theme")
                        }
                    }
                }

                // Saved Custom Themes
                val customThemes = themes.filter { !it.isBuiltIn }
                item {
                    Text("Saved Custom Themes (${customThemes.size})", style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                }
                if (customThemes.isEmpty()) {
                    item {
                        GlassCard {
                            Text("No custom themes saved yet. Customize colors above and tap Save!", color = vibe.textSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else {
                    items(customThemes, key = { it.id }) { custom ->
                        GlassCard(
                            onClick = {
                                scope.launch {
                                    if (conversationIdToCustomize != null) {
                                        themeRepository.assignConversationTheme(conversationIdToCustomize, custom.id)
                                        statusBanner = "Assigned '${custom.name}' to this conversation."
                                    } else {
                                        themeRepository.applyTheme(custom.id)
                                        statusBanner = "Applied '${custom.name}'."
                                    }
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(
                                                        ThemeRepository.parseColorSafe(custom.backgroundHex),
                                                        ThemeRepository.parseColorSafe(custom.accentHex),
                                                    )
                                                )
                                            )
                                    )
                                    Column {
                                        Text(custom.name, style = MaterialTheme.typography.titleMedium, color = vibe.textPrimary)
                                        Text(
                                            if (custom.id == activeThemeId) "Active Theme" else "Tap to apply",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (custom.id == activeThemeId) vibe.accent else vibe.textSecondary,
                                        )
                                    }
                                }
                                Row {
                                    IconButton(onClick = { renameTarget = custom }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Rename", tint = vibe.textSecondary)
                                    }
                                    IconButton(onClick = { showShareDialog = themeRepository.exportPresetShareCode(custom) }) {
                                        Icon(Icons.Default.Share, contentDescription = "Share preset", tint = vibe.accent)
                                    }
                                    IconButton(onClick = { scope.launch { themeRepository.deleteCustomTheme(custom.id) } }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFF43F5E))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    activePickerTarget?.let { (key, initialHex) ->
        RgbHexColorPickerDialog(
            title = "Customize Color",
            initialHex = initialHex,
            onDismiss = { activePickerTarget = null },
            onConfirmHex = { hex ->
                when (key) {
                    "bg" -> bgHex = hex
                    "bgEnd" -> bgEndHex = hex
                    "sent" -> sentHex = hex
                    "recv" -> recvHex = hex
                    "accent" -> accentHex = hex
                    "txt1" -> txt1Hex = hex
                    "nav" -> navHex = hex
                    "btn" -> btnHex = hex
                }
                activePickerTarget = null
            }
        )
    }

    showShareDialog?.let { code ->
        AlertDialog(
            onDismissRequest = { showShareDialog = null },
            title = { Text("Share Theme Preset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Copy this JSON preset code to share your custom mood with friends:")
                    OutlinedTextField(value = code, onValueChange = {}, readOnly = true, maxLines = 6)
                }
            },
            confirmButton = {
                Button(onClick = {
                    clipboard.setText(AnnotatedString(code))
                    statusBanner = "Theme preset code copied to clipboard!"
                    showShareDialog = null
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Code")
                }
            },
            dismissButton = {
                TextButton(onClick = { showShareDialog = null }) { Text("Close") }
            }
        )
    }

    if (showImportDialog) {
        var importCode by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Shared Theme Preset") },
            text = {
                OutlinedTextField(
                    value = importCode,
                    onValueChange = { importCode = it },
                    label = { Text("Paste ES Theme JSON") },
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        themeRepository.importPresetShareCode(currentUserId, importCode)
                            .onSuccess { statusBanner = "Imported '${it.name}'!" }
                            .onFailure { statusBanner = it.message }
                        showImportDialog = false
                    }
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { showImportDialog = false }) { Text("Cancel") } }
        )
    }

    renameTarget?.let { target ->
        var newName by remember { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Theme") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New Theme Name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        themeRepository.renameCustomTheme(target.id, newName)
                            .onFailure { statusBanner = it.message }
                        renameTarget = null
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }
}
