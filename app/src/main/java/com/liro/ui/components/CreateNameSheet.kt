package com.liro.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.annotation.DrawableRes
import com.liro.R
import com.liro.model.Folder
import com.liro.ui.theme.LiroTheme
import kotlinx.coroutines.launch

/**
 * Botón de crear con nombre del header (carpeta en la Biblioteca, lista en Favoritos). Abre una hoja inferior modal, con velo, por encima de todo
 * (barra de navegación y mini-player incluidos). La hoja lleva el nombre (máx. 40, contador a la vista), Cancelar y un
 * "Crear" de dos toques en Mint: el primero lo cambia a "¿Crear?" con el velo que se retira en [DOWNLOAD_CONFIRM_MS],
 * el segundo crea y cierra. Con el nombre vacío o repetido, "Crear" no responde.
 * Se cierra con Cancelar, tocando el velo, deslizando el asa hacia abajo o con Back; cerrar sin crear descarta lo escrito ([onDismiss]).
 * El teclado no sale solo al abrirla: aparece al tocar el campo, para que primero se vea la hoja entera.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateNameButton(
    /** Icono del botón del header (nueva carpeta, nueva lista). */
    @DrawableRes icon: Int,
    /** Título de la hoja y descripción del botón ("Crear carpeta", "Nueva lista"). */
    title: String,
    hint: String,
    /** Aviso cuando el nombre ya existe. */
    takenMessage: String,
    name: String,
    nameTaken: Boolean,
    canCreate: Boolean,
    armed: Boolean,
    onNameChange: (String) -> Unit,
    onCreateClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier) {
        Icon(painterResource(icon), title, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (!open) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Cancelar y crear bajan la hoja con la misma animación que el gesto antes de quitarla.
    val close = {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            open = false
            onDismiss()
        }
    }
    ModalBottomSheet(
        onDismissRequest = {
            open = false
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        CreateNameForm(
            title = title,
            hint = hint,
            takenMessage = takenMessage,
            name = name,
            nameTaken = nameTaken,
            canCreate = canCreate,
            armed = armed,
            onNameChange = onNameChange,
            onCreateClick = {
                val creates = armed // el segundo toque crea: el aviso de abajo lo confirma
                onCreateClick()
                if (creates) close()
            },
            onCancel = { close() },
        )
    }
}

@Composable
private fun CreateNameForm(
    title: String,
    hint: String,
    takenMessage: String,
    name: String,
    nameTaken: Boolean,
    canCreate: Boolean,
    armed: Boolean,
    onNameChange: (String) -> Unit,
    onCreateClick: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(20.dp))
        NameField(name, hint, onNameChange)
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp), verticalAlignment = Alignment.Top) {
            // El aviso de repetido se anuncia al aparecer; el contador no, para no hablar en cada letra.
            Text(
                text = if (nameTaken) takenMessage else "",
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${name.length}/${Folder.MAX_NAME_LENGTH}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth()) {
            // Tonal neutro, no secondaryContainer: en claro es Mint y competiría con "Crear".
            Button(
                onClick = onCancel,
                colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceContainerHighest, contentColor = colors.onSurface),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.cancel), style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.width(12.dp))
            ConfirmButton(
                label = stringResource(R.string.folder_create),
                armedLabel = stringResource(R.string.folder_create_sure),
                armed = armed,
                onClick = onCreateClick,
                tone = ConfirmTone.Brand,
                enabled = canCreate,
                filled = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Píldora de texto como la de Buscar. No pide el foco al abrirse: el teclado sale al tocarla. */
@Composable
private fun NameField(name: String, label: String, onNameChange: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val accent = MaterialTheme.colorScheme.tertiary
    val selection = TextSelectionColors(handleColor = accent, backgroundColor = accent.copy(alpha = 0.35f))
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        CompositionLocalProvider(LocalTextSelectionColors provides selection) {
            BasicTextField(
                value = name,
                onValueChange = onNameChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .semantics { contentDescription = label },
                decorationBox = { field ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        if (name.isEmpty()) {
                            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        field()
                    }
                },
            )
        }
    }
}

@Preview(name = "Oscuro · repetido")
@Composable
private fun CreateNameFormPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            CreateNameForm(stringResource(R.string.folder_create_open), stringResource(R.string.folder_name_hint), stringResource(R.string.folder_name_taken), name = "Para el bus", nameTaken = true, canCreate = false, armed = false, onNameChange = {}, onCreateClick = {}, onCancel = {})
        }
    }
}

@Preview(name = "Claro · armado")
@Composable
private fun CreateNameFormArmedPreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            CreateNameForm(stringResource(R.string.playlist_create_open), stringResource(R.string.playlist_name_hint), stringResource(R.string.playlist_name_taken), name = "Gym", nameTaken = false, canCreate = true, armed = true, onNameChange = {}, onCreateClick = {}, onCancel = {})
        }
    }
}
