package com.junkfood.seal.ui.theme

import android.os.Build
import android.provider.Settings
import android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDirection
import com.google.android.material.color.MaterialColors
import com.junkfood.seal.ui.common.LocalFixedColorRoles
import com.kyant.monet.LocalTonalPalettes

@Immutable
data class DnloadPalette(
    val isDark: Boolean,
    val pageBackground: Color,
    val mainText: Color,
    val secondaryText: Color,
    val accent: Color,
    val onAccent: Color,
    val frostedPill: Color,
    val pillBorder: Color,
    val cardGradientStart: Color,
    val cardGradientEnd: Color,
    val cardBorder: Color,
    val menuSurface: Color,
    val inactiveControl: Color,
    val subtleBorder: Color,
    val errorColor: Color,
    val errorSurface: Color,
    val reducedMotion: Boolean,
)

val LightDnloadPalette =
    DnloadPalette(
        isDark = false,
        pageBackground = Color(0xFFFFFFFF),
        mainText = Color(0xFF17212D),
        secondaryText = Color(0xFF718494),
        accent = Color(0xFF10A8DE),
        onAccent = Color(0xFFFFFFFF),
        frostedPill = Color(0xFFE1F4FB),
        pillBorder = Color(0xFFB8E0EE),
        cardGradientStart = Color(0xFFD2EFF9),
        cardGradientEnd = Color(0xFFBDE6F6),
        cardBorder = Color(0xFF92D2E6),
        menuSurface = Color(0xFFF3FAFD),
        inactiveControl = Color(0xFFE1F4FB),
        subtleBorder = Color(0xFFB8E0EE),
        errorColor = Color(0xFFD32F2F),
        errorSurface = Color(0xFFFDECEA),
        reducedMotion = false,
    )

val DarkDnloadPalette =
    DnloadPalette(
        isDark = true,
        pageBackground = Color(0xFF000000),
        mainText = Color(0xFFEDF6FC),
        secondaryText = Color(0xFF94AABB),
        accent = Color(0xFF20AFE3),
        onAccent = Color(0xFF00141D),
        frostedPill = Color(0xFF10171D),
        pillBorder = Color(0xFF22313C),
        cardGradientStart = Color(0xFF080C10),
        cardGradientEnd = Color(0xFF080C10),
        cardBorder = Color(0xFF22313C),
        menuSurface = Color(0xFF0B1015),
        inactiveControl = Color(0xFF10171D),
        subtleBorder = Color(0xFF22313C),
        errorColor = Color(0xFFFF6B6B),
        errorSurface = Color(0xFF1C0E10),
        reducedMotion = false,
    )

val LocalDnloadPalette = staticCompositionLocalOf { LightDnloadPalette }

fun Color.applyOpacity(enabled: Boolean): Color {
    return if (enabled) this else this.copy(alpha = 0.62f)
}

@Composable
@ReadOnlyComposable
fun Color.harmonizeWith(other: Color) =
    Color(MaterialColors.harmonize(this.toArgb(), other.toArgb()))

@Composable
@ReadOnlyComposable
fun Color.harmonizeWithPrimary(): Color =
    this.harmonizeWith(other = MaterialTheme.colorScheme.primary)

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale =
            runCatching {
                    Settings.Global.getFloat(
                        context.contentResolver,
                        Settings.Global.ANIMATOR_DURATION_SCALE,
                        1f,
                    )
                }
                .getOrDefault(1f)
        scale == 0f
    }
}

@Composable
fun SealTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isHighContrastModeEnabled: Boolean = false,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val reducedMotion = rememberReducedMotion()

    LaunchedEffect(darkTheme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (darkTheme) {
                view.windowInsetsController?.setSystemBarsAppearance(
                    0,
                    APPEARANCE_LIGHT_STATUS_BARS,
                )
            } else {
                view.windowInsetsController?.setSystemBarsAppearance(
                    APPEARANCE_LIGHT_STATUS_BARS,
                    APPEARANCE_LIGHT_STATUS_BARS,
                )
            }
        }
    }

    val targetPalette = if (darkTheme) DarkDnloadPalette else LightDnloadPalette
    val animSpec = if (reducedMotion) snap<Color>() else tween<Color>(durationMillis = 200)

    val pageBackground = animateColorAsState(targetPalette.pageBackground, animSpec, label = "bg").value
    val mainText = animateColorAsState(targetPalette.mainText, animSpec, label = "text").value
    val secondaryText = animateColorAsState(targetPalette.secondaryText, animSpec, label = "subtext").value
    val accent = animateColorAsState(targetPalette.accent, animSpec, label = "accent").value
    val onAccent = animateColorAsState(targetPalette.onAccent, animSpec, label = "onAccent").value
    val frostedPill = animateColorAsState(targetPalette.frostedPill, animSpec, label = "pill").value
    val pillBorder = animateColorAsState(targetPalette.pillBorder, animSpec, label = "pillBorder").value
    val cardGradientStart =
        animateColorAsState(targetPalette.cardGradientStart, animSpec, label = "cardStart").value
    val cardGradientEnd =
        animateColorAsState(targetPalette.cardGradientEnd, animSpec, label = "cardEnd").value
    val cardBorder = animateColorAsState(targetPalette.cardBorder, animSpec, label = "cardBorder").value
    val menuSurface =
        animateColorAsState(targetPalette.menuSurface, animSpec, label = "menuSurface").value
    val inactiveControl =
        animateColorAsState(targetPalette.inactiveControl, animSpec, label = "inactive").value
    val subtleBorder =
        animateColorAsState(targetPalette.subtleBorder, animSpec, label = "subtleBorder").value

    val animatedPalette =
        targetPalette.copy(
            pageBackground = pageBackground,
            mainText = mainText,
            secondaryText = secondaryText,
            accent = accent,
            onAccent = onAccent,
            frostedPill = frostedPill,
            pillBorder = pillBorder,
            cardGradientStart = cardGradientStart,
            cardGradientEnd = cardGradientEnd,
            cardBorder = cardBorder,
            menuSurface = menuSurface,
            inactiveControl = inactiveControl,
            subtleBorder = subtleBorder,
            reducedMotion = reducedMotion,
        )

    val colorScheme =
        if (darkTheme) {
            darkColorScheme(
                primary = accent,
                onPrimary = onAccent,
                background = pageBackground,
                onBackground = mainText,
                surface = cardGradientStart,
                onSurface = mainText,
                surfaceVariant = inactiveControl,
                onSurfaceVariant = secondaryText,
                outline = subtleBorder,
                surfaceContainerLowest = pageBackground,
                surfaceContainerLow = cardGradientStart,
                surfaceContainer = menuSurface,
                surfaceContainerHigh = inactiveControl,
                surfaceContainerHighest = inactiveControl,
            )
        } else {
            lightColorScheme(
                primary = accent,
                onPrimary = onAccent,
                background = pageBackground,
                onBackground = mainText,
                surface = pageBackground,
                onSurface = mainText,
                surfaceVariant = frostedPill,
                onSurfaceVariant = secondaryText,
                outline = pillBorder,
                surfaceContainerLowest = pageBackground,
                surfaceContainerLow = menuSurface,
                surfaceContainer = frostedPill,
                surfaceContainerHigh = cardGradientStart,
                surfaceContainerHighest = cardGradientEnd,
            )
        }

    val textStyle =
        LocalTextStyle.current.copy(
            lineBreak = LineBreak.Paragraph,
            textDirection = TextDirection.Content,
        )

    val tonalPalettes = LocalTonalPalettes.current

    CompositionLocalProvider(
        LocalDnloadPalette provides animatedPalette,
        LocalFixedColorRoles provides FixedColorRoles.fromTonalPalettes(tonalPalettes),
        LocalTextStyle provides textStyle,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content,
        )
    }
}

@Composable
@Deprecated("Use SealTheme instead", replaceWith = ReplaceWith("SealTheme(content)"))
fun PreviewThemeLight(content: @Composable () -> Unit) {
    SealTheme(darkTheme = false, content = content)
}
