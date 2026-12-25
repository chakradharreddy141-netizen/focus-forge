package com.focusforge.ui.stats

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusforge.domain.analytics.*
import com.focusforge.ui.components.ForgeCard
import com.focusforge.ui.MedalShelf
import com.focusforge.ui.growth
import java.time.LocalTime
import kotlin.math.*

internal enum class Habitat(val title: String, val sky: Long, val glow: Long, val ink: Long) {
    RIDGE("Alpine lake", 0xFF0F3545, 0xFFFFD6A1, 0xFF092C30),
    COAST("Golden bay", 0xFF552D51, 0xFFFFA468, 0xFF301F38),
    MOON("Moon valley", 0xFF0A1138, 0xFF92A6D8, 0xFF09142B)
}

@Composable
internal fun Landscape(scene: Habitat, days: Int, modifier: Modifier, drift: Float = 0f) {
    val light = Color(scene.glow)
    val dark = Color(scene.ink)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val x = .73f * w
        val sun = Offset(x, h * (.30f + .05f * drift))
        drawRect(Brush.verticalGradient(listOf(Color(scene.sky), light, dark), endY = .99f * h))
        if (scene == Habitat.MOON) repeat(54) { i ->
            drawCircle(Color.White.copy(.32f + i % 4 * .13f), 1f + i % 3 * .52f,
                Offset((i * 53 % 107) / 107f * w, (i * 83 % 101) / 220f * h))
        }
        val r = min(h * .105f, w * .085f)
        drawCircle(Brush.radialGradient(listOf(light.copy(.68f),Color.Transparent),sun, r * 3.4f), r * 3.4f, sun)
        drawCircle(if (scene == Habitat.MOON) Color(0xFFEBF8FF) else Color(0xFFFFE6AC),r,sun)
        repeat(4) { z ->
            val path = Path().apply {
                moveTo(0f,h)
                for (i in 0..112) {
                    val t = i / 112f
                    val peaks = if (scene == Habitat.COAST) .02f else .095f
                    val y = .49f + .055f * z + peaks * sin(t * 8f + z * 2.6f) +
                        peaks * .3f * cos(t * 19f + z) - abs(t - .58f) * .24f
                    lineTo(t * w, y * h)
                }
                lineTo(w,h)
                close()
            }
            drawPath(path, lerp(dark,light,.49f - z * .118f))
        }
        drawRect(Brush.verticalGradient(listOf(lerp(dark,light,.42f),dark),startY = .64f*h),
            topLeft = Offset(0f,.64f*h))
        repeat(19) { i ->
            val y = h * (.652f + i * .013f)
            val mid = x + w * .023f * sin(i * 7f + drift * 5f)
            val span = (.015f + .05f * (i % 4) / 4f) * w
            drawLine(light.copy(.58f - i * .025f),Offset(mid-span,y),Offset(mid+span,y),1.8f)
        }
        fun ground(t: Float) = h * (.93f - .24f * (1-t).pow(3) + .02f * sin(t*10f))
        val bank = Path().apply {
            moveTo(0f,h)
            for (i in 0..80) lineTo(i*w/80, ground(i/80f))
            lineTo(w,h)
            close()
        }
        drawPath(bank,dark)
        repeat(days.coerceIn(0,100)) { i ->
            val t = .04f + ((i * 37) % 101) * .0058f
            val y = ground(t) + h * .035f
            val height = h * (.13f + .024f * ((i*7+4)%6)) * (1f-t*.8f)
            val pine = Path().apply {
                moveTo(w*t,y-height)
                for (k in 1..3) {
                    lineTo(w*t+height*(.05f*k+.04f),y-height*(.75f-.25f*k))
                    lineTo(w*t+height*.056f*k,y-height*(.75f-.25f*k))
                }
                for (k in 3 downTo 1) {
                    lineTo(w*t-height*.056f*k,y-height*(.75f-.25f*k))
                    lineTo(w*t-height*(.05f*k+.04f),y-height*(.75f-.25f*k))
                }
                close()
            }
            drawPath(pine,lerp(dark,light, .03f*(i%4)))
        }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, dark), startY = h * .78f))
    }
}

@Composable
internal fun FocusWorld(state: StatsUiState, focus: () -> Unit, habits: () -> Unit, rank: () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("quick-study",0)
    val practice = state.growth()
    val days = maxOf(prefs.getInt("medalDays", 0), practice.all.size)
    LaunchedEffect(days) {
        if (days > prefs.getInt("medalDays", 0)) prefs.edit().putInt("medalDays", days).apply()
    }
    var scene by remember { mutableStateOf(Habitat.entries.firstOrNull {
        it.name == prefs.getString("habitat", null)
    } ?: if (LocalTime.now().hour in 6..17) Habitat.RIDGE else Habitat.MOON) }
    val next = listOf(1,3,7,14,30,60,100).firstOrNull { it > days }
    val drift by rememberInfiniteTransition(label="Water").animateFloat(0f,1f,
        infiniteRepeatable(tween(9000,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="Light")
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(scene.ink))) {
                Box {
                    Crossfade(scene, animationSpec = tween(580), label="Landscape") { landscape ->
                        Landscape(landscape, days, Modifier.fillMaxWidth().height(241.dp), drift)
                    }
                    Text("YOUR WORLD   /   ${days.coerceAtMost(100)} " + if (days == 1) "PINE" else "PINES", Modifier.padding(18.dp),
                        fontSize=11.sp, letterSpacing=1.3.sp, color=Color.White, fontWeight=FontWeight.Bold)
                }
                Column(Modifier.padding(start=18.dp,end=18.dp,bottom=18.dp)) {
                    Text(forestStage(days), color=Color.White, style=MaterialTheme.typography.headlineMedium)
                    Text(if (next == null) "Evergreen reached · $days qualifying days" else
                        if (days == 0) "Focus for 10 minutes, choose to leave a challenge or keep your routine." else "${if (days == 1) "1 day" else "$days days"} earned · ${forestStage(next)} at $next",
                        color=Color(0xFFE2F3EF), style=MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        Habitat.entries.forEach { option ->
                            val chosen = option == scene
                            Surface(onClick = {
                                scene = option
                                prefs.edit().putString("habitat",option.name).apply()
                            }, shape = RoundedCornerShape(20.dp),
                            color = if (chosen) Color.White else Color.White.copy(.12f),
                            contentColor = if (chosen) Color(scene.ink) else Color.White) {
                                Text(option.title, Modifier.padding(horizontal=12.dp,vertical=13.dp), fontSize=12.sp)
                            }
                        }
                    }
                }
            }
        }
        item {
            Text("One pine per day for ten focused minutes, a voluntary exit or keeping your routine.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        item {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick=habits,modifier=Modifier.weight(1f)) { Text("Habits") }
                if (com.focusforge.ui.showRanks()) OutlinedButton(onClick=rank, modifier=Modifier.weight(1f)) { Text("Rank & XP") }
            }
        }
        item { com.focusforge.ui.MonthChapter(state, practice) }
        item { Trail(state, practice.freedom) }
        item { MedalShelf(days,focus) }
        item {
            ForgeCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Personal records",style=MaterialTheme.typography.titleLarge)
                    Text("Longest session   ·   ${state.patterns.longest} min")
                    Text("Best day   ·   ${state.patterns.bestDay} min")
                    Text("Lifetime focus   ·   ${state.totalFocusMinutes} min")
                }
            }
        }
    }
}

@Composable
internal fun PatternCard(patterns: FocusPatterns, protect: () -> Unit) {
    val total = patterns.finished + patterns.abandoned
    if (total == 0 && patterns.windows.none { it.passes + it.resisted > 0 }) return
    var index by remember(patterns.windows) {
        val selected = patterns.suggestion ?: patterns.windows.maxByOrNull { it.passes + it.resisted }
        mutableIntStateOf(patterns.windows.indexOf(selected).coerceAtLeast(0))
    }
    ForgeCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("Last 7 days · including today", style=MaterialTheme.typography.labelLarge, color=MaterialTheme.colorScheme.primary)
            if (total > 0) Text("${patterns.activeDays} of 7 days with focus", style=MaterialTheme.typography.titleLarge)
            if (total > 0) Text("${patterns.finished} of $total sessions saved · ${patterns.abandoned} stopped without saving")
            if (patterns.windows.any { it.passes + it.resisted > 0 }) {
                Text("What happened after a block",fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    patterns.windows.forEachIndexed { i, window ->
                        val count = window.passes + window.resisted
                        val alpha = .08f + .25f * count / patterns.windows.maxOf { it.passes + it.resisted }
                        Surface(onClick={index=i}, modifier=Modifier.weight(1f),shape=RoundedCornerShape(14.dp),
                            color=if(index==i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha),
                            contentColor=if(index==i) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) {
                            Column(Modifier.padding(vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                Text(window.label,fontSize=12.sp)
                                Text("$count",fontWeight=FontWeight.Bold)
                            }
                        }
                    }
                }
                AnimatedContent(index,label="Decisions") { i ->
                    val w=patterns.windows[i]
                    Text("Unlocked · ${w.passes}     Went back · ${w.resisted}")
                }
                patterns.suggestion?.let {
                    Text("You unlocked apps in the ${it.label} window on ${it.distinctDays} days. Try a schedule for those hours.")
                    TextButton(onClick=protect) { Text("Review protection") }
                }
            }
        }
    }
}
