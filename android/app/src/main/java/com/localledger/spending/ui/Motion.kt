package com.localledger.spending.ui

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/**
 * Motion rules for the whole app (after Apple's "Designing Fluid Interfaces"):
 * springs instead of fixed durations, critically damped by default (no bounce), feedback on press not release,
 * and everything off when Android's "Remove animations" is on.
 */
object LLMotion {
    // Apple's response ≈ 0.35 s with damping 1.0  →  stiffness (2π / 0.35)² ≈ 320
    const val STIFFNESS = 320f
    // press feedback must feel instant: response ≈ 0.15 s
    const val PRESS_STIFFNESS = 1700f
}

/** True when the user turned animations off (Settings › Accessibility › Remove animations). */
@Composable
fun reduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember { runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
}

/** The default spring: settles smoothly, no overshoot, always starts from where the value is now (interruptible). */
@Composable
fun <T> llSpring(stiffness: Float = LLMotion.STIFFNESS): AnimationSpec<T> =
    if (reduceMotion()) snap() else spring(dampingRatio = 1f, stiffness = stiffness)

/**
 * Tap target with Apple-style press feedback: shrinks to 97 % the instant a finger lands (not on release),
 * springs back when it lifts, keeps the system ripple and accessibility label.
 */
fun Modifier.tappable(enabled: Boolean = true, onClickLabel: String? = null, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.97f else 1f, llSpring(LLMotion.PRESS_STIFFNESS), label = "press")
    this.graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = LocalIndication.current, enabled = enabled, onClickLabel = onClickLabel, onClick = onClick)
}

/** Press feedback for Material buttons that own their click: pass the same [source] to the Button. */
fun Modifier.pressScale(source: MutableInteractionSource, enabled: Boolean = true): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.97f else 1f, llSpring(LLMotion.PRESS_STIFFNESS), label = "press")
    this.graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Haptics only where they mean something: a save, a delete, a reorder step. Same frame as the visual change. */
class Haptics(private val view: View) {
    fun confirm() = view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    fun reject() = view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
    fun tick() = view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK)
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}

/** Strong ease-out (starts fast, settles softly): for things entering, leaving or changing colour. */
val EaseOut = androidx.compose.animation.core.CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** A short tween on [EaseOut]; snaps when animations are off. */
@Composable
fun <T> llTween(ms: Int): androidx.compose.animation.core.FiniteAnimationSpec<T> =
    if (reduceMotion()) snap() else androidx.compose.animation.core.tween(ms, easing = EaseOut)

/**
 * Inline panels that open under a row (delete confirmations, a chart's details): grow and fade in over 220 ms,
 * leave faster (160 ms) - the system answering should never feel slower than the tap that asked.
 */
@Composable
fun Reveal(visible: Boolean, content: @Composable () -> Unit) {
    val off = reduceMotion()
    androidx.compose.animation.AnimatedVisibility(
        visible,
        enter = if (off) androidx.compose.animation.fadeIn(snap()) else
            androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(220, easing = EaseOut), expandFrom = androidx.compose.ui.Alignment.Top) +
            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, easing = EaseOut)),
        exit = if (off) androidx.compose.animation.fadeOut(snap()) else
            androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(160, easing = EaseOut), shrinkTowards = androidx.compose.ui.Alignment.Top) +
            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120, easing = EaseOut)),
    ) { content() }
}

/** Soft boundary: the further past the edge, the less the element follows (Apple's rubber-band curve). */
fun rubberband(overshoot: Float, dimension: Float, constant: Float = 0.55f): Float =
    (overshoot * dimension * constant) / (dimension + constant * kotlin.math.abs(overshoot))
