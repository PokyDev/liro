package com.liro.ui.feature.search

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.SearchFilter
import com.liro.ui.theme.LiroTheme

/**
 * Botón del header de Buscar y su hoja: qué muestran los resultados. Cada toque se aplica al momento (la búsqueda se
 * repite detrás de la hoja). El icono toma el acento cuando lo elegido no es lo de siempre (solo música).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchFilterButton(filters: Set<SearchFilter>, onToggle: (SearchFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(
        if (filters == SearchFilter.Default) colors.onSurfaceVariant else colors.tertiary,
        tween(250, easing = EaseInOut),
        label = "filterTint",
    )
    val music = stringResource(R.string.search_filter_music)
    val video = stringResource(R.string.search_filter_video)
    val active = SearchFilter.entries.filter { it in filters }.joinToString { if (it == SearchFilter.MUSIC) music else video }
    IconButton(
        onClick = {
            focusManager.clearFocus() // el teclado baja antes de que suba la hoja
            open = true
        },
        modifier = Modifier.semantics { stateDescription = active },
    ) {
        Icon(painterResource(R.drawable.ic_filter), stringResource(R.string.search_filter_title), tint = tint)
    }
    if (!open) return
    ModalBottomSheet(
        onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        SearchFilterContent(filters, onToggle)
    }
}

@Composable
private fun SearchFilterContent(filters: Set<SearchFilter>, onToggle: (SearchFilter) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
        Text(
            text = stringResource(R.string.search_filter_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SearchFilter.entries.forEach { filter ->
                val checked = filter in filters
                FilterToggle(
                    icon = if (filter == SearchFilter.MUSIC) R.drawable.ic_music else R.drawable.ic_video,
                    label = stringResource(if (filter == SearchFilter.MUSIC) R.string.search_filter_music else R.string.search_filter_video),
                    checked = checked,
                    enabled = !checked || filters.size > 1, // el último encendido no se apaga
                    onToggle = { onToggle(filter) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.search_filter_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Encendido: Mint con ✓. Con [enabled] en false conserva su aspecto (sigue encendido), solo no responde. */
@Composable
private fun FilterToggle(
    @DrawableRes icon: Int,
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spec = tween<Color>(250, easing = EaseInOut)
    val fill by animateColorAsState(if (checked) colors.primaryContainer else colors.surfaceContainerHighest, spec, label = "filterFill")
    val content by animateColorAsState(if (checked) colors.onPrimaryContainer else colors.onSurfaceVariant, spec, label = "filterContent")
    val check by animateFloatAsState(if (checked) 1f else 0f, tween(250, easing = EaseInOut), label = "filterCheck")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .drawBehind { drawRect(fill) }
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = { onToggle() })
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // Su hueco queda reservado: el texto no se mueve al encender.
        Icon(
            painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(20.dp).graphicsLayer { alpha = check },
        )
    }
}

@Preview(name = "Oscuro · solo música")
@Composable
private fun SearchFilterPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) { SearchFilterContent(SearchFilter.Default, {}) }
    }
}

@Preview(name = "Claro · los dos")
@Composable
private fun SearchFilterLightPreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) { SearchFilterContent(SearchFilter.entries.toSet(), {}) }
    }
}
