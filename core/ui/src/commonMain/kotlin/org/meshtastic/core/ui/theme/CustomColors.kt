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
package org.meshtastic.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// ─── Brand Colors (Retained symbol names for cross-module compatibility) ───
val MeshtasticGreen = Color(0xFF8826A4) // Primary Brand Purple
val MeshtasticAlt = Color(0xFF23192D) // Elevated Plum Surface

// ─── Neutral Scale ───
object NeutralPalette {
    val N950 = Color(0xFF0A070D)
    val N900 = Color(0xFF0E0A12)
    val N800 = Color(0xFF1B1323)
    val N700 = Color(0xFF281F30)
    val N600 = Color(0xFF392B44)
    val N500 = Color(0xFF56485D)
    val N400 = Color(0xFF7D6B87)
    val N300 = Color(0xFFB9A6C4)
    val N200 = Color(0xFFD2C6D8)
    val N100 = Color(0xFFF3ECF6)
    val N50 = Color(0xFFF7F4F9)
}

// ─── Neutral Variant Scale ───
object NeutralVariantPalette {
    val NV900 = Color(0xFF110C16)
    val NV800 = Color(0xFF23192D)
    val NV700 = Color(0xFF2C2038)
    val NV600 = Color(0xFF42324F)
    val NV500 = Color(0xFF6B5578)
    val NV400 = Color(0xFF8E799B)
    val NV300 = Color(0xFFB9A6C4)
    val NV200 = Color(0xFFD8CCDF)
    val NV100 = Color(0xFFECE4F0)
    val NV50 = Color(0xFFF6F1F9)
}

// ─── Green Scale (Semantic / compatibility scale) ───
object GreenPalette {
    val G950 = Color(0xFF061108)
    val G900 = Color(0xFF0D2310)
    val G800 = Color(0xFF1B3A1E)
    val G700 = Color(0xFF2E7D32)
    val G600 = Color(0xFF388E3C)
    val G500 = Color(0xFF4CAF50)
    val G400 = Color(0xFF66BB6A)
    val G300 = Color(0xFF81C784)
    val G200 = Color(0xFFA5D6A7)
    val G100 = Color(0xFFC8E6C9)
    val G50 = Color(0xFFE8F5E9)
}

// ─── Accent Scale ───
object BluePalette {
    val B950 = Color(0xFF061B20)
    val B900 = Color(0xFF0A2A32)
    val B800 = Color(0xFF11404B)
    val B700 = Color(0xFF1C6270)
    val B600 = Color(0xFF2B8696)
    val B500 = Color(0xFF4DD0E1)
    val B400 = Color(0xFF68D9E7)
    val B300 = Color(0xFF8DE2ED)
    val B200 = Color(0xFFB2ECF3)
    val B100 = Color(0xFFD4F4F8)
    val B50 = Color(0xFFEAFBFD)
}

// ─── Error Scale ───
object ErrorPalette {
    val E900 = Color(0xFF2B0707)
    val E800 = Color(0xFF421010)
    val E700 = Color(0xFF8B0000)
    val E600 = Color(0xFFC62828)
    val E500 = Color(0xFFE53935)
    val E400 = Color(0xFFEF5350)
    val E300 = Color(0xFFE57373)
    val E200 = Color(0xFFEF9A9A)
    val E100 = Color(0xFFFFCDD2)
}

// ─── Semantic Colors ───
object SemanticColors {
    val Accent = Color(0xFF8826A4)
    val AccentLight = Color(0xFFF3DAF9)
    val Info = Color(0xFF2B8696)
    val InfoLight = Color(0xFFD4F4F8)
    val Warning = Color(0xFFE68A00)
    val WarningLight = Color(0xFFFFF3E0)
    val Error = Color(0xFFE53935)
    val ErrorLight = Color(0xFFFCE4E4)
    val Success = Color(0xFF2E7D32)
    val SuccessLight = Color(0xFFE8F5E9)
}

val HyperlinkBlue = Color(0xFF9C3BB8)
val AnnotationColor = Color(0xFFE68A00)

object TracerouteColors {
    val OutgoingRoute = Color(0xCCFFB300) // Amber @ ~80% opacity
    val ReturnRoute = Color(0xCC26C6DA) // Cyan @ ~80% opacity
}

object IAQColors {
    val IAQExcellent = Color(0xFF00E400)
    val IAQGood = Color(0xFF92D050)
    val IAQLightlyPolluted = Color(0xFFFFFF00)
    val IAQModeratelyPolluted = Color(0xFFFF7300)
    val IAQHeavilyPolluted = Color(0xFFFF0000)
    val IAQSeverelyPolluted = Color(0xFF99004C)
    val IAQExtremelyPolluted = Color(0xFF663300)
    val IAQDangerouslyPolluted = Color(0xFF663300)
}

object GraphColors {
    val InfantryBlue = Color(0xFF4DD0E1)
    val LightGreen = Color(0xFF66BB6A)
    val Purple = Color(0xFFCE7FE8)
    val Pink = Color(0xFFF06292)
    val Orange = Color(0xFFFFA726)
    val Gold = Color(0xFFFFCA28)
    val Cyan = Color(0xFF26C6DA)
    val Red = Color(0xFFEF5350)
    val Blue = Color(0xFF42A5F5)
    val Green = Color(0xFF4CAF50)
    val Teal = Color(0xFF26A69A)
    val Amber = Color(0xFFFFB300)
    val Lime = Color(0xFFD4E157)
    val Indigo = Color(0xFF7986CB)
    val DeepOrange = Color(0xFFFF7043)
    val Magenta = Color(0xFFEC407A)
    val SkyBlue = Color(0xFF29B6F6)
    val Chartreuse = Color(0xFF9CCC65)
    val Coral = Color(0xFFFF8A65)
}

object StatusColors {
    val ColorScheme.StatusGreen: Color
        @Composable
        get() = if (background.luminance() < 0.5f) Color(0xFF4CAF50) else Color(0xFF2E7D32)

    val ColorScheme.StatusYellow: Color
        @Composable
        get() = if (background.luminance() < 0.5f) Color(0xFFFFB300) else Color(0xFFB86E00)

    val ColorScheme.StatusOrange: Color
        @Composable
        get() = if (background.luminance() < 0.5f) Color(0xFFFF7043) else Color(0xFFD84315)

    val ColorScheme.StatusRed: Color
        @Composable
        get() = if (background.luminance() < 0.5f) Color(0xFFEF5350) else Color(0xFFC62828)

    val ColorScheme.StatusBlue: Color
        @Composable
        get() = if (background.luminance() < 0.5f) Color(0xFF4DD0E1) else Color(0xFF00838F)
}

object MessageItemColors {
    val Red = Color(0x4DE53935)
}