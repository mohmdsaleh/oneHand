package com.appname.onehand.core.model

/** How the items of a grid ring fall into rows, shared by the real grid and the editor's preview. */
object GridLayout {
    val widgets = setOf(
        ActionIds.GRID_W_BRIGHTNESS, ActionIds.GRID_W_VOLUME, ActionIds.GRID_W_CLOCK, ActionIds.GRID_W_BATTERY,
        ActionIds.GRID_W_MEDIA, ActionIds.GRID_W_WIFI, ActionIds.GRID_W_BLUETOOTH, ActionIds.GRID_W_TIMER,
    )

    private fun actionId(r: ActionRef?): String? = r?.takeIf { it.kind == ActionKind.ACTION }?.id

    /** Dividers and live widgets take a whole row. */
    fun isFullRow(r: ActionRef?): Boolean = actionId(r).let { it == ActionIds.GRID_DIVIDER || it in widgets || AppWidgetRefs.isWidget(r) }

    fun spanOf(r: ActionRef?, columns: Int): Int = (r?.span ?: 1).coerceIn(1, columns)

    /** Rows of item indexes: a cell counts as many columns as its span; a full-row item stands alone. */
    fun rows(refs: List<ActionRef>, idx: List<Int>, columns: Int): List<List<Int>> {
        val rows = mutableListOf<List<Int>>()
        var cur = mutableListOf<Int>()
        var used = 0
        for (i in idx) {
            val r = refs.getOrNull(i)
            if (isFullRow(r)) {
                if (cur.isNotEmpty()) rows.add(cur)
                rows.add(listOf(i))
                cur = mutableListOf(); used = 0
                continue
            }
            val span = spanOf(r, columns)
            if (used + span > columns) { rows.add(cur); cur = mutableListOf(); used = 0 }
            cur.add(i); used += span
            if (used == columns) { rows.add(cur); cur = mutableListOf(); used = 0 }
        }
        if (cur.isNotEmpty()) rows.add(cur)
        return rows
    }
}

/** Free grid: sizes and automatic positions, in dp, shared by the editor and the real grid. */
object GridFree {
    fun sizeDp(span: Int, iconDp: Int): Int = iconDp * span + 8 * (span - 1)

    /** Where an item that was never moved sits: a plain grid in reading order. */
    fun autoXY(index: Int, columns: Int, iconDp: Int): Pair<Float, Float> {
        val cell = iconDp + 8f
        return (index % columns) * cell to (index / columns) * cell
    }

    /** Position of item [index] in dp inside a canvas of [w]×[h]. */
    fun xy(r: ActionRef, index: Int, columns: Int, iconDp: Int, w: Float, h: Float): Pair<Float, Float> {
        val size = sizeDp(r.span.coerceIn(1, 4), iconDp)
        if (r.fx < 0f || r.fy < 0f) return autoXY(index, columns, iconDp)
        return r.fx * (w - size).coerceAtLeast(0f) to r.fy * (h - size).coerceAtLeast(0f)
    }

    /**
     * Pulls [v] to the nearest grid line (multiples of [grid], if above 0) or to one of [edges] when within [threshold].
     * Returns the new value and the edge it lined up with (for drawing a guide), or null.
     */
    fun snap(v: Float, grid: Int, edges: List<Float>, threshold: Float = 6f): Pair<Float, Float?> {
        val edge = edges.minByOrNull { kotlin.math.abs(it - v) }?.takeIf { kotlin.math.abs(it - v) <= threshold }
        if (edge != null) return edge to edge
        if (grid > 0) return (kotlin.math.round(v / grid) * grid) to null
        return v to null
    }

    /** The fractions to store for an item dropped at [x],[y] dp. */
    fun fraction(x: Float, y: Float, size: Int, w: Float, h: Float): Pair<Float, Float> =
        (if (w - size > 0f) x / (w - size) else 0f).coerceIn(0f, 1f) to (if (h - size > 0f) y / (h - size) else 0f).coerceIn(0f, 1f)
}

/** An app widget inside a grid is stored as an action whose id says which widget it is and which provider made it. */
object AppWidgetRefs {
    /** An Android app widget placed in a grid has the id "appwidget:<widget id>:<provider>". */
    const val PREFIX = "appwidget:"

    fun make(widgetId: Int, provider: String, label: String): ActionRef =
        ActionRef(ActionKind.ACTION, "${PREFIX}$widgetId:$provider", label)

    fun isWidget(r: ActionRef?): Boolean = r != null && r.kind == ActionKind.ACTION && r.id.startsWith(PREFIX)

    fun widgetId(id: String): Int? =
        if (!id.startsWith(PREFIX)) null else id.removePrefix(PREFIX).substringBefore(':').toIntOrNull()

    /** The flattened component name of the widget's provider. */
    fun provider(id: String): String? =
        if (!id.startsWith(PREFIX)) null else id.removePrefix(PREFIX).substringAfter(':', "").ifBlank { null }
}
