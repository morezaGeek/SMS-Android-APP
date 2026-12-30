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
                    primary = Color(0xFF72BFFF),
                    onPrimary = Color(0xFF002D52),
                    primaryContainer = Color(0xFF0A4474),
                    onPrimaryContainer = Color(0xFFD6EAFF),
                    secondary = Color(0xFF9AC5E8),
                    secondaryContainer = Color(0xFF1F364B),
                    tertiary = Color(0xFF4CD9B8),
                    background = Color(0xFF0B1016),
                    surface = Color(0xFF0B1016),
                    surfaceVariant = Color(0xFF1E2936),
                    surfaceContainerLow = Color(0xFF111821),
                    surfaceContainer = Color(0xFF16202C),
                    surfaceContainerHigh = Color(0xFF223040),
                    outlineVariant = Color(0xFF2E3F52)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF0B63B5),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFCCE4FF),
                    onPrimaryContainer = Color(0xFF001C38),
                    secondary = Color(0xFF425E79),
                    secondaryContainer = Color(0xFFD5E5F4),
                    tertiary = Color(0xFF0D8670),
                    background = Color(0xFFE9EFF6),
                    surface = Color(0xFFE9EFF6),
                    surfaceVariant = Color(0xFFD7E2EE),
                    surfaceContainerLow = Color(0xFFF6F9FC),
                    surfaceContainer = Color(0xFFFFFFFF),
                    surfaceContainerHigh = Color(0xFFDDE7F2),
                    outlineVariant = Color(0xFFC1D0E0)
                )
            }

            AccentColor.EMERALD -> if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFF4AD9AC),
                    onPrimary = Color(0xFF003425),
                    primaryContainer = Color(0xFF074E3B),
                    onPrimaryContainer = Color(0xFFBDF7E2),
                    secondary = Color(0xFF98CFC0),
                    secondaryContainer = Color(0xFF1A3931),
                    tertiary = Color(0xFF53B8E8),
                    background = Color(0xFF0A1210),
                    surface = Color(0xFF0A1210),
                    surfaceVariant = Color(0xFF1B2C27),
                    surfaceContainerLow = Color(0xFF101B18),
                    surfaceContainer = Color(0xFF152420),
                    surfaceContainerHigh = Color(0xFF20342F),
                    outlineVariant = Color(0xFF2B443E)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF0B8263),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFBDF2DF),
                    onPrimaryContainer = Color(0xFF002117),
                    secondary = Color(0xFF3F6258),
                    secondaryContainer = Color(0xFFD1EAE1),
                    tertiary = Color(0xFF1477A6),
                    background = Color(0xFFE8F1EE),
                    surface = Color(0xFFE8F1EE),
                    surfaceVariant = Color(0xFFD3E4DE),
                    surfaceContainerLow = Color(0xFFF5FAF8),
                    surfaceContainer = Color(0xFFFFFFFF),
                    surfaceContainerHigh = Color(0xFFD9EAE4),
                    outlineVariant = Color(0xFFB7D2C8)
                )
            }

            AccentColor.PURPLE -> if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFBEB0FF),
                    onPrimary = Color(0xFF290F72),
                    primaryContainer = Color(0xFF43289E),
                    onPrimaryContainer = Color(0xFFE8E1FF),
                    secondary = Color(0xFFC2B9DC),
                    secondaryContainer = Color(0xFF2E2744),
                    tertiary = Color(0xFFFF88B8),
                    background = Color(0xFF0F0D17),
                    surface = Color(0xFF0F0D17),
                    surfaceVariant = Color(0xFF241F35),
                    surfaceContainerLow = Color(0xFF161321),
                    surfaceContainer = Color(0xFF1D192B),
                    surfaceContainerHigh = Color(0xFF2A243D),
                    outlineVariant = Color(0xFF3A3252)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF6344F5),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFE2D9FF),
                    onPrimaryContainer = Color(0xFF1C0961),
                    secondary = Color(0xFF5A5374),
                    secondaryContainer = Color(0xFFE3DDF5),
                    tertiary = Color(0xFFC73D82),
                    background = Color(0xFFEDEAF6),
                    surface = Color(0xFFEDEAF6),
                    surfaceVariant = Color(0xFFDDD7EE),
                    surfaceContainerLow = Color(0xFFF8F6FD),
                    surfaceContainer = Color(0xFFFFFFFF),
                    surfaceContainerHigh = Color(0xFFE2DCF2),
                    outlineVariant = Color(0xFFC7BFE0)
                )
            }

            AccentColor.CORAL -> if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFFFAB98),
                    onPrimary = Color(0xFF591607),
                    primaryContainer = Color(0xFF812B18),
                    onPrimaryContainer = Color(0xFFFFDAD2),
                    secondary = Color(0xFFE3B9AF),
                    secondaryContainer = Color(0xFF3F2823),
                    tertiary = Color(0xFFFFB74D),
                    background = Color(0xFF16100F),
                    surface = Color(0xFF16100F),
                    surfaceVariant = Color(0xFF2E211E),
                    surfaceContainerLow = Color(0xFF1D1514),
                    surfaceContainer = Color(0xFF251B19),
                    surfaceContainerHigh = Color(0xFF352623),
                    outlineVariant = Color(0xFF4B3732)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFFD44B2F),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFFFD5CA),
                    onPrimaryContainer = Color(0xFF3E0A02),
                    secondary = Color(0xFF77554D),
                    secondaryContainer = Color(0xFFF4DCD6),
                    tertiary = Color(0xFFD9820B),
                    background = Color(0xFFF4ECE9),
                    surface = Color(0xFFF4ECE9),
                    surfaceVariant = Color(0xFFEBDAD5),
                    surfaceContainerLow = Color(0xFFFDF8F6),
                    surfaceContainer = Color(0xFFFFFFFF),
                    surfaceContainerHigh = Color(0xFFF0DFDA),
                    outlineVariant = Color(0xFFDCC2BA)
                )
            }

            AccentColor.AMBER -> if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFFFC559),
                    onPrimary = Color(0xFF402900),
                    primaryContainer = Color(0xFF604100),
                    onPrimaryContainer = Color(0xFFFFDFAA),
                    secondary = Color(0xFFDCC297),
                    secondaryContainer = Color(0xFF3C311E),
                    tertiary = Color(0xFFFF8A5B),
                    background = Color(0xFF15120C),
                    surface = Color(0xFF15120C),
                    surfaceVariant = Color(0xFF2C2519),
                    surfaceContainerLow = Color(0xFF1C1810),
                    surfaceContainer = Color(0xFF231E14),
                    surfaceContainerHigh = Color(0xFF322B1E),
                    outlineVariant = Color(0xFF473D2B)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFFB36A00),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFFFDDA6),
                    onPrimaryContainer = Color(0xFF2B1800),
                    secondary = Color(0xFF705937),
                    secondaryContainer = Color(0xFFF2E2C9),
                    tertiary = Color(0xFFD45A28),
                    background = Color(0xFFF3EEE5),
                    surface = Color(0xFFF3EEE5),
                    surfaceVariant = Color(0xFFE9DFCE),
                    surfaceContainerLow = Color(0xFFFDF9F2),
                    surfaceContainer = Color(0xFFFFFFFF),
                    surfaceContainerHigh = Color(0xFFEDE4D4),
                    outlineVariant = Color(0xFFD7C8B0)
                )
            }

            AccentColor.ROSE -> if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFFFA8C4),
                    onPrimary = Color(0xFF5A0F2F),
                    primaryContainer = Color(0xFF7E2248),
                    onPrimaryContainer = Color(0xFFFFD9E3),
                    secondary = Color(0xFFE3BAC7),
                    secondaryContainer = Color(0xFF3E242E),
                    tertiary = Color(0xFFB896FF),
                    background = Color(0xFF160F13),
                    surface = Color(0xFF160F13),
                    surfaceVariant = Color(0xFF2E2027),
                    surfaceContainerLow = Color(0xFF1D1419),
                    surfaceContainer = Color(0xFF251A20),
                    surfaceContainerHigh = Color(0xFF35252D),
                    outlineVariant = Color(0xFF4B3440)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFFC22965),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFFFD3E0),
                    onPrimaryContainer = Color(0xFF3E001D),
                    secondary = Color(0xFF73535E),
                    secondaryContainer = Color(0xFFF2DAE2),
                    tertiary = Color(0xFF7D4AE8),
                    background = Color(0xFFF4EBF0),
                    surface = Color(0xFFF4EBF0),
                    surfaceVariant = Color(0xFFEBD8E1),
                    surfaceContainerLow = Color(0xFFFDF7FA),
                    surfaceContainer = Color(0xFFFFFFFF),
                    surfaceContainerHigh = Color(0xFFF0DDE6),
                    outlineVariant = Color(0xFFDABEC9)
                )
            }
        }
    }

    val brightDarkTextBase = if (darkTheme) {
        base.copy(
            onBackground = Color(0xFFF5F8FC),
            onSurface = Color(0xFFF5F8FC),
            onSurfaceVariant = Color(0xFFD5DEE8),
            onSecondaryContainer = Color(0xFFECF3FA)
        )
    } else {
        base
    }

    return if (darkTheme && amoled) {
        brightDarkTextBase.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0D),
            surfaceContainer = Color(0xFF13151B),
            surfaceContainerHigh = Color(0xFF1E212B),
            surfaceVariant = Color(0xFF212430),
            outlineVariant = Color(0xFF323644),
            onBackground = Color(0xFFF7FAFF),
            onSurface = Color(0xFFF7FAFF),
            onSurfaceVariant = Color(0xFFD9E2EC)
        )
    } else {
        brightDarkTextBase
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
