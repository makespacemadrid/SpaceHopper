package com.mks.hackerspaces.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/*
 * "Deep space": indigo and violet from the app icon, rocket orange as the only warm accent.
 * Green, red and grey are reserved for the status of a space.
 */

internal val LightColors = lightColorScheme(
    primary = Color(0xFF4B3FBF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4DFFF),
    onPrimaryContainer = Color(0xFF15067A),
    inversePrimary = Color(0xFFC6BFFF),
    secondary = Color(0xFF5B5875),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3DFF8),
    onSecondaryContainer = Color(0xFF1A1830),
    tertiary = Color(0xFF9A4600),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDBC8),
    onTertiaryContainer = Color(0xFF321200),
    background = Color(0xFFF8F7FD),
    onBackground = Color(0xFF191826),
    surface = Color(0xFFF8F7FD),
    onSurface = Color(0xFF191826),
    surfaceVariant = Color(0xFFE5E2F0),
    onSurfaceVariant = Color(0xFF47455A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEFEDF8),
    surfaceContainerHigh = Color(0xFFE9E7F3),
    surfaceContainerHighest = Color(0xFFE3E1ED),
    outline = Color(0xFF787589),
    outlineVariant = Color(0xFFC9C6D8),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFFC6BFFF),
    onPrimary = Color(0xFF1E0E8E),
    primaryContainer = Color(0xFF342AA5),
    onPrimaryContainer = Color(0xFFE4DFFF),
    inversePrimary = Color(0xFF4B3FBF),
    secondary = Color(0xFFC6C2E0),
    onSecondary = Color(0xFF2F2C45),
    secondaryContainer = Color(0xFF45425C),
    onSecondaryContainer = Color(0xFFE3DFF8),
    tertiary = Color(0xFFFFB68B),
    onTertiary = Color(0xFF532200),
    tertiaryContainer = Color(0xFF753400),
    onTertiaryContainer = Color(0xFFFFDBC8),
    background = Color(0xFF0F0E1A),
    onBackground = Color(0xFFE5E2F0),
    surface = Color(0xFF0F0E1A),
    onSurface = Color(0xFFE5E2F0),
    surfaceVariant = Color(0xFF47455A),
    onSurfaceVariant = Color(0xFFC9C6D8),
    surfaceContainerLowest = Color(0xFF0A0914),
    surfaceContainerLow = Color(0xFF181724),
    surfaceContainer = Color(0xFF1C1B29),
    surfaceContainerHigh = Color(0xFF272534),
    surfaceContainerHighest = Color(0xFF32303F),
    outline = Color(0xFF928FA3),
    outlineVariant = Color(0xFF47455A),
)

/** Colours of one status: [main] for glyphs and text, [container]/[onContainer] for surfaces. */
@Immutable
data class StatusTone(val main: Color, val onMain: Color, val container: Color, val onContainer: Color)

@Immutable
data class StatusColors(
    val open: StatusTone,
    val closed: StatusTone,
    val unknown: StatusTone,
    /** A place that publishes no status: not one of the status colours. */
    val listed: StatusTone,
)

internal val LightStatusColors = StatusColors(
    open = StatusTone(Color(0xFF12713F), Color(0xFFFFFFFF), Color(0xFFD2F3DF), Color(0xFF00391C)),
    closed = StatusTone(Color(0xFFB3261E), Color(0xFFFFFFFF), Color(0xFFFFDAD6), Color(0xFF410002)),
    unknown = StatusTone(Color(0xFF5E5C70), Color(0xFFFFFFFF), Color(0xFFE5E2F0), Color(0xFF242234)),
    listed = StatusTone(Color(0xFF4B3FBF), Color(0xFFFFFFFF), Color(0xFFE4DFFF), Color(0xFF15067A)),
)

internal val DarkStatusColors = StatusColors(
    open = StatusTone(Color(0xFF6FDD9C), Color(0xFF00391C), Color(0xFF0E4A2A), Color(0xFFC1F5D4)),
    closed = StatusTone(Color(0xFFFF9C92), Color(0xFF4A0704), Color(0xFF6E1B16), Color(0xFFFFDAD6)),
    unknown = StatusTone(Color(0xFFAFADC2), Color(0xFF1C1B29), Color(0xFF32303F), Color(0xFFE5E2F0)),
    listed = StatusTone(Color(0xFFC6BFFF), Color(0xFF1E0E8E), Color(0xFF2C2670), Color(0xFFE4DFFF)),
)
