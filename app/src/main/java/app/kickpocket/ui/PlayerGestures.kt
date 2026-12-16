package app.kickpocket.ui

import android.view.GestureDetector
import android.view.MotionEvent
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.media3.ui.PlayerView
import app.kickpocket.player.PlayerController
import kotlin.math.abs
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

// Observe before PlayerView so a swipe starting over a playback button also works.
internal fun Modifier.swipeToMinimize(enabled: Boolean, onMinimize: () -> Unit): Modifier =
    if (!enabled) this else pointerInput(Unit) {
        val threshold = 56.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var dragging = false
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                if (change.id != down.id || change.isConsumed) break
                val delta = change.position - down.position
                if (!dragging && delta.getDistance() > viewConfiguration.touchSlop) {
                    if (delta.y <= abs(delta.x)) break
                    dragging = true
                }
                if (dragging) change.consume()
                if (!change.pressed) {
                    if (dragging && delta.y >= threshold && delta.y > abs(delta.x)) onMinimize()
                    break
                }
            }
        }
    }

@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
// Single taps call PlayerView.performClick through GestureDetector; native control buttons keep their own clicks.
@android.annotation.SuppressLint("ClickableViewAccessibility")
internal fun PlayerGestures(view: PlayerView?, controller: PlayerController, recorded: Boolean, onHint: (String) -> Unit) {
    val context = LocalContext.current
    val hint by rememberUpdatedState(onHint)
    DisposableEffect(view, recorded) {
        if (view == null) return@DisposableEffect onDispose { }
        var boosted = false
        var previousSpeed = 1f
        val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(event: MotionEvent): Boolean {
                return true
            }
            override fun onSingleTapConfirmed(event: MotionEvent): Boolean { view.performClick(); return true }
            override fun onDoubleTap(event: MotionEvent): Boolean {
                if (recorded) {
                    val offset = if (event.x < view.width / 2) -10_000L else 10_000L
                    controller.seekBy(offset); hint(if (offset < 0) "−10 seconds" else "+10 seconds")
                } else view.showController()
                return true
            }
            override fun onLongPress(event: MotionEvent) {
                if (recorded) {
                    previousSpeed = controller.player.playbackParameters.speed
                    controller.speed(2f, persist = false); boosted = true; hint("2× while held")
                }
            }
        })
        view.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                if (boosted) { controller.speed(previousSpeed, persist = false); boosted = false; hint("${previousSpeed}×") }
            }
            true
        }
        onDispose {
            view.setOnTouchListener(null)
            if (boosted) controller.speed(previousSpeed, persist = false)
        }
    }
}
