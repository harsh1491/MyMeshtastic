/*
 * Copyright (c) 2026 Meshtastic LLC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
@file:Suppress("MatchingDeclarationName")
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package org.meshtastic.core.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme.Companion.standard
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class AppColorPalette {
    PURPLE,
    OLIVE,
}

private val purpleLightScheme =
    lightColorScheme(
        primary = primaryLight,
        onPrimary = onPrimaryLight,
        primaryContainer = primaryContainerLight,
        onPrimaryContainer = onPrimaryContainerLight,
        secondary = secondaryLight,
        onSecondary = onSecondaryLight,
        secondaryContainer = secondaryContainerLight,
        onSecondaryContainer = onSecondaryContainerLight,
        tertiary = tertiaryLight,
        onTertiary = onTertiaryLight,
        tertiaryContainer = tertiaryContainerLight,
        onTertiaryContainer = onTertiaryContainerLight,
        error = errorLight,
        onError = onErrorLight,
        errorContainer = errorContainerLight,
        onErrorContainer = onErrorContainerLight,
        background = backgroundLight,
        onBackground = onBackgroundLight,
        surface = surfaceLight,
        onSurface = onSurfaceLight,
        surfaceVariant = surfaceVariantLight,
        onSurfaceVariant = onSurfaceVariantLight,
        outline = outlineLight,
        outlineVariant = outlineVariantLight,
        scrim = scrimLight,
        inverseSurface = inverseSurfaceLight,
        inverseOnSurface = inverseOnSurfaceLight,
        inversePrimary = inversePrimaryLight,
        surfaceDim = surfaceDimLight,
        surfaceBright = surfaceBrightLight,
        surfaceContainerLowest = surfaceContainerLowestLight,
        surfaceContainerLow = surfaceContainerLowLight,
        surfaceContainer = surfaceContainerLight,
        surfaceContainerHigh = surfaceContainerHighLight,
        surfaceContainerHighest = surfaceContainerHighestLight,
    )

private val purpleDarkScheme =
    darkColorScheme(
        primary = primaryDark,
        onPrimary = onPrimaryDark,
        primaryContainer = primaryContainerDark,
        onPrimaryContainer = onPrimaryContainerDark,
        secondary = secondaryDark,
        onSecondary = onSecondaryDark,
        secondaryContainer = secondaryContainerDark,
        onSecondaryContainer = onSecondaryContainerDark,
        tertiary = tertiaryDark,
        onTertiary = onTertiaryDark,
        tertiaryContainer = tertiaryContainerDark,
        onTertiaryContainer = onTertiaryContainerDark,
        error = errorDark,
        onError = onErrorDark,
        errorContainer = errorContainerDark,
        onErrorContainer = onErrorContainerDark,
        background = backgroundDark,
        onBackground = onBackgroundDark,
        surface = surfaceDark,
        onSurface = onSurfaceDark,
        surfaceVariant = surfaceVariantDark,
        onSurfaceVariant = onSurfaceVariantDark,
        outline = outlineDark,
        outlineVariant = outlineVariantDark,
        scrim = scrimDark,
        inverseSurface = inverseSurfaceDark,
        inverseOnSurface = inverseOnSurfaceDark,
        inversePrimary = inversePrimaryDark,
        surfaceDim = surfaceDimDark,
        surfaceBright = surfaceBrightDark,
        surfaceContainerLowest = surfaceContainerLowestDark,
        surfaceContainerLow = surfaceContainerLowDark,
        surfaceContainer = surfaceContainerDark,
        surfaceContainerHigh = surfaceContainerHighDark,
        surfaceContainerHighest = surfaceContainerHighestDark,
    )

private val oliveLightScheme =
    lightColorScheme(
        primary = olivePrimaryLight,
        onPrimary = oliveOnPrimaryLight,
        primaryContainer = olivePrimaryContainerLight,
        onPrimaryContainer = oliveOnPrimaryContainerLight,
        secondary = oliveSecondaryLight,
        onSecondary = oliveOnSecondaryLight,
        secondaryContainer = oliveSecondaryContainerLight,
        onSecondaryContainer = oliveOnSecondaryContainerLight,
        tertiary = oliveTertiaryLight,
        onTertiary = oliveOnTertiaryLight,
        tertiaryContainer = oliveTertiaryContainerLight,
        onTertiaryContainer = oliveOnTertiaryContainerLight,
        error = oliveErrorLight,
        onError = oliveOnErrorLight,
        errorContainer = oliveErrorContainerLight,
        onErrorContainer = oliveOnErrorContainerLight,
        background = oliveBackgroundLight,
        onBackground = oliveOnBackgroundLight,
        surface = oliveSurfaceLight,
        onSurface = oliveOnSurfaceLight,
        surfaceVariant = oliveSurfaceVariantLight,
        onSurfaceVariant = oliveOnSurfaceVariantLight,
        outline = oliveOutlineLight,
        outlineVariant = oliveOutlineVariantLight,
        scrim = scrimLight,
        inverseSurface = oliveInverseSurfaceLight,
        inverseOnSurface = oliveInverseOnSurfaceLight,
        inversePrimary = oliveInversePrimaryLight,
        surfaceDim = oliveSurfaceDimLight,
        surfaceBright = oliveSurfaceBrightLight,
        surfaceContainerLowest = oliveSurfaceContainerLowestLight,
        surfaceContainerLow = oliveSurfaceContainerLowLight,
        surfaceContainer = oliveSurfaceContainerLight,
        surfaceContainerHigh = oliveSurfaceContainerHighLight,
        surfaceContainerHighest = oliveSurfaceContainerHighestLight,
    )

private val oliveDarkScheme =
    darkColorScheme(
        primary = olivePrimaryDark,
        onPrimary = oliveOnPrimaryDark,
        primaryContainer = olivePrimaryContainerDark,
        onPrimaryContainer = oliveOnPrimaryContainerDark,
        secondary = oliveSecondaryDark,
        onSecondary = oliveOnSecondaryDark,
        secondaryContainer = oliveSecondaryContainerDark,
        onSecondaryContainer = oliveOnSecondaryContainerDark,
        tertiary = oliveTertiaryDark,
        onTertiary = oliveOnTertiaryDark,
        tertiaryContainer = oliveTertiaryContainerDark,
        onTertiaryContainer = oliveOnTertiaryContainerDark,
        error = oliveErrorDark,
        onError = oliveOnErrorDark,
        errorContainer = oliveErrorContainerDark,
        onErrorContainer = oliveOnErrorContainerDark,
        background = oliveBackgroundDark,
        onBackground = oliveOnBackgroundDark,
        surface = oliveSurfaceDark,
        onSurface = oliveOnSurfaceDark,
        surfaceVariant = oliveSurfaceVariantDark,
        onSurfaceVariant = oliveOnSurfaceVariantDark,
        outline = oliveOutlineDark,
        outlineVariant = oliveOutlineVariantDark,
        scrim = scrimDark,
        inverseSurface = oliveInverseSurfaceDark,
        inverseOnSurface = oliveInverseOnSurfaceDark,
        inversePrimary = oliveInversePrimaryDark,
        surfaceDim = oliveSurfaceDimDark,
        surfaceBright = oliveSurfaceBrightDark,
        surfaceContainerLowest = oliveSurfaceContainerLowestDark,
        surfaceContainerLow = oliveSurfaceContainerLowDark,
        surfaceContainer = oliveSurfaceContainerDark,
        surfaceContainerHigh = oliveSurfaceContainerHighDark,
        surfaceContainerHighest = oliveSurfaceContainerHighestDark,
    )

@Immutable
data class ColorFamily(val color: Color, val onColor: Color, val colorContainer: Color, val onColorContainer: Color)

val unspecified_scheme = ColorFamily(Color.Unspecified, Color.Unspecified, Color.Unspecified, Color.Unspecified)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    colorPalette: AppColorPalette = AppColorPalette.PURPLE,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when (colorPalette) {
            AppColorPalette.PURPLE -> if (darkTheme) purpleDarkScheme else purpleLightScheme
            AppColorPalette.OLIVE -> if (darkTheme) oliveDarkScheme else oliveLightScheme
        }

    // Material You dynamic wallpaper colors stay disabled to preserve brand identity
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        shapes = AppShapes,
        typography = AppTypography,
        motionScheme = standard(),
    ) {
        content()
    }
}

const val MODE_DYNAMIC = 6969420