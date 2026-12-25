package com.focusforge.ui.stats

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focusforge.domain.analytics.focusTrail
import com.focusforge.ui.dailyPlan
import java.time.format.DateTimeFormatter

@Composable
internal fun Trail(state: StatsUiState, freedom: Set<java.time.LocalDate>) {
    val days = remember(state.today, state.focusHistory) {
        focusTrail(state.today, state.focusHistory).entries.toList()
    }
    val goal = LocalContext.current.dailyPlan().goal
    val format = DateTimeFormatter.ofPattern("MMM d")
    var picked by remember(state.today) { mutableIntStateOf(3) }
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Your last 28 days", style = MaterialTheme.typography.titleLarge)
        Text("${days.sumOf { it.value }} min focused  ·  Freedom  ${days.count { it.key in freedom }}/28")
        days.chunked(7).forEachIndexed { index, week ->
            Surface(onClick = { picked = index }, shape = MaterialTheme.shapes.medium,
                color = if (picked == index) colors.primaryContainer else colors.surface) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(week.first().key.format(format), Modifier.width(65.dp))
                    week.forEach { day ->
                        val fill = (day.value.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
                        Surface(Modifier.weight(1f).height(20.dp), shape = MaterialTheme.shapes.extraSmall,
                            color = if (day.key in freedom) colors.tertiary else if (fill == 0f) colors.onSurface.copy(.1f) else colors.primary.copy(.3f + fill * .7f)) {}
                    }
                }
            }
        }
        val week = days.chunked(7)[picked]
        Text("${week.first().key.format(format)} – ${week.last().key.format(format)} · ${week.sumOf { it.value }} min")
        Text("A second color marks freedom days. Tap a week for focused minutes.",
            style = MaterialTheme.typography.bodySmall)
    }
}
