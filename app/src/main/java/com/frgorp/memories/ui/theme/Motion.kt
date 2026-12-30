package com.frgorp.memories.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

/**
 * Motion guardrail: when `true`, infinite animations render expressive static frames and
 * spatial transitions collapse to swift crossfades or instant snaps.
 *
 * Driven automatically by Android's `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` at runtime,
 * and explicitly overridable via `MemoriesTheme(reducedMotion = true)` for deterministic
 * Robolectric / Roborazzi screenshot capture.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * Convenience inverse of [LocalReducedMotion].
 */
val LocalAnimationsEnabled = staticCompositionLocalOf { true }

/**
 * Editorial motion tokens for **Memories** — calm, literary, and weighted with zero cartoonish bounce.
 */
object MemoriesMotion {
    val ArchivalEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val StandardEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    const val DurationInstant = 90
    const val DurationQuick = 150
    const val DurationTabCrossfade = 200
    const val DurationStandard = 220
    const val DurationScreen = 280
    const val DurationEmphasis = 340
    const val DurationPulse = 1400
    const val DurationSyncSpin = 1200

    fun <T> calmSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.85f,
        stiffness = Spring.StiffnessMediumLow,
    )

    fun <T> crispSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.88f,
        stiffness = Spring.StiffnessMedium,
    )

    fun <T> gentleSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.86f,
        stiffness = Spring.StiffnessLow,
    )

    fun <T> colorSpec(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else tween(durationMillis = DurationStandard, easing = ArchivalEasing)

    fun <T> dpSpec(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else crispSpring()

    fun <T> floatSpec(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else tween(durationMillis = DurationStandard, easing = ArchivalEasing)

    fun <T> progressSpec(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else tween(durationMillis = DurationQuick, easing = StandardEasing)

    fun enterFadeExpand(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        fadeIn(animationSpec = tween(durationMillis = DurationInstant))
    } else {
        fadeIn(animationSpec = tween(durationMillis = DurationStandard, easing = ArchivalEasing)) +
            expandVertically(animationSpec = tween(durationMillis = DurationStandard, easing = ArchivalEasing))
    }

    fun exitFadeShrink(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        fadeOut(animationSpec = tween(durationMillis = DurationInstant))
    } else {
        fadeOut(animationSpec = tween(durationMillis = DurationQuick, easing = ArchivalEasing)) +
            shrinkVertically(animationSpec = tween(durationMillis = DurationStandard, easing = ArchivalEasing))
    }
}

/**
 * Safely reads Android's global animator duration scale to honor system reduced-motion settings.
 */
fun isSystemReducedMotion(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
}.getOrDefault(false)

@Composable
internal fun rememberSystemReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { isSystemReducedMotion(context) }
}

/**
 * Subtle tactile press compression for cards and pills that respects [LocalReducedMotion].
 */
fun Modifier.archivalPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.985f,
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) pressedScale else 1f,
        animationSpec = MemoriesMotion.dpSpec(reducedMotion),
        label = "ArchivalPressScale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
