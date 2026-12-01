package com.yeivikas.olyzecs.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.yeivikas.olyzecs.engine.distortion.DistortionField
import com.yeivikas.olyzecs.engine.distortion.DistortionFreezeMask
import androidx.compose.ui.geometry.Offset
import kotlin.math.sin

// ============================================================================
//  GestureBridges.kt — Puentes de gestos de las herramientas Extrusión 3D y Distortion
// ============================================================================
//  ORIGEN: movido TAL CUAL desde `EditorScreen.kt` (Fase 3 del plan de ingeniería; ADR-022). Sin cambios de lógica.
//  El paquete SIGUE siendo `com.yeivikas.olyzecs.ui` (la carpeta `editor/` es solo organización).
// ============================================================================

/**
 * Puente liviano entre el gesto de arrastre/pellizco del canvas
 * principal (definido acá arriba, en el cuerpo de [EditorScreen]) y el
 * estado de rotación de la ventana flotante "Básico"
 * ([Basico3DFloatingWindow], varios composables más abajo en el árbol).
 *
 * En vez de mover TODO el estado de edición 3D (rotaciones,
 * profundidad, bisel, bitmaps en memoria, debounce de guardado) hacia
 * arriba y rehacer la firma de [Basico3DFloatingWindow] para pasarlo de
 * nuevo hacia abajo, [Basico3DFloatingWindow] simplemente se "registra"
 * acá con dos callbacks mientras está en pantalla (ver su
 * DisposableEffect) y se da de baja (todo a null/false) al salir de
 * la pestaña "Básico" o cambiar de capa. El canvas solo necesita saber
 * SI hay alguien escuchando ([active], para decidir si dibuja el
 * marco normal de "mover/escalar/rotar" o entra en modo orbital sin
 * marco) y, si lo hay, delegarle los grados de arrastre/pellizco —
 * quién los usa y cómo (currentParams, debounce de guardado, etc.) es
 * un detalle que [Basico3DFloatingWindow] resuelve por su cuenta.
 */
internal class Extrude3DGestureBridge {
    var active by mutableStateOf(false)

    /** Arrastre de 1+ dedos: gira el cuerpo 3D (izq/der → Y, arriba/abajo → X), como orbitar una cámara. */
    var onOrbitDrag: ((dxDeg: Float, dyDeg: Float) -> Unit)? = null

    /** Giro de 2 dedos (el mismo gesto que rotaría la capa en 2D): acá gira el eje Z del cuerpo 3D. */
    var onTwistDrag: ((dzDeg: Float) -> Unit)? = null
}

/**
 * Mismo patrón y mismo motivo que [Extrude3DGestureBridge] (ver su
 * comentario grande arriba), ahora para la categoría "Distorsión" de la
 * pestaña "Efectos" ([DistortionPanel]): mientras está activo, el gesto
 * de UN dedo sobre el canvas deja de mover/escalar la capa y pasa a
 * pintar un trazo de la herramienta elegida — [onStrokeStart]/
 * [onStrokeMove]/[onStrokeEnd] reciben la posición ya convertida a
 * coordenadas UV de la capa (0..1, ver [screenPointToLayerUv]), no
 * píxeles de pantalla, porque el motor de deformación
 * ([com.yeivikas.olyzecs.engine.distortion.DistortionField]) trabaja
 * enteramente en UV — resolución-independiente entre la vista previa
 * chica y el bitmap final. Con 2 dedos, en cambio, el gesto SÍ sigue
 * moviendo/escalando/rotando la capa con total libertad (pellizco +
 * giro, igual que el resto de los modos) — solo 1 dedo pinta.
 */
internal class DistortionGestureBridge {
    var active by mutableStateOf(false)
    var onStrokeStart: ((Offset) -> Unit)? = null
    var onStrokeMove: ((Offset) -> Unit)? = null
    var onStrokeEnd: (() -> Unit)? = null

    // --- Deshacer/rehacer de Distorsión, subidos hasta acá para que la
    // barra superior (el mismo ↩/↪ que ya existía para deshacer/rehacer
    // "de proyecto" — transform/keyframes/orden/visibilidad, ver
    // `viewModel.undo()`/`redo()`) pueda reusarse también para esto, en
    // vez de duplicar los botones abajo del todo en el propio
    // DistortionPanel. A PEDIDO DEL USUARIO: tener DOS pares de flechas
    // de deshacer/rehacer en pantalla a la vez (una arriba siempre
    // visible, otra propia de Distorsión más abajo) es justo el tipo de
    // affordance duplicada/confusa que no debería pasar un review
    // profesional — con esto queda un solo control, que cambia de
    // "objetivo" según qué esté activo.
    //
    // Mismo patrón que `onStrokeStart`/`onStrokeMove`/`onStrokeEnd`
    // arriba: DistortionPanel es dueño real del historial (su propio
    // `undoStack`/`redoStack` de [DistortionField], ver ese archivo),
    // acá solo se publican los callbacks + el estado de habilitado para
    // que la barra superior los invoque sin conocer nada de mallas de
    // distorsión.
    var onUndo: (() -> Unit)? = null
    var onRedo: (() -> Unit)? = null
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)

    // --- Overlay visual de "congelar zona" (bloque `distortionBridge.
    // freezeModeActive` dentro del Box principal del canvas, en
    // EditorScreen) — DistortionPanel es dueño real de la máscara (vive
    // en su propio `remember`), acá solo se publica una REFERENCIA + un
    // contador de versión para que el overlay sepa cuándo volver a
    // leerla. La máscara se muta in-place (no es un MutableState en sí
    // misma, ver DistortionFreezeMask), así que sin el contador de
    // versión el overlay nunca se enteraría de un trazo nuevo.
    var freezeMask by mutableStateOf<DistortionFreezeMask?>(null)
    var freezeMaskVersion by mutableStateOf(0)
    var freezeModeActive by mutableStateOf(false)

    // --- "Eliminar" desde la ventana flotante, A PEDIDO EXPLÍCITO DEL
    // USUARIO cuando "Distorsión" pasó a tener ventana propia (ver
    // [DistortionFloatingWindow]). Mismo criterio EXACTO que
    // `onUndo`/`onRedo` de arriba: `resetAll()` es una función LOCAL
    // dentro de [DistortionPanel] (dueño real del historial/malla), y el
    // botón "Eliminar" vive en el chrome de [FloatingToolWindow], por
    // fuera de ese composable — no hay forma de llamar una función local
    // de otro composable directamente, así que se publica acá, igual que
    // ya se hace con deshacer/rehacer.
    var onResetRequested: (() -> Unit)? = null
}
