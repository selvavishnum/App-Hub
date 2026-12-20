package com.tulsigroups.apphub

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class Glyph { Menu, Search, More, Home, Groups, Steps, Settings, Plus, Close, Up, Down, Eye, EyeOff, Check, Chevron, Note }

/** Thin outline icons, drawn here so that no icon library is needed. 24 dp, a 1.75 dp line. */
@Composable
fun GlyphIcon(glyph: Glyph, tint: Color, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 24f
        val line = Stroke(width = 1.75f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        fun poly(vararg points: Float, close: Boolean = false) {
            val path = Path()
            for (i in points.indices step 2) if (i == 0) path.moveTo(points[i] * s, points[i + 1] * s) else path.lineTo(points[i] * s, points[i + 1] * s)
            if (close) path.close()
            drawPath(path, tint, style = line)
        }
        fun seg(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(tint, p(x1, y1), p(x2, y2), strokeWidth = line.width, cap = StrokeCap.Round)
        fun box(x: Float, y: Float, w: Float, h: Float, r: Float) =
            drawRoundRect(tint, p(x, y), Size(w * s, h * s), CornerRadius(r * s), style = line)
        when (glyph) {
            Glyph.Menu -> { seg(4f, 7f, 20f, 7f); seg(4f, 12f, 20f, 12f); seg(4f, 17f, 20f, 17f) }
            Glyph.Search -> { drawCircle(tint, 6.2f * s, p(10.5f, 10.5f), style = line); seg(15.2f, 15.2f, 20f, 20f) }
            Glyph.More -> for (y in floatArrayOf(5.5f, 12f, 18.5f)) drawCircle(tint, 1.5f * s, p(12f, y))
            Glyph.Home -> { poly(3.5f, 11f, 12f, 4f, 20.5f, 11f); poly(6f, 9.5f, 6f, 19.5f, 18f, 19.5f, 18f, 9.5f); poly(10f, 19.5f, 10f, 14f, 14f, 14f, 14f, 19.5f) }
            Glyph.Groups -> { box(4f, 4f, 7f, 7f, 2f); box(13f, 4f, 7f, 7f, 2f); box(4f, 13f, 7f, 7f, 2f); box(13f, 13f, 7f, 7f, 2f) }
            Glyph.Steps -> {
                drawOval(tint, p(6.5f, 4.5f), Size(5f * s, 8f * s), style = line); drawCircle(tint, 1.5f * s, p(9f, 16.5f), style = line)
                drawOval(tint, p(13f, 8f), Size(5f * s, 8f * s), style = line); drawCircle(tint, 1.5f * s, p(15.5f, 20f), style = line)
            }
            Glyph.Settings -> {
                seg(4f, 6f, 8f, 6f); seg(13f, 6f, 20f, 6f); drawCircle(tint, 2.4f * s, p(10.5f, 6f), style = line)
                seg(4f, 12f, 13f, 12f); seg(18f, 12f, 20f, 12f); drawCircle(tint, 2.4f * s, p(15.5f, 12f), style = line)
                seg(4f, 18f, 6f, 18f); seg(11f, 18f, 20f, 18f); drawCircle(tint, 2.4f * s, p(8.5f, 18f), style = line)
            }
            Glyph.Plus -> { seg(12f, 5f, 12f, 19f); seg(5f, 12f, 19f, 12f) }
            Glyph.Close -> { seg(6f, 6f, 18f, 18f); seg(18f, 6f, 6f, 18f) }
            Glyph.Up -> poly(6f, 15f, 12f, 9f, 18f, 15f)
            Glyph.Down -> poly(6f, 9f, 12f, 15f, 18f, 9f)
            Glyph.Chevron -> poly(9f, 6f, 15f, 12f, 9f, 18f)
            Glyph.Check -> poly(5f, 12.5f, 10f, 17.5f, 19f, 7f)
            Glyph.Eye -> { poly(2.5f, 12f, 7f, 7f, 12f, 5.5f, 17f, 7f, 21.5f, 12f, 17f, 17f, 12f, 18.5f, 7f, 17f, close = true); drawCircle(tint, 2.8f * s, p(12f, 12f), style = line) }
            Glyph.EyeOff -> { poly(2.5f, 12f, 7f, 7f, 12f, 5.5f, 17f, 7f, 21.5f, 12f, 17f, 17f, 12f, 18.5f, 7f, 17f, close = true); seg(4f, 4f, 20f, 20f) }
            Glyph.Note -> { box(5f, 4f, 14f, 16f, 3f); seg(8.5f, 9f, 15.5f, 9f); seg(8.5f, 13f, 13f, 13f) }
        }
    }
}
