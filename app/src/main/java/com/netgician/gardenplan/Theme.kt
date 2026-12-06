package com.netgician.gardenplan

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Light theme = design B "Clean Pixel". Dark theme = design C "Outdoor high-contrast".
 * Colors and sizes are copied from the approved mockups.
 */

data class GardenColors(
    val bg: Color, val surface: Color, val surface2: Color,
    val ink: Color, val muted: Color, val line: Color,
    val accent: Color, val onAccent: Color, val accentSoft: Color, val onAccentSoft: Color,
    val nav: Color, val navOn: Color, val banner: Color, val onBanner: Color,
    val path: Color, val bed: Color, val trellis: Color,
    val start: Color, val onStart: Color, val startBorder: Color,
    val plant: Color, val onPlant: Color, val harvest: Color, val onHarvest: Color,
    val border: Dp, val radius: Dp, val dark: Boolean,
    // type sizes
    val fs: TextUnit, val fsS: TextUnit, val fsT: TextUnit, val fsH: TextUnit, val fsC: TextUnit, val fsN: TextUnit,
)

val LightGarden = GardenColors(
    bg = Color(0xFFF6F8F1), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFE7EDDF),
    ink = Color(0xFF1A1C18), muted = Color(0xFF44483E), line = Color(0xFFDDE3D5),
    accent = Color(0xFF386A20), onAccent = Color.White, accentSoft = Color(0xFFC9EEB0), onAccentSoft = Color(0xFF0C2000),
    nav = Color(0xFFEEF2E7), navOn = Color(0xFFC9EEB0), banner = Color(0xFFDFE9D4), onBanner = Color(0xFF1A1C18),
    path = Color(0xFFD6DFCC), bed = Color.White, trellis = Color(0xFF1A1C18),
    start = Color(0xFF2F4B7C), onStart = Color.White, startBorder = Color(0xFF2F4B7C),
    plant = Color(0xFF3F7A2D), onPlant = Color.White, harvest = Color(0xFFF0B45A), onHarvest = Color(0xFF1A1C18),
    border = 0.dp, radius = 20.dp, dark = false,
    fs = 16.sp, fsS = 14.sp, fsT = 17.sp, fsH = 28.sp, fsC = 13.sp, fsN = 12.sp,
)

val DarkGarden = GardenColors(
    bg = Color(0xFF0B0D0B), surface = Color(0xFF171B17), surface2 = Color(0xFF232923),
    ink = Color.White, muted = Color(0xFFD0D8CD), line = Color(0xFF3D473D),
    accent = Color(0xFFFFD23F), onAccent = Color(0xFF111111), accentSoft = Color(0xFF3B3412), onAccentSoft = Color(0xFFFFE680),
    nav = Color.Black, navOn = Color(0xFF3B3412), banner = Color(0xFFFFD23F), onBanner = Color(0xFF111111),
    path = Color(0xFF2B322B), bed = Color(0xFF171B17), trellis = Color.White,
    start = Color(0xFF0B0D0B), onStart = Color(0xFF9EC5FF), startBorder = Color(0xFF9EC5FF),
    plant = Color(0xFF46C766), onPlant = Color(0xFF0B0D0B), harvest = Color(0xFFFFD23F), onHarvest = Color(0xFF0B0D0B),
    border = 2.dp, radius = 14.dp, dark = true,
    fs = 18.sp, fsS = 16.sp, fsT = 20.sp, fsH = 30.sp, fsC = 15.sp, fsN = 14.sp,
)

val LocalGarden = staticCompositionLocalOf { LightGarden }

@Composable
fun GardenTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val g = if (dark) DarkGarden else LightGarden
    val scheme = if (dark) darkColorScheme(
        primary = g.accent, onPrimary = g.onAccent, primaryContainer = g.accentSoft, onPrimaryContainer = g.onAccentSoft,
        secondaryContainer = g.navOn, background = g.bg, onBackground = g.ink, surface = g.surface, onSurface = g.ink,
        surfaceContainerHigh = g.surface, surfaceContainerHighest = g.surface2, onSurfaceVariant = g.muted, outline = g.line,
    ) else lightColorScheme(
        primary = g.accent, onPrimary = g.onAccent, primaryContainer = g.accentSoft, onPrimaryContainer = g.onAccentSoft,
        secondaryContainer = g.navOn, background = g.bg, onBackground = g.ink, surface = g.surface, onSurface = g.ink,
        surfaceContainerHigh = g.surface, surfaceContainerHighest = g.surface2, onSurfaceVariant = g.muted, outline = g.line,
    )
    CompositionLocalProvider(LocalGarden provides g) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Line icons drawn from the mockup's SVG paths (24x24, 2-px stroke). */
object GardenIcons {
    private fun icon(name: String, vararg paths: String, width: Float = 2f): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in paths) b.addPath(
            pathData = addPathNodes(d), fill = null, stroke = SolidColor(Color.Black),
            strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
        return b.build()
    }

    val Week = icon("week", "M9 6h11M9 12h11M9 18h11M4 6l1 1 2-2M4 12l1 1 2-2M4 18l1 1 2-2")
    val Calendar = icon("calendar", "M4 6h16v14H4zM4 10h16M8 3v4M16 3v4")
    val Beds = icon("beds", "M3 5h8v6H3zM13 5h8v6h-8zM3 14h8v6H3zM13 14h8v6h-8z")
    val Crops = icon("crops", "M12 21v-9M12 12C12 7 9 5 4 5c0 5 3 7 8 7zM12 14c0-4 3-6 8-6 0 4-3 6-8 6z")
    val Settings = icon(
        "settings",
        "M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0z",
        "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
    )
    val Sun = icon("sun", "M12 2v3M12 19v3M4.9 4.9l2.1 2.1M17 17l2.1 2.1M2 12h3M19 12h3M4.9 19.1L7 17M17 7l2.1-2.1", "M16 12a4 4 0 1 1-8 0a4 4 0 1 1 8 0z")
    val Back = icon("back", "M19 12H5M11 6l-6 6 6 6", width = 2.2f)
    val Prev = icon("prev", "M15 6l-6 6 6 6", width = 2.2f)
    val Next = icon("next", "M9 6l6 6-6 6", width = 2.2f)
    val Check = icon("check", "M5 12.5l4.5 4.5L19 7.5", width = 3f)
    val Leaf = icon("leaf", "M12 21v-9M12 12C12 7 9 5 4 5c0 5 3 7 8 7zM12 14c0-4 3-6 8-6 0 4-3 6-8 6z")
}
