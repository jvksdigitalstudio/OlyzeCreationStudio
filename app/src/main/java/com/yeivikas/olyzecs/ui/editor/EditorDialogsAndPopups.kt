package com.yeivikas.olyzecs.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.yeivikas.olyzecs.R
import com.yeivikas.olyzecs.viewmodel.SaveState
import kotlin.math.sin

// ============================================================================
//  EditorDialogsAndPopups.kt — Popups y diálogos del editor: posición del popup, estado de guardado, añadir pista y renombrar
// ============================================================================
//  ORIGEN: movido TAL CUAL desde `EditorScreen.kt` (Fase 3 del plan de ingeniería; ADR-022). Sin cambios de lógica.
//  Visibilidad: AddTrackDialog, RenameProjectDialog, SaveStatusLabel pasan de `private` a `internal` (se usan entre
//      archivos del paquete).
//  El paquete SIGUE siendo `com.yeivikas.olyzecs.ui` (la carpeta `editor/` es solo organización).
// ============================================================================

/**
 * Centra el Popup horizontalmente bajo su ancla (no alineado al borde
 * izquierdo, como el popup angosto de capa en TimelineView.kt —
 * ese sirve para paneles angostos pegados a un ícono chico; este menú es
 * más ancho que el ícono de cuadrícula que lo abre, así que centrarlo se
 * ve mejor). Recorta contra los bordes de la pantalla para que nunca
 * quede cortado si el ícono está cerca del borde derecho.
 */
internal class BelowAnchorCenteredPopupPositionProvider(
    private val gapPx: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val anchorCenterX = anchorBounds.left + anchorBounds.width / 2
        var x = anchorCenterX - popupContentSize.width / 2
        x = x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val y = anchorBounds.bottom + gapPx
        return IntOffset(x, y)
    }
}

@Composable
internal fun SaveStatusLabel(saveState: SaveState) {
    val (text, color) = when (saveState) {
        is SaveState.Idle -> "" to Color.Transparent
        is SaveState.Saving -> "Guardando…" to MaterialTheme.colorScheme.onSurfaceVariant
        is SaveState.Saved -> "Guardado" to MaterialTheme.colorScheme.primary
        is SaveState.Error -> "No se pudo guardar" to MaterialTheme.colorScheme.error
    }
    if (text.isNotEmpty()) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

/**
 * Ventana que abre el "+" de la fila de agregar pista, debajo del master
 * en el timeline. El "+" crea CAPAS NUEVAS (como en la playlist de FL Studio
 * Mobile): "Imagen" una capa de imagen y "Audio" una capa de audio, tantas
 * como se quieran. Cargar otro clip en una capa de audio ya existente NO se
 * hace desde acá, sino tocando su carril (botón "+Clip" / doble toque).
 *
 * Ya no dice "Agregar pista" (término de producción musical) — cada opción
 * es directamente la acción en sí, con su propio ícono real. Modelo 3D /
 * Grabar audio se suman como filas nuevas más adelante, en este mismo
 * diálogo.
 */
@Composable
internal fun AddTrackDialog(
    onDismiss: () -> Unit,
    onImportImageClick: () -> Unit,
    onImportAudioClick: () -> Unit
) {
    // Tamaño fijo y cuadrado (ancho == alto aprox.), como el popup
    // compacto de FL Studio Mobile — antes usaba fillMaxWidth() y se
    // estiraba al ancho de pantalla completo, quedando una franja
    // horizontal en vez de una ventana cuadrada.
    val dialogSize = 260.dp
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RectangleShape, tonalElevation = 6.dp) {
            Column(
                modifier = Modifier
                    .width(dialogSize)
                    .height(dialogSize)
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Antes decía "Agregar pista" (término de producción
                    // musical, no aplica a esta app de películas) y el "+"
                    // vivía suelto como botón flotante en la esquina de la
                    // pantalla. Ahora "Imagen" es directamente la opción
                    // clickeable, sin ese título — con su ícono real de
                    // imagen (antes tenía el "+" genérico, que ahora queda
                    // reservado como glifo de "agregar pista" en general,
                    // no de esta opción en particular).
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onImportImageClick)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_image_placeholder),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Imagen", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_close),
                            contentDescription = "Cerrar",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // --- "Audio": crea una capa de audio NUEVA. Dispara el
                // selector nativo de archivos (`onImportAudioClick` →
                // `pickAudioLauncher` en MainActivity → `viewModel.importAudio`).
                // Más clips en una capa existente se cargan desde su carril.
                // Mismo ícono (`ic_music_note`) que el reproductor flotante de
                // audio.
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onImportAudioClick)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_music_note),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Audio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Diálogo compacto para renombrar el proyecto actual desde dentro del editor. */
@Composable
internal fun RenameProjectDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialName) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RectangleShape, tonalElevation = 6.dp) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Renombrar proyecto", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) { Text("Guardar") }
                }
            }
        }
    }
}
