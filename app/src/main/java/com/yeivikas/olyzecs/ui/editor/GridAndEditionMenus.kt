package com.yeivikas.olyzecs.ui

import android.graphics.Bitmap
import com.yeivikas.olyzecs.engine.audio.label
import com.yeivikas.olyzecs.engine.audio.track
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.yeivikas.olyzecs.ui.theme.BrandPurpleLight
import com.yeivikas.olyzecs.ui.theme.SurfaceTintedElevated
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.yeivikas.olyzecs.R
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
//  GridAndEditionMenus.kt — Rejilla y menús de la barra superior (Edición y Rejilla): cálculo, dibujo, controles y diálogos
// ============================================================================
//  ORIGEN: movido TAL CUAL desde `EditorScreen.kt` (Fase 3 del plan de ingeniería; ADR-022). Sin cambios de lógica.
//  Visibilidad: EdicionMenu, GRID_AXIS_RANGE, GRID_CAROUSEL_VISIBLE, GRID_SHAPES, GridMenu, GridShape, GridSpec,
//      gridLineDrawColor, layerAabbHalfExtentsPx, rasterizeGridBitmap, snapTranslateToGrid pasan de `private` a `internal`
//      (se usan entre archivos del paquete).
//  El paquete SIGUE siendo `com.yeivikas.olyzecs.ui` (la carpeta `editor/` es solo organización).
// ============================================================================

/**
 * Posiciones en píxeles (del box del canvas) de las líneas de guía de
 * `shape`/`spec` — SOLO para las formas rectilíneas (líneas rectas
 * horizontales/verticales: [GridShape.RECTANGLE], [GridShape.SQUARE],
 * [GridShape.CROSS]), que son las que tiene sentido "imantar" al
 * arrastrar una capa. Las formas diagonales/redondas ([GridShape.
 * DIAGONAL_RIGHT]/[DIAGONAL_LEFT]/[DIAGONAL_CROSS]/[ROUND]) no tienen
 * líneas rectas paralelas a los ejes, así que no participan del snap —
 * quedan puramente visuales, como antes. Mismas fórmulas exactas que
 * [drawGridGuides] usa para DIBUJAR cada forma, para que el imán caiga
 * siempre justo sobre la línea que el usuario ve, sin desvíos.
 */
private fun gridSnapLinesPx(
    shape: GridShape,
    spec: GridSpec,
    boxWidthPx: Float,
    boxHeightPx: Float
): Pair<List<Float>, List<Float>> {
    val columns = spec.columns.coerceAtLeast(1)
    val rows = spec.rows.coerceAtLeast(1)
    return when (shape) {
        GridShape.RECTANGLE -> {
            val verticalLines = (1 until columns).map { boxWidthPx * it / columns }
            val horizontalLines = (1 until rows).map { boxHeightPx * it / rows }
            verticalLines to horizontalLines
        }
        GridShape.SQUARE -> {
            // Mismo cálculo de celda cuadrada + margen centrado que
            // drawGridGuides (rama SQUARE) — ver ese comentario para el
            // detalle de por qué se reparte el sobrante mitad/mitad.
            val cell = (boxWidthPx / columns).coerceAtLeast(1f)
            val verticalLines = mutableListOf<Float>()
            val colsFit = (boxWidthPx / cell).toInt().coerceAtLeast(1)
            val xMargin = (boxWidthPx - colsFit * cell) / 2f
            var x = xMargin + cell
            val xEnd = boxWidthPx - xMargin - cell * 0.5f
            while (x < xEnd) {
                verticalLines += x
                x += cell
            }
            val horizontalLines = mutableListOf<Float>()
            val rowsFit = (boxHeightPx / cell).toInt().coerceAtLeast(1)
            val yMargin = (boxHeightPx - rowsFit * cell) / 2f
            var y = yMargin + cell
            val yEnd = boxHeightPx - yMargin - cell * 0.5f
            while (y < yEnd) {
                horizontalLines += y
                y += cell
            }
            verticalLines to horizontalLines
        }
        GridShape.CROSS -> listOf(boxWidthPx / 2f) to listOf(boxHeightPx / 2f)
        else -> emptyList<Float>() to emptyList()
    }
}

/**
 * Semi-ancho/alto en píxeles del AABB (bounding box alineado a los ejes)
 * de la capa en pantalla — el mismo criterio de tamaño que usa
 * [hitTestLayerAt] (fitScaleX/Y según el aspect ratio de la imagen vs.
 * el del box, `scale`/`scaleX`/`scaleY` de las manijas), pero además
 * proyectado a través de la rotación: si la capa está girada, su caja
 * VISIBLE (la que el ojo ve como "los bordes de la imagen") es más
 * ancha/alta que su caja local sin rotar — es la fórmula estándar de
 * AABB de un rectángulo rotado (`|w·cosθ| + |h·sinθ|`). Necesario para
 * que el snap de BORDES (ver [snapTranslateToGrid]) enganche donde el
 * usuario realmente ve el borde, no donde estaría si la capa no
 * hubiera girado.
 */
internal fun layerAabbHalfExtentsPx(
    imageWidthPx: Int,
    imageHeightPx: Int,
    scale: Float,
    scaleX: Float,
    scaleY: Float,
    rotationDeg: Float,
    boxWidthPx: Float,
    boxHeightPx: Float
): Pair<Float, Float> {
    if (imageWidthPx <= 0 || imageHeightPx <= 0 || boxWidthPx <= 0f || boxHeightPx <= 0f) return 0f to 0f
    val imageAspect = imageWidthPx.toFloat() / imageHeightPx.toFloat()
    val viewportAspect = boxWidthPx / boxHeightPx
    val fitScaleX: Float
    val fitScaleY: Float
    if (imageAspect > viewportAspect) {
        fitScaleX = 2f
        fitScaleY = 2f * viewportAspect / imageAspect
    } else {
        fitScaleY = 2f
        fitScaleX = 2f * imageAspect / viewportAspect
    }
    val localHalfWidthNdc = kotlin.math.abs(0.5f * fitScaleX * scale * scaleX)
    val localHalfHeightNdc = kotlin.math.abs(0.5f * fitScaleY * scale * scaleY)
    val rad = Math.toRadians(rotationDeg.toDouble())
    val cosA = kotlin.math.abs(cos(rad)).toFloat()
    val sinA = kotlin.math.abs(sin(rad)).toFloat()
    val aabbHalfWidthNdc = localHalfWidthNdc * cosA + localHalfHeightNdc * sinA
    val aabbHalfHeightNdc = localHalfWidthNdc * sinA + localHalfHeightNdc * cosA
    return (aabbHalfWidthNdc * boxWidthPx / 2f) to (aabbHalfHeightNdc * boxHeightPx / 2f)
}

/**
 * Snap magnético al arrastrar una capa con la cuadrícula activa — mismo
 * comportamiento estándar de apps premium de edición/diseño (Figma,
 * Photoshop, etc.): mientras CUALQUIERA de los 3 puntos de referencia
 * del objeto en cada eje — borde inicial, centro, o borde final — pasa
 * cerca de una línea de la cuadrícula (dentro de [snapThresholdPx]), el
 * objeto entero se corre lo justo para que ESE punto quede exactamente
 * sobre la línea. Cada eje (X e Y) se evalúa por separado — el objeto
 * puede engancharse por su borde izquierdo en X y por su centro en Y al
 * mismo tiempo, por ejemplo. Si ningún punto de un eje cae lo bastante
 * cerca de ninguna línea de ese eje, ese eje no se toca. Si no hay
 * ninguna línea lo bastante cerca en NINGÚN eje, devuelve
 * `translateX`/`translateY` sin tocar.
 *
 * `halfWidthPx`/`halfHeightPx` — semi-ancho/alto del AABB de la capa en
 * píxeles (ver [layerAabbHalfExtentsPx]) — son los que definen dónde
 * caen sus bordes izq/der/arriba/abajo a partir del centro.
 *
 * `parallaxFactor` entra en la cuenta porque el centro real en pantalla
 * de una capa con paralaje no es `translateX`/`translateY` directo —
 * ver la misma fórmula en [layerBoundingQuadPx] (`centerX = translateX *
 * parallaxFactor`). Con `parallaxFactor == 0` (o el box sin tamaño
 * todavía) no hay snap posible y se devuelve tal cual, para no dividir
 * por cero.
 */
internal fun snapTranslateToGrid(
    translateX: Float,
    translateY: Float,
    parallaxFactor: Float,
    halfWidthPx: Float,
    halfHeightPx: Float,
    boxWidthPx: Float,
    boxHeightPx: Float,
    shape: GridShape,
    spec: GridSpec,
    snapThresholdPx: Float
): Pair<Float, Float> {
    if (parallaxFactor == 0f || boxWidthPx <= 0f || boxHeightPx <= 0f) return translateX to translateY
    val (verticalLines, horizontalLines) = gridSnapLinesPx(shape, spec, boxWidthPx, boxHeightPx)

    // Busca, entre los 3 puntos candidatos de un eje (borde inicial,
    // centro, borde final) y todas las líneas de ese eje, el corrimiento
    // (línea - candidato) MÁS CHICO en valor absoluto que además esté
    // dentro del umbral — ese corrimiento, aplicado al centro, es lo que
    // hace falta para que el candidato más cercano quede EXACTO sobre su
    // línea más cercana.
    fun bestShift(candidates: List<Float>, lines: List<Float>): Float? {
        var best: Float? = null
        for (candidate in candidates) {
            val nearestLine = lines.minByOrNull { kotlin.math.abs(it - candidate) } ?: continue
            val diff = nearestLine - candidate
            if (kotlin.math.abs(diff) <= snapThresholdPx && (best == null || kotlin.math.abs(diff) < kotlin.math.abs(best))) {
                best = diff
            }
        }
        return best
    }

    var snappedX = translateX
    if (verticalLines.isNotEmpty()) {
        val centerPxX = (translateX * parallaxFactor + 1f) / 2f * boxWidthPx
        val candidatesX = listOf(centerPxX - halfWidthPx, centerPxX, centerPxX + halfWidthPx)
        val shift = bestShift(candidatesX, verticalLines)
        if (shift != null) {
            val snappedNdcX = (centerPxX + shift) / boxWidthPx * 2f - 1f
            snappedX = (snappedNdcX / parallaxFactor).coerceIn(-2f, 2f)
        }
    }

    var snappedY = translateY
    if (horizontalLines.isNotEmpty()) {
        val centerPxY = (1f - translateY * parallaxFactor) / 2f * boxHeightPx
        val candidatesY = listOf(centerPxY - halfHeightPx, centerPxY, centerPxY + halfHeightPx)
        val shift = bestShift(candidatesY, horizontalLines)
        if (shift != null) {
            val snappedNdcY = 1f - 2f * (centerPxY + shift) / boxHeightPx
            snappedY = (snappedNdcY / parallaxFactor).coerceIn(-2f, 2f)
        }
    }

    return snappedX to snappedY
}

/**
 * Dibuja las guías de `shape` con la densidad de `spec` dentro del
 * DrawScope actual — función ÚNICA y compartida entre el overlay real
 * del canvas del editor y las miniaturas de vista previa del carrusel
 * del menú, para que la vista previa sea SIEMPRE fiel a lo que se ve en
 * el canvas de verdad, sin sorpresas.
 */
private fun DrawScope.drawGridGuides(shape: GridShape, spec: GridSpec, color: Color, strokeWidth: Float) {
    val columns = spec.columns.coerceAtLeast(1)
    val rows = spec.rows.coerceAtLeast(1)
    when (shape) {
        GridShape.RECTANGLE -> {
            for (i in 1 until columns) {
                val x = size.width * i / columns
                drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth)
            }
            for (i in 1 until rows) {
                val y = size.height * i / rows
                drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth)
            }
        }
        GridShape.DIAGONAL_RIGHT -> drawDiagonalGuideLines(columns, ascending = true, color, strokeWidth)
        GridShape.DIAGONAL_LEFT -> drawDiagonalGuideLines(columns, ascending = false, color, strokeWidth)
        GridShape.DIAGONAL_CROSS -> {
            // Las dos direcciones juntas — Columnas controla un sentido,
            // Filas el otro, totalmente independientes entre sí, tal
            // como confirmaste que debía ser esta opción (aparte de las
            // diagonales de una sola dirección, no el resultado de
            // "activar las dos a la vez").
            drawDiagonalGuideLines(columns, ascending = true, color, strokeWidth)
            drawDiagonalGuideLines(rows, ascending = false, color, strokeWidth)
        }
        GridShape.ROUND -> {
            val cellW = size.width / columns
            val cellH = size.height / rows
            val radius = minOf(cellW, cellH) / 2f
            for (r in 0 until rows) {
                for (c in 0 until columns) {
                    val center = Offset((c + 0.5f) * cellW, (r + 0.5f) * cellH)
                    drawCircle(color = color, radius = radius, center = center, style = Stroke(width = strokeWidth))
                }
            }
        }
        GridShape.SQUARE -> {
            // Celdas realmente CUADRADAS (mismo lado en X e Y), a
            // diferencia de RECTANGLE que reparte columnas/filas
            // independientes y termina con celdas rectangulares si el
            // encuadre no es cuadrado. El lado sale de `columns` sobre el
            // ancho — mismo criterio de una grilla de referencia tipo
            // Blender, pero plana, sin la perspectiva del piso 3D.
            //
            // CENTRADO: el ancho SIEMPRE cae justo (cell = width/columns
            // es una división exacta), pero el mismo tamaño de celda
            // aplicado al alto casi nunca entra un número entero de
            // veces — antes eso dejaba SIEMPRE el "sobrante" pegado
            // contra el borde inferior (arrancaba a dibujar desde arriba
            // sin más), y la cuadrícula se veía corrida/descentrada
            // verticalmente. Ahora el sobrante se reparte MITAD arriba,
            // MITAD abajo (y lo mismo en X, por las dudas de que el
            // ancho no caiga perfecto por redondeo de punto flotante) —
            // igual que una hoja cuadriculada centrada en el marco, en
            // vez de pegada a una esquina.
            val cell = (size.width / columns).coerceAtLeast(1f)

            val colsFit = (size.width / cell).toInt().coerceAtLeast(1)
            val xMargin = (size.width - colsFit * cell) / 2f
            var x = xMargin + cell
            val xEnd = size.width - xMargin - cell * 0.5f
            while (x < xEnd) {
                drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth)
                x += cell
            }

            val rowsFit = (size.height / cell).toInt().coerceAtLeast(1)
            val yMargin = (size.height - rowsFit * cell) / 2f
            var y = yMargin + cell
            val yEnd = size.height - yMargin - cell * 0.5f
            while (y < yEnd) {
                drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth)
                y += cell
            }
        }
        GridShape.CROSS -> {
            // Cruz simple y fija: una línea vertical y una horizontal
            // cruzando el centro exacto del cuadro — sin densidad
            // configurable, por eso no usa `columns`/`rows` para nada.
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawLine(color, Offset(cx, 0f), Offset(cx, size.height), strokeWidth)
            drawLine(color, Offset(0f, cy), Offset(size.width, cy), strokeWidth)
        }
    }
}

/**
 * Rasteriza la cuadrícula de composición a un [Bitmap], reutilizando TAL
 * CUAL la misma función [drawGridGuides] que dibuja cualquiera de las 7
 * formas — no se duplica ni un poco la matemática de cada una, así el
 * resultado es pixel-idéntico a como se veía el overlay antes.
 *
 * BUG/COMPORTAMIENTO REAL corregido: antes la cuadrícula se dibujaba como
 * un Canvas de Compose flotando SIEMPRE por encima de las capas (dentro
 * del mismo Box, pero después del GLPreview en el orden de hijos = más
 * arriba en el z-order) — tapando imágenes, logos, texto, cualquier cosa
 * que hubiera debajo, algo que ningún programa profesional (Photoshop,
 * Lightroom, Premiere, CapCut) hace: en esos programas la guía de
 * composición vive EN el lienzo, detrás de las capas reales, y solo se
 * asoma por donde una capa es transparente o no llega a cubrir.
 *
 * Para lograr eso de verdad (no solo simularlo con transparencia) la
 * cuadrícula se rasteriza acá a un bitmap del mismo tamaño que el lienzo
 * y se sube al motor GL como una textura más — dibujada PRIMERO, antes
 * que cualquier capa real (ver GLRenderer.onDrawFrame). Así, el propio
 * pipeline de composición GL hace que cualquier píxel opaco de una capa
 * tape la cuadrícula donde corresponde, exactamente como en un canvas
 * profesional.
 */
internal fun rasterizeGridBitmap(
    widthPx: Int,
    heightPx: Int,
    shape: GridShape,
    spec: GridSpec,
    color: Color,
    strokeWidthPx: Float
): Bitmap? {
    if (widthPx <= 0 || heightPx <= 0) return null
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    // NO tocar setPremultiplied acá: android.graphics.Canvas EXIGE que su
    // bitmap destino esté premultiplicado si tiene alpha — usar
    // setPremultiplied(false) antes de dibujar hace que el propio
    // constructor de Canvas tire una RuntimeException ("trying to use a
    // non-premultiplied bitmap") apenas se activa la cuadrícula. El
    // arreglo real del color apagado NO va acá — va en el blend function
    // de OpenGL, en [LayerDrawer], que es quien tiene que saber que el
    // bitmap que le llega viene premultiplicado (ver comentario ahí).
    val androidCanvas = android.graphics.Canvas(bitmap)
    CanvasDrawScope().draw(
        density = Density(1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = androidx.compose.ui.graphics.Canvas(androidCanvas),
        size = Size(widthPx.toFloat(), heightPx.toFloat())
    ) {
        drawGridGuides(shape, spec, color, strokeWidthPx)
    }
    return bitmap
}

/**
 * Color real con el que se dibujan las líneas de guía en el canvas —
 * blanco de toda la vida (mismo look de siempre) si el usuario no
 * activó un color personalizado, o el matiz elegido en
 * [GridLineColorBar] si lo activó. Se aplica IGUAL sin importar la
 * forma activa (Rectángulo, Cuadrado, Diagonales, etc.), tal como
 * pediste — es un ajuste independiente de la forma y de la densidad.
 * Misma [opacity] en los dos casos (blanco o color), para que activar
 * un color no cambie de golpe qué tan "fuerte" se ve la guía sobre el
 * video — solo cambia el tono, no la intensidad.
 *
 * `opacity` ANTES era un 0.4f fijo a fuego acá adentro, sin control
 * ninguno — con fondos muy saturados (el verde chroma-key por defecto)
 * y un matiz casi-complementario (magenta, violeta), 0.4 de mezcla
 * daba un resultado gris/apagado, matemáticamente correcto pero nada
 * vívido. Ahora [GridOpacitySlider] deja subirlo cuando hace falta más
 * presencia, sin tocar el matiz — 0.4f sigue siendo el default, así
 * que un proyecto guardado antes de este control se ve exactamente
 * igual al reabrirlo.
 */
internal fun gridLineDrawColor(colorEnabled: Boolean, hue: Float, opacity: Float): Color {
    val clampedOpacity = opacity.coerceIn(0f, 1f)
    return if (colorEnabled) Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f).copy(alpha = clampedOpacity)
    else Color.White.copy(alpha = clampedOpacity)
}

/**
 * `count` líneas diagonales parejas a 45°, cubriendo todo el ancho y
 * alto del DrawScope de punta a punta (el barrido arranca antes del
 * borde izquierdo y termina después del derecho, para que ninguna
 * esquina quede sin cubrir — por eso el Canvas que llama a esto necesita
 * `clipToBounds()`). `ascending = true` = pendiente "/" (subiendo de
 * izquierda a derecha, la dirección que confirmaste como "Diagonal ↗");
 * `false` = pendiente "\" ("Diagonal ↖", la dirección contraria).
 */
private fun DrawScope.drawDiagonalGuideLines(count: Int, ascending: Boolean, color: Color, strokeWidth: Float) {
    val lines = count.coerceAtLeast(1)
    val span = size.width + size.height
    val step = span / lines
    for (i in 0 until lines) {
        val offset = step * (i + 0.5f) - size.height
        val start: Offset
        val end: Offset
        if (ascending) {
            start = Offset(offset, size.height)
            end = Offset(offset + size.height, 0f)
        } else {
            start = Offset(offset, 0f)
            end = Offset(offset + size.height, size.height)
        }
        drawLine(color, start, end, strokeWidth)
    }
}

/**
 * Los dos ejes de [GridSpec] que se pueden editar manualmente desde
 * [GridAxisInputDialog] — identifica cuál de los dos números está
 * editando el usuario en un momento dado. El TEXTO visible ya no vive
 * fijo acá adentro (antes era siempre "Columnas"/"Filas") — ahora
 * depende de la forma activa (ver [GridShape.axisXLabel] /
 * [GridShape.axisYLabel]), así que se resuelve aparte en [GridMenu].
 */
private enum class GridAxis { COLUMNS, ROWS }

/**
 * Paradas de color para la franja de [GridLineColorBar] — calcadas del
 * recorrido EXACTO de la franja de referencia que mandaste: arranca en
 * magenta, pasa por rojo, naranja, amarillo, verde, y termina en
 * celeste/azul clarito — SIN dar la vuelta completa al círculo de matiz
 * (no pasa por violeta ni azul puro antes de cortar, tal como se ve en
 * tu imagen). Por eso el recorrido no es un simple 0°→360°: arranca en
 * [HUE_START] (magenta, ~300°) y avanza [HUE_SPAN] grados (260°) —
 * suficiente para llegar bien pasado el verde hasta el celeste, pero
 * sin volver a entrar en la zona violeta/azul puro por el otro extremo.
 */
private const val HUE_START = 300f
private const val HUE_SPAN = 260f

/** fracción de la franja (0f–1f) → matiz HSV real (0°–360°), siguiendo el recorrido [HUE_START]→[HUE_START]+[HUE_SPAN]. */
private fun gridBarFractionToHue(fraction: Float): Float {
    val hue = (HUE_START + fraction.coerceIn(0f, 1f) * HUE_SPAN) % 360f
    return if (hue < 0f) hue + 360f else hue
}

/** matiz HSV real (0°–360°) → fracción de la franja (0f–1f), la inversa de [gridBarFractionToHue]. */
private fun gridBarHueToFraction(hue: Float): Float {
    var diff = (hue - HUE_START) % 360f
    if (diff < 0f) diff += 360f
    return (diff / HUE_SPAN).coerceIn(0f, 1f)
}

private val HUE_GRADIENT_STOPS: List<Color> = (0..12).map { step ->
    Color.hsv(gridBarFractionToHue(step / 12f), 1f, 1f)
}

/**
 * Barra de color de las líneas de guía — selector de matiz horizontal
 * calcado del que mostraste de Blender: franja arcoíris de ancho
 * completo con una línea vertical que marca el matiz elegido. Tocar en
 * cualquier punto de la franja O arrastrar el dedo por ella mueve esa
 * línea y actualiza el color EN VIVO — un solo gesto cubre las dos
 * formas de usarla, no hace falta soltar y volver a tocar para
 * "empezar" un arrastre.
 * Es INDEPENDIENTE de la forma activa y de los steppers de arriba — se
 * aplica igual sin importar qué figura esté eligiendo el usuario, tal
 * como pediste — por eso tiene su propio switch "activar/desactivar":
 * apagado, las líneas quedan blancas (el look de toda la vida); prendido,
 * usan el matiz elegido acá. La franja se puede seguir tocando con el
 * switch apagado (para dejar elegido un color de antemano), solo que se
 * ve atenuada mientras tanto.
 */
@Composable
private fun GridLineColorBar(
    enabled: Boolean,
    hue: Float,
    onToggle: () -> Unit,
    onHueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Color de línea",
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(modifier = Modifier.weight(1f))
            Switch(
                checked = enabled,
                onCheckedChange = { onToggle() },
                modifier = Modifier
                    .height(20.dp)
                    .scale(0.7f),
                colors = SwitchDefaults.colors(checkedTrackColor = BrandPurpleLight)
            )
        }

        // Ancho medido de la franja (en px) — necesario para convertir
        // la posición X del dedo en un matiz de 0 a 360.
        var barWidthPx by remember { mutableFloatStateOf(0f) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                // Atenuada mientras el switch está apagado — mismo
                // lenguaje visual que un control deshabilitado — pero
                // sigue siendo tocable, para poder dejar el matiz
                // elegido de antemano sin tener que prender el switch
                // primero.
                .alpha(if (enabled) 1f else 0.35f)
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.horizontalGradient(HUE_GRADIENT_STOPS))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                .onSizeChanged { barWidthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    // Gesto único y manual (no detectTapGestures +
                    // detectHorizontalDragGestures por separado) para
                    // que el PRIMER toque ya mueva la línea a esa
                    // posición, y arrastrar desde ahí la siga
                    // actualizando en el mismo gesto — sin esto, un
                    // toque simple (sin arrastre) no movería nada,
                    // porque los detectores de arrastre solo reaccionan
                    // después de cruzar el umbral de movimiento.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        if (barWidthPx > 0f) {
                            onHueChange(gridBarFractionToHue(down.position.x / barWidthPx))
                        }
                        val pointerId = down.id
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) break
                            change.consume()
                            if (barWidthPx > 0f) {
                                onHueChange(gridBarFractionToHue(change.position.x / barWidthPx))
                            }
                        }
                    }
                }
        ) {
            // Línea indicadora — el "handle" que marca el matiz elegido,
            // calcada de la referencia de Blender.
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(2.dp)
                    .offset {
                        val x = if (barWidthPx > 0f) gridBarHueToFraction(hue) * barWidthPx else 0f
                        IntOffset((x - 1.dp.toPx()).roundToInt(), 0)
                    }
                    .background(Color.White)
                    .border(0.5.dp, Color.Black.copy(alpha = 0.35f))
            )
        }
    }
}

/** Rango de grosor permitido para las líneas de guía, en dp. */
private const val GRID_THICKNESS_MIN_DP = 0.5f
private const val GRID_THICKNESS_MAX_DP = 6f

/**
 * Slider de grosor de línea — mismo lenguaje visual que [GridLineColorBar]
 * (franja de 26dp, mismo radio y borde, mismo patrón de gesto tap+drag en
 * un solo detector), pero en vez de matiz controla el grosor real que usa
 * [drawGridGuides] (0.5dp a 6dp). Se aplica por igual a CUALQUIER forma
 * activa — por eso vive entre el carrusel de formas y los steppers de
 * Columnas/Filas: un solo control para todas las formas, en vez de
 * repetirlo por cada una.
 */
@Composable
private fun GridThicknessSlider(
    thicknessDp: Float,
    onThicknessChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Grosor",
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                // Un decimal alcanza — el usuario arrastra por sensación
                // visual, no tipea un número exacto (a diferencia de los
                // steppers de Columnas/Filas, este control no tiene
                // diálogo numérico).
                "${(thicknessDp * 10).roundToInt() / 10f} dp",
                color = Color.White.copy(alpha = 0.55f),
                style = MaterialTheme.typography.labelSmall
            )
        }

        // Thumb más chico y prolijo (14dp, antes 18dp) — un thumb de ese
        // tamaño sobre una franja de 26dp de alto se leía "gordo"/poco
        // premium; este tamaño es el mismo lenguaje que sliders nativos
        // de iOS/Android (thumb claramente más chico que el alto total
        // del control táctil).
        val thumbDiameter = 14.dp
        val thumbRadiusPx = with(androidx.compose.ui.platform.LocalDensity.current) { (thumbDiameter / 2).toPx() }

        var trackWidthPx by remember { mutableFloatStateOf(0f) }
        val fraction = ((thicknessDp - GRID_THICKNESS_MIN_DP) / (GRID_THICKNESS_MAX_DP - GRID_THICKNESS_MIN_DP))
            .coerceIn(0f, 1f)

        // BUG REAL corregido: antes el thumb (18dp) vivía DENTRO de un Box
        // con .clip(RoundedCornerShape(6.dp)) aplicado a esa misma cadena
        // de modifiers — como el thumb se centra sobre la posición X del
        // valor y a fraction=1 su mitad derecha queda más allá del ancho
        // del track, esa mitad se recortaba contra el borde redondeado
        // ("se ve cortado el final del slider"). Ahora el thumb es un
        // Box HERMANO sin clip (nunca se recorta) y el track reserva
        // `thumbDiameter / 2` de padding a cada lado — el mismo patrón
        // que un Slider de Material — así el thumb siempre queda 100%
        // visible, en cualquier extremo, sin salirse tampoco del menú.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .padding(horizontal = thumbDiameter / 2)
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    // Gesto único (no tap + drag por separado): el primer
                    // toque ya mueve el thumb a esa posición, y arrastrar
                    // desde ahí lo sigue actualizando en el mismo gesto —
                    // idéntico patrón que la franja de color de arriba.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        if (trackWidthPx > 0f) {
                            val f = (down.position.x / trackWidthPx).coerceIn(0f, 1f)
                            onThicknessChange(GRID_THICKNESS_MIN_DP + f * (GRID_THICKNESS_MAX_DP - GRID_THICKNESS_MIN_DP))
                        }
                        val pointerId = down.id
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) break
                            change.consume()
                            if (trackWidthPx > 0f) {
                                val f = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                                onThicknessChange(GRID_THICKNESS_MIN_DP + f * (GRID_THICKNESS_MAX_DP - GRID_THICKNESS_MIN_DP))
                            }
                        }
                    }
                }
        ) {
            // Riel delgado (4dp, antes 26dp macizo) — el mismo criterio
            // fino/premium que usan Instagram, CapCut o Lightroom para
            // este tipo de control: una línea sutil, no una barra gruesa.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(2.dp))
            )
            // Relleno hasta el valor actual, sobre el mismo riel delgado.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(fraction.coerceAtLeast(0.001f))
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(BrandPurpleLight)
            )
            // Thumb circular — el "handle" que marca el grosor elegido.
            // Vive FUERA del riel clippeado (ver comentario arriba) para
            // no recortarse nunca, y el padding horizontal del Box padre
            // garantiza que, aun centrado en los extremos, no se salga
            // del menú.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        val x = if (trackWidthPx > 0f) fraction * trackWidthPx else 0f
                        IntOffset((x - thumbRadiusPx).roundToInt(), 0)
                    }
                    .size(thumbDiameter)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(0.5.dp, Color.Black.copy(alpha = 0.35f), CircleShape)
            )
        }
    }
}

/** Rango de opacidad permitido para las líneas de guía. 0.05 (no 0) para que
 *  siempre quede algo visible — un slider que llegue a "invisible del
 *  todo" es indistinguible de un bug para el usuario. */
private const val GRID_OPACITY_MIN = 0.05f
private const val GRID_OPACITY_MAX = 1f

/**
 * Slider de opacidad de línea — MISMO lenguaje visual y patrón de gesto
 * que [GridThicknessSlider] (riel de 4dp, thumb de 14dp, tap+drag en un
 * solo detector), pero controla [gridLineDrawColor]'s alpha en vez del
 * grosor. Se agregó porque, con un fondo bien saturado (el verde
 * chroma-key por defecto) y un matiz casi-complementario elegido en
 * [GridLineColorBar] (magenta, violeta), la alpha fija de 0.4 que había
 * antes mezclaba demasiado con el fondo y el color se veía apagado/
 * grisáceo — correcto matemáticamente (es blending, no bug), pero nada
 * vívido. Vive debajo de Grosor (pedido puntual), arriba de los
 * steppers de Columnas/Filas.
 */
@Composable
private fun GridOpacitySlider(
    opacity: Float,
    onOpacityChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Opacidad",
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                "${(opacity * 100).roundToInt()}%",
                color = Color.White.copy(alpha = 0.55f),
                style = MaterialTheme.typography.labelSmall
            )
        }

        val thumbDiameter = 14.dp
        val thumbRadiusPx = with(androidx.compose.ui.platform.LocalDensity.current) { (thumbDiameter / 2).toPx() }

        var trackWidthPx by remember { mutableFloatStateOf(0f) }
        val fraction = ((opacity - GRID_OPACITY_MIN) / (GRID_OPACITY_MAX - GRID_OPACITY_MIN))
            .coerceIn(0f, 1f)

        // Mismo patrón táctil que [GridThicknessSlider]: gesto único
        // (tap ya mueve el thumb a esa posición, arrastrar lo sigue
        // actualizando en el mismo gesto, sin esperar a cruzar un
        // umbral) y thumb HERMANO del riel clippeado (no adentro), para
        // que nunca se recorte contra el borde redondeado en los
        // extremos.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .padding(horizontal = thumbDiameter / 2)
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        if (trackWidthPx > 0f) {
                            val f = (down.position.x / trackWidthPx).coerceIn(0f, 1f)
                            onOpacityChange(GRID_OPACITY_MIN + f * (GRID_OPACITY_MAX - GRID_OPACITY_MIN))
                        }
                        val pointerId = down.id
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) break
                            change.consume()
                            if (trackWidthPx > 0f) {
                                val f = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                                onOpacityChange(GRID_OPACITY_MIN + f * (GRID_OPACITY_MAX - GRID_OPACITY_MIN))
                            }
                        }
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(2.dp))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(fraction.coerceAtLeast(0.001f))
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(BrandPurpleLight)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        val x = if (trackWidthPx > 0f) fraction * trackWidthPx else 0f
                        IntOffset((x - thumbRadiusPx).roundToInt(), 0)
                    }
                    .size(thumbDiameter)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(0.5.dp, Color.Black.copy(alpha = 0.35f), CircleShape)
            )
        }
    }
}

/**
 * Ventana premium que abre el texto "Edición" de la barra superior,
 * al lado del ícono Grabar. Por ahora tiene una sola opción, "Imagen",
 * con una casilla cuadrada propia (ic_checkbox_unchecked / _checked —
 * no el Switch/Checkbox default de Material3, para que el check tenga
 * identidad visual propia y consistente con el resto de íconos SVG a
 * medida de la app).
 *
 * Ancho: antes fijo en 168dp (mucho más ancho que "Imagen" + su
 * casilla), así que centrado bajo un ancla angosta como el texto
 * "Edición" sobraba de sobra hacia la derecha, tapando el ícono Grabar
 * que está pegado a su derecha. Ahora envuelve su contenido
 * (wrapContentWidth) con paddings reducidos — la fila queda tan angosta
 * como su propio contenido ("Imagen" + casilla nomás).
 *
 * Posición: [BelowAnchorCenteredPopupPositionProvider], igual que
 * [GridMenu] — centrado bajo el ancla. ARREGLADO: hubo un intento previo
 * de alinearlo por el borde izquierdo en vez de centrarlo, pensando que
 * así se evitaba el solape con Grabar — pero al ya ser angosto
 * (wrapContentWidth), alinear a la izquierda dejaba el popup visualmente
 * corrido hacia la derecha de "Edición" (su borde izquierdo coincidía
 * con el de "Edición", pero como el popup es más ancho que el texto,
 * todo el resto se notaba desplazado). Centrado, con este ancho
 * compacto, el popup ya no llega a alcanzar a Grabar (la diferencia de
 * ancho entre el popup y "Edición" es bastante menor que los 16dp de
 * separación hacia el ícono), así que se puede volver al mismo criterio
 * que el resto de menús de la barra sin reintroducir el bug original.
 */
@Composable
internal fun EdicionMenu(
    imagenChecked: Boolean,
    onImagenToggle: () -> Unit,
    onDismiss: () -> Unit
) {
    Popup(
        popupPositionProvider = BelowAnchorCenteredPopupPositionProvider(gapPx = 8),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = false)
    ) {
        Surface(
            modifier = Modifier
                .wrapContentWidth()
                .shadow(elevation = 10.dp, shape = RectangleShape),
            color = SurfaceTintedElevated,
            shape = RectangleShape,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onImagenToggle() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                // Ícono SVG delante de la opción, referenciado a lo que
                // hace (afecta a la capa de imagen seleccionada) — mismo
                // criterio que el resto de los mini-menús de la app
                // (Editar/Restablecer/Solo-Todos), que ya lo tenían. Este
                // era el único que le faltaba.
                Icon(
                    painter = painterResource(id = R.drawable.ic_image_placeholder),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Imagen",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.width(10.dp))
                Icon(
                    painter = painterResource(
                        id = if (imagenChecked) R.drawable.ic_checkbox_checked else R.drawable.ic_checkbox_unchecked
                    ),
                    contentDescription = if (imagenChecked) "Imagen activada" else "Activar Imagen",
                    tint = Color.Unspecified,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Menú que se despliega justo debajo del ícono de cuadrícula de la barra
 * de arriba. Con estándar de apps profesionales premium (Figma,
 * Photoshop, Lightroom, editores de video pro):
 *  - Switch arriba para prender/apagar sin perder el ajuste guardado.
 *  - Carrusel de FORMAS (Rectángulo, Diagonal ↗, Diagonal ↖, Diagonal
 *    cruzada, Redondo, Cuadrado, Cruz) — 3 visibles a la vez, mismo
 *    hueco de siempre, pero con flechas ‹ › a los costados Y arrastrable
 *    con el dedo como una rueda real: el carrusel sigue el dedo 1:1
 *    mientras arrastrás (nada de esperar a cruzar un umbral fijo para
 *    reaccionar) y se asienta con un resorte suave al soltar.
 *  - Debajo, los steppers numéricos de la forma ACTIVA — con las dos
 *    formas de ajustar que ya pediste (– / + y tocar el número). Si la
 *    forma solo tiene un eje con sentido geométrico (las diagonales de
 *    una sola dirección), el segundo stepper directamente no se
 *    muestra.
 *  - Al pie de todo, [GridLineColorBar]: una barra de color INDEPENDIENTE
 *    de la forma/densidad — se aplica igual sin importar qué figura esté
 *    activa — con su propio switch "activar/desactivar" (si está
 *    apagada, las líneas quedan blancas, el look de toda la vida) y la
 *    franja arcoíris arrastrable para elegir el matiz, calcada del
 *    selector de color de Blender que mandaste de referencia.
 * Todo en una Column angosta (no una Row ancha), y el Popup se mantiene
 * en el mismo ancho de siempre (184dp) — no se agranda ni se achica.
 */
@Composable
internal fun GridMenu(
    enabled: Boolean,
    shape: GridShape,
    spec: GridSpec,
    lineColorEnabled: Boolean,
    lineHue: Float,
    lineThicknessDp: Float,
    lineOpacity: Float,
    snapEnabled: Boolean,
    onShapeSelect: (GridShape) -> Unit,
    onAxisChange: (GridSpec) -> Unit,
    onToggle: () -> Unit,
    onSnapToggle: () -> Unit,
    onLineColorToggle: () -> Unit,
    onLineHueChange: (Float) -> Unit,
    onThicknessChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    // Qué eje se está escribiendo a mano ahora mismo (o ninguno). El
    // diálogo numérico vive en un Dialog aparte — una ventana propia,
    // focusable, para que el teclado del sistema funcione normal — así
    // que puede convivir sin problema con el Popup no-focusable del menú.
    var editingAxis by remember { mutableStateOf<GridAxis?>(null) }

    // Índice del primer elemento visible del carrusel de formas — va de
    // 0 a (cantidad de formas − formas visibles). Arrastrar con el dedo
    // O tocar las flechas ‹ › mueven este MISMO estado; un solo estado,
    // dos formas de cambiarlo, tal como pediste.
    val maxCarouselStart = (GRID_SHAPES.size - GRID_CAROUSEL_VISIBLE).coerceAtLeast(0)
    // Arranca centrado en la forma YA SELECCIONADA, no siempre en 0 —
    // antes, cada vez que se cerraba y volvía a abrir el menú, el
    // Popup se desmontaba por completo y este estado se perdía, así
    // que el carrusel "saltaba" de vuelta al principio y la forma
    // elegida (si no era de las primeras 3) quedaba fuera de vista,
    // dando la sensación de que "se movía" o se perdía la selección.
    // Ahora, al volver a abrir, el carrusel arranca ya posicionado
    // para que la forma activa se vea de entrada, sin tener que
    // buscarla arrastrando.
    var carouselStart by remember {
        val selectedIndex = GRID_SHAPES.indexOf(shape).coerceAtLeast(0)
        val centeredStart = selectedIndex - GRID_CAROUSEL_VISIBLE / 2
        mutableIntStateOf(centeredStart.coerceIn(0, maxCarouselStart))
    }
    val coroutineScope = rememberCoroutineScope()

    Popup(
        popupPositionProvider = BelowAnchorCenteredPopupPositionProvider(gapPx = 8),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = false)
    ) {
        Surface(
            modifier = Modifier
                .width(184.dp)
                .shadow(elevation = 10.dp, shape = RectangleShape),
            color = SurfaceTintedElevated,
            shape = RectangleShape,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Cuadrícula",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Switch(
                        checked = enabled,
                        onCheckedChange = { onToggle() },
                        modifier = Modifier
                            .height(20.dp)
                            .scale(0.7f),
                        colors = SwitchDefaults.colors(checkedTrackColor = BrandPurpleLight)
                    )
                }

                // --- "Snap" (imán a la cuadrícula) — pedido explícito:
                // justo debajo de "Cuadrícula" y su switch, no mezclado
                // con el resto de los controles visuales (grosor,
                // opacidad, color). Es una opción INDEPENDIENTE: con la
                // cuadrícula visible pero el snap apagado, la capa se
                // mueve completamente libre por el canvas (el
                // comportamiento de toda la vida); con el snap prendido,
                // arrastrar cerca de una línea la imanta (ver
                // snapTranslateToGrid). No depende de si `enabled`
                // (Cuadrícula) está prendido o no en esta fila — el
                // gesto de arrastre igual solo aplica el snap real si
                // AMBOS están activos (sin cuadrícula visible no hay
                // contra qué imantar), pero el switch queda siempre
                // visible y tocable acá, para no obligar a abrir el
                // menú dos veces.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Snap",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Switch(
                        checked = snapEnabled,
                        onCheckedChange = { onSnapToggle() },
                        modifier = Modifier
                            .height(20.dp)
                            .scale(0.7f),
                        colors = SwitchDefaults.colors(checkedTrackColor = BrandPurpleLight)
                    )
                }

                // --- Carrusel de formas: flecha izquierda, 3 formas
                // visibles (arrastrables), flecha derecha. El gesto de
                // arrastre se detecta sobre TODO el Row del medio (no
                // solo sobre las 3 cajitas individuales) para que
                // arrastrar desde cualquier punto de esa franja funcione,
                // como una rueda de verdad.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GridCarouselArrow(
                        iconRes = R.drawable.ic_chevron_left,
                        contentDescription = "Formas anteriores",
                        enabled = carouselStart > 0,
                        onClick = { if (carouselStart > 0) carouselStart-- }
                    )

                    // Ancho medido del carril (en px) — se usa para saber
                    // cuánto mide cada forma y así poder mover el
                    // carrusel a la MISMA velocidad que el dedo (1:1),
                    // en vez de esperar a cruzar un umbral fijo antes de
                    // reaccionar. Vive en mutableFloatStateOf (no en un
                    // array) porque si cambia (rotación, resize) el
                    // carrusel debe redibujarse con el nuevo ancho.
                    var railWidthPx by remember { mutableFloatStateOf(0f) }
                    // Offset visual EN VIVO del carrusel mientras se
                    // arrastra — a diferencia de la versión anterior
                    // (que solo reaccionaba tras cruzar 26dp de un tirón,
                    // sintiéndose "trabada"/con lag), acá las 3 formas
                    // se deslizan pegadas al dedo desde el primer
                    // milímetro de arrastre, como una rueda de verdad.
                    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .onSizeChanged { railWidthPx = it.width.toFloat() }
                            .pointerInput(maxCarouselStart) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        // Al soltar, vuelve a 0 con un
                                        // resorte suave — el "asentado"
                                        // final típico de un carrusel
                                        // premium (Lightroom/Photos).
                                        val start = dragOffsetPx
                                        coroutineScope.launch {
                                            animate(
                                                initialValue = start,
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            ) { value, _ -> dragOffsetPx = value }
                                        }
                                    },
                                    onDragCancel = { dragOffsetPx = 0f },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        val itemWidthPx = railWidthPx / GRID_CAROUSEL_VISIBLE
                                        // Si todavía no se midió el carril
                                        // (primer frame), no hay con qué
                                        // calcular el paso — se ignora
                                        // ese evento nomás, el siguiente
                                        // ya va a tener el ancho posta.
                                        if (itemWidthPx > 0f) {
                                            var offset = dragOffsetPx + dragAmount
                                            // Arrastrar a la izquierda
                                            // avanza el carrusel (revela
                                            // formas siguientes); a la
                                            // derecha retrocede. El
                                            // `while` (no `if`) es a
                                            // propósito: un arrastre largo
                                            // en un solo gesto puede pasar
                                            // varias formas de una, como
                                            // una rueda real — pero acá el
                                            // offset visual se ajusta en
                                            // el momento, sin saltos, para
                                            // que las formas nunca
                                            // "salten" de golpe.
                                            while (offset <= -itemWidthPx && carouselStart < maxCarouselStart) {
                                                carouselStart++
                                                offset += itemWidthPx
                                            }
                                            while (offset >= itemWidthPx && carouselStart > 0) {
                                                carouselStart--
                                                offset -= itemWidthPx
                                            }
                                            // Efecto "goma" en los
                                            // extremos: si ya no hay más
                                            // formas para revelar de ese
                                            // lado, el arrastre se frena
                                            // en vez de deslizarse
                                            // libremente al vacío.
                                            val rubberBandLimit = itemWidthPx * 0.35f
                                            if (carouselStart == 0 && offset > rubberBandLimit) offset = rubberBandLimit
                                            if (carouselStart == maxCarouselStart && offset < -rubberBandLimit) offset = -rubberBandLimit
                                            dragOffsetPx = offset
                                        }
                                    }
                                )
                            },
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (slot in 0 until GRID_CAROUSEL_VISIBLE) {
                            val shapeOption = GRID_SHAPES[carouselStart + slot]
                            GridShapeOption(
                                shape = shapeOption,
                                spec = spec,
                                isSelected = enabled && shape == shapeOption,
                                lineColorEnabled = lineColorEnabled,
                                lineHue = lineHue,
                                onClick = { onShapeSelect(shapeOption) },
                                modifier = Modifier
                                    .weight(1f)
                                    .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
                            )
                        }
                    }

                    GridCarouselArrow(
                        iconRes = R.drawable.ic_chevron_right,
                        contentDescription = "Más formas",
                        enabled = carouselStart < maxCarouselStart,
                        onClick = { if (carouselStart < maxCarouselStart) carouselStart++ }
                    )
                }

                // Grosor de línea — INDEPENDIENTE de la forma/densidad, se
                // aplica igual sin importar qué figura esté activa (mismo
                // criterio que [GridLineColorBar] más abajo). Va acá, entre
                // el carrusel de formas y los steppers de Columnas/Filas,
                // tal como pediste.
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                GridThicknessSlider(
                    thicknessDp = lineThicknessDp,
                    onThicknessChange = onThicknessChange
                )

                // Opacidad de línea — pedida explícitamente para ir JUSTO
                // debajo del slider de Grosor (mismo criterio: control
                // independiente de la forma, se aplica igual a
                // cualquiera de las 7). Va ACÁ y no al pie junto a
                // [GridLineColorBar] porque afecta tanto al blanco por
                // defecto como al color elegido — es una propiedad de
                // "cuánto se nota la línea", no del color en sí.
                GridOpacitySlider(
                    opacity = lineOpacity,
                    onOpacityChange = onOpacityChange
                )

                // Los steppers (y el divisor de arriba) solo aparecen si
                // la forma activa tiene algún número que editar — [CROSS]
                // no tiene ninguno (es siempre la misma cruz centrada),
                // así que en ese caso el menú se queda corto, sin dejar
                // un divisor colgado arriba de nada.
                val axisXLabel = shape.axisXLabel
                if (axisXLabel != null) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    GridAxisStepper(
                        label = axisXLabel,
                        value = spec.columns,
                        onValueChange = { onAxisChange(spec.copy(columns = it)) },
                        onValueTap = { editingAxis = GridAxis.COLUMNS }
                    )
                    // El segundo eje solo se muestra si la forma activa
                    // realmente lo usa geométricamente (ver comentario en
                    // GridShape.axisYLabel más arriba).
                    if (shape.axisYLabel != null) {
                        GridAxisStepper(
                            label = shape.axisYLabel,
                            value = spec.rows,
                            onValueChange = { onAxisChange(spec.copy(rows = it)) },
                            onValueTap = { editingAxis = GridAxis.ROWS }
                        )
                    }
                }

                // Color de las líneas — independiente de la forma y de
                // los steppers de arriba: se aplica igual sin importar
                // qué figura esté activa (Rectángulo, Cuadrado,
                // Diagonales, etc.), por eso vive SIEMPRE al pie del
                // menú, incluso con [GridShape.CROSS] que no tiene
                // ningún stepper.
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                GridLineColorBar(
                    enabled = lineColorEnabled,
                    hue = lineHue,
                    onToggle = onLineColorToggle,
                    onHueChange = onLineHueChange
                )
            }
        }
    }

    // El diálogo de entrada manual vive AFUERA del Popup (no anidado
    // adentro) — así es una ventana propia e independiente que se puede
    // enfocar para que el teclado del sistema aparezca sin pelear con las
    // propiedades no-focusable del Popup del menú.
    val axisBeingEdited = editingAxis
    if (axisBeingEdited != null) {
        // shape.axisXLabel solo puede ser null para CROSS, que no tiene
        // stepper ninguno — así que nunca llega acá con editingAxis
        // seteado; el "?:" es solo una red de seguridad para que el
        // compilador no exija un valor no-nulo que en la práctica
        // siempre está presente en este punto del flujo.
        val axisLabel = if (axisBeingEdited == GridAxis.COLUMNS) (shape.axisXLabel ?: "")
            else (shape.axisYLabel ?: shape.axisXLabel ?: "")
        GridAxisInputDialog(
            label = axisLabel,
            initialValue = if (axisBeingEdited == GridAxis.COLUMNS) spec.columns else spec.rows,
            range = GRID_AXIS_RANGE,
            onDismiss = { editingAxis = null },
            onConfirm = { newValue ->
                onAxisChange(
                    if (axisBeingEdited == GridAxis.COLUMNS) spec.copy(columns = newValue)
                    else spec.copy(rows = newValue)
                )
                editingAxis = null
            }
        )
    }
}

/** Flechita chica del carrusel de formas — mismo lenguaje visual que [GridStepperButton], apenas más compacta (20dp) para dejarle espacio a las 3 formas. */
@Composable
private fun GridCarouselArrow(
    iconRes: Int,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (enabled) 0.08f else 0.03f))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = if (enabled) 0.9f else 0.3f),
            modifier = Modifier.size(13.dp)
        )
    }
}

/**
 * Diálogo compacto para escribir a mano la cantidad de líneas de la
 * forma activa — la segunda forma de ajustar el valor que pidió el
 * usuario, además de los botones – / +. Mismo patrón visual que
 * [RenameProjectDialog] (Dialog + Surface + OutlinedTextField), para
 * consistencia con el resto de la app. Solo acepta dígitos y solo deja
 * confirmar si el número entra en [range] — mismo límite que ya
 * respetan los botones – / + del stepper, para que nunca haya manera de
 * terminar con una cuadrícula fuera de rango.
 */
@Composable
private fun GridAxisInputDialog(
    label: String,
    initialValue: Int,
    range: IntRange,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var text by remember { mutableStateOf(initialValue.toString()) }
    val parsed = text.toIntOrNull()
    val isValid = parsed != null && parsed in range
    val focusRequester = remember { FocusRequester() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RectangleShape, tonalElevation = 6.dp) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Entre ${range.first} y ${range.last}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { new ->
                        // Solo dígitos, máximo 2 caracteres — el rango
                        // permitido (GRID_AXIS_RANGE) nunca llega a 3
                        // cifras, así que no hace falta más.
                        if (new.length <= 2 && new.all { it.isDigit() }) text = new
                    },
                    singleLine = true,
                    isError = text.isNotEmpty() && !isValid,
                    supportingText = {
                        if (text.isNotEmpty() && !isValid) {
                            Text("Ingresá un número entre ${range.first} y ${range.last}")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { parsed?.takeIf { isValid }?.let(onConfirm) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { parsed?.takeIf { isValid }?.let(onConfirm) }, enabled = isValid) { Text("Aplicar") }
                }
            }
        }
    }

    // Foco automático al abrir, para que el teclado aparezca de una sin
    // que el usuario tenga que tocar el campo — mismo criterio "menos
    // toques" que el resto de la app.
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
}

/**
 * Una forma del carrusel del menú — dibuja EN VIVO su propia guía con
 * [drawGridGuides] usando la densidad actual (`spec`) Y el color de
 * línea actual (`lineColorEnabled`/`lineHue`), en vez de un ícono
 * estático o un blanco fijo, para que la vista previa sea EXACTAMENTE
 * fiel a cómo se va a ver en el canvas real si se elige — antes la
 * miniatura ignoraba el color elegido en [GridLineColorBar] y siempre
 * se veía blanca, lo cual contradecía la fidelidad que promete este
 * mismo comentario; quedó corregido. Cuadrada y compacta para que las 3
 * visibles quepan holgadas en un menú angosto.
 */
@Composable
private fun GridShapeOption(
    shape: GridShape,
    spec: GridSpec,
    isSelected: Boolean,
    lineColorEnabled: Boolean,
    lineHue: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isSelected) BrandPurpleLight.copy(alpha = 0.28f)
                else Color.White.copy(alpha = 0.06f)
            )
            .then(
                if (isSelected) Modifier.border(1.5.dp, BrandPurpleLight, RoundedCornerShape(8.dp))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
            val previewAlpha = if (isSelected) 0.95f else 0.7f
            val lineColor = if (lineColorEnabled) {
                Color.hsv(lineHue.coerceIn(0f, 360f), 1f, 1f).copy(alpha = previewAlpha)
            } else {
                Color.White.copy(alpha = previewAlpha)
            }
            drawGridGuides(shape, spec, lineColor, 1.dp.toPx())
        }
    }
}

/**
 * Stepper numérico compacto (– valor +) para un solo eje de la forma
 * activa — así el usuario "manipula los valores en números" como pidió.
 * TRES formas de ajustar el valor, todas disponibles al mismo tiempo:
 *  1. Los botones – / + de siempre, para tocar y afinar de a uno — y
 *     ahora además con AUTO-REPETICIÓN: mantenerlos apretados dispara el
 *     valor en ráfaga, cada vez más rápido, hasta soltar (ver
 *     [GridStepperButton]) — mismo estándar que cualquier stepper
 *     numérico de software profesional (Premiere, los +/- de iOS/macOS).
 *  2. Tocar el número en sí (`onValueTap`) abre [GridAxisInputDialog]
 *     para escribirlo directo con el teclado — pedido puntual del
 *     usuario para poner un valor exacto sin tocar +/- muchas veces.
 *  3. Arrastrar el dedo VERTICALMENTE sobre el número: arriba sube,
 *     abajo baja, a razón de un paso cada pocos dp recorridos — y si el
 *     gesto se suelta con velocidad (un "flick" rápido, no un arrastre
 *     lento) se suma un empujón extra de pasos en esa misma dirección,
 *     así un toque-y-suelta rápido hacia arriba/abajo también mueve el
 *     valor aunque el recorrido haya sido corto, tal como pediste.
 * El número vive en su propia "cajita" con fondo sutil (en vez de texto
 * suelto) para que se vea, a simple vista, que es tocable/arrastrable —
 * mismo lenguaje visual que los botones – / + de al lado.
 * Acotado a [GRID_AXIS_RANGE]; los botones – / + se deshabilitan solos
 * al llegar al límite, mismo criterio visual que el resto de la barra
 * superior (undo/redo atenuados cuando no hay nada que hacer).
 */
@Composable
private fun GridAxisStepper(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    onValueTap: () -> Unit
) {
    // Referencia siempre-actualizada al valor actual, para leerla desde
    // adentro del gesto de arrastre vertical (que vive en un
    // pointerInput(Unit) de vida larga — no se reinicia en cada
    // recomposición, así que leer `value` directo ahí adentro daría un
    // valor viejo "congelado" del primer arranque del gesto).
    val currentValue = rememberUpdatedState(value)
    // Mismo motivo para `onValueChange`: es una FUNCIÓN, no solo un
    // dato, y closures armadas en la composición de más arriba (en
    // GridMenu) capturan el `spec` de ESE momento. Sin este
    // rememberUpdatedState, el gesto de arrastre de abajo llamaría para
    // siempre a la primera versión de `onValueChange` que vio al
    // montarse — con un `spec` viejo adentro — y terminaría PISANDO el
    // otro eje (por ejemplo, arrastrar Columnas después de haber tocado
    // Filas revertiría Filas al valor que tenía cuando se montó este
    // stepper). Bug real, ya corregido acá.
    val latestOnValueChange = rememberUpdatedState(onValueChange)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = Color.White.copy(alpha = 0.75f),
            style = MaterialTheme.typography.labelSmall
        )
        Spacer(modifier = Modifier.weight(1f))
        val canDecrease = value > GRID_AXIS_RANGE.first
        val canIncrease = value < GRID_AXIS_RANGE.last
        GridStepperButton(
            iconRes = R.drawable.ic_remove,
            contentDescription = "Menos $label",
            enabled = canDecrease,
            onClick = { if (currentValue.value > GRID_AXIS_RANGE.first) onValueChange(currentValue.value - 1) }
        )
        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .clickable(onClick = onValueTap)
                .pointerInput(Unit) {
                    // Sensibilidad del arrastre: cuántos px de recorrido
                    // vertical equivalen a un paso — compacto a
                    // propósito (la cajita mide apenas 28dp), así que no
                    // hace falta arrastrar muy lejos para notar el
                    // cambio.
                    val pxPerStep = 12.dp.toPx()
                    // Umbral de velocidad (px/s) a partir del cual un
                    // gesto se considera un "flick" rápido en vez de un
                    // arrastre lento — cada tramo de esta velocidad por
                    // encima del umbral suma un paso extra al soltar.
                    val flingPxPerSecondPerStep = 900f
                    var dragAccumulatorPx = 0f
                    var appliedSteps = 0
                    var baseValue = currentValue.value
                    val velocityTracker = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragAccumulatorPx = 0f
                            appliedSteps = 0
                            baseValue = currentValue.value
                            velocityTracker.resetTracking()
                        },
                        onDragEnd = {
                            val flingVelocityY = velocityTracker.calculateVelocity().y
                            if (abs(flingVelocityY) > flingPxPerSecondPerStep) {
                                // Negativo = flick hacia arriba (sube);
                                // positivo hacia abajo (baja) — mismo
                                // sentido que el arrastre normal de más
                                // arriba.
                                val flingSteps = (-flingVelocityY / flingPxPerSecondPerStep).toInt()
                                if (flingSteps != 0) {
                                    val newValue = (currentValue.value + flingSteps).coerceIn(GRID_AXIS_RANGE)
                                    latestOnValueChange.value(newValue)
                                }
                            }
                        },
                        onDragCancel = { }
                    ) { change, dragAmount ->
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        dragAccumulatorPx += dragAmount
                        // Arriba (recorrido acumulado negativo) sube el
                        // valor; abajo lo baja — mismo sentido "natural"
                        // que arrastrar un fader hacia arriba para subir.
                        val targetSteps = (-dragAccumulatorPx / pxPerStep).toInt()
                        if (targetSteps != appliedSteps) {
                            appliedSteps = targetSteps
                            val newValue = (baseValue + appliedSteps).coerceIn(GRID_AXIS_RANGE)
                            latestOnValueChange.value(newValue)
                        }
                    }
                }
                .width(28.dp)
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                value.toString(),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        GridStepperButton(
            iconRes = R.drawable.ic_add,
            contentDescription = "Más $label",
            enabled = canIncrease,
            onClick = { if (currentValue.value < GRID_AXIS_RANGE.last) onValueChange(currentValue.value + 1) }
        )
    }
}

/**
 * Botón chico y redondo para el stepper — 24dp, para no ensanchar el
 * menú. Con AUTO-REPETICIÓN al mantener apretado: el primer toque aplica
 * un paso al instante (como siempre), y si el dedo se queda apretando
 * más de ~380ms, arranca a repetir a velocidad tope constante (45ms entre
 * pasos, sin rampa) hasta que se suelta. Mismo estándar de cualquier
 * stepper numérico de software profesional (los +/- de iOS/macOS, los
 * steppers de Premiere y Photoshop). El círculo se ve un toque más claro
 * mientras está apretado, para que el auto-repeat tenga feedback visual
 * de que el botón sigue "activo".
 */
@Composable
private fun GridStepperButton(
    iconRes: Int,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    // Referencia siempre-actualizada a onClick — el gesto de auto-repeat
    // vive en un pointerInput de vida larga (keyed por `enabled`, no por
    // `onClick`, para que CADA paso que dispara onClick() y cambia el
    // valor no reinicie el gesto a mitad de un apretón sostenido).
    val latestOnClick = rememberUpdatedState(onClick)
    var isPressed by remember { mutableStateOf(false) }
    val backgroundAlpha = when {
        !enabled -> 0.03f
        isPressed -> 0.18f
        else -> 0.08f
    }
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = backgroundAlpha))
            .then(
                if (enabled) {
                    Modifier.pointerInput(enabled) {
                        awaitEachGesture {
                            awaitFirstDown()
                            isPressed = true
                            try {
                                latestOnClick.value()
                                // Misma corrección que en SliderStepButton
                                // (EditorScreen.kt): la única pausa larga
                                // es la PRIMERA, para que un toque simple
                                // dispare un solo paso; apenas vence esa
                                // espera, salta directo a velocidad tope
                                // constante — nada de rampa gradual que se
                                // sienta como si "fuera tomando impulso".
                                var waitMs = 380L
                                while (true) {
                                    val released = withTimeoutOrNull(waitMs) { waitForUpOrCancellation() }
                                    if (released != null) break
                                    latestOnClick.value()
                                    waitMs = 45L
                                }
                            } finally {
                                isPressed = false
                            }
                        }
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = if (enabled) 0.9f else 0.3f),
            modifier = Modifier.size(14.dp)
        )
    }
}
