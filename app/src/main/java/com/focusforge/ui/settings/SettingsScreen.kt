package com.focusforge.ui.settings

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.focusforge.ui.components.SceneHeader
import com.focusforge.ui.components.tactile
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.PermissionController
import com.focusforge.data.usage.HealthConnectStepSyncManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.BuildConfig
import com.focusforge.service.BlockForegroundService
import com.focusforge.service.FocusForgeDeviceAdmin
import com.focusforge.util.DeviceOptimizationHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: (() -> Unit)? = null,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val s = state.settings

    var a11yGranted by remember { mutableStateOf(DeviceOptimizationHelper.isAccessibilityEnabled(context)) }
    var overlayGranted by remember { mutableStateOf(DeviceOptimizationHelper.canDrawOverlays(context)) }
    var usageGranted by remember { mutableStateOf(DeviceOptimizationHelper.hasUsageStatsPermission(context)) }
    var batteryGranted by remember { mutableStateOf(DeviceOptimizationHelper.isIgnoringBatteryOptimizations(context)) }
    var activityGranted by remember { mutableStateOf(DeviceOptimizationHelper.hasActivityRecognitionPermission(context)) }
    var adminGranted by remember { mutableStateOf(DeviceOptimizationHelper.isDeviceAdminActive(context)) }

    val activityRecLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        activityGranted = granted
        if (granted) {
            runCatching {
                context.startForegroundService(Intent(context, BlockForegroundService::class.java))
            }
        }
    }

    val healthConnectLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) {
        viewModel.refreshHealthConnect()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                a11yGranted = DeviceOptimizationHelper.isAccessibilityEnabled(context)
                overlayGranted = DeviceOptimizationHelper.canDrawOverlays(context)
                usageGranted = DeviceOptimizationHelper.hasUsageStatsPermission(context)
                batteryGranted = DeviceOptimizationHelper.isIgnoringBatteryOptimizations(context)
                activityGranted = DeviceOptimizationHelper.hasActivityRecognitionPermission(context)
                adminGranted = DeviceOptimizationHelper.isDeviceAdminActive(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { viewModel.exportToUri(it) }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importFromUri(it) }
    }

    var section by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }
    val sections = listOf("Blocking access", "Unlocks & bedtime", "Appearance", "Step tracking", "Advanced locks", "Data & setup")
    val descriptions = listOf("Permissions and background reliability", "Pass length, journal and night hours",
        "Theme, colors and wallpaper", "Optional movement and health access",
        "Settings guard and uninstall protection", "Export, import and setup guide")
    androidx.activity.compose.BackHandler(section != null) { section = null }
    Scaffold(
        topBar = {
            if (onBack != null) {
                TopAppBar(
                    title = { Text(section?.let { sections[it] } ?: "Settings", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { if (section != null) section = null else onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        }
    ) { padding ->
        androidx.compose.runtime.key(section) { LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            state.statusMessage?.let { msg ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(msg, modifier = Modifier.weight(1f))
                            TextButton(onClick = { viewModel.clearMessage() }) { Text("OK") }
                        }
                    }
                }
            }

            if (section == null) {
                item {
                    val missing = listOf(a11yGranted, overlayGranted).count { !it }
                    SceneHeader("Protection", when (missing) {
                        0 -> "Blocking permissions granted. Check live status in Protect."
                        1 -> "One blocking permission needed"
                        else -> "Two blocking permissions needed"
                    })
                }
                sections.forEachIndexed { index, title ->
                    item(key = title) {
                        Surface(onClick = { section = index }, shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(listOf(Icons.Default.Shield, Icons.Default.Timer, Icons.Default.Palette,
                                    Icons.Default.DirectionsWalk, Icons.Default.Lock, Icons.Default.Backup)[index],
                                    null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                    Text(title, style = MaterialTheme.typography.titleMedium)
                                    Text(descriptions[index], style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Default.ChevronRight, null)
                            }
                        }
                    }
                }
                item {
                    ListItem(
                        headlineContent = { Text("FocusForge v${BuildConfig.VERSION_NAME}") },
                        supportingContent = { Text("100% Free & Open Source (GPL-3.0) · Zero Internet Permission") },
                        leadingContent = { Icon(Icons.Default.Info, contentDescription = null) }
                    )
                }
            }
            if (section == 0) {
                item {
                    PermissionCard(
                        icon = Icons.Default.Accessibility,
                        title = "Accessibility Service",
                        description = "Detects blocked apps, Reels, Shorts & browser URLs",
                        isGranted = a11yGranted,
                        onClick = { DeviceOptimizationHelper.openAccessibilitySettings(context) }
                    )
                }

                item {
                    PermissionCard(
                        icon = Icons.Default.Layers,
                        title = "Display Over Other Apps",
                        description = "Shows the unlock wall on top of blocked apps",
                        isGranted = overlayGranted,
                        onClick = { DeviceOptimizationHelper.openOverlaySettings(context) }
                    )
                }

                item {
                    PermissionCard(
                        icon = Icons.Default.BarChart,
                        title = "Usage Access",
                        description = "Powers screen time reports & daily app budgets",
                        isGranted = usageGranted,
                        onClick = { DeviceOptimizationHelper.openUsageAccessSettings(context) }
                    )
                }

                item {
                    PermissionCard(
                        icon = Icons.Default.BatteryChargingFull,
                        title = "Battery settings",
                        description = "Prevents aggressive battery managers from killing FocusForge",
                        isGranted = batteryGranted,
                        onClick = { DeviceOptimizationHelper.openBatteryOptimizationDialog(context) }
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { DeviceOptimizationHelper.openAutoStartSettings(context) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Auto-start")
                        }
                        OutlinedButton(
                            onClick = { DeviceOptimizationHelper.openAppInfoForRestrictedSettings(context) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("App info")
                        }
                    }
                }

                item {
                    Card {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Keep protection running", fontWeight = FontWeight.Medium)
                                Text(
                                    "Launch persistent foreground notification for background stability",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(onClick = {
                                context.startForegroundService(Intent(context, BlockForegroundService::class.java))
                            }) { Text("Start") }
                        }
                    }
                }

            }
            if (section == 1) {
                item {
                    Card {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Unlock Pass Duration", fontWeight = FontWeight.Medium)
                            Text(
                                "How long an app stays unlocked after completing a challenge",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(listOf(2, 5, 10, 15, 30)) { mins ->
                                    FilterChip(
                                        selected = s.unlockGraceMinutes == mins,
                                        onClick = { viewModel.setUnlockGraceMinutes(mins) },
                                        label = { Text("${mins}m") }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    ToggleCard(
                        title = "Usage Journal Prompt",
                        subtitle = "Ask \"Why are you opening this?\" before unlocking",
                        checked = s.askJournalOnUnlock,
                        onCheckedChange = { viewModel.setAskJournal(it) }
                    )
                }

                item {
                    ToggleCard(
                        title = "Grayscale Overlay Cue",
                        subtitle = "Desaturates the block screen for a calmer visual pause",
                        checked = s.grayscaleOverlayCue,
                        onCheckedChange = { viewModel.setGrayscaleCue(it) }
                    )
                }

                item { SectionHeader("Bedtime Guardian") }

                item {
                    Card {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Bedtime Wind-Down Blocking", fontWeight = FontWeight.Medium)
                                    Text(
                                        "Active ${"%02d:%02d".format(s.bedtimeStartHour, s.bedtimeStartMinute)} - ${"%02d:%02d".format(s.bedtimeEndHour, s.bedtimeEndMinute)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = s.bedtimeEnabled,
                                    onCheckedChange = { viewModel.setBedtimeEnabled(it) }
                                )
                            }
                            if (s.bedtimeEnabled) {
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item {
                                        AssistChip(
                                            onClick = { viewModel.setBedtimePreset(22, 30, 6, 30) },
                                            label = { Text("22:30 - 06:30") }
                                        )
                                    }
                                    item {
                                        AssistChip(
                                            onClick = { viewModel.setBedtimePreset(23, 0, 7, 0) },
                                            label = { Text("23:00 - 07:00") }
                                        )
                                    }
                                    item {
                                        AssistChip(
                                            onClick = { viewModel.setBedtimePreset(0, 0, 7, 30) },
                                            label = { Text("00:00 - 07:30") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

            }
            if (section == 2) {
                item {
                    val prefs = context.getSharedPreferences("quick-study", 0)
                    var visible by remember { mutableStateOf(prefs.getBoolean("showRank", true)) }
                    ToggleCard("Show ranks and XP", "Hide ranks and promotions without losing points.",
                        visible) { visible = it; prefs.edit().putBoolean("showRank", it).apply() }
                }
                item {
                    Card {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("App Theme", fontWeight = FontWeight.Medium)
                            Text(
                                "Dark mode defaults Pure black background regardless of phone system theme",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(com.focusforge.data.prefs.AppThemeMode.entries) { mode ->
                                    FilterChip(
                                        selected = s.appThemeMode == mode,
                                        onClick = { viewModel.setAppThemeMode(mode) },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    ToggleCard(
                        title = "Pure black background",
                        subtitle = "Use a black background in dark mode",
                        checked = s.amoledDarkMode,
                        onCheckedChange = { viewModel.setAmoledDark(it) }
                    )
                }

                item {
                    ToggleCard(
                        title = "Material You Dynamic Colors",
                        subtitle = "Match accent palette to your phone wallpaper (Android 12+)",
                        checked = s.dynamicColors,
                        onCheckedChange = { viewModel.setDynamicColors(it) }
                    )
                }

                item {
                    ToggleCard(
                        title = "Auto-Update Streak Wallpaper",
                        subtitle = "Automatically refresh lock screen wallpaper on daily check-in",
                        checked = s.autoUpdateWallpaper,
                        onCheckedChange = { viewModel.setAutoUpdateWallpaper(it) }
                    )
                }

            }
            if (section == 3) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    item {
                        PermissionCard(
                            icon = Icons.Default.DirectionsWalk,
                            title = "Physical Activity (Step Tracking)",
                            description = "Enables hardware step counter for Walk challenges & daily step analysis",
                            isGranted = activityGranted,
                            onClick = {
                                if (activityGranted) {
                                    DeviceOptimizationHelper.openAppInfoForRestrictedSettings(context)
                                } else {
                                    activityRecLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                }
                            }
                        )
                    }
                }

                if (state.healthConnectStatus != HealthConnectStepSyncManager.Status.UNAVAILABLE) {
                    item {
                        val needsUpdate = state.healthConnectStatus == HealthConnectStepSyncManager.Status.PROVIDER_UPDATE_REQUIRED
                        PermissionCard(
                            icon = Icons.Default.Sync,
                            title = if (needsUpdate) "Health Connect (Update Required)" else "Health Connect Step Sync",
                            description = "Reads daily total steps on-device to match Google Fit & wearables",
                            isGranted = state.hasHealthConnectSteps,
                            onClick = {
                                if (needsUpdate) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse("market://details?id=com.google.android.apps.healthdata")
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                } else {
                                    healthConnectLauncher.launch(viewModel.healthConnectStepSyncManager.requiredPermissions)
                                }
                            }
                        )
                    }
                }

            }
            if (section == 4) {
                item {
                    val adminComponent = ComponentName(context, FocusForgeDeviceAdmin::class.java)
                    PermissionCard(
                        icon = Icons.Default.AdminPanelSettings,
                        title = "Device Admin (Uninstall Protection)",
                        description = "Blocks impulsive uninstalls while strict mode is active",
                        isGranted = adminGranted,
                        onClick = {
                            context.startActivity(
                                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                                    putExtra(
                                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                        "Prevents bypassing FocusForge via uninstall."
                                    )
                                }
                            )
                        }
                    )
                }

                item {
                    ToggleCard(
                        title = "Protect system settings",
                        subtitle = "Requires a deliberate 45s Hold before accessing Settings force-stop/uninstall while Focus or Nuclear Mode is active",
                        checked = s.antiTamperGuard,
                        onCheckedChange = { viewModel.setAntiTamper(it) }
                    )
                }

                if (s.antiTamperGuard) {
                    item {
                        val remainingMs = (s.strictLockUntilEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
                        val remainingMins = (remainingMs / 60_000L).toInt()
                        Card {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Timed Strict Lockout (Settings Access)", fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (remainingMs > 0L) "Locked for $remainingMins more minute(s)."
                                    else "Optional finite lock blocking FocusForge force-stop/uninstall until the timer expires.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item {
                                        FilterChip(
                                            selected = remainingMs == 0L,
                                            onClick = { viewModel.setStrictLockHours(0) },
                                            enabled = remainingMs == 0L,
                                            label = { Text("Off") }
                                        )
                                    }
                                    items(listOf(1, 4, 8)) { hrs ->
                                        FilterChip(
                                            selected = remainingMs in ((hrs - 1) * 3_600_000L + 1L)..(hrs * 3_600_000L),
                                            onClick = { viewModel.setStrictLockHours(hrs) },
                                            enabled = remainingMs == 0L,
                                            label = { Text("${hrs}h Lock") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

            }
            if (section == 5) {
                item {
                    SectionHeader("Back up settings")
                    Text(
                        text = "Includes rules, sites, streaks, focus plans & settings (excludes private journal & usage history).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { exportLauncher.launch("focusforge-backup.json") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Export")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Import")
                        }
                        IconButton(onClick = {
                            scope.launch {
                                val json = viewModel.getShareableJson()
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "FocusForge Config")
                                    putExtra(Intent.EXTRA_TEXT, json)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share FocusForge Config"))
                            }
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share JSON")
                        }
                    }
                }

                item {
                    OutlinedButton(
                        onClick = { viewModel.reopenOnboarding() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open setup guide")
                    }
                }

            }
        } }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun ToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.tactile(),
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (isGranted)
                MaterialTheme.colorScheme.surfaceVariant
            else
                MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isGranted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.Medium)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.ChevronRight,
                contentDescription = null,
                tint = if (isGranted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
