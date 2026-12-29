package com.revanthmukka.bambuflow.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun parseHex(hex: String, fallback: Color = Color(0xFF8E9089)): Color {
    val h = hex.trim().removePrefix("#")
    if (h.length < 6) return fallback
    return runCatching { Color(("FF" + h.take(6)).toLong(16)) }.getOrDefault(fallback)
}

fun formatDuration(sec: Int): String {
    if (sec <= 0) return "–"
    val h = sec / 3600
    val m = (sec % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

@Composable
fun ColorDot(hex: String, size: Dp = 14.dp, empty: Boolean = false) {
    Box(
        Modifier
            .size(size)
            .background(if (empty) Color.Transparent else parseHex(hex), CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), CircleShape)
    )
}
