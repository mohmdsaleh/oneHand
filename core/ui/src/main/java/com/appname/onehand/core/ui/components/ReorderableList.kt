package com.appname.onehand.core.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.appname.onehand.core.ui.R

/**
 * Small drag-to-reorder list (meant for a handful of rows, like the 7 slices). Drag the "="
 * handle; TalkBack users get "Move up" / "Move down" actions on every row.
 */
@Composable
fun <T> ReorderableColumn(
    items: List<T>,
    keyOf: (T) -> Any,
    onCommit: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    row: @Composable (item: T, index: Int, pos: GroupPos, handle: @Composable () -> Unit) -> Unit,
) {
    var working by remember(items) { mutableStateOf(items) }
    var dragKey by remember { mutableStateOf<Any?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableIntStateOf(1) }
    val moveUp = stringResource(R.string.move_up)
    val moveDown = stringResource(R.string.move_down)

    fun move(from: Int, to: Int) {
        if (from == to || to !in working.indices) return
        working = working.toMutableList().apply { add(to, removeAt(from)) }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        working.forEachIndexed { index, item ->
            val k = keyOf(item)
            key(k) {
                val dragging = dragKey == k
                Box(
                    Modifier
                        .onSizeChanged { if (it.height > 0) rowHeight = it.height }
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (dragging) dragOffset else 0f
                            val s = if (dragging) 1.02f else 1f
                            scaleX = s
                            scaleY = s
                        }
                        .semantics {
                            customActions = buildList {
                                if (index > 0) add(CustomAccessibilityAction(moveUp) { move(index, index - 1); onCommit(working); true })
                                if (index < working.size - 1) add(CustomAccessibilityAction(moveDown) { move(index, index + 1); onCommit(working); true })
                            }
                        },
                ) {
                    row(item, index, groupPos(index, working.size)) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .pointerInput(k) {
                                    detectDragGestures(
                                        onDragStart = { dragKey = k; dragOffset = 0f },
                                        onDragEnd = { dragKey = null; dragOffset = 0f; onCommit(working) },
                                        onDragCancel = { dragKey = null; dragOffset = 0f; working = items },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                            val current = working.indexOfFirst { keyOf(it) == k }
                                            val step = rowHeight + 3.dp.toPx()
                                            if (dragOffset > step / 2 && current < working.size - 1) {
                                                move(current, current + 1)
                                                dragOffset -= step
                                            } else if (dragOffset < -step / 2 && current > 0) {
                                                move(current, current - 1)
                                                dragOffset += step
                                            }
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.DragHandle, stringResource(R.string.cd_reorder), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
