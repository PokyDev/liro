package com.liro.ui.feature.update

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liro.R
import com.liro.ui.components.EmptyState
import com.liro.ui.components.rememberAnimationsOff
import com.liro.ui.theme.LiroTheme

/**
 * Capa a pantalla completa sobre la app: aviso de versión nueva, progreso de la actualización y éxito tras instalarla.
 * Se desvanece al cerrarse. Abre el instalador del sistema y los Ajustes de "instalar apps desconocidas".
 */
@Composable
fun UpdateRoute(viewModel: UpdateViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val downloaded by viewModel.downloaded.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val installer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onInstallerReturned()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onPermissionReturned()
    }
    LaunchedEffect(state) {
        val apk = (state as? UpdateUiState.Installing)?.apk ?: return@LaunchedEffect
        installer.launch(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(apk, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    // Mientras se descarga o se instala, Back no cierra (se perdería el trabajo); en el resto equivale a cerrar.
    val busy = state is UpdateUiState.Downloading || state is UpdateUiState.Verifying || state is UpdateUiState.Installing
    BackHandler(enabled = state != UpdateUiState.Hidden) { if (!busy) viewModel.onDismiss() }

    // El último estado visible se conserva para que el fundido de salida no muestre una pantalla vacía.
    var shown by remember { mutableStateOf(state) }
    if (state != UpdateUiState.Hidden) shown = state
    AnimatedVisibility(
        visible = state != UpdateUiState.Hidden,
        enter = fadeIn(tween(300, easing = EaseInOut)),
        exit = fadeOut(tween(300, easing = EaseInOut)),
        modifier = modifier,
    ) {
        UpdateScreen(
            state = shown,
            downloaded = { downloaded },
            onUpdate = viewModel::onUpdate,
            onDismiss = viewModel::onDismiss,
            onAllowInstall = {
                permission.launch(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
                )
            },
            onInstallAgain = viewModel::onInstallAgain,
        )
    }
}

/** Cada fase tiene su título; dentro de una fase solo cambian la ilustración, el mensaje y los controles. */
private enum class Phase { Prompt, Working, Failed, Done }

private val UpdateUiState.phase: Phase
    get() = when (this) {
        is UpdateUiState.Available, UpdateUiState.Hidden -> Phase.Prompt
        is UpdateUiState.Failed -> Phase.Failed
        is UpdateUiState.Success -> Phase.Done
        else -> Phase.Working
    }

@Composable
fun UpdateScreen(
    state: UpdateUiState,
    downloaded: () -> Long,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
    onAllowInstall: () -> Unit,
    onInstallAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Surface consume los toques: la app de debajo no responde mientras la capa está delante.
    Surface(color = MaterialTheme.colorScheme.background, modifier = modifier.fillMaxSize()) {
        // Fundido entre fases; dentro de una fase el contenido recibe el estado nuevo sin repetir el fundido.
        AnimatedContent(
            targetState = state,
            contentKey = { it.phase },
            transitionSpec = { fadeIn(tween(400, easing = EaseInOut)) togetherWith fadeOut(tween(400, easing = EaseInOut)) },
            label = "updatePhase",
            modifier = Modifier.safeDrawingPadding(),
        ) { s ->
            when (s.phase) {
                Phase.Prompt -> {
                    val available = s as? UpdateUiState.Available ?: return@AnimatedContent
                    EmptyState(
                        illustration = R.drawable.ic_update_available,
                        title = stringResource(R.string.update_available_title),
                        message = stringResource(R.string.update_available_message, available.version),
                        action = {
                            Actions(
                                primary = stringResource(R.string.update_action),
                                onPrimary = onUpdate,
                                secondary = stringResource(R.string.update_ignore),
                                onSecondary = onDismiss,
                                caption = if (available.sizeBytes > 0) {
                                    stringResource(R.string.update_size, fileSize(available.sizeBytes))
                                } else {
                                    null
                                },
                            )
                        },
                    )
                }
                Phase.Working -> EmptyState(
                    art = { WorkingArt(s) },
                    title = stringResource(R.string.update_working_title),
                    message = when (s) {
                        is UpdateUiState.NeedsPermission -> stringResource(R.string.update_permission_message)
                        is UpdateUiState.InstallPending -> stringResource(R.string.update_pending_message, s.version)
                        else -> stringResource(R.string.update_working_message)
                    },
                    action = {
                        Crossfade(targetState = s.waiting, label = "updateControls") { waiting ->
                            if (waiting) {
                                Actions(
                                    primary = stringResource(
                                        if (s is UpdateUiState.NeedsPermission) R.string.update_permission_action else R.string.update_install_action,
                                    ),
                                    onPrimary = if (s is UpdateUiState.NeedsPermission) onAllowInstall else onInstallAgain,
                                    secondary = stringResource(R.string.update_later),
                                    onSecondary = onDismiss,
                                )
                            } else {
                                Progress(s, downloaded)
                            }
                        }
                    },
                )
                Phase.Failed -> EmptyState(
                    illustration = R.drawable.ic_update_error,
                    title = stringResource(R.string.update_failed_title),
                    message = stringResource(R.string.update_failed_message),
                    action = {
                        Actions(
                            primary = stringResource(R.string.retry),
                            onPrimary = onUpdate,
                            secondary = stringResource(R.string.update_later),
                            onSecondary = onDismiss,
                        )
                    },
                )
                Phase.Done -> {
                    val success = s as? UpdateUiState.Success ?: return@AnimatedContent
                    EmptyState(
                        illustration = R.drawable.ic_update_done,
                        title = stringResource(R.string.update_done_title),
                        message = stringResource(R.string.update_done_message, success.version),
                        action = {
                            Actions(primary = stringResource(R.string.update_done_action), onPrimary = onDismiss)
                        },
                    )
                }
            }
        }
    }
}

/** Esperando al usuario (permiso o instalador cancelado): botones en lugar de la barra. */
private val UpdateUiState.waiting: Boolean
    get() = this is UpdateUiState.NeedsPermission || this is UpdateUiState.InstallPending

/** La ilustración cambia con cada paso; al descargar, la flecha baja una y otra vez hacia la bandeja. */
@Composable
private fun WorkingArt(state: UpdateUiState) {
    val art = when (state) {
        is UpdateUiState.Downloading -> 0
        is UpdateUiState.Verifying, is UpdateUiState.NeedsPermission -> R.drawable.ic_update_verify
        else -> R.drawable.ic_update_install
    }
    Crossfade(targetState = art, animationSpec = tween(350, easing = EaseInOut), label = "updateArt") { res ->
        if (res == 0) DownloadArt() else Illustration(res)
    }
}

@Composable
private fun DownloadArt() {
    val drop: () -> Float = if (rememberAnimationsOff()) {
        { 0f }
    } else {
        val transition = rememberInfiniteTransition(label = "updateArrow")
        val value = transition.animateFloat(
            initialValue = -6f,
            targetValue = 6f,
            animationSpec = infiniteRepeatable(tween(900, easing = EaseInOut), RepeatMode.Reverse),
            label = "updateArrowDrop",
        )
        value::value
    }
    Box {
        Illustration(R.drawable.ic_update_tray)
        Illustration(R.drawable.ic_update_arrow, Modifier.graphicsLayer { translationY = drop() * density })
    }
}

@Composable
private fun Illustration(@DrawableRes res: Int, modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(res),
        contentDescription = null, // decorativa: el título y el mensaje lo dicen
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(120.dp),
    )
}

/** Barra y, debajo, el paso en curso. Los bytes se leen aquí y en la barra, no en la raíz de la pantalla. */
@Composable
private fun Progress(state: UpdateUiState, downloaded: () -> Long) {
    val total = (state as? UpdateUiState.Downloading)?.sizeBytes ?: 0L
    Column(
        modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = {
                if (state is UpdateUiState.Downloading) {
                    if (total > 0) (downloaded().toFloat() / total).coerceIn(0f, 1f) else 0f
                } else {
                    1f
                }
            },
            color = MaterialTheme.colorScheme.primaryContainer,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(6.dp),
        )
        Spacer(Modifier.height(12.dp))
        val step = when (state) {
            is UpdateUiState.Downloading -> {
                val done = downloaded()
                if (done == 0L) {
                    stringResource(R.string.update_step_connecting)
                } else {
                    stringResource(R.string.update_step_downloading, fileSize(done), fileSize(total))
                }
            }
            is UpdateUiState.Verifying -> stringResource(R.string.update_step_verifying)
            else -> stringResource(R.string.update_step_installing)
        }
        Text(
            text = step,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Acción principal en Mint a todo el ancho (máx. 320 dp) y, debajo, la secundaria como texto. */
@Composable
private fun Actions(
    primary: String,
    onPrimary: () -> Unit,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    caption: String? = null,
) {
    Column(
        modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Button(
            onClick = onPrimary,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Text(primary, style = MaterialTheme.typography.titleMedium)
        }
        if (secondary != null) {
            TextButton(
                onClick = onSecondary,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(secondary, style = MaterialTheme.typography.titleSmall)
            }
        }
        if (caption != null) {
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun fileSize(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

@Preview(name = "Aviso · oscuro", showSystemUi = true)
@Composable
private fun UpdateAvailableDarkPreview() = UpdatePreview(UpdateUiState.Available("1.3-alpha", 4_000_000), darkTheme = true)

@Preview(name = "Aviso · claro", showSystemUi = true)
@Composable
private fun UpdateAvailableLightPreview() = UpdatePreview(UpdateUiState.Available("1.3-alpha", 4_000_000), darkTheme = false)

@Preview(name = "Descargando · oscuro", showSystemUi = true)
@Composable
private fun UpdateDownloadingDarkPreview() = UpdatePreview(UpdateUiState.Downloading("1.3-alpha", 4_000_000), darkTheme = true)

@Preview(name = "Descargando · claro", showSystemUi = true)
@Composable
private fun UpdateDownloadingLightPreview() = UpdatePreview(UpdateUiState.Downloading("1.3-alpha", 4_000_000), darkTheme = false)

@Preview(name = "Permiso", showSystemUi = true)
@Composable
private fun UpdatePermissionPreview() = UpdatePreview(UpdateUiState.NeedsPermission("1.3-alpha"), darkTheme = true)

@Preview(name = "Error", showSystemUi = true)
@Composable
private fun UpdateFailedPreview() = UpdatePreview(UpdateUiState.Failed("1.3-alpha"), darkTheme = false)

@Preview(name = "Listo", showSystemUi = true)
@Composable
private fun UpdateSuccessPreview() = UpdatePreview(UpdateUiState.Success("1.3-alpha"), darkTheme = true)

@Composable
private fun UpdatePreview(state: UpdateUiState, darkTheme: Boolean) {
    LiroTheme(darkTheme = darkTheme) {
        UpdateScreen(
            state = state,
            downloaded = { 2_100_000 },
            onUpdate = {},
            onDismiss = {},
            onAllowInstall = {},
            onInstallAgain = {},
        )
    }
}
