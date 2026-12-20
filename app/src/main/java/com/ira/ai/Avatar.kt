package com.ira.ai

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.*

val Rose = Color(0xFFFF7AA8)
val Cyan = Color(0xFF6FE7F0)
val Night = Color(0xFF0D0B1F)

/** Cute 2D animated face with HUD rings and waveform. */
@Composable
fun Avatar(status: String, level: Float, modifier: Modifier) {
    val t by rememberInfiniteTransition(label = "t").animateFloat(
        0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "t")
    Canvas(modifier) {
        val u = min(size.width, size.height) / 100f
        val c = Offset(size.width / 2, size.height * .45f)
        fun oval(color: Color, x: Float, y: Float, w: Float, h: Float) =
            drawOval(color, Offset(c.x + (x - w / 2) * u, c.y + (y - h / 2) * u), Size(w * u, h * u))
        for (i in 0..2) drawArc(Cyan.copy(alpha = .6f - i * .15f), t * 360 * (if (i == 1) -1 else 1) + i * 90, 220f, false,
            Offset(c.x - (34 + i * 4) * u, c.y - (34 + i * 4) * u), Size((68 + i * 8) * u, (68 + i * 8) * u), style = Stroke(.6f * u))
        val hair = Color(0xFF4B2A63)
        oval(hair, 0f, 8f, 52f, 66f)
        oval(Color(0xFFF7D0BE), 0f, 4f, 36f, 44f)
        oval(hair, -5f, -15f, 34f, 14f)
        oval(hair, -12f, -12f, 14f, 12f)
        val blink = t > .96f
        for (x in listOf(-8f, 8f)) {
            oval(Color.White, x, 2f, 9f, if (blink) .8f else 10f)
            oval(Color(0xFF3A1F4D), x, 2f, 6f, if (blink) .6f else 8f)
            if (!blink) oval(Color.White, x + 1.3f, -.5f, 2.2f, 2.2f)
            drawLine(Night, Offset(c.x + (x - 5f) * u, c.y - 3.5f * u), Offset(c.x + (x + 5f) * u, c.y - 3.5f * u), 1.1f * u)
            oval(Rose.copy(alpha = .45f), x * 1.5f, 11f, 8f, 5f)
        }
        if (status == "Speaking") {
            oval(Color(0xFFC2416B), 0f, 16f, 8f, 2f + 4f * abs(sin(t * 60)))
        } else {
            drawArc(Color(0xFFC2416B), 20f, 140f, false,
                Offset(c.x - 5f * u, c.y + 12f * u), Size(10f * u, 6f * u), style = Stroke(1.1f * u, cap = StrokeCap.Round))
        }
        val amp = when (status) { "Speaking" -> 1f; "Listening" -> level; "Thinking" -> .25f; else -> .08f }
        for (i in 0..30) {
            val h = (1f + 12f * amp * abs(sin(t * 40 + i * .7f))) * u
            val x = size.width / 2 + (i - 15) * 3f * u
            val y = size.height - 8 * u
            drawLine(Rose, Offset(x, y - h / 2), Offset(x, y + h / 2), 1.4f * u)
        }
    }
}
