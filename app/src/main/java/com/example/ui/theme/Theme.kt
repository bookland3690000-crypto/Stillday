package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = DeepSagePrimary,
    onPrimary = OnDeepSage,
    primaryContainer = MistySageContainer,
    onPrimaryContainer = OnMistySageContainer,
    secondary = DriftwoodSecondary,
    onSecondary = OnDriftwood,
    secondaryContainer = WarmStoneContainer,
    onSecondaryContainer = OnWarmStoneContainer,
    tertiary = TerracottaTertiary,
    onTertiary = OnTerracotta,
    tertiaryContainer = DawnClayContainer,
    onTertiaryContainer = OnDawnClayContainer,
    background = LinenBackground,
    onBackground = CharcoalInk,
    surface = AlabasterSurface,
    onSurface = CharcoalInk,
    surfaceVariant = WarmSandSurfaceVariant,
    onSurfaceVariant = MossSlate,
    surfaceContainerLowest = AlabasterSurface,
    surfaceContainerLow = SubtlePaperContainer,
    surfaceContainer = SubtlePaperContainer,
    surfaceContainerHigh = ElevatedPaperContainer,
    surfaceContainerHighest = WarmSandSurfaceVariant,
    outline = StoneOutline,
    outlineVariant = HairlineOutline,
    error = SoftCrimsonError,
    onError = OnSoftCrimson,
    errorContainer = SoftCrimsonContainer,
    onErrorContainer = OnSoftCrimsonContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = MoonlitSagePrimary,
    onPrimary = OnMoonlitSage,
    primaryContainer = DeepMossContainer,
    onPrimaryContainer = OnDeepMossContainer,
    secondary = SandTaupeSecondary,
    onSecondary = OnSandTaupe,
    secondaryContainer = DuskTaupeContainer,
    onSecondaryContainer = OnDuskTaupeContainer,
    tertiary = DuskClayTertiary,
    onTertiary = OnDuskClay,
    tertiaryContainer = DuskClayContainer,
    onTertiaryContainer = OnDuskClayContainer,
    background = DuskBackground,
    onBackground = WarmMoonInk,
    surface = DuskSurface,
    onSurface = WarmMoonInk,
    surfaceVariant = DuskSurfaceVariant,
    onSurfaceVariant = MutedMossInk,
    surfaceContainerLowest = DuskBackground,
    surfaceContainerLow = DuskSurface,
    surfaceContainer = DuskContainer,
    surfaceContainerHigh = DuskContainerHigh,
    surfaceContainerHighest = DuskSurfaceVariant,
    outline = DuskOutline,
    outlineVariant = DuskHairlineOutline,
    error = DuskError,
    onError = OnDuskError,
    errorContainer = DuskErrorContainer,
    onErrorContainer = OnDuskErrorContainer
)

val StillDayShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun StillDayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StillDayTypography,
        shapes = StillDayShapes,
        content = content
    )
}
