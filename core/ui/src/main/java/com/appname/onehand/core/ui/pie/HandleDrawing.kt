package com.appname.onehand.core.ui.pie

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.appname.onehand.core.model.HandleConfig
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.model.HandleColorMode
import com.appname.onehand.core.model.HandleShape
import com.appname.onehand.core.ui.theme.hueOf

fun handleColor(handle: HandleConfig, scheme: ColorScheme): Color = when (handle.colorMode) {
    HandleColorMode.THEME -> scheme.onSurfaceVariant
    HandleColorMode.ACCENT -> scheme.primary
    HandleColorMode.CONTRAST -> Color.White
    HandleColorMode.CUSTOM -> Color(handle.customColor)
}

/**
 * Draws a handle hugging [edge] inside the current draw area. The draw area is the touch zone,
 * which is wider than the drawn shape; the shape is [thicknessPx] wide and fills the height.
 */
fun DrawScope.drawHandle(
    shape: HandleShape,
    color: Color,
    edge: Edge,
    thicknessPx: Float,
    alpha: Float,
    contrastOutline: Boolean = false,
) {
    val h = size.height
    val w = size.width
    val t = thicknessPx.coerceIn(1f, w)
    val inset = 2f * density
    val right = edge == Edge.RIGHT
    fun xFor(width: Float, gap: Float = inset): Float = if (right) w - width - gap else gap

    when (shape) {
        HandleShape.PILL -> {
            val x = xFor(t)
            drawRoundRect(color, Offset(x, 0f), Size(t, h), CornerRadius(t / 2f), alpha = alpha)
            if (contrastOutline) drawRoundRect(Color.Black, Offset(x, 0f), Size(t, h), CornerRadius(t / 2f), alpha = alpha * 0.6f, style = Stroke(density))
        }

        HandleShape.THREAD -> {
            val lw = (t / 3f).coerceAtLeast(1.5f * density)
            val x = xFor(lw)
            drawRoundRect(
                Brush.verticalGradient(listOf(color.copy(alpha = 0f), color, color.copy(alpha = 0f))),
                Offset(x, 0f), Size(lw, h), CornerRadius(lw / 2f), alpha = alpha,
            )
        }

        HandleShape.GLOW -> {
            val gw = (t * 3.5f).coerceAtMost(w)
            val x = if (right) w - gw else 0f
            val brush = if (right) Brush.horizontalGradient(listOf(color.copy(alpha = 0f), color), startX = x, endX = w)
            else Brush.horizontalGradient(listOf(color, color.copy(alpha = 0f)), startX = 0f, endX = gw)
            drawRoundRect(brush, Offset(x, 0f), Size(gw, h), CornerRadius(gw / 2f), alpha = alpha)
        }

        HandleShape.BEADS -> {
            val count = (h / (t * 2.6f)).toInt().coerceIn(3, 9)
            val step = h / count
            val r = t / 2f
            val cx = if (right) w - inset - r else inset + r
            for (i in 0 until count) drawCircle(color, r, Offset(cx, step * (i + 0.5f)), alpha = alpha)
        }

        HandleShape.DROP -> {
            val bulge = (t * 2.4f).coerceAtMost(w)
            val edgeX = if (right) w else 0f
            val outX = if (right) w - bulge else bulge
            val path = Path().apply {
                moveTo(edgeX, 0f)
                cubicTo(edgeX, h * 0.3f, outX, h * 0.35f, outX, h * 0.55f)
                cubicTo(outX, h * 0.8f, edgeX, h * 0.85f, edgeX, h)
                close()
            }
            drawPath(path, color, alpha = alpha)
        }

        HandleShape.MOON -> {
            val mw = (t * 2.6f).coerceAtMost(w)
            val outer = Path().apply {
                addOval(if (right) Rect(w - mw, 0f, w + mw, h) else Rect(-mw, 0f, mw, h))
            }
            val cut = Path().apply {
                val shift = mw * 0.55f
                addOval(if (right) Rect(w - mw + shift, h * 0.06f, w + mw + shift, h * 0.94f) else Rect(-mw - shift, h * 0.06f, mw - shift, h * 0.94f))
            }
            val moon = Path()
            moon.op(outer, cut, PathOperation.Difference)
            drawPath(moon, color, alpha = alpha)
        }

        HandleShape.TAB -> {
            val tw = (t * 2.2f).coerceAtMost(w)
            val x = if (right) w - tw else 0f
            val r = CornerRadius(tw * 0.6f)
            val rr = if (right) {
                RoundRect(Rect(x, 0f, w, h), topLeft = r, topRight = CornerRadius.Zero, bottomRight = CornerRadius.Zero, bottomLeft = r)
            } else {
                RoundRect(Rect(0f, 0f, tw, h), topLeft = CornerRadius.Zero, topRight = r, bottomRight = r, bottomLeft = CornerRadius.Zero)
            }
            drawPath(Path().apply { addRoundRect(rr) }, color, alpha = alpha)
        }

        HandleShape.AURORA -> {
            val hue = hueOf(color)
            val colors = listOf(
                Color.hsl((hue + 300f) % 360f, 0.9f, 0.7f),
                color,
                Color.hsl((hue + 60f) % 360f, 0.9f, 0.7f),
                Color.hsl((hue + 120f) % 360f, 0.9f, 0.7f),
            )
            val x = xFor(t)
            drawRoundRect(Brush.verticalGradient(colors), Offset(x, 0f), Size(t, h), CornerRadius(t / 2f), alpha = alpha)
        }
    }
}
