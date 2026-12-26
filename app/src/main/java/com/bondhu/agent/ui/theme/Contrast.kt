package com.bondhu.agent.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** WCAG contrast ratio between two colours. 1 is unreadable, 21 is black on white. */
fun contrastRatio(first: Color, second: Color): Float {
    val a = first.luminance()
    val b = second.luminance()
    val lighter = maxOf(a, b)
    val darker = minOf(a, b)
    return (lighter + 0.05f) / (darker + 0.05f)
}

fun blendColors(from: Color, to: Color, amount: Float): Color {
    val t = amount.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * t,
        green = from.green + (to.green - from.green) * t,
        blue = from.blue + (to.blue - from.blue) * t,
        alpha = 1f
    )
}

/**
 * Moves a colour toward black or white until it reaches the ratio against another colour.
 * It returns the same colour when the ratio is already good.
 */
fun ensureContrast(color: Color, against: Color, minRatio: Float = 4.5f): Color {
    if (contrastRatio(color, against) >= minRatio) return color
    val target = if (against.luminance() > 0.5f) Color.Black else Color.White
    var result = color
    repeat(24) {
        if (contrastRatio(result, against) >= minRatio) return result
        result = blendColors(result, target, 0.12f)
    }
    return result
}
