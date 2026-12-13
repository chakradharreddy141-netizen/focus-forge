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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.focusforge.ui.components.ForgeCard
import com.focusforge.ui.components.ForgeStatusKeycap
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
            Surface(tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onFinish,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("Start with timer")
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
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(46.dp)
                    ) {
                        Text(
                            text = if (hasAccessibility && hasOverlay) "Continue" else "Continue setup",
                            fontWeight = FontWeight.Medium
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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "FocusForge setup",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Offline focus timer, distraction blocker, and usage tracker with zero internet permission. Timer and journal features work without granting system blocking access.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                ForgeCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Android 13 and higher sideload setup",
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "If Accessibility is greyed out after tapping Enable below, open App Info, tap the three-dot menu in the top corner, choose Allow restricted settings, and return here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { DeviceOptimizationHelper.openAppInfoForRestrictedSettings(context) },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Open App Info")
                        }
                    }
                }
            }

            item {
                SetupPermissionCard(
                    icon = Icons.Outlined.AccessibilityNew,
                    title = "Accessibility Service",
                    requirementLabel = "Needed for blocking",
                    description = "Detects blocked apps, Reels, Shorts, and browser URLs locally on this device.",
                    isDone = hasAccessibility,
                    buttonLabel = if (hasAccessibility) "Enabled" else "Enable",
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
            modifier = Modifier.padding(16.dp),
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ForgeStatusKeycap(
                    label = if (isDone) "Ready" else requirementLabel,
                    active = isDone,
                    dotColor = if (isDone) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
