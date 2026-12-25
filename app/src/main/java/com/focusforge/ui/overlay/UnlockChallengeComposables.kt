package com.focusforge.ui.overlay

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusforge.domain.engine.ChallengeProblemGenerator
import com.focusforge.domain.model.ChallengeDifficulty
import com.focusforge.domain.model.JournalMood
import com.focusforge.domain.model.MathOperation
import com.focusforge.util.DeviceOptimizationHelper
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sqrt

@Composable
fun HoldToUnlock(
    durationSec: Int,
    accentColor: Color,
    onGoBack: () -> Unit,
    onUnlocked: () -> Unit
) {
    val durationMs = durationSec.coerceAtLeast(1) * 1000L
    var startedAt by remember(durationMs) { mutableStateOf<Long?>(null) }
    val isHolding = startedAt != null
    var progress by remember(durationMs) { mutableFloatStateOf(0f) }
    var unlockedFired by remember(durationMs) { mutableStateOf(false) }
    val complete by rememberUpdatedState(onUnlocked)
    val haptic = LocalHapticFeedback.current

    val pulseScale by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    fun finishHold() {
        if (unlockedFired) return
        unlockedFired = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        complete()
    }

    // MotionEvent timestamps and uptimeMillis use the same monotonic clock.
    LaunchedEffect(startedAt, durationMs) {
        val start = startedAt ?: return@LaunchedEffect
        while (startedAt == start && !unlockedFired) {
            val elapsed = (SystemClock.uptimeMillis() - start).coerceAtLeast(0L)
            if (elapsed >= durationMs) {
                progress = 1f
                finishHold()
                break
            }
            progress = elapsed.toFloat() / durationMs
            delay(minOf(50L, durationMs - elapsed))
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(144.dp)
                .scale(if (isHolding) 1f else pulseScale)
                .clip(CircleShape)
                .background(
                    if (isHolding) accentColor.copy(alpha = 0.25f + progress * 0.5f)
                    else Color.White.copy(alpha = 0.08f)
                )
                .pointerInput(durationMs) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        startedAt = down.uptimeMillis
                        try {
                            val up = waitForUpOrCancellation()
                            if (up != null && up.uptimeMillis - down.uptimeMillis >= durationMs) {
                                finishHold()
                            }
                        } finally {
                            startedAt = null
                            progress = 0f
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(124.dp),
                color = accentColor,
                trackColor = Color.White.copy(alpha = 0.12f),
                strokeWidth = 5.dp
            )
            Text(
                text = if (isHolding) "${(progress * durationSec).toInt()}s" else "HOLD",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Hold for ${durationSec}s to continue",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
fun MathChallenge(
    operation: MathOperation,
    difficulty: ChallengeDifficulty,
    accentColor: Color,
    onGoBack: () -> Unit,
    onUnlocked: () -> Unit
) {
    val problem = remember(operation, difficulty) {
        ChallengeProblemGenerator.generate(operation, difficulty)
    }
    var input by remember { mutableStateOf("") }
    var isWrong by remember { mutableStateOf(false) }

    val submitAnswer = {
        if (input.toIntOrNull() == problem.answer) {
            onUnlocked()
        } else {
            isWrong = true
            input = ""
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val opLabel = when (operation) {
            MathOperation.ADDITION -> "Addition"
            MathOperation.SUBTRACTION -> "Subtraction"
            MathOperation.MULTIPLICATION -> "Multiplication"
            MathOperation.MIXED -> "Mixed Math"
        }
        val diffLabel = difficulty.name.lowercase().replaceFirstChar { it.uppercase() }
        Text(
            text = "$opLabel ($diffLabel) - Solve to unlock:",
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = problem.prompt,
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it.filter { ch -> ch.isDigit() }
                isWrong = false
            },
            label = { Text("Answer") },
            isError = isWrong,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { submitAnswer() }),
            colors = overlayTextFieldColors(accentColor),
            modifier = Modifier.width(210.dp)
        )

        if (isWrong) {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Not quite, try again", color = Color(0xFFFF6B6B), fontSize = 12.sp)
        }

        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = submitAnswer,
            colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
        ) {
            Text("Verify", fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
fun TypeChallenge(
    customSentence: String,
    accentColor: Color,
    onGoBack: () -> Unit,
    onUnlocked: () -> Unit
) {
    val defaultSentences = remember {
        listOf(
            "I am choosing to be present",
            "This urge will pass shortly",
            "My attention is worth protecting",
            "I am opening this intentionally",
            "Real life is happening now"
        )
    }
    val target = remember(customSentence) {
        customSentence.trim().ifBlank { defaultSentences.random() }
    }
    var input by remember { mutableStateOf("") }
    var isMismatch by remember { mutableStateOf(false) }
    var unlockedFired by remember { mutableStateOf(false) }

    val normalize = { s: String ->
        s.trim().trimEnd('.', '!', '?').replace(Regex("\\s+"), " ").lowercase()
    }
    val targetNorm = remember(target) { normalize(target) }
    val matchRatio = remember(input, targetNorm) {
        if (targetNorm.isEmpty()) 1f
        else (input.trim().length.toFloat() / targetNorm.length.toFloat()).coerceIn(0f, 1f)
    }

    val verifyInput = {
        if (!unlockedFired && normalize(input) == targetNorm) {
            unlockedFired = true
            onUnlocked()
        } else {
            isMismatch = true
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = "Type this sentence exactly:", color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "\"$target\"",
            color = accentColor,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { matchRatio },
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(6.dp)
                .clip(CircleShape),
            color = accentColor,
            trackColor = Color.White.copy(alpha = 0.14f)
        )
        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it
                isMismatch = false
                if (!unlockedFired && normalize(it) == targetNorm) {
                    unlockedFired = true
                    onUnlocked()
                }
            },
            label = { Text("Type here") },
            isError = isMismatch,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { verifyInput() }),
            colors = overlayTextFieldColors(accentColor),
            modifier = Modifier.fillMaxWidth(0.92f)
        )

        if (isMismatch) {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Check spelling and match the prompt", color = Color(0xFFFF6B6B), fontSize = 12.sp)
        }

        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = verifyInput,
            colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
        ) {
            Text("Verify", fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun StepsChallenge(
    targetSteps: Int,
    accentColor: Color,
    onGoBack: () -> Unit,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    var stepsCount by remember { mutableIntStateOf(0) }
    var hasHardwareSensor by remember { mutableStateOf(true) }
    var usingAccelFallback by remember { mutableStateOf(false) }

    DisposableEffect(context, targetSteps) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val hasActivityPerm = DeviceOptimizationHelper.hasActivityRecognitionPermission(context)
        val stepDetector = if (hasActivityPerm) sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) else null
        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        var gravityEstimate = SensorManager.GRAVITY_EARTH
        var waitingForValley = false
        var lastPeakTime = 0L
        var unlockedFired = false

        val recordStep = {
            if (!unlockedFired) {
                stepsCount++
                if (stepsCount >= targetSteps) {
                    unlockedFired = true
                    onUnlocked()
                }
            }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_STEP_DETECTOR) {
                    recordStep()
                } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    val mag = sqrt(x * x + y * y + z * z)
                    gravityEstimate = gravityEstimate * 0.85f + mag * 0.15f
                    val linearDelta = abs(mag - gravityEstimate)
                    val now = System.currentTimeMillis()
                    if (!waitingForValley && linearDelta > 2.4f && now - lastPeakTime > 360L) {
                        lastPeakTime = now
                        waitingForValley = true
                        recordStep()
                    } else if (waitingForValley && linearDelta < 1.1f) {
                        waitingForValley = false
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        val registered = when {
            stepDetector != null -> {
                usingAccelFallback = false
                sensorManager.registerListener(listener, stepDetector, SensorManager.SENSOR_DELAY_FASTEST, 0)
            }
            accelSensor != null -> {
                usingAccelFallback = true
                sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
            }
            else -> {
                hasHardwareSensor = false
                false
            }
        }
        if (!registered && accelSensor != null && stepDetector != null) {
            usingAccelFallback = true
            sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
        } else if (!registered && accelSensor == null) {
            hasHardwareSensor = false
        }

        onDispose { sensorManager.unregisterListener(listener) }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "$stepsCount / $targetSteps steps",
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { (stepsCount.toFloat() / targetSteps.toFloat()).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(8.dp)
                .clip(CircleShape),
            color = accentColor,
            trackColor = Color.White.copy(alpha = 0.15f)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = when {
                !hasHardwareSensor -> "No motion sensor available on device"
                usingAccelFallback -> "Walk $targetSteps steps with your phone to break the loop (motion cadence active)"
                else -> "Get up and walk $targetSteps steps to break the loop"
            },
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(28.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MicroJournalStep(
    appName: String,
    graceMinutes: Int,
    accentColor: Color,
    onGoBack: () -> Unit,
    onConfirmUnlock: (JournalMood?, String, Int) -> Unit
) {
    var duration by remember(graceMinutes) { mutableStateOf(graceMinutes) }
    var selectedMood by remember { mutableStateOf<JournalMood?>(null) }
    var note by remember { mutableStateOf("") }
    val quickReasons = remember {
        listOf("Reply to DM", "Work / Study", "Quick Lookup", "Taking a break", "Just bored")
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Time for $appName", color = Color.White, fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (graceMinutes > 1) {
            Spacer(Modifier.height(12.dp))

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                com.focusforge.domain.analytics.passOptions(graceMinutes).forEach { minutes ->
                    FilterChip(selected = duration == minutes, onClick = { duration = minutes },
                        label = { Text("$minutes min") })
                }
            }
        }
        var expanded by remember { mutableStateOf(false) }
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Hide details" else if (selectedMood == null && note.isBlank())
                "Add a reason (optional)" else "Edit reason", color = accentColor)
        }
        androidx.compose.animation.AnimatedVisibility(visible = expanded) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    JournalMood.entries.forEach { mood ->
                        FilterChip(
                            selected = selectedMood == mood,
                            onClick = { selectedMood = mood.takeUnless { it == selectedMood } },
                            label = { Text(mood.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                var addNote by remember { mutableStateOf(false) }
                if (selectedMood == null) {
                    Text("Optional · Only you can see this.", color = Color.White.copy(alpha = .72f), fontSize = 13.sp)
                }
                TextButton(onClick = { addNote = !addNote }) {
                    Text(if (addNote) "Close note" else if (note.isBlank()) "Add a private note" else "Edit private note",
                        color = accentColor)
                }
                if (addNote) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickReasons.forEach { preset ->
                            AssistChip(onClick = { note = preset }, label = { Text(preset, fontSize = 12.sp) })
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Private note") },
                        singleLine = true,
                        colors = overlayTextFieldColors(accentColor),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GoBackButton(onGoBack)
            Button(
                onClick = { onConfirmUnlock(selectedMood, note, duration) },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
            ) {
                Text("Open · ${duration}m", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun StrictWall(
    onGoBack: () -> Unit,
    goBackLabel: String = "Go Back",
    secondaryLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "This rule has no temporary passes.",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(28.dp))
        GoBackButton(onGoBack = onGoBack, label = goBackLabel)
        if (secondaryLabel != null && onSecondaryAction != null) {
            Spacer(modifier = Modifier.height(10.dp))
            TextButton(
                onClick = onSecondaryAction,
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = 0.85f))
            ) {
                Text(secondaryLabel)
            }
        }
    }
}

@Composable
fun GoBackButton(onGoBack: () -> Unit, label: String = "Go Back") {
    OutlinedButton(
        onClick = onGoBack,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
        border = ButtonDefaults.outlinedButtonBorder(enabled = true)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = label,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun overlayTextFieldColors(accentColor: Color) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = accentColor,
    unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
    focusedLabelColor = accentColor,
    unfocusedLabelColor = Color.White.copy(alpha = 0.55f),
    cursorColor = accentColor
)
