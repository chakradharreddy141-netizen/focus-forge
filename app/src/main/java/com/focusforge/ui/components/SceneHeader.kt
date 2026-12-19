package com.focusforge.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

enum class Scene(val sky: Color, val sun: Color) {
    PINES(Color(0xFF388887), Color(0xFFB7F7DF)),
    DUNES(Color(0xFFCC795D), Color(0xFFFFDF95)),
    TIDE(Color(0xFF6467A9), Color(0xFFE0DAFF)),
    NIGHT(Color(0xFF435C81), Color(0xFFBEDDFF))
}

@Composable
fun SceneHeader(
    title: String, detail: String, scene: Scene, modifier: Modifier = Modifier,
    phase: Float = 0f, actions: @Composable RowScope.() -> Unit = {}
) {
    val shift by animateFloatAsState(phase.coerceIn(0f,1f), tween(500), label = "Horizon")
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))) {
        val compact = maxHeight < 350.dp
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val ink = Color(0xFF101D2A)
            drawRect(Brush.linearGradient(listOf(ink, scene.sky), Offset(w*.18f,0f), Offset(w,h*.55f)))
            val center = Offset(w*((if (scene == Scene.DUNES) .61f else .69f) + shift*.045f), h*(.32f + shift*.17f))
            val r = minOf(h*.153f,w*.044f)
            drawCircle(Brush.radialGradient(listOf(scene.sun.copy(.36f),Color.Transparent),center,r*3f),r*3f,center)
            for (i in 2..4) drawCircle(scene.sun.copy(.18f),r*i,center,style=Stroke(.65.dp.toPx()))
            drawCircle(scene.sun,r,center)
            if (scene == Scene.NIGHT || scene == Scene.TIDE) repeat(34) {
                drawCircle(Color.White.copy(.58f), .8.dp.toPx(),Offset(w*((it*31)%83)/83f,h*((it*17)%47)/80f))
            }
            repeat(4) { layer ->
                val ridge = Path().apply {
                    moveTo(0f,h)
                    for (i in 0..100) {
                        val x = i/100f
                        val wave = sin(x*10f + layer*1.7f + shift*.6f)
                        val y = .53f + layer*.116f + wave*(if (scene == Scene.TIDE) .045f else .114f)
                        lineTo(x*w,h*y)
                    }
                    lineTo(w,h)
                    close()
                }
                drawPath(ridge,lerp(scene.sky,ink,.32f+layer*.19f))
            }
            if (scene == Scene.PINES) repeat(18) {
                val x = w*(.53f+it*.03f)
                val top = h*(.56f+(it*7%11)*.027f)
                drawPath(Path().apply {
                    moveTo(x,top); lineTo(x-w*.025f,h); lineTo(x+w*.025f,h); close()
                },ink.copy(.77f))
            }
            drawRect(Brush.horizontalGradient(listOf(ink,ink.copy(.68f),Color.Transparent),endX=w*.69f))
        }
        Row(Modifier.fillMaxWidth().heightIn(min=if(compact) 60.dp else 108.dp)
            .padding(start=18.dp,end=12.dp,top=10.dp,bottom=10.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title,color=Color(0xFFFFF6E7),fontWeight=FontWeight.SemiBold,
                    fontSize=if(compact) 22.sp else 29.sp,letterSpacing=(-.8).sp)
                if (!compact) Text(detail,color=Color(0xFFE2ECF5),style=MaterialTheme.typography.bodyMedium,
                    modifier=Modifier.padding(top=4.dp).fillMaxWidth(.82f))
            }
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0x99091420)),content=actions)
            }
        }
    }
}
