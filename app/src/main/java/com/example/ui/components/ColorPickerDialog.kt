package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.repository.ThemeRepository

@Composable
fun RgbHexColorPickerDialog(
    title: String,
    initialHex: String,
    onDismiss: () -> Unit,
    onConfirmHex: (String) -> Unit,
) {
    val initialColor = ThemeRepository.parseColorSafe(initialHex, Color(0xFF3B82F6))
    var red by remember { mutableIntStateOf((initialColor.red * 255).toInt()) }
    var green by remember { mutableIntStateOf((initialColor.green * 255).toInt()) }
    var blue by remember { mutableIntStateOf((initialColor.blue * 255).toInt()) }
    var hexInput by remember { mutableStateOf(ThemeRepository.normalizeHex(initialHex, "#3B82F6")) }

    val previewColor = Color(red, green, blue)
    val onPreviewColor = ThemeRepository.accessibleOnColor(previewColor)

    fun syncHexFromRgb() {
        hexInput = "#%02X%02X%02X".format(red, green, blue)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(previewColor)
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "$hexInput • Accessible Contrast Ready",
                        color = onPreviewColor,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        hexInput = raw.uppercase().take(7)
                        val clean = raw.removePrefix("#")
                        if (clean.length == 6 && clean.all { it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f' }) {
                            val parsed = ThemeRepository.parseColorSafe("#$clean")
                            red = (parsed.red * 255).toInt()
                            green = (parsed.green * 255).toInt()
                            blue = (parsed.blue * 255).toInt()
                        }
                    },
                    label = { Text("HEX (#RRGGBB)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                RgbChannelSlider("Red", red, Color(0xFFEF4444)) {
                    red = it; syncHexFromRgb()
                }
                RgbChannelSlider("Green", green, Color(0xFF10B981)) {
                    green = it; syncHexFromRgb()
                }
                RgbChannelSlider("Blue", blue, Color(0xFF3B82F6)) {
                    blue = it; syncHexFromRgb()
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirmHex("#%02X%02X%02X".format(red, green, blue))
            }) {
                Text("Apply Color")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun RgbChannelSlider(
    label: String,
    value: Int,
    tint: Color,
    onChange: (Int) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value.toString(), style = MaterialTheme.typography.labelSmall)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
        )
    }
}
