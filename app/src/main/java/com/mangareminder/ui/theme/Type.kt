package com.mangareminder.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mangareminder.R

/**
 * Titres : Dela Gothic One, épaisse comme sur une couverture de manga. Texte : Zen Kaku Gothic New.
 * Les fichiers ne contiennent que les caractères latins : un titre en japonais prend la police du téléphone.
 */
private val Dela = FontFamily(Font(R.font.dela_gothic_one))
private val Zen = FontFamily(
    Font(R.font.zen_kaku_gothic_regular, FontWeight.Normal),
    Font(R.font.zen_kaku_gothic_medium, FontWeight.Medium),
    Font(R.font.zen_kaku_gothic_bold, FontWeight.Bold),
)

/** Une seule graisse existe : la demander évite qu'Android épaississe encore les lettres. */
private fun TextStyle.title(size: Int, line: Int) = copy(
    fontFamily = Dela,
    fontWeight = FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = 0.sp,
)

private fun TextStyle.text(weight: FontWeight? = fontWeight) = copy(fontFamily = Zen, fontWeight = weight)

val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.title(52, 60),
        displayMedium = displayMedium.title(44, 52),
        displaySmall = displaySmall.title(36, 44),
        headlineLarge = headlineLarge.title(30, 38),
        headlineMedium = headlineMedium.title(26, 34),
        headlineSmall = headlineSmall.title(20, 28),
        titleLarge = titleLarge.title(21, 28),
        titleMedium = titleMedium.title(16, 22),
        titleSmall = titleSmall.text(FontWeight.Bold),
        bodyLarge = bodyLarge.text(FontWeight.Medium),
        bodyMedium = bodyMedium.text(FontWeight.Medium),
        bodySmall = bodySmall.text(FontWeight.Medium),
        labelLarge = labelLarge.text(FontWeight.Bold),
        labelMedium = labelMedium.text(),
        labelSmall = labelSmall.text(),
    )
}

/** Coins presque droits, comme un livre. */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(8.dp),
)
