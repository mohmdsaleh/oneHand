package com.appname.onehand.core.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowRightAlt
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** The few things that can be drawn straight onto a pinned picture. */
internal enum class QuickTool { PEN, LINE, ARROW, HIGHLIGHT }

/** One thing drawn, in the picture's own pixels. */
internal data class QuickStroke(val tool: QuickTool, val color: Long, val width: Float, val points: List<Offset>)

/** What is being drawn on a pin; the picture itself changes only when it is done. */
internal class QuickDrawing {
    var tool by mutableStateOf(QuickTool.PEN)
    var color by mutableStateOf(COLORS[0])
    var size by mutableStateOf(1)
    var strokes by mutableStateOf(listOf<QuickStroke>())
    var current by mutableStateOf<QuickStroke?>(null)

    /** A new stroke; [perDp] is how many of the picture's pixels one dp on screen covers. */
    fun begin(at: Offset, perDp: Float) {
        val width = SIZES[size] * perDp * if (tool == QuickTool.HIGHLIGHT) 4f else 1f
        current = QuickStroke(tool, color, width, listOf(at))
    }

    fun extend(to: Offset) {
        val now = current ?: return
        val straight = now.tool == QuickTool.LINE || now.tool == QuickTool.ARROW
        current = now.copy(points = if (straight) listOf(now.points.first(), to) else now.points + to)
    }

    fun end() {
        current?.let { strokes = strokes + it }
        current = null
    }

    fun undo() {
        strokes = strokes.dropLast(1)
    }

    companion object {
        val COLORS = longArrayOf(0xFFE53935, 0xFFFFD600, 0xFF00C853, 0xFF2979FF, 0xFF000000, 0xFFFFFFFF)
        val SIZES = floatArrayOf(2.5f, 5f, 9f)

        /** The points to join: the arrow's head is two more lines from its end. */
        fun segments(s: QuickStroke): List<List<Offset>> {
            if (s.tool != QuickTool.ARROW || s.points.size < 2) {
                // A single touch leaves a dot.
                return listOf(if (s.points.size == 1) listOf(s.points[0], s.points[0] + Offset(0.1f, 0f)) else s.points)
            }
            val a = s.points.first()
            val b = s.points.last()
            val angle = atan2(b.y - a.y, b.x - a.x)
            val long = s.width * 4f
            val head = listOf(-0.5f, 0.5f).map { side ->
                Offset(b.x - long * cos(angle + side), b.y - long * sin(angle + side))
            }
            return listOf(s.points, listOf(head[0], b, head[1]))
        }

        private fun alpha(s: QuickStroke) = if (s.tool == QuickTool.HIGHLIGHT) 0x66 else 0xFF

        /** The picture with the strokes drawn into it. */
        fun bake(picture: Bitmap, strokes: List<QuickStroke>): Bitmap {
            if (strokes.isEmpty()) return picture
            val out = picture.copy(Bitmap.Config.ARGB_8888, true) ?: return picture
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            strokes.forEach { s ->
                paint.color = s.color.toInt()
                paint.alpha = alpha(s)
                paint.strokeWidth = s.width
                // One path for the whole stroke, so a highlight doesn't darken where it overlaps itself.
                val path = Path()
                segments(s).forEach { line ->
                    path.moveTo(line[0].x, line[0].y)
                    line.drop(1).forEach { path.lineTo(it.x, it.y) }
                }
                canvas.drawPath(path, paint)
            }
            return out
        }
    }

    /** The strokes as they look over the picture while they are still loose. */
    @Composable
    fun Preview(picturePixels: Int, modifier: Modifier) {
        val all = strokes + listOfNotNull(current)
        Canvas(modifier) {
            scale(size.width / picturePixels, pivot = Offset.Zero) {
                all.forEach { s ->
                    val path = androidx.compose.ui.graphics.Path()
                    segments(s).forEach { line ->
                        path.moveTo(line[0].x, line[0].y)
                        line.drop(1).forEach { path.lineTo(it.x, it.y) }
                    }
                    drawPath(
                        path, Color(s.color.toInt()), alpha = alpha(s) / 255f,
                        style = Stroke(s.width, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
    }
}

/** The small bar of the quick drawing, in the place of the pin's buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickDrawBar(drawing: QuickDrawing, onDone: () -> Unit, onCancel: () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
        Column(Modifier.widthIn(max = 260.dp).padding(4.dp)) {
            FlowRow {
                listOf(
                    Triple(QuickTool.PEN, Icons.Rounded.Edit, R.string.quick_pen),
                    Triple(QuickTool.LINE, Icons.Rounded.HorizontalRule, R.string.quick_line),
                    Triple(QuickTool.ARROW, Icons.Rounded.ArrowRightAlt, R.string.quick_arrow),
                    Triple(QuickTool.HIGHLIGHT, Icons.Rounded.BorderColor, R.string.quick_highlight),
                ).forEach { (tool, icon, label) ->
                    IconAct(icon, label, selected = drawing.tool == tool, size = 36) { drawing.tool = tool }
                }
                IconAct(Icons.Rounded.Undo, R.string.quick_undo, enabled = drawing.strokes.isNotEmpty(), size = 36) { drawing.undo() }
                IconAct(Icons.Rounded.Close, R.string.quick_cancel, size = 36) { onCancel() }
                IconAct(Icons.Rounded.Check, R.string.quick_done, size = 36) { onDone() }
            }
            FlowRow {
                QuickDrawing.COLORS.forEach { c ->
                    Box(Modifier.size(34.dp).clickable { drawing.color = c }, contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(if (drawing.color == c) 28.dp else 20.dp).background(Color(c.toInt()), CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                    }
                }
                QuickDrawing.SIZES.indices.forEach { i ->
                    Box(Modifier.size(34.dp).clickable { drawing.size = i }, contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size((8 + i * 7).dp).background(
                                if (drawing.size == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape,
                            ),
                        )
                    }
                }
            }
        }
    }
}
