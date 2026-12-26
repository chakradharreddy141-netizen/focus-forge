package com.focusforge.ui.onboarding

import com.focusforge.ui.stamp
import com.focusforge.ui.launchable
import com.focusforge.domain.engine.Profile
import com.focusforge.ui.routine
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.core.content.edit

import android.Manifest
import com.focusforge.ui.components.tactile
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.data.db.BlockRuleDao
import com.focusforge.domain.model.BlockRule
import com.focusforge.domain.model.BlockType
import com.focusforge.domain.model.FeatureTarget
import com.focusforge.service.BlockAccessibilityService
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.focusforge.service.BlockForegroundService
import com.focusforge.service.FocusForgeDeviceAdmin
import com.focusforge.ui.Trigger
import com.focusforge.ui.components.ForgeCard
import com.focusforge.ui.components.ForgeStatusKeycap
import com.focusforge.util.DeviceOptimizationHelper

private enum class Goal(val title: String, val detail: String) {
    TIMER("Just the timer", "Start a session without granting access."),
    REELS("Block Reels", "Keep messages available."),
    SHORTS("Block Shorts", "Keep regular YouTube videos available."),
    YOUTUBE("Block all of YouTube", "Pause the entire Android app."),
    CUSTOM("Choose other distractions", "Pick your apps and websites in Protect.")
}

@HiltViewModel
class SetupViewModel @Inject constructor(private val rules: BlockRuleDao) : ViewModel() {
    suspend fun saveReels(hours: Profile) {
        val app = "com.instagram.android"
        if (rules.getAllRulesOnce().any { it.packageName == app &&
                (it.blockType == BlockType.FULL_APP || FeatureTarget.REELS in it.featureTargets) }) return
        rules.insertRule(BlockRule(packageName = app, appName = "Instagram",
            scheduleStart = hours.start, scheduleEnd = hours.end, daysOfWeek = hours.days,
            blockType = BlockType.FEATURE_ONLY, featureTargets = listOf(FeatureTarget.REELS)))
    }
    suspend fun saveYoutubeRule(shortsOnly: Boolean, hours: Profile) {
        val app = "com.google.android.youtube"
        val type = if (shortsOnly) BlockType.FEATURE_ONLY else BlockType.FULL_APP
        // Never replace an existing rule, including a scheduled or locked one.
        if (rules.getAllRulesOnce().any { it.packageName == app && it.blockType == type }) return
        rules.insertRule(BlockRule(packageName = app, appName = "YouTube", blockType = type,
            scheduleStart = hours.start, scheduleEnd = hours.end, daysOfWeek = hours.days,
            featureTargets = if (shortsOnly) listOf(FeatureTarget.SHORTS) else emptyList()))
    }
}

@Composable
fun OnboardingScreen(onFinish: () -> Unit, setup: SetupViewModel = hiltViewModel()) {
    var trigger by rememberSaveable { mutableStateOf<Trigger?>(null) }
    var choosingMoment by rememberSaveable { mutableStateOf(true) }
    var goal by rememberSaveable { mutableStateOf(Goal.TIMER) }
    var pickedGoal by rememberSaveable { mutableStateOf(false) }
    var reels by rememberSaveable { mutableStateOf(false) }
    var hours by rememberSaveable(trigger) { mutableStateOf(trigger.routine()) }
    val combined = reels && (goal == Goal.SHORTS || goal == Goal.YOUTUBE)
    var permissions by rememberSaveable { mutableStateOf(false) }
    var planning by rememberSaveable { mutableStateOf(false) }
    if (planning) com.focusforge.ui.PlanDialog({ planning = false }, onboarding = true, selected = trigger) {
        planning = false
        if (goal == Goal.TIMER) onFinish() else permissions = true
    }
    var extras by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val connected by BlockAccessibilityService.isRunningFlow.collectAsStateWithLifecycle()
    BackHandler(enabled = !permissions && !choosingMoment && !planning) { choosingMoment = true }
    BackHandler(enabled = permissions && !saving) { permissions = false }
    val context = LocalContext.current
    var youtube by remember { mutableStateOf(context.launchable("com.google.android.youtube")) }
    var instagram by remember { mutableStateOf(context.launchable("com.instagram.android")) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        youtube = context.launchable("com.google.android.youtube")
        instagram = context.launchable("com.instagram.android")
        onPauseOrDispose { }
    }
    val unavailable = (reels && !instagram) || ((goal == Goal.SHORTS || goal == Goal.YOUTUBE) && !youtube)
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasAccessibility by remember { mutableStateOf(DeviceOptimizationHelper.isAccessibilityEnabled(context)) }
    var hasOverlay by remember { mutableStateOf(DeviceOptimizationHelper.canDrawOverlays(context)) }
    var hasUsage by remember { mutableStateOf(DeviceOptimizationHelper.hasUsageStatsPermission(context)) }
    var hasBattery by remember { mutableStateOf(DeviceOptimizationHelper.isIgnoringBatteryOptimizations(context)) }
    var hasNotifications by remember { mutableStateOf(DeviceOptimizationHelper.hasNotificationPermission(context)) }
    var hasActivityRec by remember { mutableStateOf(DeviceOptimizationHelper.hasActivityRecognitionPermission(context)) }
    var hasDeviceAdmin by remember { mutableStateOf(DeviceOptimizationHelper.isDeviceAdminActive(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccessibility = DeviceOptimizationHelper.isAccessibilityEnabled(context)
                hasOverlay = DeviceOptimizationHelper.canDrawOverlays(context)
                hasUsage = DeviceOptimizationHelper.hasUsageStatsPermission(context)
                hasBattery = DeviceOptimizationHelper.isIgnoringBatteryOptimizations(context)
                hasNotifications = DeviceOptimizationHelper.hasNotificationPermission(context)
                hasActivityRec = DeviceOptimizationHelper.hasActivityRecognitionPermission(context)
                hasDeviceAdmin = DeviceOptimizationHelper.isDeviceAdminActive(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifications = granted
    }

    val activityRecLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasActivityRec = granted
        if (granted) {
            runCatching {
                context.startForegroundService(Intent(context, BlockForegroundService::class.java))
            }
        }
    }

    Scaffold(
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                    if (failed) Text("Couldn’t save the rule. Try again.", color = MaterialTheme.colorScheme.error)
                    Button(
                        enabled = !saving && (choosingMoment || pickedGoal),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().tactile().heightIn(min = 54.dp),
                        onClick = {
                            when {
                                choosingMoment -> {
                                    choosingMoment = false
                                    pickedGoal = false
                                    goal = Goal.TIMER
                                    reels = false
                                }
                                !permissions && goal == Goal.TIMER -> planning = true
                                !permissions -> permissions = true
                                else -> {
                                    saving = true
                                    scope.launch {
                                        try {
                                            if (reels) setup.saveReels(hours)
                                            if (goal == Goal.SHORTS || goal == Goal.YOUTUBE) {
                                                setup.saveYoutubeRule(goal == Goal.SHORTS, hours)
                                            }
                                            if (connected) runCatching {
                                                context.startForegroundService(Intent(context, BlockForegroundService::class.java))
                                            }
                                            context.getSharedPreferences("quick-study", 0).edit {
                                                putString("trigger", trigger?.name)
                                                putString("lead", "protect")
                                                putString("planAt/${java.time.LocalDate.now()}",
                                                    com.focusforge.ui.DailyPlan(10, "Anytime", trigger, "protect").stamp().encoded)
                                                putBoolean("openProtection", true)
                                            }
                                            onFinish()
                                        } catch (e: kotlinx.coroutines.CancellationException) {
                                            throw e
                                        } catch (_: Exception) {
                                            failed = true
                                            saving = false
                                        }
                                    }
                                }
                            }
                        }
                    ) {
                        Text(when {
                            choosingMoment -> if (trigger == null) "Skip this step" else "Continue"
                            !permissions && !pickedGoal -> "Choose a starting point"
                            !permissions && goal == Goal.TIMER -> "Set my focus time"
                            !permissions -> "Set up protection"
                            goal == Goal.CUSTOM -> "Choose apps in Protect"
                            unavailable -> "Save for later · app unavailable"
                            hasAccessibility && connected && hasOverlay -> "Save and continue"
                            else -> "Save for later · blocking off"
                        }, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (choosingMoment) {
                item {
                    com.focusforge.ui.components.Daymark(Modifier.size(48.dp))
                    Text("When do you lose track of time?", style = MaterialTheme.typography.headlineLarge,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
                    Text("Pick one moment. You can change it in My plan.",
                        modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Trigger.entries.forEach { option ->
                    item(key = option.name) {
                        val picked = trigger == option
                        Surface(onClick = { trigger = if (picked) null else option },
                            modifier = Modifier.fillMaxWidth().semantics { selected = picked },
                            color = if (picked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp)) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(option.moment, fontWeight = FontWeight.SemiBold)
                                    if (picked) Text(option.action, modifier = Modifier.padding(top = 6.dp),
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                                RadioButton(picked, onClick = null)
                            }
                        }
                    }
                }
                return@LazyColumn
            }
            if (!permissions) {
                item {
                    com.focusforge.ui.components.SceneHeader(when (trigger) {
                        Trigger.NIGHT -> "Before bed"
                        Trigger.WAKE -> "A quieter morning"
                        Trigger.BREAK -> "During breaks"
                        Trigger.STUCK -> "Back to work"
                        null -> "Choose your tools"
                    }, if (trigger == Trigger.NIGHT) "Start with a 22:00 – 07:00 block or set your own hours."
                        else "Pick a distraction to block or start a timer.")
                }
                val order = if (trigger == Trigger.STUCK) Goal.entries.toList() else
                    listOf(Goal.SHORTS, Goal.REELS, Goal.YOUTUBE, Goal.CUSTOM, Goal.TIMER)
                        .sortedBy { if (it == Goal.REELS && !instagram || (it == Goal.SHORTS || it == Goal.YOUTUBE) && !youtube) 1 else 0 }
                order.forEach { choice ->
                    item(key = choice.name) {
                        val chosen = pickedGoal && (if (choice == Goal.REELS) reels else choice == goal)
                        val missing = when (choice) {
                            Goal.REELS -> !instagram
                            Goal.SHORTS, Goal.YOUTUBE -> !youtube
                            else -> false
                        }
                        Surface(onClick = {
                            pickedGoal = true
                            when (choice) {
                                Goal.REELS -> {
                                    reels = !reels
                                    if (goal != Goal.SHORTS && goal != Goal.YOUTUBE) {
                                        goal = if (reels) Goal.REELS else Goal.TIMER
                                        pickedGoal = reels
                                    }
                                }
                                Goal.SHORTS, Goal.YOUTUBE -> {
                                    goal = if (!chosen) choice else if (reels) Goal.REELS else Goal.TIMER
                                    pickedGoal = !chosen || reels
                                }
                                else -> { reels = false; goal = choice }
                            }
                        }, shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth().semantics { selected = chosen },
                            color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(when (choice) {
                                    Goal.TIMER -> Icons.Outlined.Timer
                                    Goal.REELS, Goal.SHORTS -> Icons.Outlined.VideoLibrary
                                    Goal.YOUTUBE -> Icons.Outlined.Block
                                    Goal.CUSTOM -> Icons.Outlined.Tune
                                }, null, modifier = Modifier.size(22.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(choice.title, fontWeight = FontWeight.SemiBold)
                                    Text(if (missing) "App unavailable · save for later" else choice.detail,
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Checkbox(checked = chosen, onCheckedChange = null)
                            }
                        }
                    }
                }
                return@LazyColumn
            }
            item {
                TextButton(onClick = { permissions = false }, enabled = !saving) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Change goal")
                }
                Text(if (combined) "Reels + " + (if (goal == Goal.SHORTS) "Shorts" else "YouTube") else goal.title, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text((if (combined) "Instagram Reels will also be blocked. " else "") + when (goal) {
                    Goal.REELS -> "FocusForge checks Instagram’s visible controls for Reels. Detection depends on the app layout."
                    Goal.SHORTS -> "FocusForge checks the YouTube app’s visible controls for Shorts. Detection depends on its layout. Add browser rules separately in Protect."
                    Goal.YOUTUBE -> "This rule covers the YouTube app. Browser rules are separate."
                    else -> "Choose apps and websites in Protect. You can set different hours for each."
                }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (goal != Goal.CUSTOM) item {
                if (unavailable) Text("A selected app isn’t available on this phone. You can save the rule, then test it after installing the app.",
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                Text("When should it work?", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (listOf(trigger.routine(), Profile.ALWAYS, Profile.SLEEP, Profile.WORK, Profile.MORNING)
                        .distinct()).forEach { option ->
                        FilterChip(hours == option, { hours = option }, { Text(option.label) })
                    }
                }
                Text(if (hours == Profile.ALWAYS) "All day, every day" else hours.description,
                    color = MaterialTheme.colorScheme.primary)
                Text(if (goal == Goal.YOUTUBE) "A hold challenge lets you take a temporary pass."
                     else "Blocked feeds go back automatically. Choose a challenge instead in Protect.",
                    style = MaterialTheme.typography.bodySmall)
            }
            item {
                SetupPermissionCard(
                    icon = Icons.Outlined.AccessibilityNew,
                    title = "Accessibility Service",
                    requirementLabel = "Needed for blocking",
                    description = "Reads on-screen app controls and browser addresses to match your rules locally. Nothing is sent online.",
                    isDone = hasAccessibility && connected,
                    buttonLabel = if (connected && hasAccessibility) "Enabled" else if (hasAccessibility) "Reconnect" else "Enable",
                    onClick = { DeviceOptimizationHelper.openAccessibilitySettings(context) }
                )
            }

            item {
                SetupPermissionCard(
                    icon = Icons.Outlined.Layers,
                    title = "Display over other apps",
                    requirementLabel = "Needed for shields",
                    description = "Displays the pause or unlock challenge overlay over blocked apps.",
                    isDone = hasOverlay,
                    buttonLabel = if (hasOverlay) "Allowed" else "Allow",
                    onClick = { DeviceOptimizationHelper.openOverlaySettings(context) }
                )
            }

            if (!hasAccessibility && Build.VERSION.SDK_INT >= 33) {
                item {
                    TextButton(onClick = { DeviceOptimizationHelper.openAppInfoForRestrictedSettings(context) }) {
                        Text("Accessibility greyed out? Open App info")
                    }
                    Text("In the three-dot menu, look for Allow restricted settings, then return here.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                TextButton(onClick = { extras = !extras }) {
                    Text(if (extras) "Hide optional permissions" else "Show optional permissions")
                }
            }
            if (!extras) return@LazyColumn

            item {
                SetupPermissionCard(
                    icon = Icons.Outlined.BarChart,
                    title = "Usage access",
                    requirementLabel = "Needed for screen time",
                    description = "Reads local app usage events for daily budgets and weekly charts.",
                    isDone = hasUsage,
                    buttonLabel = if (hasUsage) "Granted" else "Grant",
                    onClick = { DeviceOptimizationHelper.openUsageAccessSettings(context) }
                )
            }

            item {
                SetupPermissionCard(
                    icon = Icons.Outlined.BatteryChargingFull,
                    title = "Battery optimization exemption",
                    requirementLabel = "Recommended",
                    description = "Keeps the accessibility blocker and focus timer reliable in the background.",
                    isDone = hasBattery,
                    buttonLabel = if (hasBattery) "Unrestricted" else "Allow",
                    onClick = { DeviceOptimizationHelper.openBatteryOptimizationDialog(context) },
                    secondaryLabel = "Auto-Start settings",
                    onSecondaryClick = { DeviceOptimizationHelper.openAutoStartSettings(context) }
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    SetupPermissionCard(
                        icon = Icons.Outlined.Notifications,
                        title = "Notifications",
                        requirementLabel = "Optional",
                        description = "Shows active timer controls in the notification shade.",
                        isDone = hasNotifications,
                        buttonLabel = if (hasNotifications) "Allowed" else "Allow",
                        onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    )
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                item {
                    SetupPermissionCard(
                        icon = Icons.Outlined.DirectionsWalk,
                        title = "Physical activity",
                        requirementLabel = "Optional",
                        description = "Enables hardware step counting for walk challenges.",
                        isDone = hasActivityRec,
                        buttonLabel = if (hasActivityRec) "Allowed" else "Allow",
                        onClick = { activityRecLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }
                    )
                }
            }

            item {
                val adminComponent = ComponentName(context, FocusForgeDeviceAdmin::class.java)
                SetupPermissionCard(
                    icon = Icons.Outlined.AdminPanelSettings,
                    title = "Device Admin protection",
                    requirementLabel = "Optional",
                    description = "Prevents impulsive uninstallation while strict mode is active.",
                    isDone = hasDeviceAdmin,
                    buttonLabel = if (hasDeviceAdmin) "Active" else "Enable",
                    onClick = {
                        context.startActivity(
                            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                                putExtra(
                                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                    "Prevents bypassing FocusForge via uninstallation during active blocks."
                                )
                            }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun SetupPermissionCard(
    icon: ImageVector,
    title: String,
    requirementLabel: String,
    description: String,
    isDone: Boolean,
    buttonLabel: String,
    onClick: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null
) {
    ForgeCard(
        containerColor = if (isDone) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isDone) Icons.Outlined.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (isDone) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Medium)
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ForgeStatusKeycap(
                    label = if (isDone) "Ready" else requirementLabel,
                    active = isDone,
                    dotColor = if (isDone) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (secondaryLabel != null && onSecondaryClick != null) {
                        OutlinedButton(
                            onClick = onSecondaryClick,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(secondaryLabel)
                        }
                    }
                    if (isDone) {
                        OutlinedButton(
                            onClick = onClick,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(buttonLabel)
                        }
                    } else {
                        Button(
                            onClick = onClick,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(buttonLabel)
                        }
                    }
                }
            }
        }
    }
}
