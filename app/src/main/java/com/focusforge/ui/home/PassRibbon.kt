package com.focusforge.ui.home

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.focusforge.domain.model.BlockRule
import com.focusforge.ui.components.tactile
import kotlinx.coroutines.delay

internal fun passName(key: String, rules: List<BlockRule>): String {
    val parts = key.split(":", limit = 3)
    val target = parts.getOrNull(1) ?: return "Temporary access"
    if (parts.first() == "site") return key.substringAfter(':')
    val app = rules.firstOrNull { it.packageName == target }?.appName ?: target
    val feature = parts.getOrNull(2)?.replace('_', ' ')?.lowercase()
    return if (feature == null) app else "$app · $feature"
}

@Composable
internal fun ActivePasses(vm: HomeViewModel, rules: List<BlockRule>) {
    var passes by remember { mutableStateOf(vm.activePasses()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var ended by remember { mutableStateOf<String?>(null) }
    fun refresh() {
        now = System.currentTimeMillis()
        passes = vm.activePasses()
    }
    LifecycleResumeEffect(Unit) {
        refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(passes.isEmpty()) {
        while (passes.isNotEmpty()) {
            delay(500)
            refresh()
        }
    }
    LaunchedEffect(ended) {
        if (ended != null) { delay(2200); ended = null }
    }
    val colors = MaterialTheme.colorScheme
    AnimatedVisibility(passes.isNotEmpty() || ended != null,
        enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)
            .clip(RoundedCornerShape(18.dp)).background(colors.primaryContainer)
            .heightIn(max = 176.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp)) {
            for (pass in passes) {
                val label = passName(pass.key, rules)
                val remaining = ((pass.expiresAt - now + 999) / 1000).coerceAtLeast(0)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 6.dp)) {
                        Text(label, fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)
                        Text("Pass · %d:%02d left".format(remaining / 60, remaining % 60),
                            color = colors.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
                    }
                    Button({
                        if (vm.endPass(pass)) ended = "$label pass ended"
                        refresh()
                    }, Modifier.tactile().heightIn(min = 46.dp)) { Text("End now") }
                }
            }
            ended?.let { Text(it, Modifier.padding(vertical = 10.dp), color = colors.onPrimaryContainer) }
        }
    }
}
