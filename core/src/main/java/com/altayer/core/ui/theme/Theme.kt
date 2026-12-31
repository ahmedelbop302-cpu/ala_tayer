package com.altayer.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Distinct accent palette per standalone app while sharing the same warm Arabic brand feel.
 */
enum class AppAccent {
    CUSTOMER, // Coral (#E35B2B)
    SHOP,     // Nile Teal (#0F6B6E)
    DRIVER,   // Nubian Amber (#D97706)
    ADMIN     // Executive Slate (#1E293B)
}

val AlTayerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AlTayerTheme(
    accent: AppAccent = AppAccent.CUSTOMER,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        val (primary, primaryContainer, onPrimaryContainer) = when (accent) {
            AppAccent.CUSTOMER -> Triple(CoralPrimaryDark, CoralContainerDark, OnCoralContainerDark)
            AppAccent.SHOP -> Triple(NileTealLight, NileTealContainerDark, OnNileTealContainerDark)
            AppAccent.DRIVER -> Triple(NubianAmberDark, NubianAmberContainerDark, OnNubianAmberContainerDark)
            AppAccent.ADMIN -> Triple(AdminSlateLight, AdminSlateContainerDark, OnAdminSlateContainerDark)
        }
        darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF14110F),
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = NileTealLight,
            onSecondary = Color(0xFF003638),
            secondaryContainer = NileTealContainerDark,
            onSecondaryContainer = OnNileTealContainerDark,
            tertiary = NubianAmberDark,
            onTertiary = Color(0xFF3E2600),
            tertiaryContainer = NubianAmberContainerDark,
            onTertiaryContainer = OnNubianAmberContainerDark,
            background = DarkCanvas,
            onBackground = DarkInk,
            surface = DarkSurface,
            onSurface = DarkInk,
            surfaceVariant = DarkSurfaceHigh,
            onSurfaceVariant = DarkMuted,
            outline = DarkBorder,
            outlineVariant = Color(0xFF2D2723),
            error = Color(0xFFFFB4AB),
            errorContainer = Color(0xFF93000A)
        )
    } else {
        val (primary, primaryContainer, onPrimaryContainer) = when (accent) {
            AppAccent.CUSTOMER -> Triple(CoralPrimary, CoralContainerLight, OnCoralContainerLight)
            AppAccent.SHOP -> Triple(NileTeal, NileTealContainerLight, OnNileTealContainerLight)
            AppAccent.DRIVER -> Triple(NubianAmber, NubianAmberContainerLight, OnNubianAmberContainerLight)
            AppAccent.ADMIN -> Triple(AdminSlate, AdminSlateContainerLight, OnAdminSlateContainerLight)
        }
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = if (accent == AppAccent.SHOP) CoralPrimary else NileTeal,
            onSecondary = Color.White,
            secondaryContainer = if (accent == AppAccent.SHOP) CoralContainerLight else NileTealContainerLight,
            onSecondaryContainer = if (accent == AppAccent.SHOP) OnCoralContainerLight else OnNileTealContainerLight,
            tertiary = NubianAmber,
            onTertiary = Color.White,
            tertiaryContainer = NubianAmberContainerLight,
            onTertiaryContainer = OnNubianAmberContainerLight,
            background = WarmAlabaster,
            onBackground = EspressoInk,
            surface = WarmSurface,
            onSurface = EspressoInk,
            surfaceVariant = WarmSurfaceVariant,
            onSurfaceVariant = EspressoMuted,
            outline = WarmBorder,
            outlineVariant = Color(0xFFEFE8DE),
            error = StatusError,
            errorContainer = StatusErrorContainer
        )
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AlTayerTypography,
            shapes = AlTayerShapes,
            content = content
        )
    }
}
