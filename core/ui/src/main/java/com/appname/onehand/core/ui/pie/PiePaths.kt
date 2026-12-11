package com.appname.onehand.core.ui.pie

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

private fun rad(d: Float) = d * PI.toFloat() / 180f
private fun deg(r: Float) = r * 180f / PI.toFloat()

fun polar(cx: Float, cy: Float, r: Float, screenDeg: Float): Offset =
    Offset(cx + r * cos(rad(screenDeg)), cy + r * sin(rad(screenDeg)))

private fun circle(center: Offset, r: Float) = Rect(center.x - r, center.y - r, center.x + r, center.y + r)

/**
 * Annular sector with rounded corners between screen angles [startDeg] < [endDeg]
 * (degrees, 0 = +x, clockwise), radii [r1] < [r2] around ([cx],[cy]).
 */
fun annularSectorPath(cx: Float, cy: Float, r1: Float, r2: Float, startDeg: Float, endDeg: Float, corner: Float): Path {
    val path = Path()
    val sweep = endDeg - startDeg
    if (sweep <= 0.05f || r2 <= r1 + 0.5f) return path
    val center = Offset(cx, cy)
    val half = sweep / 2f

    var co = corner.coerceIn(0f, (r2 - r1) / 2f)
    while (co > 0.5f && deg(asin((co / (r2 - co)).coerceAtMost(1f))) > half) co *= 0.8f
    var ci = corner.coerceIn(0f, (r2 - r1) / 2f)
    while (ci > 0.5f && (r1 <= 0.5f || deg(asin((ci / (r1 + ci)).coerceAtMost(1f))) > half)) ci *= 0.8f
    if (co <= 0.5f) co = 0f
    if (ci <= 0.5f) ci = 0f

    val dOut = if (co > 0f) deg(asin(co / (r2 - co))) else 0f
    val dIn = if (ci > 0f) deg(asin(ci / (r1 + ci))) else 0f

    val oc0 = startDeg + dOut
    val oc1 = endDeg - dOut
    val ic0 = startDeg + dIn
    val ic1 = endDeg - dIn

    path.arcTo(circle(center, r2), oc0, oc1 - oc0, true)
    if (co > 0f) path.arcTo(circle(polar(cx, cy, r2 - co, oc1), co), oc1, 90f + dOut, false)
    if (r1 > 0.5f) {
        if (ci > 0f) path.arcTo(circle(polar(cx, cy, r1 + ci, ic1), ci), endDeg + 90f, 90f - dIn, false)
        else polar(cx, cy, r1, endDeg).let { path.lineTo(it.x, it.y) }
        path.arcTo(circle(center, r1), ic1, -(ic1 - ic0), false)
        if (ci > 0f) path.arcTo(circle(polar(cx, cy, r1 + ci, ic0), ci), ic0 + 180f, 90f - dIn, false)
    } else {
        path.lineTo(cx, cy)
    }
    if (co > 0f) path.arcTo(circle(polar(cx, cy, r2 - co, oc0), co), startDeg - 90f, 90f + dOut, false)
    path.close()
    return path
}
