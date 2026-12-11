package com.appname.onehand.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.ui.R

/**
 * "Editing handle: [Right] [Left] …". Everything under it on a screen belongs to the chosen handle.
 * Hidden when there is only one handle.
 */
@Composable
fun HandleSelector(settings: AppSettings, onSelect: (String) -> Unit, modifier: Modifier = Modifier, alwaysShow: Boolean = false) {
    if (settings.handles.size < 2 && !alwaysShow) return
    Column(modifier.padding(bottom = 4.dp)) {
        Text(
            stringResource(R.string.editing_handle),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
            items(settings.handles, key = { it.id }) { h ->
                FilterChip(
                    selected = h.id == settings.selectedHandle?.id,
                    onClick = { onSelect(h.id) },
                    label = { Text(if (h.enabled) h.name else stringResource(R.string.handle_off_suffix, h.name)) },
                    leadingIcon = {
                        Icon(
                            if (h.edge == Edge.RIGHT) Icons.Rounded.KeyboardDoubleArrowLeft else Icons.Rounded.KeyboardDoubleArrowRight,
                            null, Modifier.size(18.dp),
                        )
                    },
                    shape = CircleShape,
                )
            }
        }
    }
}
