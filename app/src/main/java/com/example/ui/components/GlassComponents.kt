package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.repository.ThemeRepository
import com.example.ui.theme.LocalVibeTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VibeAtmosphericBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val vibe = LocalVibeTheme.current
    val transition = rememberInfiniteTransition(label = "bg_orb")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rad = vibe.gradientAngleDeg * (PI / 180.0)
            val dx = cos(rad).toFloat() * size.width * 0.5f
            val dy = sin(rad).toFloat() * size.height * 0.5f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(vibe.backgroundStart, vibe.backgroundEnd),
                    start = Offset(center.x - dx, center.y - dy),
                    end = Offset(center.x + dx, center.y + dy),
                )
            )

            when (vibe.wallpaperPattern) {
                "AURORA_MIST" -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(vibe.accent.copy(alpha = 0.22f), Color.Transparent),
                            center = Offset(size.width * (0.2f + 0.1f * pulse), size.height * 0.18f),
                            radius = size.minDimension * 0.7f,
                        ),
                        radius = size.minDimension * 0.7f,
                        center = Offset(size.width * (0.2f + 0.1f * pulse), size.height * 0.18f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(vibe.bubbleSent.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * (0.75f - 0.08f * pulse)),
                            radius = size.minDimension * 0.65f,
                        ),
                        radius = size.minDimension * 0.65f,
                        center = Offset(size.width * 0.85f, size.height * (0.75f - 0.08f * pulse)),
                    )
                }
                "CONSTELLATION" -> {
                    val dots = listOf(
                        0.12f to 0.15f, 0.34f to 0.22f, 0.75f to 0.14f,
                        0.88f to 0.38f, 0.22f to 0.58f, 0.62f to 0.66f, 0.45f to 0.85f
                    )
                    dots.forEachIndexed { idx, (fx, fy) ->
                        val p = Offset(size.width * fx, size.height * fy)
                        drawCircle(
                            color = vibe.accent.copy(alpha = if (idx % 2 == 0) 0.28f else 0.16f),
                            radius = if (idx % 2 == 0) 4.dp.toPx() else 2.5.dp.toPx(),
                            center = p,
                        )
                    }
                }
                "SILK_WAVES" -> {
                    for (i in 0..3) {
                        val yBase = size.height * (0.22f + i * 0.2f)
                        val path = Path().apply {
                            moveTo(0f, yBase)
                            cubicTo(
                                size.width * 0.3f, yBase - 40.dp.toPx() * (0.5f + pulse),
                                size.width * 0.7f, yBase + 40.dp.toPx(),
                                size.width, yBase - 12.dp.toPx(),
                            )
                        }
                        drawPath(
                            path = path,
                            color = vibe.accent.copy(alpha = 0.11f),
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                    }
                }
                "BOTANICAL" -> {
                    drawCircle(
                        color = vibe.accent.copy(alpha = 0.08f),
                        radius = size.minDimension * 0.45f,
                        center = Offset(size.width * 0.9f, size.height * 0.15f),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    drawCircle(
                        color = vibe.bubbleSent.copy(alpha = 0.09f),
                        radius = size.minDimension * 0.35f,
                        center = Offset(size.width * 0.1f, size.height * 0.85f),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val vibe = LocalVibeTheme.current
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = vibe.glassSurface,
        border = BorderStroke(1.dp, vibe.glassBorder),
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun VibeAvatar(
    name: String,
    colorHex: String,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    badgeEmoji: String? = null,
    modifier: Modifier = Modifier,
) {
    val bgColor = ThemeRepository.parseColorSafe(colorHex, LocalVibeTheme.current.accent)
    val fgColor = ThemeRepository.accessibleOnColor(bgColor)
    val initials = name.trim().split(" ").filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifBlank { "V" }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(bgColor, bgColor.copy(alpha = 0.72f))
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                color = fgColor,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        if (isOnline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.28f)
                    .clip(CircleShape)
                    .background(Color(0xFF10B981))
                    .padding(1.5.dp)
            )
        }
        if (!badgeEmoji.isNullOrBlank()) {
            Surface(
                modifier = Modifier.align(Alignment.TopEnd),
                shape = CircleShape,
                color = LocalVibeTheme.current.navBar,
            ) {
                Text(
                    text = badgeEmoji,
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
fun VibeEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val vibe = LocalVibeTheme.current
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            modifier = Modifier.size(68.dp),
            shape = CircleShape,
            color = vibe.accent.copy(alpha = 0.15f),
            border = BorderStroke(1.dp, vibe.accent.copy(alpha = 0.35f)),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = vibe.accent, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = vibe.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = vibe.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun VibeLoadingState(label: String = "Syncing encrypted workspace...") {
    val vibe = LocalVibeTheme.current
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = vibe.accent)
        Spacer(Modifier.height(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = vibe.textSecondary)
    }
}
