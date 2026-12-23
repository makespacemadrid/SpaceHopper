package com.mks.hackerspaces.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Base = Typography()

private fun TextStyle.tight(weight: FontWeight) = copy(fontWeight = weight, letterSpacing = (-0.4).sp)

/** A monospaced "readout" for data: ages, counts and sensor values. */
private fun TextStyle.readout() = copy(fontFamily = FontFamily.Monospace, letterSpacing = 0.sp)

val Typography = Typography(
    displaySmall = Base.displaySmall.tight(FontWeight.ExtraBold),
    headlineLarge = Base.headlineLarge.tight(FontWeight.ExtraBold),
    headlineMedium = Base.headlineMedium.tight(FontWeight.ExtraBold),
    headlineSmall = Base.headlineSmall.tight(FontWeight.Bold),
    titleLarge = Base.titleLarge.tight(FontWeight.Bold),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.Bold),
    titleSmall = Base.titleSmall.copy(fontWeight = FontWeight.Bold),
    labelSmall = Base.labelSmall.readout(),
)
