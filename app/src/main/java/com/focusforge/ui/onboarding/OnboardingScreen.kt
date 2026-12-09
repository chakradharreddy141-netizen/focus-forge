package com.focusforge.ui.onboarding

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.focusforge.service.BlockForegroundService
import com.focusforge.service.FocusForgeDeviceAdmin
import com.focusforge.util.DeviceOptimizationHelper

@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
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
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = onFinish,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Skip for now")
                    }
                    Button(
                        onClick = {
                            runCatching {
                                context.startForegroundService(
                                    Intent(context, BlockForegroundService::class.java)
                                )
                            }
                            onFinish()
                        },
                        modifier = Modifier.weight(1.6f)
                    ) {
                        Text(
                            if (hasAccessibility && hasOverlay) "Start FocusForge" else "Continue Anyway",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "Welcome to FocusForge",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Every WallHabit & Regain feature for free. Zero ads, zero subscriptions, zero internet permission.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Restricted settings guidance for Android 13+ sideloaded APKs
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Android 13+ Sideload Tip (If Accessibility Is Greyed Out)",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "1) First tap Enable on Accessibility below and tap FocusForge to trigger the 'Restricted setting' popup (tap OK). 2) Only after that popup appears, tap 'Open App Info' -> 3-dot menu (top-right) -> 'Allow restricted settings'.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(
                            onClick = { DeviceOptimizationHelper.openAppInfoForRestrictedSettings(context) }
                        ) {
                            Text("Open App Info")
                        }
                    }
                }
            }

            item {
                StepCard(
                    stepNumber = 1,
                    icon = Icons.Default.Accessibility,
                    title = "Accessibility Service (Required)",
                    description = "Detects blocked apps, Reels, Shorts, Explore & browser URLs locally.",
                    isDone = hasAccessibility,
                    buttonLabel = if (hasAccessibility) "Enabled" else "Enable",
                    onClick = { DeviceOptimizationHelper.openAccessibilitySettings(context) }
                )
            }

            item {
                StepCard(
                    stepNumber = 2,
                    icon = Icons.Default.Layers,
                    title = "Display Over Other Apps (Required)",
                    description = "Draws the hold-to-unlock or challenge shield on top of distractions.",
                    isDone = hasOverlay,
                    buttonLabel = if (hasOverlay) "Allowed" else "Allow",
                    onClick = { DeviceOptimizationHelper.openOverlaySettings(context) }
                )
            }

            item {
                StepCard(
                    stepNumber = 3,
                    icon = Icons.Default.BarChart,
                    title = "Usage Access",
                    description = "Powers real screen time analytics and per-app daily time budgets.",
                    isDone = hasUsage,
                    buttonLabel = if (hasUsage) "Granted" else "Grant",
                    onClick = { DeviceOptimizationHelper.openUsageAccessSettings(context) }
                )
            }

            item {
                StepCard(
                    stepNumber = 4,
                    icon = Icons.Default.BatteryChargingFull,
                    title = "Battery & Auto-Start",
                    description = "Stops your phone's battery manager from killing FocusForge in the background. On Xiaomi/ColorOS/Vivo, also lock FocusForge in Recent Apps.",
                    isDone = hasBattery,
                    buttonLabel = if (hasBattery) "Unrestricted" else "Whitelist",
                    onClick = { DeviceOptimizationHelper.openBatteryOptimizationDialog(context) },
                    secondaryLabel = "Auto-Start Settings",
                    onSecondaryClick = { DeviceOptimizationHelper.openAutoStartSettings(context) }
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    StepCard(
                        stepNumber = 5,
                        icon = Icons.Default.Notifications,
                        title = "Notifications",
                        description = "Shows the Focus Timer countdown and keeps background protection alive.",
                        isDone = hasNotifications,
                        buttonLabel = if (hasNotifications) "Allowed" else "Allow",
                        onClick = {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    )
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                item {
                    StepCard(
                        stepNumber = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 6 else 5,
                        icon = Icons.Default.DirectionsWalk,
                        title = "Physical Activity / Steps (Optional)",
                        description = "Powers hardware step tracking for Walk-to-Unlock challenges and Personality Development.",
                        isDone = hasActivityRec,
                        buttonLabel = if (hasActivityRec) "Allowed" else "Allow",
                        onClick = {
                            activityRecLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                        }
                    )
                }
            }

            item {
                val adminComponent = ComponentName(context, FocusForgeDeviceAdmin::class.java)
                val stepNum = when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> 7
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> 6
                    else -> 5
                }
                StepCard(
                    stepNumber = stepNum,
                    icon = Icons.Default.AdminPanelSettings,
                    title = "Uninstall Protection (Optional)",
                    description = "Prevents impulsive uninstalling when Strict or Nuclear Mode is active.",
                    isDone = hasDeviceAdmin,
                    buttonLabel = if (hasDeviceAdmin) "Active" else "Enable",
                    onClick = {
                        context.startActivity(
                            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                                putExtra(
                                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                    "Prevents bypassing blocks by uninstalling FocusForge."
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
private fun StepCard(
    stepNumber: Int,
    icon: ImageVector,
    title: String,
    description: String,
    isDone: Boolean,
    buttonLabel: String,
    onClick: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isDone)
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isDone) Icons.Default.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (isDone) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("$stepNumber. $title", fontWeight = FontWeight.SemiBold)
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onClick) {
                    Text(buttonLabel)
                }
                if (secondaryLabel != null && onSecondaryClick != null) {
                    OutlinedButton(onClick = onSecondaryClick) {
                        Text(secondaryLabel)
                    }
                }
            }
        }
    }
}
