package com.appname.onehand.core.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.model.HandleShape
import com.appname.onehand.core.ui.pie.drawHandle

/**
 * The visible edge handle. A plain View (not Compose) to stay as light as possible; it reuses
 * the same Compose DrawScope drawing code as the in-app previews through [CanvasDrawScope].
 * The view is the touch zone, which is wider than the drawn shape.
 */
@SuppressLint("ViewConstructor")
class EdgeHandleView(
    context: Context,
    val handleId: String,
    val edge: Edge,
    private val onTouch: (String, Edge, MotionEvent) -> Unit,
) : View(context) {
    var shape: HandleShape = HandleShape.PILL
    var color: Color = Color.White
    var thicknessPx: Float = 6f
    var handleAlpha: Float = 0.6f
    var contrastOutline: Boolean = false

    /** True: don't ask the phone to ignore swipes here, so its own gestures (back) work as usual. */
    var leaveToSystem: Boolean = false
        set(v) {
            if (field == v) return
            field = v
            requestLayout()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) applyExclusion()
        }

    private val drawScope = CanvasDrawScope()
    private val density = Density(context)

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
    }

    fun refresh() = invalidate()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        drawScope.draw(
            density,
            LayoutDirection.Ltr,
            androidx.compose.ui.graphics.Canvas(canvas),
            Size(width.toFloat(), height.toFloat()),
        ) {
            drawHandle(shape, color, edge, thicknessPx, handleAlpha, contrastOutline)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) applyExclusion()
    }

    private fun applyExclusion() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (leaveToSystem || width == 0 || height == 0) {
            systemGestureExclusionRects = emptyList()
            return
        }
        // Ask gesture navigation to leave our handle alone so the back gesture doesn't fire too.
        // Android honours at most 200dp of height per edge, so keep the middle of a long handle.
        val limit = (200 * resources.displayMetrics.density).toInt()
        val h = minOf(height, limit)
        val top = (height - h) / 2
        systemGestureExclusionRects = listOf(Rect(0, top, width, top + h))
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        onTouch(handleId, edge, event)
        return true
    }
}
