package com.focusforge.ui.settings

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.outlined.*
import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.core.content.edit
import android.os.Build
import com.focusforge.ui.components.SceneHeader
import com.focusforge.ui.components.tactile
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.PermissionController
import com.focusforge.data.usage.HealthConnectStepSyncManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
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
    val sections = listOf("Blocking access", "Passes & night lock", "Appearance", "Step tracking", "Advanced locks", "Data & setup")
    val granted = listOf(a11yGranted, overlayGranted).count { it }
    val descriptions = listOf(
        if (granted == 2) "Both permissions granted" else "$granted of 2 permissions granted",
        "${s.unlockGraceMinutes} min passes · " + if (s.bedtimeEnabled) "extra lock on" else "extra lock off",
        s.appThemeMode.name.lowercase().replaceFirstChar { it.uppercase() } + " · colors and wallpaper",
        "Optional movement and health access",
        if (s.antiTamperGuard) "Settings guard on" else "Settings and uninstall protection",
        "Personal backup and configuration")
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
        androidx.compose.runtime.key(section) {
            val colors = MaterialTheme.colorScheme
            val enter = remember { Animatable(0f) }
            LaunchedEffect(Unit) { enter.animateTo(1f, tween(245)) }
            LazyColumn(
            modifier = Modifier
                .graphicsLayer {
                    translationX = 16.dp.toPx() * (1f - enter.value) * if (section == null) -1 else 1
                    alpha = .55f + .45f * enter.value
                }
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
                val icons = listOf(Icons.Outlined.Shield, Icons.Outlined.Bedtime, Icons.Outlined.Palette,
                    Icons.AutoMirrored.Filled.DirectionsWalk, Icons.Outlined.Lock, Icons.Outlined.Inventory2)
                val accents = listOf(colors.primary, colors.tertiary, colors.secondary)
                listOf("Protection", "Personal", "Privacy & data").forEachIndexed { group, name ->
                    item(key = name) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(name, fontFamily = FontFamily.Serif, fontSize = 23.sp,
                                lineHeight = 27.sp, modifier = Modifier.padding(top = 6.dp, start = 3.dp))
                            Surface(color = colors.surfaceContainer, shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)) {
                                Column {
                                    repeat(2) { offset ->
                                        val index = 2 * group + offset
                                        val accent = accents[group]
                                        if (offset != 0) HorizontalDivider(Modifier.padding(start = 64.dp),
                                            color = colors.outline.copy(alpha = .18f))
                                        Row(Modifier.fillMaxWidth().tactile().clickable { section = index }
                                            .padding(horizontal = 15.dp, vertical = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                                            Box(Modifier.size(36.dp).background(accent.copy(.11f),
                                                androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                                                Icon(icons[index], null, Modifier.size(20.dp), tint = accent)
                                            }
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(sections[index], style = MaterialTheme.typography.titleMedium)
                                                Text(descriptions[index], style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.onSurfaceVariant)
                                            }
                                            Icon(Icons.Default.ChevronRight, null, tint = colors.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item { Text("FocusForge ${BuildConfig.VERSION_NAME}  ·  Offline  ·  GPL 3.0",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
                            Text("Default pass length", fontWeight = FontWeight.Medium)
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
                    val quick = context.getSharedPreferences("quick-study", 0)
                    var extra by remember { mutableStateOf(quick.getBoolean("extraHold", false)) }
                    ToggleCard("Slow repeated opens", "After two passes in 30 minutes, add 3 seconds per repeat to hold challenges, up to 9 extra seconds.", extra) {
                        extra = it
                        quick.edit { putBoolean("extraHold", extra) }
                    }
                }
                item {
                    ToggleCard(
                        title = "Optional unlock journal",
                        subtitle = "Offer a private reason or note after the challenge",
                        checked = s.askJournalOnUnlock,
                        onCheckedChange = { viewModel.setAskJournal(it) }
                    )
                }

                item {
                    ToggleCard(
                        title = "Mute block screen colors",
                        subtitle = "Desaturates the block screen for a calmer visual pause",
                        checked = s.grayscaleOverlayCue,
                        onCheckedChange = { viewModel.setGrayscaleCue(it) }
                    )
                }

                item { SectionHeader("Extra night lock")
                    Text("Adds a 15-second hold for apps with whole-app blocks or daily limits. Manage Shorts, Reels and regular hours in Protect → Edit hours.",
                        style = MaterialTheme.typography.bodyMedium) }

                item {
                    Card {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Extra hold at night", fontWeight = FontWeight.Medium)
                                    Text(
                                        if (!s.bedtimeEnabled) "Off" else "Scheduled ${"%02d:%02d".format(s.bedtimeStartHour, s.bedtimeStartMinute)} - ${"%02d:%02d".format(s.bedtimeEndHour, s.bedtimeEndMinute)}",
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
                    ToggleCard("Show game elements", "Hide the forest, ranks and promotions without losing progress.",
                        visible) { visible = it; prefs.edit { putBoolean("showRank", visible) } }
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
                            icon = Icons.AutoMirrored.Filled.DirectionsWalk,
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
                item { ArchiveControls(viewModel) }
                item {
                    SectionHeader("Unencrypted settings file")
                    Text(
                        text = "For sharing rules, sites and settings only. Your personal history and XP stay out of the JSON file.",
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
    Row(Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(.2f))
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
