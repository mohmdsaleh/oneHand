package com.appname.onehand.core.overlay

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** A button that is only its icon. Holding it says what it does. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun IconAct(icon: ImageVector, label: Int, selected: Boolean = false, enabled: Boolean = true, size: Int = 38, onClick: () -> Unit) {
    val context = LocalContext.current
    val name = stringResource(label)
    val background = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(background).combinedClickable(
            enabled = enabled,
            onClick = onClick,
            onLongClick = { Toast.makeText(context, name, Toast.LENGTH_SHORT).show() },
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, name, Modifier.size((size * 0.55f).dp), tint = tint)
    }
}
