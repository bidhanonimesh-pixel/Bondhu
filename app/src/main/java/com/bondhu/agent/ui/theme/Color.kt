package com.bondhu.agent.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Palette: warm pink, deep violet, fresh teal and amber.
val PinkLight = Color(0xFFE13B78)
val PinkDark = Color(0xFFFF7FA8)
val Violet = Color(0xFF6C4BFF)
val Teal = Color(0xFF00998A)
val TealLight = Color(0xFF4FE3D0)
val Amber = Color(0xFFF08A00)
val AmberLight = Color(0xFFFFC24B)
val Ink = Color(0xFF1E1218)
val CanvasLight = Color(0xFFFFF8FC)
val CanvasDark = Color(0xFF120D18)
val SurfaceDark = Color(0xFF1C1421)
val SurfaceVariantDark = Color(0xFF2C2033)

/** The gradient brushes in use. The theme engine replaces them at runtime. */
data class BondhuGradientSet(
    val hero: List<Color>,
    val fresh: List<Color>,
    val warm: List<Color>,
    val night: List<Color>
)

val DefaultGradients = BondhuGradientSet(
    hero = listOf(Color(0xFFFF7A59), Color(0xFFFF3CAC), Color(0xFF7B5BFF)),
    fresh = listOf(Color(0xFF00C2A8), Color(0xFF3BA3FF)),
    warm = listOf(Color(0xFFFFC24B), Color(0xFFFF7A59)),
    night = listOf(Color(0xFF7B5BFF), Color(0xFF00C2A8))
)

val LocalBondhuGradients = staticCompositionLocalOf { DefaultGradients }

/** Corner radius comes from the runtime theme. */
fun bondhuShapes(radiusDp: Int): Shapes {
    val r = radiusDp.coerceIn(0, 40).dp
    return Shapes(
        extraSmall = RoundedCornerShape(r * 0.35f),
        small = RoundedCornerShape(r * 0.6f),
        medium = RoundedCornerShape(r),
        large = RoundedCornerShape(r * 1.25f),
        extraLarge = RoundedCornerShape(r * 1.6f)
    )
}
