package com.focusforge.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput

// Observe presses without consuming the click or interfering with list scrolling.
fun Modifier.tactile(amount: Float = .967f): Modifier = composed {
    var down by remember { mutableStateOf(false) }
    val factor = animateFloatAsState(if (down) amount else 1f,
        spring(dampingRatio = .72f, stiffness = if (down) 950f else 460f), label = "Press")
    graphicsLayer { scaleX = factor.value; scaleY = factor.value }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            down = true
            try { waitForUpOrCancellation() } finally { down = false }
        }
    }
}
