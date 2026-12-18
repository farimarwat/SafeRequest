package com.farimarwat.saferequestexample.ui

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/*
 * The owner's motion rules (2026-12-08), one step after the other:
 *  1. the old content leaves (fade + a short slide away),
 *  2. the space changes size (skipped when old and new are the same size: no empty pause),
 *  3. the new content arrives (fade + slide in, or a small scale-up when there is no direction).
 * Every swap in the sample (page to page, a card's states) uses this, so all move the same way.
 */
private object Timing {
    const val OUT_MS = 110
    const val IN_MS = 240
    const val REDUCED_IN_MS = 150
    fun sizeMs(dp: Float): Int = when {
        dp < 48f -> 200
        dp <= 150f -> 260
        else -> 420
    }
    val Accelerate = CubicBezierEasing(0.3f, 0f, 1f, 1f)
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
}

/** Which way the new content comes from. */
enum class SwapAxis { HORIZONTAL, VERTICAL }

private class SwapMemory<S>(var last: S) {
    var from: S = last
    /** How many contents of each key are still on screen (an old one stays while it fades out). */
    val alive = mutableStateMapOf<Any?, Int>()
    val sizes = HashMap<Any?, IntSize>()
}

/**
 * Swaps [target]'s content in steps: old out, size change, new in. [direction] from (old, new):
 * +1 the new content comes from the end (forward), -1 from the start (back), 0 a small scale-up.
 * Only a change of [contentKey] swaps; other changes of [target] update the content in place.
 */
@Composable
fun <S> StepSwap(
    target: S,
    modifier: Modifier = Modifier,
    axis: SwapAxis = SwapAxis.HORIZONTAL,
    contentAlignment: Alignment = Alignment.TopStart,
    direction: (from: S, to: S) -> Int = { _, _ -> 0 },
    contentKey: (S) -> Any? = { it },
    label: String = "stepSwap",
    content: @Composable (S) -> Unit,
) {
    val context = LocalContext.current
    // Reduced motion (Settings > Accessibility > Remove animations, or animator scale 0): fades only.
    val spatial = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
    val density = LocalDensity.current
    val shift = with(density) { 24.dp.toPx() }
    val outShift = with(density) { 12.dp.roundToPx() }
    val memory = remember { SwapMemory(target) }
    if (contentKey(memory.last) != contentKey(target)) { memory.from = memory.last; memory.last = target }
    AnimatedContent(
        target,
        modifier,
        transitionSpec = {
            // The new content's own fade and slide are driven below, once its size is known.
            val dir = direction(initialState, targetState)
            val exitTween = tween<androidx.compose.ui.unit.IntOffset>(Timing.OUT_MS, easing = Timing.Accelerate)
            val exit = if (!spatial) fadeOut(tween(Timing.OUT_MS)) else fadeOut(tween(Timing.OUT_MS, easing = Timing.Accelerate)) +
                if (axis == SwapAxis.HORIZONTAL) slideOutHorizontally(exitTween) { -dir * outShift }
                else slideOutVertically(exitTween) { -dir * outShift }
            (EnterTransition.None togetherWith exit).using(SizeTransform(clip = false) { a, b ->
                if (!spatial) snap(Timing.OUT_MS)
                else tween(Timing.sizeMs(with(density) { maxOf(abs(a.height - b.height), abs(a.width - b.width)).toDp().value }),
                    Timing.OUT_MS, Timing.Standard)
            })
        },
        contentAlignment = contentAlignment,
        label = label,
        contentKey = contentKey,
    ) { s ->
        val entering = remember { transition.currentState == EnterExitState.PreEnter }
        val progress = remember { Animatable(if (entering) 0f else 1f) }
        val dir = remember { if (entering) direction(memory.from, s) else 0 }
        val fromKey = remember { contentKey(memory.from) }
        val myKey = contentKey(s)
        DisposableEffect(myKey) {
            memory.alive[myKey] = (memory.alive[myKey] ?: 0) + 1
            onDispose { memory.alive[myKey] = (memory.alive[myKey] ?: 1) - 1 }
        }
        var showAfter by remember { mutableStateOf(-1) }
        LaunchedEffect(showAfter) {
            if (showAfter < 0) return@LaunchedEffect
            // Wait until the old content has really gone, then for the size step: never both at once.
            withTimeoutOrNull(3L * Timing.OUT_MS + 200) { snapshotFlow { (memory.alive[fromKey] ?: 0) <= 0 }.first { it } }
            delay(showAfter.toLong())
            progress.animateTo(1f, tween(if (spatial) Timing.IN_MS else Timing.REDUCED_IN_MS, easing = Timing.EmphasizedDecelerate))
        }
        Box(
            Modifier
                .onSizeChanged { size ->
                    if (entering && showAfter < 0) {
                        val old = memory.sizes[contentKey(memory.from)]
                        val delta = if (old == null) 0f else with(density) {
                            maxOf(abs(old.height - size.height), abs(old.width - size.width)).toDp().value
                        }
                        // Same size (under 2 dp): no size step, the new content follows at once.
                        showAfter = if (!spatial || delta < 2f) 0 else Timing.sizeMs(delta)
                    }
                    memory.sizes[contentKey(s)] = size
                }
                .graphicsLayer {
                    val p = progress.value
                    alpha = p
                    if (spatial) {
                        if (axis == SwapAxis.HORIZONTAL) translationX = (1f - p) * dir * shift
                        else translationY = (1f - p) * dir * shift
                        if (dir == 0) { val k = 0.94f + 0.06f * p; scaleX = k; scaleY = k }
                    }
                },
        ) {
            content(s)
        }
    }
}
