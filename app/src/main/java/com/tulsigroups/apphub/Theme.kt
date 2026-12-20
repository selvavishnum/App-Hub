package com.tulsigroups.apphub

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The colours of the luxury white look, and of the optional dark one. Gold is used sparingly. */
@Immutable
class AppColors(
    val bg: Color,
    val sheet: Color,
    val card: Color,
    val ink: Color,
    val soft: Color,
    val gold: Color,
    val pill: Color,
    val line: Color,
    val dark: Boolean,
)

val LightColors = AppColors(
    bg = Color(0xFFFAFAF8), sheet = Color(0xFFFFFFFF), card = Color(0xFFFFFFFF),
    ink = Color(0xFF111111), soft = Color(0xFF6B6B6B), gold = Color(0xFFB8975A),
    pill = Color(0xFFF0F0EE), line = Color(0xFFEDEDE9), dark = false,
)

val DarkColors = AppColors(
    bg = Color(0xFF1A1A1A), sheet = Color(0xFF1E1E1E), card = Color(0xFF242424),
    ink = Color(0xFFF2F2F0), soft = Color(0xFFA6A6A2), gold = Color(0xFFB8975A),
    pill = Color(0xFF2E2E2E), line = Color(0xFF303030), dark = true,
)

val LocalColors = staticCompositionLocalOf { LightColors }

/** True when the person turned "Remove animations" on in Android: then nothing moves. */
val LocalReducedMotion = staticCompositionLocalOf { false }

fun animationsOff(context: Context): Boolean = try {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
} catch (e: Exception) {
    false
}

@Composable
fun AppTheme(dark: Boolean, reducedMotion: Boolean, content: @Composable () -> Unit) {
    val c = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.gold, onPrimary = Color(0xFF111111), background = c.bg, onBackground = c.ink,
            surface = c.card, onSurface = c.ink, surfaceVariant = c.pill, onSurfaceVariant = c.soft, outline = c.line,
        )
    } else {
        lightColorScheme(
            primary = c.gold, onPrimary = Color.White, background = c.bg, onBackground = c.ink,
            surface = c.card, onSurface = c.ink, surfaceVariant = c.pill, onSurfaceVariant = c.soft, outline = c.line,
        )
    }
    CompositionLocalProvider(LocalColors provides c, LocalReducedMotion provides reducedMotion) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** The one spring of the app, for the nav pill, the drag and the pop of a badge. Instant when motion is off. */
@Composable
fun <T> springSpec(): FiniteAnimationSpec<T> =
    if (LocalReducedMotion.current) snap() else spring(dampingRatio = 0.8f, stiffness = 400f)

/** A fade of 200 to 350 ms. Instant when motion is off. */
@Composable
fun <T> fadeSpec(millis: Int = 250): FiniteAnimationSpec<T> =
    if (LocalReducedMotion.current) snap() else tween(millis, easing = FastOutSlowInEasing)
