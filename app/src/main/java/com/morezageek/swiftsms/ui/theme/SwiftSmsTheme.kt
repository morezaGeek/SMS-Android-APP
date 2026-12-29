package com.morezageek.swiftsms.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.morezageek.swiftsms.R
import com.morezageek.swiftsms.data.preferences.AccentColor
import com.morezageek.swiftsms.data.preferences.AppFont
import com.morezageek.swiftsms.data.preferences.ThemeMode
import com.morezageek.swiftsms.data.preferences.UserSettings

val VazirmatnFontFamily = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold)
)

val SahelFontFamily = FontFamily(
    Font(R.font.sahel_regular, FontWeight.Normal),
    Font(R.font.sahel_regular, FontWeight.Medium),
    Font(R.font.sahel_bold, FontWeight.Bold)
)

fun resolveFontFamily(font: AppFont): FontFamily = when (font) {
    AppFont.VAZIRMATN -> VazirmatnFontFamily
    AppFont.SAHEL -> SahelFontFamily
    AppFont.SYSTEM -> FontFamily.SansSerif
    AppFont.SERIF -> FontFamily.Serif
    AppFont.MONOSPACE -> FontFamily.Monospace
}

fun accentSwatchColor(accent: AccentColor): Color = when (accent) {
    AccentColor.DYNAMIC -> Color(0xFF3F6AA6)
    AccentColor.OCEAN -> Color(0xFF0F6CBD)
    AccentColor.EMERALD -> Color(0xFF0D8A6A)
    AccentColor.PURPLE -> Color(0xFF6B4EFF)
    AccentColor.CORAL -> Color(0xFFD95338)
    AccentColor.AMBER -> Color(0xFFC57B00)
    AccentColor.ROSE -> Color(0xFFC62F6B)
}

private fun buildColorScheme(
    accent: AccentColor,
    darkTheme: Boolean,
    amoled: Boolean,
    dynamicScheme: ColorScheme?
): ColorScheme {
    val base = if (accent == AccentColor.DYNAMIC && dynamicScheme != null) {
        dynamicScheme
    } else {
        when (accent) {
            AccentColor.OCEAN, AccentColor.DYNAMIC -> if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFF7CC4FA),
                    onPrimary = Color(0xFF003258),
                    primaryContainer = Color(0xFF00497D),
                    onPrimaryContainer = Color(0xFFD1E4FF),
                    secondary = Color(0xFF9ECAED),
                    secondaryContainer = Color(0xFF20384C),
                    tertiary = Color(0xFF5DD8B6),
                    background = Color(0xFF0E1318),
                    surface = Color(0xFF0E1318),
                    surfaceVariant = Color(0xFF1D2630),
                    surfaceContainer = Color(0xFF161D24),
                    surfaceContainerHigh = Color(0xFF1E2731)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF0F6CBD),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFD6E9FF),
                    onPrimaryContainer = Color(0xFF001D36),
                    secondary = Color(0xFF47617A),
                    secondaryContainer = Color(0xFFDDE8F3),
                    tertiary = Color(0xFF0E7C66),
                    background = Color(0xFFF6F8FB),
                    surface = Color(0xFFF6F8FB),
                    surfaceVariant = Color(0xFFE4EBF2),
                    surfaceContainer = Color(0xFFFFFFFF),
                    surfaceContainerHigh = Color(0xFFEDF2F7)
                )
            }

            AccentColor.EMERALD -> if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFF5ADBB5),
                    onPrimary = Color(0xFF00382A),
                    primaryContainer = Color(0xFF00513E),
                    onPrimaryContainer = Color(0xFFBDF7E2),
                    secondary = Color(0xFF9ED1C0),
                    secondaryContainer = Color(0xFF1C3B32),
                    background = Color(0xFF0D1412),
                    surface = Color(0xFF0D1412),
                    surfaceVariant = Color(0xFF1B2925),
                    surfaceContainer = Color(0xFF141E1B)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF0D8A6A),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFC5F4E4),
                    onPrimaryContainer = Color(0xFF002117),
                    secondary = Color(0xFF46645B),
                    secondaryContainer = Color(0xFFD9ECE5),
                    background = Color(0xFFF5FAF8),
                    surface = Color(0xFFF5FAF8),
                    surfaceVariant = Color(0xFFE0ECE7),
                    surfaceContainer = Color(0xFFFFFFFF)
                )
            }

            AccentColor.PURPLE -> if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFC2B5FF),
                    onPrimary = Color(0xFF2B1275),
                    primaryContainer = Color(0xFF43289E),
                    onPrimaryContainer = Color(0xFFE5DEFF),
                    secondary = Color(0xFFC5BDDC),
                    secondaryContainer = Color(0xFF2D2742),
                    background = Color(0xFF110F18),
                    surface = Color(0xFF110F18),
                    surfaceVariant = Color(0xFF231F30),
                    surfaceContainer = Color(0xFF1A1724)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF6B4EFF),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFE7E0FF),
                    onPrimaryContainer = Color(0xFF1E0B63),
                    secondary = Color(0xFF5D5775),
                    secondaryContainer = Color(0xFFE8E4F5),
                    background = Color(0xFFF8F7FC),
                    surface = Color(0xFFF8F7FC),
                    surfaceVariant = Color(0xFFEAE7F3),
                    surfaceContainer = Color(0xFFFFFFFF)
                )
            }

            AccentColor.CORAL -> if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFFFB4A3),
                    onPrimary = Color(0xFF5D190A),
                    primaryContainer = Color(0xFF812B18),
                    onPrimaryContainer = Color(0xFFFFDAD2),
                    secondary = Color(0xFFE5BEB5),
                    secondaryContainer = Color(0xFF3E2924),
                    background = Color(0xFF171110),
                    surface = Color(0xFF171110),
                    surfaceVariant = Color(0xFF2B201E),
                    surfaceContainer = Color(0xFF201816)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFFD95338),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFFFDBD2),
                    onPrimaryContainer = Color(0xFF3E0A02),
                    secondary = Color(0xFF775750),
                    secondaryContainer = Color(0xFFF5E0DB),
                    background = Color(0xFFFDF7F5),
                    surface = Color(0xFFFDF7F5),
                    surfaceVariant = Color(0xFFF2E5E1),
                    surfaceContainer = Color(0xFFFFFFFF)
                )
            }

            AccentColor.AMBER -> if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFFFCA66),
                    onPrimary = Color(0xFF422C00),
                    primaryContainer = Color(0xFF604100),
                    onPrimaryContainer = Color(0xFFFFDFAA),
                    secondary = Color(0xFFDCC39A),
                    secondaryContainer = Color(0xFF3A301F),
                    background = Color(0xFF16130E),
                    surface = Color(0xFF16130E),
                    surfaceVariant = Color(0xFF292319),
                    surfaceContainer = Color(0xFF1F1A12)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFFB87000),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFFFE1B3),
                    onPrimaryContainer = Color(0xFF2B1800),
                    secondary = Color(0xFF725B3A),
                    secondaryContainer = Color(0xFFF4E6D0),
                    background = Color(0xFFFDF9F3),
                    surface = Color(0xFFFDF9F3),
                    surfaceVariant = Color(0xFFF1E8DA),
                    surfaceContainer = Color(0xFFFFFFFF)
                )
            }

            AccentColor.ROSE -> if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFFFB0C9),
                    onPrimary = Color(0xFF5D1132),
                    primaryContainer = Color(0xFF7E2248),
                    onPrimaryContainer = Color(0xFFFFD9E3),
                    secondary = Color(0xFFE3BDC8),
                    secondaryContainer = Color(0xFF3D252E),
                    background = Color(0xFF171014),
                    surface = Color(0xFF171014),
                    surfaceVariant = Color(0xFF2B1F25),
                    surfaceContainer = Color(0xFF20171C)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFFC62F6B),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFFFD9E4),
                    onPrimaryContainer = Color(0xFF3E001D),
                    secondary = Color(0xFF745660),
                    secondaryContainer = Color(0xFFF4DFE6),
                    background = Color(0xFFFDF6F9),
                    surface = Color(0xFFFDF6F9),
                    surfaceVariant = Color(0xFFF2E3E9),
                    surfaceContainer = Color(0xFFFFFFFF)
                )
            }
        }
    }

    return if (darkTheme && amoled) {
        base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainer = Color(0xFF0C0C0F),
            surfaceContainerLow = Color(0xFF070709),
            surfaceContainerHigh = Color(0xFF151519),
            surfaceVariant = Color(0xFF18181D)
        )
    } else {
        base
    }
}

private fun buildScaledTypography(fontFamily: FontFamily, scale: Float): Typography {
    fun s(sp: Float) = (sp * scale).sp
    return Typography(
        headlineMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = s(24f), lineHeight = s(32f)),
        headlineSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = s(20f), lineHeight = s(28f)),
        titleLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = s(19f), lineHeight = s(26f)),
        titleMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = s(16f), lineHeight = s(23f)),
        titleSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = s(14f), lineHeight = s(20f)),
        bodyLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = s(15.5f), lineHeight = s(23f)),
        bodyMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = s(14f), lineHeight = s(20.5f)),
        bodySmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = s(12.5f), lineHeight = s(18f)),
        labelLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = s(13.5f), lineHeight = s(19f)),
        labelMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = s(12f), lineHeight = s(16f)),
        labelSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = s(11f), lineHeight = s(15f))
    )
}

@Composable
fun SwiftSmsTheme(
    settings: UserSettings,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val useAmoled = settings.themeMode == ThemeMode.AMOLED

    val context = LocalContext.current
    val dynamicScheme = if (settings.accentColor == AccentColor.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }

    val colorScheme = buildColorScheme(
        accent = settings.accentColor,
        darkTheme = useDark,
        amoled = useAmoled,
        dynamicScheme = dynamicScheme
    )

    val typography = buildScaledTypography(
        fontFamily = resolveFontFamily(settings.font),
        scale = settings.fontScale
    )

    val layoutDirection = if (settings.isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
