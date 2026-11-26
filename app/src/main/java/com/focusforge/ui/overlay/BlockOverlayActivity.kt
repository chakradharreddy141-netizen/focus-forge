package com.focusforge.ui.overlay

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.focusforge.data.db.JournalEntryDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.domain.engine.UnlockSessionManager
import com.focusforge.domain.model.JournalEntry
import com.focusforge.domain.model.JournalMood
import com.focusforge.domain.model.UnlockChallenge
import com.focusforge.service.BlockAccessibilityService
import com.focusforge.ui.theme.FocusForgeTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.sqrt

/**
 * Full-screen distraction shield shown when a blocked app, feature, or URL is detected.
 * Supports 5 challenge types (Hold, Math, Type, Steps, None), an optional App Usage Journal
 * prompt before granting a timed pass, grayscale visual cueing, and clean Home/Back exit.
 */
@AndroidEntryPoint
class BlockOverlayActivity : ComponentActivity() {

    @Inject lateinit var unlockSessionManager: UnlockSessionManager
    @Inject lateinit var journalEntryDao: JournalEntryDao
    @Inject lateinit var preferences: FocusForgePreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pkgName = intent.getStringExtra("package_name") ?: ""
        val appName = intent.getStringExtra("app_name") ?: "this app"
        val challengeType = intent.getStringExtra("challenge_type")
            ?.let { runCatching { UnlockChallenge.valueOf(it) }.getOrNull() }
            ?: UnlockChallenge.HOLD
        val holdDuration = intent.getIntExtra("hold_duration", 5)
        val featureBlocked = intent.getStringExtra("feature_blocked")
        val blockedSite = intent.getStringExtra("blocked_site")
        val isNuclear = intent.getBooleanExtra("is_nuclear", false)
        val isStrict = intent.getBooleanExtra("is_strict", false)
        val isBedtime = intent.getBooleanExtra("is_bedtime", false)
        val isFocusLock = intent.getBooleanExtra("is_focus_lock", false)
        val customReason = intent.getStringExtra("custom_reason")
        val grayscaleCue = intent.getBooleanExtra("grayscale_cue", true)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                exitSafely(pkgName, featureBlocked, isNuclear)
            }
        })

        lifecycleScope.launch {
            val settings = preferences.getSnapshot()
            setContent {
                FocusForgeTheme(amoledDark = true, dynamicColor = false) {
                    BlockOverlayScreen(
                        appName = appName,
                        challengeType = challengeType,
                        holdDurationSec = holdDuration,
                        featureBlocked = featureBlocked,
                        blockedSite = blockedSite,
                        isNuclear = isNuclear,
                        isStrict = isStrict,
                        isBedtime = isBedtime,
                        isFocusLock = isFocusLock,
                        customReason = customReason,
                        grayscaleCue = grayscaleCue,
                        askJournalOnUnlock = settings.askJournalOnUnlock,
                        graceMinutes = settings.unlockGraceMinutes,
                        onGoBack = { exitSafely(pkgName, featureBlocked, isNuclear) },
                        onCompleteUnlock = { mood, reason ->
                            lifecycleScope.launch {
                                if (mood != null) {
                                    journalEntryDao.insertEntry(
                                        JournalEntry(
                                            packageName = pkgName,
                                            reason = reason.ifBlank { "Mindful unlock ($appName)" },
                                            mood = mood
                                        )
                                    )
                                }
                                when {
                                    blockedSite != null ->
                                        unlockSessionManager.grantSitePass(blockedSite, settings.unlockGraceMinutes)
                                    featureBlocked != null ->
                                        unlockSessionManager.grantFeaturePass(pkgName, featureBlocked, settings.unlockGraceMinutes)
                                    else ->
                                        unlockSessionManager.grantAppPass(pkgName, settings.unlockGraceMinutes)
                                }
                                finish()
                            }
                        }
                    )
                }
            }
        }
    }

    private fun exitSafely(pkgName: String, featureBlocked: String?, isNuclear: Boolean) {
        if (featureBlocked != null && !isNuclear) {
            // Suppress briefly so the overlay closes BEFORE sending Back to the app underneath
            unlockSessionManager.suppressBriefly(pkgName, 1600L)
            finish()
            BlockAccessibilityService.requestDelayedBack(280L)
        } else {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(homeIntent)
            finish()
        }
    }
}

@Composable
fun BlockOverlayScreen(
    appName: String,
    challengeType: UnlockChallenge,
    holdDurationSec: Int,
    featureBlocked: String?,
    blockedSite: String?,
    isNuclear: Boolean,
    isStrict: Boolean,
    isBedtime: Boolean,
    isFocusLock: Boolean,
    customReason: String?,
    grayscaleCue: Boolean,
    askJournalOnUnlock: Boolean,
    graceMinutes: Int,
    onGoBack: () -> Unit,
    onCompleteUnlock: (JournalMood?, String) -> Unit
) {
    var challengeSolved by remember { mutableStateOf(false) }

    val gradientColors = when {
        isNuclear -> listOf(Color(0xFF1A0000), Color(0xFF3A0505), Color(0xFF120000))
        isFocusLock -> listOf(Color(0xFF0A141E), Color(0xFF112233), Color(0xFF070C12))
        grayscaleCue || isBedtime -> listOf(Color(0xFF0A0A0A), Color(0xFF161616), Color(0xFF0C0C0C))
        else -> listOf(Color(0xFF0D0D0D), Color(0xFF1A1A2E), Color(0xFF16213E))
    }

    val accentColor = when {
        isNuclear -> Color(0xFFFF5252)
        isFocusLock -> Color(0xFF64FFDA)
        grayscaleCue || isBedtime -> Color(0xFFD0D5DD)
        else -> Color(0xFF64FFDA)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradientColors)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp)
        ) {
            Icon(
                imageVector = when {
                    isNuclear -> Icons.Default.Warning
                    isFocusLock -> Icons.Default.Timer
                    isBedtime -> Icons.Default.Bedtime
                    else -> Icons.Default.Lock
                },
                contentDescription = "Blocked",
                tint = accentColor,
                modifier = Modifier.size(60.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            val headline = when {
                isNuclear -> "NUCLEAR MODE"
                isFocusLock -> "FOCUS SESSION ACTIVE"
                isBedtime -> "BEDTIME GUARDIAN"
                isStrict -> "STRICT BLOCK"
                else -> "Pause & Breathe"
            }

            Text(
                text = headline,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            val subtitle = customReason ?: when {
                blockedSite != null -> "Access to \"$blockedSite\" is blocked."
                featureBlocked != null -> "${featureBlocked.lowercase().replaceFirstChar { it.uppercase() }} in $appName is blocked."
                else -> "You chose to protect your time from $appName."
            }

            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(36.dp))

            if (challengeSolved && askJournalOnUnlock) {
                MicroJournalStep(
                    appName = appName,
                    graceMinutes = graceMinutes,
                    accentColor = accentColor,
                    onGoBack = onGoBack,
                    onConfirmUnlock = { mood, note -> onCompleteUnlock(mood, note) }
                )
            } else {
                val finishUnlock = {
                    if (askJournalOnUnlock) {
                        challengeSolved = true
                    } else {
                        onCompleteUnlock(null, "")
                    }
                }

                if (isNuclear || isFocusLock || isStrict || challengeType == UnlockChallenge.NONE) {
                    StrictWall(onGoBack = onGoBack)
                } else {
                    when (challengeType) {
                        UnlockChallenge.HOLD -> HoldToUnlock(
                            durationSec = holdDurationSec,
                            accentColor = accentColor,
                            onGoBack = onGoBack,
                            onUnlocked = finishUnlock
                        )
                        UnlockChallenge.MATH -> MathChallenge(
                            accentColor = accentColor,
                            onGoBack = onGoBack,
                            onUnlocked = finishUnlock
                        )
                        UnlockChallenge.TYPE_SENTENCE -> TypeChallenge(
                            accentColor = accentColor,
                            onGoBack = onGoBack,
                            onUnlocked = finishUnlock
                        )
                        UnlockChallenge.STEPS -> StepsChallenge(
                            targetSteps = 15,
                            accentColor = accentColor,
                            onGoBack = onGoBack,
                            onUnlocked = finishUnlock
                        )
                        UnlockChallenge.NONE -> StrictWall(onGoBack = onGoBack)
                    }
                }
            }
        }
    }
}

@Composable
fun HoldToUnlock(
    durationSec: Int,
    accentColor: Color,
    onGoBack: () -> Unit,
    onUnlocked: () -> Unit
) {
    var isHolding by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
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

    LaunchedEffect(isHolding) {
        if (isHolding) {
            val stepMs = 50L
            val totalSteps = (durationSec.coerceAtLeast(1) * 1000L) / stepMs
            for (i in 1..totalSteps) {
                delay(stepMs)
                if (!isHolding) break
                progress = i.toFloat() / totalSteps.toFloat()
            }
            if (isHolding && progress >= 0.99f) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onUnlocked()
            }
        } else {
            progress = 0f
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
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            isHolding = true
                            tryAwaitRelease()
                            isHolding = false
                        }
                    )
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
        GoBackButton(onGoBack)
    }
}

@Composable
fun MathChallenge(
    accentColor: Color,
    onGoBack: () -> Unit,
    onUnlocked: () -> Unit
) {
    val a = remember { (12..48).random() }
    val b = remember { (11..39).random() }
    val c = remember { (3..19).random() }
    val answer = remember { a + b + c }
    var input by remember { mutableStateOf("") }
    var isWrong by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Solve to unlock:",
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "$a + $b + $c = ?",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold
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
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = overlayTextFieldColors(accentColor),
            modifier = Modifier.width(200.dp)
        )

        if (isWrong) {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Not quite — try again", color = Color(0xFFFF6B6B), fontSize = 12.sp)
        }

        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = {
                if (input.toIntOrNull() == answer) onUnlocked()
                else {
                    isWrong = true
                    input = ""
                }
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = accentColor,
                contentColor = Color.Black
            )
        ) {
            Text("Verify", fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(28.dp))
        GoBackButton(onGoBack)
    }
}

@Composable
fun TypeChallenge(
    accentColor: Color,
    onGoBack: () -> Unit,
    onUnlocked: () -> Unit
) {
    val sentences = remember {
        listOf(
            "I am choosing to be present",
            "This urge will pass shortly",
            "My attention is worth protecting",
            "I am opening this intentionally",
            "Real life is happening now"
        )
    }
    val target = remember { sentences.random() }
    var input by remember { mutableStateOf("") }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Type this sentence exactly:",
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "\"$target\"",
            color = accentColor,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it
                if (it.trim().equals(target, ignoreCase = true)) onUnlocked()
            },
            label = { Text("Type here") },
            singleLine = true,
            colors = overlayTextFieldColors(accentColor),
            modifier = Modifier.fillMaxWidth(0.9f)
        )

        Spacer(modifier = Modifier.height(28.dp))
        GoBackButton(onGoBack)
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

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val stepDetector = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        var lastPeakTime = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_STEP_DETECTOR) {
                    stepsCount++
                } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    val magnitude = sqrt(x * x + y * y + z * z)
                    val now = System.currentTimeMillis()
                    if (magnitude > 12.6f && now - lastPeakTime > 380L) {
                        lastPeakTime = now
                        stepsCount++
                    }
                }
                if (stepsCount >= targetSteps) {
                    onUnlocked()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        val activeSensor = stepDetector ?: accelSensor
        if (activeSensor != null) {
            sensorManager.registerListener(listener, activeSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            hasHardwareSensor = false
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = Icons.Default.DirectionsWalk,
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
            text = if (hasHardwareSensor) "Get up and walk $targetSteps steps to break the loop"
            else "No motion sensor available on device",
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(28.dp))
        GoBackButton(onGoBack)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MicroJournalStep(
    appName: String,
    graceMinutes: Int,
    accentColor: Color,
    onGoBack: () -> Unit,
    onConfirmUnlock: (JournalMood, String) -> Unit
) {
    var selectedMood by remember { mutableStateOf(JournalMood.HABIT) }
    var note by remember { mutableStateOf("") }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "Quick check-in: Why open $appName?",
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            JournalMood.entries.forEach { mood ->
                FilterChip(
                    selected = selectedMood == mood,
                    onClick = { selectedMood = mood },
                    label = {
                        Text(mood.name.lowercase().replaceFirstChar { it.uppercase() })
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Optional note (e.g. reply to friend)") },
            singleLine = true,
            colors = overlayTextFieldColors(accentColor),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GoBackButton(onGoBack)
            Button(
                onClick = { onConfirmUnlock(selectedMood, note) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color.Black
                )
            ) {
                Text("Unlock (${graceMinutes}m)", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun StrictWall(onGoBack: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "No bypasses available.\nProtect the promise you made to yourself.",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(28.dp))
        GoBackButton(onGoBack)
    }
}

@Composable
fun GoBackButton(onGoBack: () -> Unit) {
    OutlinedButton(
        onClick = onGoBack,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
        border = ButtonDefaults.outlinedButtonBorder(enabled = true)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Go back",
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Go Back", fontWeight = FontWeight.Medium)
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
