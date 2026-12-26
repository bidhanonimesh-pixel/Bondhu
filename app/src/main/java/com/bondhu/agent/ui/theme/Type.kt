package com.bondhu.agent.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import com.bondhu.agent.data.theme.ThemeFont
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.bondhu.agent.R

/** Body family. Covers Bangla and Latin glyphs. */
val BondhuBodyFont = FontFamily(
    Font(R.font.noto_sans_bengali, FontWeight.Normal),
    Font(R.font.noto_sans_bengali, FontWeight.Medium),
    Font(R.font.noto_sans_bengali, FontWeight.SemiBold),
    Font(R.font.noto_sans_bengali, FontWeight.Bold)
)

/** Display family. Rounded, friendly, covers Bangla and Latin glyphs. */
val BondhuDisplayFont = FontFamily(
    Font(R.font.baloo_da2, FontWeight.Medium),
    Font(R.font.baloo_da2, FontWeight.SemiBold),
    Font(R.font.baloo_da2, FontWeight.Bold)
)

fun typographyWithFamilies(font: ThemeFont): Typography {
    val display = when (font) {
        ThemeFont.ROUND -> BondhuDisplayFont
        ThemeFont.SANS -> BondhuBodyFont
        ThemeFont.SYSTEM -> FontFamily.SansSerif
    }
    val body = when (font) {
        ThemeFont.ROUND, ThemeFont.SANS -> BondhuBodyFont
        ThemeFont.SYSTEM -> FontFamily.SansSerif
    }
    val base = BondhuTypography
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = display),
        displayMedium = base.displayMedium.copy(fontFamily = display),
        displaySmall = base.displaySmall.copy(fontFamily = display),
        headlineLarge = base.headlineLarge.copy(fontFamily = display),
        headlineMedium = base.headlineMedium.copy(fontFamily = display),
        headlineSmall = base.headlineSmall.copy(fontFamily = display),
        titleLarge = base.titleLarge.copy(fontFamily = display),
        titleMedium = base.titleMedium.copy(fontFamily = body),
        titleSmall = base.titleSmall.copy(fontFamily = body),
        bodyLarge = base.bodyLarge.copy(fontFamily = body),
        bodyMedium = base.bodyMedium.copy(fontFamily = body),
        bodySmall = base.bodySmall.copy(fontFamily = body),
        labelLarge = base.labelLarge.copy(fontFamily = body),
        labelMedium = base.labelMedium.copy(fontFamily = body),
        labelSmall = base.labelSmall.copy(fontFamily = body)
    )
}

val BondhuTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = BondhuDisplayFont, fontWeight = FontWeight.Bold,
        fontSize = 52.sp, lineHeight = 58.sp
    ),
    displayMedium = TextStyle(
        fontFamily = BondhuDisplayFont, fontWeight = FontWeight.Bold,
        fontSize = 42.sp, lineHeight = 48.sp
    ),
    displaySmall = TextStyle(
        fontFamily = BondhuDisplayFont, fontWeight = FontWeight.Bold,
        fontSize = 34.sp, lineHeight = 40.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = BondhuDisplayFont, fontWeight = FontWeight.Bold,
        fontSize = 30.sp, lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = BondhuDisplayFont, fontWeight = FontWeight.Bold,
        fontSize = 26.sp, lineHeight = 32.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = BondhuDisplayFont, fontWeight = FontWeight.Bold,
        fontSize = 22.sp, lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = BondhuDisplayFont, fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp, lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = BondhuBodyFont, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = BondhuBodyFont, fontWeight = FontWeight.Medium,
        fontSize = 14.sp, lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = BondhuBodyFont, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = BondhuBodyFont, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = BondhuBodyFont, fontWeight = FontWeight.Normal,
        fontSize = 12.sp, lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = BondhuBodyFont, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = BondhuBodyFont, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = BondhuBodyFont, fontWeight = FontWeight.Medium,
        fontSize = 11.sp, lineHeight = 15.sp
    )
)
