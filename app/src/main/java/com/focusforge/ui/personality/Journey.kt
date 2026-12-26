package com.focusforge.ui.personality

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import com.focusforge.domain.analytics.*
import kotlinx.coroutines.launch
import kotlin.math.*

private data class Vista(val name: String, val sky: Color, val horizon: Color, val land: Color)
private val vistas = listOf(
    Vista("First light", Color(0xFF392D53), Color(0xFFFFB379), Color(0xFF201C35)),
    Vista("Roots", Color(0xFF122F3C), Color(0xFFE8D884), Color(0xFF062A2A)),
    Vista("Grove", Color(0xFF12464A), Color(0xFFBDECD6), Color(0xFF092B2B)),
    Vista("Canopy", Color(0xFF462649), Color(0xFFF79989), Color(0xFF281A35)),
    Vista("Summit", Color(0xFF182B54), Color(0xFFA4DFFC), Color(0xFF0C1835)),
    Vista("Aurora", Color(0xFF160E38), Color(0xFF6192C7), Color(0xFF0C1431))
)

@Composable
private fun MountainSky(chapter: Int, offsetFraction: () -> Float, drift: androidx.compose.runtime.State<Float>, modifier: Modifier) {
    val v = vistas[chapter]
    Canvas(modifier) {
        val phase = drift.value
        val offset = offsetFraction()
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(v.sky, v.horizon, v.land), endY = h * 1.1f))
        val sun = Offset(w * (.75f + offset * .06f), h * (.35f + .032f * phase))
        val r = min(w, h) * .106f
        if (chapter == 5) {
            repeat(86) { i ->
                val t = i / 85f
                val y = h * (.20f + .14f * sin(7*t + phase * 2))
                drawLine(Brush.verticalGradient(listOf(Color.Transparent, Color(0x887DF9D6), Color.Transparent),
                    startY = y - .28f*h, endY = y + .22f*h),
                    Offset(t*w, y - .28f*h), Offset(t*w - .13f*w, y + .22f*h), w/74)
            }
        }
        repeat(36) { i ->
            drawCircle(Color.White.copy(.24f + .22f * sin(phase*4 + i)), .9.dp.toPx(),
                Offset(((i*43+26)%89)/89f*w, (i*41%79)/180f*h))
        }
        drawCircle(Brush.radialGradient(listOf(v.horizon,Color.Transparent),sun,r*2.3f), r*2.3f,sun)
        drawCircle(if (chapter >= 4) Color.White else Color(0xFFFFE8B2),r,sun)
        repeat(3) { i -> drawCircle(Color.White.copy(.24f - i * .053f), r*(1.2f+i*.35f),sun,style=Stroke(.7.dp.toPx())) }
        repeat(5) { z ->
            val path = Path()
            val layer = lerp(v.horizon,v.land,.36f+z*.152f)
            fun elevation(t: Float): Float {
                val x = t + offset * (.04f + z * .021f)
                val rough = if (chapter == 4) .14f else .071f
                return h*(.49f + z*.069f + rough*sin(x*7 + z*1.9f + chapter) +
                    .023f*cos(x*18 + z) + .009f*sin(x*48f + chapter) - abs(x-.55f)*.18f)
            }
            path.moveTo(0f,h)
            for (k in 0..140) path.lineTo(k/140f*w,elevation(k/140f))
            path.lineTo(w,h)
            path.close()
            drawPath(path,layer)
            if (z in 2..3 && chapter in 1..3) {
                repeat(72) { i ->
                    val x = w*i/71f
                    val y = elevation(i/71f)+4
                    val height = h*(.035f + (i*37%23)*.003f)*(if (z == 3) 1.4f else .7f)
                    drawPath(Path().apply {
                        moveTo(x,y-height)
                        lineTo(x-height*.22f,y); lineTo(x+height*.22f,y); close()
                    },layer)
                }
            }
        }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent,v.land),startY=h*.57f))
    }
}

@Composable
internal fun Journey(progress: RankProgress) {
    val group = progress.currentRank.group.ordinal
    val pager = rememberPagerState(initialPage = group) { vistas.size }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val drift = rememberInfiniteTransition(label = "Dawn").animateFloat(0f, 1f,
        infiniteRepeatable(tween(12000), RepeatMode.Reverse), label = "Sun")
    val page = pager.currentPage
    val chapters = RankSystem.RANKS.chunked(3)
    HorizontalPager(state = pager, pageSpacing = 12.dp) { index ->
        val ranks = chapters[index]
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))) {
            MountainSky(index, { pager.currentPage - index + pager.currentPageOffsetFraction }, drift,
                Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                Color(0x77020A13),Color.Transparent,Color(0xC0030713)))))
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("CHAPTER  0${index+1}   /   06", color = Color.White, letterSpacing = 1.6.sp, fontSize = 11.sp)
                Text(vistas[index].name, fontFamily = FontFamily.Serif, fontSize = 32.sp, lineHeight = 38.sp,
                    color = Color.White)
                Spacer(Modifier.height(88.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ranks.forEach { rank ->
                        val reached = progress.totalXp >= rank.minTotalXp
                        val current = rank == progress.currentRank
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            val tint = if (reached) Color(0xFFFFCE8E) else Color.White.copy(.74f)
                            Canvas(Modifier.fillMaxWidth().height(24.dp)) {
                                drawLine(tint.copy(.52f), Offset(0f,center.y),Offset(size.width,center.y),1.dp.toPx())
                                drawCircle(vistas[index].land,10.dp.toPx())
                                drawCircle(tint,6.dp.toPx(),style=Stroke(1.4.dp.toPx()))
                                if (reached) drawCircle(tint,3.5.dp.toPx())
                                if (current) drawCircle(tint,10.dp.toPx(),style=Stroke(1.dp.toPx()))
                            }
                            Text("Stage ${rank.step}", color = Color.White, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 12.sp)
                            Text(if (current) "You" else if (reached) "Reached" else "${rank.minTotalXp} XP",
                                color = tint, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        vistas.forEachIndexed { i, v ->
            val selectedPage = page == i
            Box(Modifier.weight(1f).height(44.dp).semantics {
                selected = selectedPage
                contentDescription = "Chapter ${i+1}, ${v.name}"
            }.clickable { scope.launch { pager.animateScrollToPage(i) } }, contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxWidth().height(if (selectedPage) 6.dp else 3.dp)
                    .background(if (selectedPage) colors.primary else colors.onSurface.copy(.22f),RoundedCornerShape(6.dp)))
            }
        }
    }
    if (page == group) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(progress.currentRank.displayTitle, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text("${progress.totalXp} XP", color = colors.primary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        LinearProgressIndicator(progress = { progress.progressFraction }, modifier = Modifier.fillMaxWidth())
        Text(progress.nextRank?.let { "${it.minTotalXp - progress.totalXp} XP to ${it.displayTitle}  ·  Swipe to explore" }
            ?: "All 18 ranks reached", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    } else {
        Text(if (page < group) "Chapter complete" else "${chapters[page].first().minTotalXp - progress.totalXp} XP to this chapter",
            style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { scope.launch { pager.animateScrollToPage(group) } }) {
            Text("Back to ${progress.currentRank.displayTitle}")
        }
    }
}
