package com.yeivikas.olyzecs.ui

import com.yeivikas.olyzecs.engine.audio.label
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import com.yeivikas.olyzecs.viewmodel.EditorViewModel
import kotlin.math.sin

// ============================================================================
//  GizmoAndGridModel.kt — Modelo de la rejilla y de los tiradores: tipos, constantes y (de)serialización del orden
// ============================================================================
//  ORIGEN: movido TAL CUAL desde `EditorScreen.kt` (Fase 3 del plan de ingeniería; ADR-022). Sin cambios de lógica.
//  Visibilidad: DEFAULT_HANDLE_ORDER, HANDLE_BADGE_CLAMP_MARGIN_DP, HandleReorderScope, MAX_LAYER_SCALE, MIN_LAYER_SCALE,
//      decodeHandleOrder, decodeHandleOrderPerLayer, encodeHandleOrder, normalizeRotationDeg pasan de `private` a
//      `internal` (se usan entre archivos del paquete).
//  El paquete SIGUE siendo `com.yeivikas.olyzecs.ui` (la carpeta `editor/` es solo organización).
// ============================================================================

/**
 * Especificación numérica de la cuadrícula de composición: columnas y
 * filas totalmente INDEPENDIENTES entre sí. Se comparte entre TODAS las
 * formas de [GridShape] — cambiar de forma no resetea estos números, así
 * que pasar de "Rectángulo" a "Redondo" mantiene la misma densidad que
 * ya tenías configurada.
 */
internal data class GridSpec(val columns: Int, val rows: Int)

/** Rango permitido para columnas y filas en el editor numérico del menú. */
internal val GRID_AXIS_RANGE = 2..16

/**
 * Las formas de guía de composición disponibles — estándar real de apps
 * premium de edición (Lightroom, Photoshop y editores de video pro traen
 * variantes parecidas: cuadrícula, diagonal, diagonal cruzada, etc.).
 * Cada forma declara cómo se llaman sus ejes editables:
 *  - `axisXLabel` es el eje principal — columnas, "tamaño" de celda, o la
 *    única cantidad de líneas que tiene sentido en las diagonales de una
 *    sola dirección. Es null cuando la forma NO tiene ningún número que
 *    editar (caso de [CROSS], que siempre es la misma cruz centrada).
 *  - `axisYLabel` es null cuando la forma geométricamente solo tiene UN
 *    grado de libertad (o ninguno) — una diagonal en una sola dirección
 *    no tiene "filas" propias, son las mismas líneas nomás con más o
 *    menos cantidad — en ese caso [GridMenu] oculta el segundo stepper
 *    en vez de mostrar un control que no haría nada, que sería peor UX
 *    que directamente no mostrarlo.
 */
internal enum class GridShape(val label: String, val axisXLabel: String?, val axisYLabel: String?) {
    RECTANGLE("Rectángulo", "Columnas", "Filas"),
    DIAGONAL_RIGHT("Diagonal ↗", "Líneas", null),
    DIAGONAL_LEFT("Diagonal ↖", "Líneas", null),
    DIAGONAL_CROSS("Diagonal cruzada", "Columnas", "Filas"),
    ROUND("Redondo", "Columnas", "Filas"),
    // Cuadrícula de celdas cuadradas parejas (estilo grilla de Blender),
    // pero plana/derecha — sin la perspectiva de "piso" del viewport 3D,
    // tal como pediste. Un solo eje ("Tamaño") define el lado de cada
    // celda; al ser cuadrada, ese mismo número gobierna ambas
    // direcciones — no necesita un segundo eje independiente.
    SQUARE("Cuadrado", "Tamaño", null),
    // Cruz de composición centrada — una sola línea vertical y una sola
    // horizontal cruzando el centro exacto del cuadro, sin densidad
    // configurable (no tiene ningún número que editar).
    CROSS("Cruz", null, null)
}

/** Orden en el que aparecen las formas en el carrusel de [GridMenu]. */
internal val GRID_SHAPES = GridShape.entries

/**
 * Cuántas formas se ven a la vez en el carrusel — el mismo hueco que
 * antes ocupaban los 3 presets de densidad, para no agrandar el menú ni
 * un dp, tal cual pediste.
 */
// Rango de escala para las manijas de "Edición > Imagen" (esquina inf.
// derecha = escala uniforme, lateral derecha = solo ancho, inferior
// centro = solo alto) y para el pellizco de dos dedos. ARREGLADO: antes
// el rango iba de 0.2x a 5x — un tope bastante bajo que se sentía en
// cualquier uso real (agrandar una capa para un fondo, o achicarla para
// un detalle chico) y que ningún editor premium (CapCut, Canva,
// Photoshop) impone en la práctica. Ahora el rango es lo bastante amplio
// como para no sentirse como un límite en absoluto — solo existe un piso
// y un techo numéricos para que el motor de render nunca reciba una
// escala 0 o negativa (eso sí rompería el dibujo), no para restringir
// ningún uso real.
internal const val MIN_LAYER_SCALE = 0.03f
// AMPLIADO de 40f a 1024f — a pedido explícito del usuario, para que el
// nuevo módulo "Zoom X" (Módulos > Cámara, ver ZoomXLevels.kt) pueda
// llegar hasta su última parada (1024×). Se sube ACÁ, el único techo real
// del campo `scale` en todo el editor, en vez de agregarle a Zoom X su
// propio límite paralelo — así el pellizco de dos dedos, las manijas de
// escala y Zoom X comparten SIEMPRE el mismo rango válido para el mismo
// campo, sin que dos mecanismos distintos puedan dejar `scale` en estados
// contradictorios entre sí.
internal const val MAX_LAYER_SCALE = 1024f

// --- La velocidad de movimiento del joystick de Control (FASE 1) ya NO
// vive acá: se movió a JoystickLayerMover.kt junto con el resto de la
// física del joystick, desacoplada de este archivo (ver el comentario
// grande en ese archivo para el detalle completo, incluyendo el bug de
// unidades que tenía la versión anterior de esta constante).

// --- Reordenar manijas del marco de edición (manija "lateral izquierda,
// medio", función reordenar/confirmar): qué función hace cada una de las
// 8 manijas (las 7 de siempre + esta) es configurable — el usuario puede
// arrastrar una manija sobre otra para intercambiarlas de lugar.
// [HandlePosition] son los 8 lugares físicos donde puede vivir una
// manija — ANTES eran 7 + 1 posición fija aparte ("lateral izquierda,
// medio", que nunca participaba del intercambio); ARREGLADO A PEDIDO
// ("todos rotan y cambian al arrastrar pero este no se mueve, quiero que
// también se reordene, claro, sin confirmar"): ahora [LEFT_MID] es una
// posición del mapa como cualquier otra, así que también se puede
// arrastrar a cualquier otro lugar (y cualquier otra manija puede
// terminar ahí) — mover la manija de reordenar de lugar solo la
// reposiciona, igual que a las demás, sin confirmar ni salir del modo
// por sí sola (eso sigue siendo un TAP simple sobre la posición que
// tenga asignado el rol [LayerHandleRole.REORDER] en cada momento, ya
// no hardcodeado a "lateral izquierda, medio"). [LayerHandleRole] es qué
// función hace cada una. [DEFAULT_HANDLE_ORDER] es el orden con el que
// arranca cualquier capa nueva o cualquier proyecto que nunca reordenó
// nada.
// Margen COMPLETO de recorte para las 8 manijas del marco de selección
// (ver [clampedHandleSlots], junto a [layerBoundingQuadPx]) — el radio
// visual del badge (11dp) + su anillo de borde (1.6dp) + un colchón
// extra (16dp) para que nunca quede pegado literalmente al filo de la
// pantalla. ÚNICA constante, usada TAL CUAL en las 4 llamadas a
// [clampedHandleSlots] (dibujo, hit-test de gestos, chequeo de pincel
// de distorsión, ancla de menús) — antes cada sitio recalculaba su
// propio margen a mano y dos de ellos (hit-test y chequeo de pincel)
// usaban solo el colchón (16dp) sin sumar el radio+anillo real del
// badge (28.6dp), un desfase real entre dónde se VE la manija y dónde
// hay que TOCARLA para activarla — más chico que el bug original
// (donde directamente desaparecía), pero el mismo tipo de problema:
// dibujo y gesto resolviendo la posición por separado. Con una sola
// constante compartida, ese desfase no puede volver a aparecer.
internal val HANDLE_BADGE_CLAMP_MARGIN_DP = 11.dp + 1.6.dp + 16.dp
// internal (no private): [ClampedHandleSlotsTest] necesita poder
// construir el mapa de resultado por nombre de posición para verificar,
// con datos reales, que cada punto medio cae exactamente sobre la línea
// entre sus dos esquinas ya recortadas (ver el fix de 14/sep/2026 en
// [clampedHandleSlots]) — sin este cambio de visibilidad el test no
// puede referirse a estos 8 valores desde fuera de este archivo.
internal enum class HandlePosition { TOP_LEFT, TOP_MID, TOP_RIGHT, RIGHT_MID, BOTTOM_RIGHT, BOTTOM_MID, BOTTOM_LEFT, LEFT_MID }
internal enum class LayerHandleRole { EDIT, DELETE, ROTATE, RESIZE_UNIFORM, RESIZE_WIDTH, RESIZE_HEIGHT, RESTORE, REORDER }
// Alcance elegido en la mini-ventana que abre la manija de reordenar:
// "Solo aquí" guarda el nuevo orden únicamente para la capa que se
// estaba editando; "Todos" lo guarda como el orden por defecto de
// cualquier capa que no tenga ya un orden propio guardado.
internal enum class HandleReorderScope { ONLY_HERE, ALL }
internal val DEFAULT_HANDLE_ORDER: Map<HandlePosition, LayerHandleRole> = mapOf(
    HandlePosition.TOP_LEFT to LayerHandleRole.EDIT,
    HandlePosition.TOP_MID to LayerHandleRole.RESTORE,
    HandlePosition.TOP_RIGHT to LayerHandleRole.DELETE,
    HandlePosition.RIGHT_MID to LayerHandleRole.RESIZE_WIDTH,
    HandlePosition.BOTTOM_RIGHT to LayerHandleRole.RESIZE_UNIFORM,
    HandlePosition.BOTTOM_MID to LayerHandleRole.RESIZE_HEIGHT,
    HandlePosition.BOTTOM_LEFT to LayerHandleRole.ROTATE,
    HandlePosition.LEFT_MID to LayerHandleRole.REORDER
)

// --- Puente entre el orden de manijas de esta pantalla (enums privados
// HandlePosition/LayerHandleRole) y el formato que persiste EditorViewModel/
// ProjectStorage (Map<String, String>, ver [EditorViewModel.updateHandleOrder]).
// Antes de esto no existía ninguna conversión: el orden reordenado vivía
// solo en las variables `remember` de esta pantalla y nunca llegaba al
// ViewModel, así que se perdía al cerrar y reabrir el proyecto. `decode*`
// ignora silenciosamente cualquier clave/valor que no matchee un enum
// vigente (por ejemplo si en el futuro se agrega o saca un rol/posición)
// en vez de romper la carga del proyecto.
internal fun encodeHandleOrder(order: Map<HandlePosition, LayerHandleRole>): Map<String, String> =
    order.entries.associate { (position, role) -> position.name to role.name }

internal fun decodeHandleOrder(order: Map<String, String>): Map<HandlePosition, LayerHandleRole> =
    order.entries.mapNotNull { (positionName, roleName) ->
        val position = runCatching { HandlePosition.valueOf(positionName) }.getOrNull()
        val role = runCatching { LayerHandleRole.valueOf(roleName) }.getOrNull()
        if (position != null && role != null) position to role else null
    }.toMap()

internal fun decodeHandleOrderPerLayer(
    perLayer: Map<String, Map<String, String>>
): Map<String, Map<HandlePosition, LayerHandleRole>> =
    perLayer.mapValues { (_, order) -> decodeHandleOrder(order) }

// --- Rotación libre 360°: antes `rotation` se recortaba con
// .coerceIn(-180f, 180f), lo que hacía que el giro se "trabara" en seco
// al llegar a ±180° (el dedo seguía moviéndose pero la capa ya no
// respondía). Pedido explícito: que gire completo, sin tope, en
// cualquier dirección. En vez de dejar crecer el float sin límite
// (impreciso a largo plazo y feo de mostrar en el slider de -180..180),
// se NORMALIZA a un rango equivalente de -180 a 180 después de cada
// actualización — mismo ángulo visual, mismo comportamiento fluido, sin
// límite de vueltas y sin que el número crezca indefinidamente.
internal fun normalizeRotationDeg(angle: Float): Float {
    var a = angle % 360f
    if (a > 180f) a -= 360f
    if (a <= -180f) a += 360f
    return a
}

internal const val GRID_CAROUSEL_VISIBLE = 3
