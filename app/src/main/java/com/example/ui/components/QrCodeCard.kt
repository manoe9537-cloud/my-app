package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.security.MessageDigest

/**
 * Renders a deterministic 25x25 QR-style finder & encoded identity matrix for VibeChat profile sharing.
 */
@Composable
fun VibeQrCodeCard(
    payload: String,
    username: String,
    modifier: Modifier = Modifier,
) {
    val matrix = remember(payload) { buildDeterministicQrMatrix(payload) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = Color.White,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(196.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .padding(10.dp)
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val n = matrix.size
                    val cell = size.width / n
                    for (r in 0 until n) {
                        for (c in 0 until n) {
                            if (matrix[r][c]) {
                                drawRect(
                                    color = Color(0xFF0F172A),
                                    topLeft = Offset(c * cell, r * cell),
                                    size = Size(cell * 0.96f, cell * 0.96f),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "@$username",
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFF0F172A),
            )
            Text(
                text = "vibechat://connect/$username",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B),
            )
        }
    }
}

private fun buildDeterministicQrMatrix(payload: String): Array<BooleanArray> {
    val n = 25
    val grid = Array(n) { BooleanArray(n) }
    val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())

    fun drawFinder(row0: Int, col0: Int) {
        for (r in 0..6) {
            for (c in 0..6) {
                val border = r == 0 || r == 6 || c == 0 || c == 6
                val core = r in 2..4 && c in 2..4
                grid[row0 + r][col0 + c] = border || core
            }
        }
    }

    drawFinder(0, 0)
    drawFinder(0, n - 7)
    drawFinder(n - 7, 0)

    var bitIndex = 0
    for (r in 0 until n) {
        for (c in 0 until n) {
            val inTopLeft = r < 8 && c < 8
            val inTopRight = r < 8 && c >= n - 8
            val inBottomLeft = r >= n - 8 && c < 8
            if (!inTopLeft && !inTopRight && !inBottomLeft) {
                val b = digest[(bitIndex / 8) % digest.size].toInt()
                val bit = (b shr (bitIndex % 8)) and 1
                grid[r][c] = bit == 1 || ((r + c) % 5 == 0 && (bitIndex % 3 == 0))
                bitIndex++
            }
        }
    }
    return grid
}
