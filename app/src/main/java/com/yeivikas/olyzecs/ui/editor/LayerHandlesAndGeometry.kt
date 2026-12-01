package com.yeivikas.olyzecs.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.yeivikas.olyzecs.engine.camera.CameraFrame
import com.yeivikas.olyzecs.engine.scene.Layer
import com.yeivikas.olyzecs.viewmodel.EditorViewModel
import com.yeivikas.olyzecs.data.ColorExtraction
import com.yeivikas.olyzecs.engine.distortion.DistortionField
import com.yeivikas.olyzecs.engine.render.PerspectiveCameraMath
import com.yeivikas.olyzecs.engine.render.QuadHomography
import com.yeivikas.olyzecs.ui.effects.EffectSources
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.atan2

// ============================================================================
//  LayerHandlesAndGeometry.kt — Gizmo de capas: glifos de los tiradores, panel de color, geometría y detección de toques
// ============================================================================
//  ORIGEN: movido TAL CUAL desde `EditorScreen.kt` (Fase 3 del plan de ingeniería; ADR-022). Sin cambios de lógica.
//  Visibilidad: LayerColorEditPanel, LayerHandleRole, drawCheckGlyph, drawGlyphForRole, drawSwapGlyph, hitTestLayerAt,
//      layerBoundingQuadPx, screenPointToLayerUv pasan de `private` a `internal` (se usan entre archivos del paquete).
//  El paquete SIGUE siendo `com.yeivikas.olyzecs.ui` (la carpeta `editor/` es solo organización).
// ============================================================================

/**
 * Calcula las 4 esquinas (en píxeles de pantalla, mismo Box que el
 * preview) del rectángulo COMPLETO que ocupa una capa — el mismo que usa
 * [hitTestLayerAt] para decidir si un toque la alcanza — sin importar
 * cuánto de ese rectángulo se vea realmente opaco. Es la geometría
 * inversa de esa función: en vez de "toque de pantalla -> ¿adentro de la
 * capa?", es "esquinas de la capa en su espacio local -> pantalla".
 *
 * Para qué sirve: mostrar un marco/guía sobre la capa seleccionada, para
 * que quede claro hasta dónde llega el "lienzo" real de esa imagen (con
 * su margen transparente y todo) — no solo lo que se ve pintado. Así el
 * usuario entiende de un vistazo por qué un toque cae "dentro" o "fuera"
 * de una capa, en vez de que sea una caja invisible.
 */
/**
 * Dibuja un par de trazos en forma de "cabeza de flecha" en [tip],
 * apuntando hacia afuera en la dirección [outwardDirRad] (radianes,
 * mismo sistema que atan2: 0 = derecha, PI/2 = abajo en pantalla).
 * Pieza compartida de [drawDoubleArrowGlyph] y [drawRotateGlyph] — así
 * las 3 manijas de flecha doble (reescalar, estirar ancho, estirar
 * alto) y la de girar usan exactamente el mismo trazo, sin duplicar la
 * trigonometría en cada una.
 */
private fun DrawScope.drawArrowheadAt(
    tip: Offset,
    outwardDirRad: Double,
    size: Float,
    color: Color,
    strokeWidthPx: Float
) {
    val spread = Math.toRadians(28.0)
    val backDir1 = outwardDirRad + Math.PI - spread
    val backDir2 = outwardDirRad + Math.PI + spread
    drawLine(
        color, tip,
        Offset(tip.x + size * cos(backDir1).toFloat(), tip.y + size * sin(backDir1).toFloat()),
        strokeWidthPx, cap = StrokeCap.Round
    )
    drawLine(
        color, tip,
        Offset(tip.x + size * cos(backDir2).toFloat(), tip.y + size * sin(backDir2).toFloat()),
        strokeWidthPx, cap = StrokeCap.Round
    )
}

/**
 * Ícono de flecha doble (dos puntas, una a cada lado del centro) sobre
 * el eje [angleRad] — 45° para "reescalar" (esquina inf. derecha), 0°
 * (horizontal) para "estirar ancho" (lateral derecha, medio) y 90°
 * (vertical) para "estirar alto" (inferior, medio). Delgado (grosor
 * mediano, no grueso) a propósito, para que se vea premium/profesional
 * y no como un ícono de sistema genérico.
 */
private fun DrawScope.drawDoubleArrowGlyph(
    center: Offset,
    r: Float,
    angleRad: Double,
    color: Color,
    strokeWidthPx: Float
) {
    val len = r * 0.55f
    val dx = (len * cos(angleRad)).toFloat()
    val dy = (len * sin(angleRad)).toFloat()
    val p1 = Offset(center.x - dx, center.y - dy)
    val p2 = Offset(center.x + dx, center.y + dy)
    drawLine(color, p1, p2, strokeWidthPx, cap = StrokeCap.Round)
    val headLen = r * 0.34f
    drawArrowheadAt(p1, angleRad + Math.PI, headLen, color, strokeWidthPx)
    drawArrowheadAt(p2, angleRad, headLen, color, strokeWidthPx)
}

/**
 * Ícono de girar (esquina inf. izquierda): un rectángulo centrado (el
 * "dispositivo"/la capa) con dos flechas circulares, una a cada lado —
 * mismo lenguaje visual que el ícono estándar de "rotar pantalla"
 * (ver ícono de referencia). Puramente visual: la manija sigue
 * funcionando igual, arrastrarla rota la capa alrededor de su centro.
 */
private fun DrawScope.drawRotateGlyph(center: Offset, r: Float, color: Color, strokeWidthPx: Float) {
    // REDISEÑADO DE NUEVO — el intento anterior (arcRadius=0.58×r, huecos
    // de 30°) seguía viéndose como un anillo casi cerrado pegado al aro:
    // con solo 30° de hueco a cada lado, las dos flechas se leían como
    // una sola pista circular gruesa (casi el mismo grosor que el aro
    // del badge), no como dos flechas separadas — de ahí el reclamo de
    // "se ve horrible/como anillo doble", más allá de que ya no se
    // salieran del botón. Ahora, calcado del ícono de referencia
    // (spinner de "rotar pantalla"): huecos de 50° a cada lado (arcos de
    // 130°, no 150°), radio más chico (0.50×r en vez de 0.58×r) y trazo
    // del arco/flechas MÁS FINO que el aro del badge (0.82× en vez de
    // 1.0×) para que se lea como línea delgada "premium", no como un
    // segundo marco grueso compitiendo con el primero. Con cabeza de
    // flecha y todo, el punto más lejano ahora queda en ~0.64×r — margen
    // amplio (~0.29×r) antes de tocar el aro (0.93×r a 1.07×r).
    val arcRadius = r * 0.50f
    val arcStroke = strokeWidthPx * 0.82f
    val arcRect = Rect(center.x - arcRadius, center.y - arcRadius, center.x + arcRadius, center.y + arcRadius)

    // Flecha circular derecha: arco de 130° (antes 150°) — deja un hueco
    // bien visible de 50° arriba y 50° abajo, para que se lea como dos
    // flechas curvas separadas y no como un anillo continuo.
    val rightStartDeg = -65f
    val rightSweepDeg = 130f
    drawArc(
        color = color,
        startAngle = rightStartDeg,
        sweepAngle = rightSweepDeg,
        useCenter = false,
        topLeft = arcRect.topLeft,
        size = arcRect.size,
        style = Stroke(width = arcStroke, cap = StrokeCap.Round)
    )
    val rightEndRad = Math.toRadians((rightStartDeg + rightSweepDeg).toDouble())
    val rightTip = Offset(center.x + arcRadius * cos(rightEndRad).toFloat(), center.y + arcRadius * sin(rightEndRad).toFloat())
    drawArrowheadAt(rightTip, rightEndRad + Math.PI / 2.0, arcRadius * 0.35f, color, arcStroke)

    // Flecha circular izquierda (misma forma, espejada, mismo hueco de
    // 50° respecto a la derecha en ambos extremos).
    val leftStartDeg = 115f
    val leftSweepDeg = 130f
    drawArc(
        color = color,
        startAngle = leftStartDeg,
        sweepAngle = leftSweepDeg,
        useCenter = false,
        topLeft = arcRect.topLeft,
        size = arcRect.size,
        style = Stroke(width = arcStroke, cap = StrokeCap.Round)
    )
    val leftEndRad = Math.toRadians((leftStartDeg + leftSweepDeg).toDouble())
    val leftTip = Offset(center.x + arcRadius * cos(leftEndRad).toFloat(), center.y + arcRadius * sin(leftEndRad).toFloat())
    drawArrowheadAt(leftTip, leftEndRad + Math.PI / 2.0, arcRadius * 0.35f, color, arcStroke)

    // Rectángulo centrado (el "dispositivo"/la capa que gira), con un
    // relleno diagonal a dos tonos (igual que la referencia: mitad clara
    // arriba-izquierda, mitad oscura abajo-derecha, simulando el brillo
    // de una pantalla) en vez de quedar vacío por dentro. Proporción
    // rectángulo:círculo igual que antes (0.29× / 0.47× del arcRadius),
    // solo que ahora arcRadius es más chico.
    val rectHalfW = arcRadius * 0.29f
    val rectHalfH = arcRadius * 0.47f
    val rectTopLeft = Offset(center.x - rectHalfW, center.y - rectHalfH)
    val rectSize = Size(rectHalfW * 2f, rectHalfH * 2f)
    val corner = CornerRadius(rectHalfW * 0.34f, rectHalfW * 0.34f)

    // El inset de la "pantalla" interior es en px de trazo, no en
    // fracción de r — con el rectángulo ya más chico (ver arriba) hay
    // que achicar también el inset, si no, no queda casi nada de
    // "pantalla" visible adentro del marco.
    val screenInset = strokeWidthPx * 0.4f
    val screenTopLeft = Offset(rectTopLeft.x + screenInset, rectTopLeft.y + screenInset)
    val screenSize = Size(rectSize.width - screenInset * 2f, rectSize.height - screenInset * 2f)
    val diagonalSplit = Path().apply {
        moveTo(screenTopLeft.x, screenTopLeft.y)
        lineTo(screenTopLeft.x + screenSize.width, screenTopLeft.y)
        lineTo(screenTopLeft.x, screenTopLeft.y + screenSize.height)
        close()
    }
    drawRoundRect(color = color.copy(alpha = 0.16f), topLeft = screenTopLeft, size = screenSize, cornerRadius = corner)
    drawPath(diagonalSplit, color = color.copy(alpha = 0.3f))

    drawRoundRect(
        color = color,
        topLeft = rectTopLeft,
        size = rectSize,
        cornerRadius = corner,
        style = Stroke(width = strokeWidthPx * 0.85f)
    )
}

/**
 * Ícono de restaurar posición (superior, medio — manija nueva): un arco
 * casi completo con una sola cabeza de flecha en la punta (look "premium"
 * de ícono de reset/restore, tipo Material "restore"/"refresh"), con un
 * pequeño rombo centrado adentro para diferenciarlo del ícono de girar
 * (mismo lenguaje visual que el resto de las manijas: arco + flecha).
 */
private fun DrawScope.drawRestoreGlyph(center: Offset, r: Float, color: Color, strokeWidthPx: Float) {
    val radius = r * 0.5f
    val startDeg = -70f
    val sweepDeg = 300f
    val rect = Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
    drawArc(
        color = color,
        startAngle = startDeg,
        sweepAngle = sweepDeg,
        useCenter = false,
        topLeft = rect.topLeft,
        size = rect.size,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
    )
    val endRad = Math.toRadians((startDeg + sweepDeg).toDouble())
    val tip = Offset(center.x + radius * cos(endRad).toFloat(), center.y + radius * sin(endRad).toFloat())
    val tangentOutward = endRad + Math.PI / 2.0
    drawArrowheadAt(tip, tangentOutward, radius * 0.6f, color, strokeWidthPx)

    // Rombo pequeño en el centro (ver ícono de referencia: flecha circular
    // envolviendo un diamante) — refuerza que es "restaurar forma", no
    // "girar".
    val d = r * 0.24f
    val diamond = Path().apply {
        moveTo(center.x, center.y - d)
        lineTo(center.x + d, center.y)
        lineTo(center.x, center.y + d)
        lineTo(center.x - d, center.y)
        close()
    }
    drawPath(diamond, color, style = Stroke(width = strokeWidthPx * 0.85f))
}

/**
 * Ícono de "reordenar manijas" (lateral izquierda, medio — manija nueva,
 * fija, no participa del intercambio).
 *
 * TERCERA VERSIÓN: reemplazado a pedido por el SVG provisto por el
 * usuario (tres cuadrados redondeados en fila conectados por una línea
 * que sube desde el izquierdo, cruza por arriba con esquinas
 * redondeadas y baja hasta el derecho, terminando en una flecha/chevron
 * — viewBox original 0 0 24 24). Mismo criterio que [drawEditGlyph]:
 * coordenadas EXACTAS del SVG original (los mismos comandos C/V/H/L),
 * re-escaladas acá para caber en el badge de radio [r] a partir del
 * centro real del viewBox (12,12).
 */
internal fun DrawScope.drawSwapGlyph(center: Offset, r: Float, color: Color, strokeWidthPx: Float) {
    val cx = 12f
    val cy = 12f
    // Diagonal del viewBox 24x24 original (24×√2 ≈ 33.94) escalada para
    // que el ícono ocupe ~1.5x el radio del badge — mismo peso visual
    // que el resto de las manijas (ver [drawEditGlyph], que usa el mismo
    // criterio de "diagonal del SVG original -> 1.55x r").
    val scale = (1.5f * r) / 33.94f

    fun tf(x: Float, y: Float): Offset = Offset(
        center.x + (x - cx) * scale,
        center.y + (y - cy) * scale
    )

    val sw = strokeWidthPx * 0.62f

    // Los 3 cuadrados redondeados (izquierda, medio, derecha) del SVG:
    // el original los traza con beziers tipo "squircle", acá se
    // aproximan con drawRoundRect — visualmente equivalente a este
    // tamaño real (badge de 22dp).
    fun square(x0: Float, y0: Float, x1: Float, y1: Float) {
        val topLeft = tf(x0, y0)
        val bottomRight = tf(x1, y1)
        val size = Size(bottomRight.x - topLeft.x, bottomRight.y - topLeft.y)
        drawRoundRect(
            color = color,
            topLeft = topLeft,
            size = size,
            cornerRadius = CornerRadius(size.minDimension * 0.42f, size.minDimension * 0.42f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
    }
    square(2f, 15f, 7f, 20f)
    square(9.5f, 15f, 14.5f, 20f)
    square(17f, 15f, 22f, 20f)

    // La línea que conecta: sube desde el cuadrado izquierdo (4.5,15),
    // cruza por arriba con esquinas redondeadas (las mismas curvas C del
    // SVG original) y baja hasta (19.5,12), cerca del cuadrado derecho.
    val link = Path().apply {
        var p = tf(4.5f, 15f); moveTo(p.x, p.y)
        p = tf(4.5f, 9f); lineTo(p.x, p.y)
        var c1 = tf(4.5f, 6.64298f); var c2 = tf(4.5f, 5.46447f); p = tf(5.23223f, 4.73223f)
        cubicTo(c1.x, c1.y, c2.x, c2.y, p.x, p.y)
        c1 = tf(5.96447f, 4f); c2 = tf(7.14298f, 4f); p = tf(9.5f, 4f)
        cubicTo(c1.x, c1.y, c2.x, c2.y, p.x, p.y)
        p = tf(14.5f, 4f); lineTo(p.x, p.y)
        c1 = tf(16.857f, 4f); c2 = tf(18.0355f, 4f); p = tf(18.7678f, 4.73223f)
        cubicTo(c1.x, c1.y, c2.x, c2.y, p.x, p.y)
        c1 = tf(19.5f, 5.46447f); c2 = tf(19.5f, 6.64298f); p = tf(19.5f, 9f)
        cubicTo(c1.x, c1.y, c2.x, c2.y, p.x, p.y)
        p = tf(19.5f, 12f); lineTo(p.x, p.y)
    }
    drawPath(link, color, style = Stroke(width = sw, cap = StrokeCap.Round))

    // Flecha (chevron) en el extremo derecho de la línea: dos trazos
    // cortos desde (19.5,12) hacia (21.5,10) y (17.5,10), igual que las
    // dos subpaths finales del SVG original.
    val apex = tf(19.5f, 12f)
    drawLine(color, apex, tf(21.5f, 10f), sw, cap = StrokeCap.Round)
    drawLine(color, apex, tf(17.5f, 10f), sw, cap = StrokeCap.Round)
}

/** Ícono de check (confirmar reordenamiento): reemplaza al ícono de
 * "reordenar" en la misma manija mientras el modo reordenar está activo. */
internal fun DrawScope.drawCheckGlyph(center: Offset, r: Float, color: Color, strokeWidthPx: Float) {
    val p1 = Offset(center.x - r * 0.42f, center.y - r * 0.02f)
    val p2 = Offset(center.x - r * 0.08f, center.y + r * 0.36f)
    val p3 = Offset(center.x + r * 0.46f, center.y - r * 0.34f)
    drawLine(color, p1, p2, strokeWidthPx, cap = StrokeCap.Round)
    drawLine(color, p2, p3, strokeWidthPx, cap = StrokeCap.Round)
}

/** Despacha al glyph correspondiente según la función asignada a una manija — usado para dibujar las 7 manijas intercambiables con el orden vigente (por defecto, por-capa, o el borrador en vivo mientras se están reordenando).
 *
 * [isEditingThisLayer]: true cuando la manija con función EDIT pertenece a
 * la capa que está ACTUALMENTE en modo edición aislado ([editModeLayerId]
 * en EditorScreen == el id de esta capa) — en ese caso se dibuja un check
 * en vez del lápiz, para que la misma manija sirva para "confirmar y
 * salir" (reemplaza al chip "Editando imagen X" que se sacó de la
 * cabecera). Para cualquier otro rol, este parámetro no tiene efecto.
 *
 * [isCancelIntent]: true cuando la manija con función DELETE está
 * funcionando como "cancelar" en vez de "eliminar capa" — mientras el
 * modo reordenar o el modo edición aislado están activos (ver los dos
 * `showCancelReorderConfirm`/`showCancelEditModeConfirm` en
 * EditorScreen). A PEDIDO EXPLÍCITO se dibuja un ícono distinto en cada
 * caso: la papelera de siempre ([drawDeleteGlyph]) solo cuando el toque
 * de verdad va a borrar la capa, y un × dentro de un círculo
 * ([drawCancelGlyph]) cuando el toque va a cancelar — así el usuario ve
 * de un vistazo cuál de las dos funciones tiene esa manija en cada
 * momento, sin que la papelera aparezca nunca en un contexto donde no
 * borra nada. Para cualquier otro rol, este parámetro no tiene efecto. */
internal fun DrawScope.drawGlyphForRole(role: LayerHandleRole, center: Offset, r: Float, color: Color, strokeWidthPx: Float, isEditingThisLayer: Boolean = false, isCancelIntent: Boolean = false) {
    when (role) {
        LayerHandleRole.EDIT -> if (isEditingThisLayer) drawCheckGlyph(center, r, color, strokeWidthPx) else drawEditGlyph(center, r, color, strokeWidthPx)
        LayerHandleRole.DELETE -> if (isCancelIntent) drawCancelGlyph(center, r, color, strokeWidthPx) else drawDeleteGlyph(center, r, color, strokeWidthPx)
        LayerHandleRole.ROTATE -> drawRotateGlyph(center, r, color, strokeWidthPx)
        LayerHandleRole.RESIZE_UNIFORM -> drawDoubleArrowGlyph(center, r, Math.toRadians(45.0), color, strokeWidthPx)
        LayerHandleRole.RESIZE_WIDTH -> drawDoubleArrowGlyph(center, r, 0.0, color, strokeWidthPx)
        LayerHandleRole.RESIZE_HEIGHT -> drawDoubleArrowGlyph(center, r, Math.PI / 2.0, color, strokeWidthPx)
        LayerHandleRole.RESTORE -> drawRestoreGlyph(center, r, color, strokeWidthPx)
        // BUG DE BUILD ENCONTRADO Y ARREGLADO: al agregar el rol REORDER (8va
        // manija) el compilador exige que este `when` sea exhaustivo, pero
        // nunca se agregó esta rama — eso rompía `gradle build`
        // (":app:compileDebugKotlin FAILED", "'when' expression must be
        // exhaustive. Add the 'REORDER' branch or an 'else' branch").
        // REORDER nunca llega hasta acá en la práctica: los dos call sites de
        // esta función (Canvas de dibujo, más arriba) lo interceptan antes con
        // `if (role == LayerHandleRole.REORDER)` y dibujan su propio ícono
        // check/swap aparte — por eso esta rama queda vacía a propósito, es
        // solo para satisfacer la exhaustividad del compilador.
        LayerHandleRole.REORDER -> {}
    }
}

/**
 * Ícono de eliminar (papelera): SVG premium provisto por el usuario —
 * balde con tapa + asa arriba y 3 líneas verticales "cortadas" adentro.
 * Reemplaza a la "X" simple de antes. SOLO se dibuja cuando la manija
 * realmente va a borrar la capa (ver [isCancelIntent] en
 * [drawGlyphForRole]) — mientras esa misma manija funciona como
 * "cancelar" se dibuja [drawCancelGlyph] en su lugar, nunca la papelera.
 *
 * Reconstruido con las mismas proporciones del .svg original (viewBox 0
 * 0 268.476 268.476: balde y=71.6..268.5, tapa y=35.8..62.7, asa
 * y=4..35.8), escalado para caber en el badge de radio [r]. Las 3
 * líneas verticales se dibujan en el blanco de fondo del badge (mismo
 * blanco que pinta [drawBadge] detrás de todo glyph) en vez de recortar
 * el path del balde con una operación de diferencia — mismo resultado
 * visual ("líneas cortadas"), más simple y robusto de renderizar sin
 * depender de `Path.op`.
 */
private fun DrawScope.drawDeleteGlyph(center: Offset, r: Float, color: Color, strokeWidthPx: Float) {
    val scale = (1.7f * r) / 268.476f
    val cx = 134.238f
    val cy = 134.238f
    fun tf(x: Float, y: Float): Offset = Offset(center.x + (x - cx) * scale, center.y + (y - cy) * scale)

    // Cuerpo del balde: trapezoide con las dos esquinas inferiores
    // redondeadas (mismas coordenadas que el subpath 1 del SVG original).
    val body = Path().apply {
        var p = tf(63.119f, 71.594f); moveTo(p.x, p.y)
        p = tf(223.730f, 71.594f); lineTo(p.x, p.y)
        p = tf(205.356f, 250.254f); lineTo(p.x, p.y)
        var c1 = tf(205.356f, 259.7f); var c2 = tf(201.4f, 268.476f); p = tf(180.774f, 268.476f)
        cubicTo(c1.x, c1.y, c2.x, c2.y, p.x, p.y)
        p = tf(87.702f, 268.476f); lineTo(p.x, p.y)
        c1 = tf(67.1f, 268.476f); c2 = tf(63.119f, 259.7f); p = tf(63.119f, 250.254f)
        cubicTo(c1.x, c1.y, c2.x, c2.y, p.x, p.y)
        close()
    }
    drawPath(body, color)

    // 3 líneas verticales "cortadas" dentro del balde, extremos
    // redondeados — mismas posiciones x que los 3 subpaths de líneas del
    // SVG original (170.0/178.98, 125.3/134.2, 89.5/98.4, promediados acá
    // al centro de cada franja).
    val lineTopY = 96f
    val lineBottomY = 235f
    val lineStroke = strokeWidthPx * 0.95f
    for (xLine in listOf(89.5f, 134.2f, 179.0f)) {
        val top = tf(xLine, lineTopY)
        val bottom = tf(xLine, lineBottomY)
        drawLine(Color.White, top, bottom, lineStroke, cap = StrokeCap.Round)
    }

    // Tapa (rectángulo redondeado tipo píldora) sobre el balde.
    val lidTopLeft = tf(35.8f, 35.8f)
    val lidBottomRight = tf(232.7f, 62.7f)
    val lidHeight = lidBottomRight.y - lidTopLeft.y
    drawRoundRect(
        color = color,
        topLeft = lidTopLeft,
        size = Size(lidBottomRight.x - lidTopLeft.x, lidHeight),
        cornerRadius = CornerRadius(lidHeight / 2f, lidHeight / 2f)
    )

    // Asa (arco redondeado, solo contorno) sobre la tapa.
    val handleTopLeft = tf(89.5f, 4f)
    val handleBottomRight = tf(179.0f, 35.8f)
    val handleSize = Size(handleBottomRight.x - handleTopLeft.x, handleBottomRight.y - handleTopLeft.y)
    drawRoundRect(
        color = color,
        topLeft = handleTopLeft,
        size = handleSize,
        cornerRadius = CornerRadius(handleSize.height, handleSize.height),
        style = Stroke(width = strokeWidthPx * 0.85f)
    )
}

/**
 * Ícono de cancelar (× dentro de un círculo relleno): SVG premium
 * provisto por el usuario para la misma manija (rol DELETE) MIENTRAS
 * funciona como "cancelar" — modo reordenar activo, o modo edición
 * aislado activo (ver [isCancelIntent] en [drawGlyphForRole]) — en vez
 * de la papelera de [drawDeleteGlyph], que solo se dibuja cuando el
 * toque de verdad va a borrar la capa.
 *
 * Reconstruido como círculo relleno + × gruesa en el blanco de fondo del
 * badge (mismo blanco que [drawDeleteGlyph] usa para sus 3 líneas):
 * visualmente equivalente al relleno-con-hueco del .svg original
 * (viewBox 0 0 96 96, círculo sólido con una × recortada adentro), sin
 * depender de `Path.op`.
 */
private fun DrawScope.drawCancelGlyph(center: Offset, r: Float, color: Color, strokeWidthPx: Float) {
    drawCircle(color, r * 0.92f, center)
    val d = r * 0.36f
    val sw = strokeWidthPx * 1.15f
    drawLine(Color.White, Offset(center.x - d, center.y - d), Offset(center.x + d, center.y + d), sw, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(center.x - d, center.y + d), Offset(center.x + d, center.y - d), sw, cap = StrokeCap.Round)
}

/** Ícono de lápiz (esquina sup. izquierda): entra directo a modo edición
 * de la capa al tocarla — sin ventana ni menú intermedio (antes abría un
 * mini-menú con una sola opción, "Editar"; se sacó ese paso extra por
 * pedido explícito).
 *
 * TERCERA VERSIÓN: las dos anteriores eran aproximaciones a mano (líneas
 * sueltas, después un hexágono relleno) que no convencían. Esta usa las
 * coordenadas EXACTAS del SVG premium provisto por el usuario (lápiz con
 * viruta/papel en la punta + cuerpo + capuchón redondeado con curvas
 * Bézier) — no una reinterpretación: son los mismos 3 subpaths del
 * archivo .svg original (viewBox 0 0 386.375 386.375), re-escalados acá
 * para caber en el badge de radio [r]. Verificado visualmente con un
 * render de referencia contra estas mismas coordenadas antes de este
 * cambio (ver preview_icono_lapiz_svg.png). */
private fun DrawScope.drawEditGlyph(center: Offset, r: Float, color: Color, strokeWidthPx: Float) {
    // Centro real del bounding box de las 3 subpaths del SVG original
    // (incluye los puntos de control de las curvas del capuchón) y el
    // factor de escala para que la diagonal del ícono ocupe ~1.55x el
    // radio del badge — mismo peso visual que el resto de las manijas.
    val cx = 193.1875f
    val cy = 193.1875f
    val scale = (1.55f * r) / 546.35f

    fun tf(x: Float, y: Float): Offset = Offset(
        center.x + (x - cx) * scale,
        center.y + (y - cy) * scale
    )

    // Subpath 1 del SVG: la "viruta"/papelito en la punta del lápiz.
    val flag = Path().apply {
        var p = tf(21.05f, 286.875f); moveTo(p.x, p.y)
        p = tf(97.55f, 363.375f); lineTo(p.x, p.y)
        p = tf(95.65f, 367.175f); lineTo(p.x, p.y)
        p = tf(0.05f, 386.375f); lineTo(p.x, p.y)
        p = tf(19.15f, 290.775f); lineTo(p.x, p.y)
        close()
    }
    drawPath(flag, color = color)

    // Subpath 2 del SVG: el cuerpo del lápiz (paralelogramo).
    val body = Path().apply {
        var p = tf(34.65f, 272.775f); moveTo(p.x, p.y)
        p = tf(111.75f, 349.875f); lineTo(p.x, p.y)
        p = tf(328.15f, 133.476f); lineTo(p.x, p.y)
        p = tf(251.049f, 56.376f); lineTo(p.x, p.y)
        close()
    }
    drawPath(body, color = color)

    // Subpath 3 del SVG: el capuchón redondeado del otro extremo, con
    // las mismas 2 curvas Bézier cúbicas (mismos puntos de control) que
    // el archivo original.
    val cap = Path().apply {
        var p = tf(374.85f, 34.375f); moveTo(p.x, p.y)
        p = tf(351.85f, 11.475f); lineTo(p.x, p.y)
        var c1 = tf(336.55f, -3.825f)
        var c2 = tf(313.651f, -3.825f)
        var end = tf(298.35f, 11.475f)
        cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
        p = tf(265.85f, 43.975f); lineTo(p.x, p.y)
        p = tf(342.35f, 120.475f); lineTo(p.x, p.y)
        p = tf(374.85f, 87.975f); lineTo(p.x, p.y)
        c1 = tf(390.15f, 72.675f)
        c2 = tf(390.15f, 49.775f)
        end = tf(374.85f, 34.475f)
        cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
        close()
    }
    drawPath(cap, color = color)
}

/**
 * Distancia (al cuadrado, no hace falta la raíz para comparar) entre dos
 * colores ARGB en el espacio RGB — usada por [LayerColorEditPanel] para
 * encontrar, dentro de una paleta recién extraída, el swatch más
 * parecido a un color que se vio en pantalla antes del recargue. No
 * pesa el canal alpha: acá siempre se comparan colores ya opacos
 * (swatches de paleta).
 */
internal fun colorDistanceSquared(a: Int, b: Int): Int {
    val dr = ((a ushr 16) and 0xFF) - ((b ushr 16) and 0xFF)
    val dg = ((a ushr 8) and 0xFF) - ((b ushr 8) and 0xFF)
    val db = (a and 0xFF) - (b and 0xFF)
    return dr * dr + dg * dg + db * db
}

/**
 * Panel de "Color" del modo edición dedicado (ver EditorScreen: overlay
 * "Editando imagen"): a la izquierda, un cuadrito por cada color
 * distinto extraído de la imagen de la capa (ColorExtraction.
 * extractPalette); a la derecha, la rueda de color profesional
 * (reutiliza ColorWheelPicker, la misma de "Color de la capa" en
 * LayerDialogs.kt). Tocar un cuadrito lo selecciona (la rueda salta a
 * su matiz/saturación); arrastrar la rueda recolorea EN VIVO solo ese
 * color en el canvas (ColorExtraction.recolor, por cercanía de color,
 * no igualdad exacta de píxel — así agarra también el sombreado/
 * antialiasing de ese color, no un único tono puro).
 *
 * Tres versiones de la imagen a propósito (ver [EffectSources] y [ProgressiveRenderScheduler]):
 *  - una COPIA CHICA (~260 px) mientras se arrastra: cada frame se recalcula y sube a GL sin lag;
 *  - una copia a RESOLUCIÓN DE PANTALLA al soltar (150 ms de pausa): la vista previa queda tan nítida como se verá;
 *  - la imagen ORIGINAL, sin reducir, de la que sale lo que se guarda a disco (500 ms después del último cambio,
 *    para no escribir decenas de archivos por segundo). El guardado jamás se calcula desde una copia reducida.
 */
@Composable
internal fun LayerColorEditPanel(
    layer: Layer,
    viewModel: EditorViewModel,
    // NOTA — hallazgo de esta misma revisión, NO tocado a propósito:
    // `extrude3DBridge` ya estaba sin ningún uso adentro de esta función
    // ANTES de que se tocara nada de "Distorsión" — no es consecuencia de
    // este cambio, así que queda fuera del alcance de esta limpieza; se
    // señala acá para que quede documentado y alguien lo decida a
    // propósito, no que se saque de paso sin que nadie lo pida.
    extrude3DBridge: Extrude3DGestureBridge,
    // La categoría de "Efectos" (antes local a EffectsPanel) sube acá
    // porque se elige desde el menú "Efecto" de la barra superior, no
    // desde una fila de chips local.
    effectsCategory: Int,
    onEffectsCategoryChange: (Int) -> Unit,
    // A PEDIDO DEL USUARIO — MULTI-VENTANA: reenviados tal cual hacia
    // [EffectsPanel] — ver el comentario grande junto a esos mismos tres
    // parámetros en la firma de EffectsPanel para el porqué completo de
    // por qué ya no se crean ahí adentro. Este panel (la ventana
    // compartida, que a esta altura ya no cubre ninguna categoría
    // accesible desde el menú "Efecto" — solo Fondo/Color/Presets) es uno
    // de los CINCO lugares que ahora usan este mismo `ctrl` para la misma
    // capa — los otros cuatro son [ContornoFloatingWindow]/
    // [ResplandorFloatingWindow]/[SombraFloatingWindow]/
    // [ReflejoFloatingWindow].
    ctrl: EffectsControlsState,
    sources: EffectSources<Bitmap>,
    modifier: Modifier = Modifier
) {
    // A PEDIDO DEL USUARIO — MULTI-VENTANA: este panel ya NO maneja
    // "Recolor" ni "Básico"/3D — esa lógica vive entera en
    // [RecolorFloatingWindow], [ColorBasicoFloatingWindow] y
    // [Basico3DFloatingWindow], las ventanas flotantes arrastrables (ver
    // EditorScreen, más arriba). El llamador (EditorScreen) solo dibuja
    // este panel cuando `effectsWindowOpen` es `true`, así que acá adentro
    // ya no hace falta ningún `if` de ruteo por pestaña: siempre es
    // "Efectos".
    Column(
        modifier = modifier.fillMaxSize()
    ) {
        // CORREGIDO en esta misma revisión: "Distorsión" TAMBIÉN se mudó
        // a su propia ventana (ver [DistortionFloatingWindow]) — este
        // comentario decía "por eso EffectsPanel también recibe
        // distortionBridge", pero [EffectsPanel] ya no lo recibe (ni
        // `context`, que solo existía para reenviarlo junto con
        // `distortionBridge` — ninguno de los dos se usaba para nada más
        // acá adentro). "Efectos" (esta ventana compartida) a esta altura
        // solo cubre Fondo/Color/Presets.
        EffectsPanel(
            layer = layer,
            viewModel = viewModel,
            selectedTopCategory = effectsCategory,
            onSelectedTopCategoryChange = onEffectsCategoryChange,
            ctrl = ctrl,
            sources = sources,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 20.dp, vertical = 8.dp)
        )
    }
}

internal fun layerBoundingQuadPx(
    translateX: Float,
    translateY: Float,
    scaleVal: Float,
    rotationDeg: Float,
    parallaxFactor: Float,
    layerWidthPx: Int,
    layerHeightPx: Int,
    boxWidthPx: Float,
    boxHeightPx: Float,
    // Estirado independiente de ancho/alto (manijas "estirar ancho" /
    // "estirar alto" del modo "Edición > Imagen") — 1f = sin estirar,
    // idéntico al comportamiento de antes de que existieran. Ver el
    // comentario completo en CameraFrame.kt.
    scaleXVal: Float = 1f,
    scaleYVal: Float = 1f,
    // BUG REAL corregido (13/sep/2026, capturas "Cr7" — "la imagen sale
    // fuera del marco"): faltaban acá, ver el KDoc completo de
    // [PerspectiveCameraMath.projectQuadCornersNdc]. Default 0f/1.6f/BASE_EYE_Z
    // reproduce el comportamiento previo (cero regresión) para cualquier
    // capa en reposo sin tilt — que es lo único que este marco sabía
    // dibujar antes de este fix.
    tiltXDeg: Float = 0f,
    tiltYDeg: Float = 0f,
    dollyZoom: Float = 0f,
    dollyRange: Float = PerspectiveCameraMath.DOLLY_RANGE,
    baseEyeZ: Float = PerspectiveCameraMath.BASE_EYE_Z
): List<Offset>? {
    if (boxWidthPx <= 0f || boxHeightPx <= 0f || layerWidthPx <= 0 || layerHeightPx <= 0) return null

    // ARREGLADO (se mantiene): scaleXVal/scaleYVal pueden ser negativos
    // (capa volteada) — se toma el valor absoluto para que el marco de
    // selección no cambie de lado al voltear (ver historial de este
    // archivo). El flip real de la imagen lo maneja el UV mapping, no la
    // geometría del marco.
    //
    // BUG REAL corregido — reportado con captura por el usuario: este
    // marco modelaba la capa como un RECTÁNGULO rotado solo en Z. Eso
    // era ya incompleto (ver el fix anterior de `depthCompensation`,
    // ADR-007) pero seguía sin capturar `tiltXDeg`/`tiltYDeg` —
    // [LayerDrawer.drawLayer] SÍ rota en X/Y antes de proyectar con la
    // cámara de perspectiva real. Confirmado numéricamente (no es una
    // suposición): con tilt distinto de 0, las 4 esquinas proyectadas
    // dejan de formar un rectángulo — forman un TRAPECIO (cada esquina
    // quedaba a una profundidad Z distinta tras la rotación, así que la
    // división de perspectiva las escala de forma distinta) — ver el
    // KDoc completo en [PerspectiveCameraMath.projectQuadCornersNdc].
    // Ningún rectángulo rotado en 2D puede representar eso, sin importar
    // qué tan bien calibrado esté `depthCompensation`. La corrección de
    // fondo es reemplazar la aproximación rectangular por la proyección
    // real de las 4 esquinas a través del MISMO pipeline (model → view →
    // proyección) que usa `drawLayer` — es decir, dejar de aproximar y
    // calcular lo mismo que GL calcula.
    val ndcCorners = PerspectiveCameraMath.projectQuadCornersNdc(
        translateX = translateX,
        translateY = translateY,
        scaleVal = scaleVal,
        scaleXVal = kotlin.math.abs(scaleXVal),
        scaleYVal = kotlin.math.abs(scaleYVal),
        rotationDeg = rotationDeg,
        tiltXDeg = tiltXDeg,
        tiltYDeg = tiltYDeg,
        parallaxFactor = parallaxFactor,
        dollyZoom = dollyZoom,
        dollyRange = dollyRange,
        baseEyeZ = baseEyeZ,
        imageWidthPx = layerWidthPx,
        imageHeightPx = layerHeightPx,
        viewportWidthPx = boxWidthPx,
        viewportHeightPx = boxHeightPx
    ) ?: return null
    // [PerspectiveCameraMath.projectQuadCornersNdc] devuelve el mismo
    // orden que `LayerDrawer.quadVertices`: arriba-izq, abajo-izq,
    // arriba-der, abajo-der. Este marco necesita arriba-izq, arriba-der,
    // abajo-der, abajo-izq (para poder dibujar el contorno en un solo
    // trazo) — se reordena acá, no se cambia el orden "de fuente única"
    // en PerspectiveCameraMath.
    val (topLeft, bottomLeft, topRight, bottomRight) = ndcCorners
    val localCorners = listOf(topLeft, topRight, bottomRight, bottomLeft)
    return localCorners.map { ndc ->
        val ndcX = ndc[0]
        val ndcY = ndc[1]
        // NDC (centro, -1..1, Y arriba) -> píxeles de pantalla (origen
        // arriba-izquierda) — el inverso exacto de lo que hace hitTestLayerAt.
        Offset(
            x = (ndcX + 1f) / 2f * boxWidthPx,
            y = (1f - ndcY) / 2f * boxHeightPx
        )
    }
}

/**
 * A PEDIDO EXPLÍCITO DEL USUARIO — BUG REAL corregido (reportado con
 * captura: el marco de selección con sus 8 manijas — ✓, ×, flechas de
 * redimensionar, restaurar, reordenar — se dibuja EXACTO en la
 * esquina/borde geométrico real de la capa (ver [layerBoundingQuadPx]).
 * En cuanto la capa se acerca al borde de la pantalla — arrastrada o
 * agrandada — la manija correspondiente queda parcial o totalmente
 * FUERA del `Canvas` que las dibuja, y ese `Canvas` recorta cualquier
 * cosa dibujada más allá de su propio tamaño: la manija no se "acerca"
 * al borde, directamente DESAPARECE (justo lo que se ve en la captura,
 * con la manija de "estirar ancho" prácticamente esfumada en el borde
 * derecho).
 *
 * Esta función recibe las 8 posiciones YA calculadas a partir de las 4
 * esquinas reales (el mismo [layerBoundingQuadPx] de siempre — nada
 * cambia en cómo se calcula el marco/línea de contorno, que sigue
 * mostrando el encuadre real de la capa tal cual es) y devuelve una
 * copia con cada una recortada ("clamp") para que el círculo completo
 * de la manija (radio + el anillo del borde + un pequeño margen) quepa
 * siempre entero dentro del `Canvas` — nunca pegada literalmente al
 * filo, nunca cortada.
 *
 * Se llama desde UN SOLO LUGAR conceptual — el dibujo, el hit-test de
 * gestos (tocar/arrastrar una manija), el intercambio al reordenar, y
 * el ancla de los menús flotantes ("Solo aquí"/"Todos",
 * "¿Restablecer?", etc.) — así los cuatro coinciden siempre en la
 * MISMA posición visible en pantalla. Antes cada uno recalculaba las 8
 * posiciones por su cuenta a partir de las esquinas crudas; ahora todos
 * pasan por acá, así que si una manija se ve en un punto, tocar ESE
 * mismo punto es garantizado que la activa — nunca "se ve acá pero hay
 * que tocar más allá, donde en realidad está el borde real de la capa
 * (posiblemente fuera de pantalla)".
 */
// internal (no private): visibilidad ampliada por el mismo motivo que
// [HandlePosition] — ver [ClampedHandleSlotsTest].
internal fun clampedHandleSlots(
    corners: List<Offset>,
    canvasSize: Size,
    marginPx: Float
): Map<HandlePosition, Offset> {
    val topLeft = corners[0]
    val topRight = corners[1]
    val bottomRight = corners[2]
    val bottomLeft = corners[3]

    // BUG REAL corregido (14/sep/2026, captura "Cr7" con zoom aplicado —
    // "el marco se ve desconectado de la imagen"): esta función clampeaba
    // los 4 PUNTOS MEDIOS (TOP_MID/RIGHT_MID/BOTTOM_MID/LEFT_MID) a partir
    // del promedio de las esquinas CRUDAS (sin recortar), y LUEGO les
    // aplicaba su propio `coerceIn` independiente — el mismo recorte por
    // eje que ya se le aplica a cada esquina por separado, pero calculado
    // sobre datos distintos. Resultado matemático: en cuanto una capa se
    // escala/acerca lo bastante como para que sus esquinas reales queden
    // afuera del Canvas (exactamente lo que pasa al hacer zoom con el
    // pellizco), la esquina y el punto medio de un mismo lado dejan de
    // recortarse hacia el mismo punto — el punto medio deja de caer sobre
    // la línea entre sus dos esquinas ya recortadas, y la manija de ese
    // lado se ve "flotando" separada del contorno, en vez de pegada a él.
    // Con una capa en reposo (esquinas todas dentro del Canvas, el caso de
    // toda la vida) el bug es invisible porque ninguna coordenada llega a
    // tocar el `coerceIn` — por eso no aparecía antes de que el usuario
    // empezara a probar zoom/escala fuerte.
    //
    // Corrección real (no un ajuste de margen): las 4 esquinas se
    // recortan PRIMERO, una sola vez; los 4 puntos medios se calculan
    // DESPUÉS, como el promedio de esas mismas esquinas YA recortadas —
    // nunca a partir de las crudas. Así un punto medio SIEMPRE cae, por
    // construcción geométrica, exactamente a mitad de camino entre las
    // dos manijas de esquina que lo rodean, sin importar cuánto se haya
    // tenido que recortar cada una. Contorno y manijas vuelven a ser,
    // aunque la capa esté muy escalada o fuera de cuadro, una sola figura
    // consistente en vez de dos cálculos independientes que coinciden
    // solo por casualidad cuando no hace falta recortar nada.
    //
    // Si todavía no hay un tamaño de canvas válido (layout sin medir), no
    // hay contra qué recortar — se devuelven las 4 esquinas crudas y sus
    // puntos medios crudos, sin tocar nada.
    if (canvasSize.width <= 0f || canvasSize.height <= 0f) {
        return mapOf(
            HandlePosition.TOP_LEFT to topLeft,
            HandlePosition.TOP_MID to Offset((topLeft.x + topRight.x) / 2f, (topLeft.y + topRight.y) / 2f),
            HandlePosition.TOP_RIGHT to topRight,
            HandlePosition.RIGHT_MID to Offset((topRight.x + bottomRight.x) / 2f, (topRight.y + bottomRight.y) / 2f),
            HandlePosition.BOTTOM_RIGHT to bottomRight,
            HandlePosition.BOTTOM_MID to Offset((bottomRight.x + bottomLeft.x) / 2f, (bottomRight.y + bottomLeft.y) / 2f),
            HandlePosition.BOTTOM_LEFT to bottomLeft,
            HandlePosition.LEFT_MID to Offset((topLeft.x + bottomLeft.x) / 2f, (topLeft.y + bottomLeft.y) / 2f)
        )
    }
    val minX = marginPx
    val maxX = (canvasSize.width - marginPx).coerceAtLeast(minX)
    val minY = marginPx
    val maxY = (canvasSize.height - marginPx).coerceAtLeast(minY)
    fun clampCorner(offset: Offset) = Offset(
        x = offset.x.coerceIn(minX, maxX),
        y = offset.y.coerceIn(minY, maxY)
    )

    val clampedTopLeft = clampCorner(topLeft)
    val clampedTopRight = clampCorner(topRight)
    val clampedBottomRight = clampCorner(bottomRight)
    val clampedBottomLeft = clampCorner(bottomLeft)

    return mapOf(
        HandlePosition.TOP_LEFT to clampedTopLeft,
        HandlePosition.TOP_MID to Offset(
            (clampedTopLeft.x + clampedTopRight.x) / 2f,
            (clampedTopLeft.y + clampedTopRight.y) / 2f
        ),
        HandlePosition.TOP_RIGHT to clampedTopRight,
        HandlePosition.RIGHT_MID to Offset(
            (clampedTopRight.x + clampedBottomRight.x) / 2f,
            (clampedTopRight.y + clampedBottomRight.y) / 2f
        ),
        HandlePosition.BOTTOM_RIGHT to clampedBottomRight,
        HandlePosition.BOTTOM_MID to Offset(
            (clampedBottomRight.x + clampedBottomLeft.x) / 2f,
            (clampedBottomRight.y + clampedBottomLeft.y) / 2f
        ),
        HandlePosition.BOTTOM_LEFT to clampedBottomLeft,
        HandlePosition.LEFT_MID to Offset(
            (clampedTopLeft.x + clampedBottomLeft.x) / 2f,
            (clampedTopLeft.y + clampedBottomLeft.y) / 2f
        )
    )
}

/**
 * Convierte un punto de pantalla (píxeles, origen arriba-izquierda) en
 * coordenadas UV [0,1]x[0,1] LOCALES de una capa — la inversa de
 * [layerBoundingQuadPx]/[hitTestLayerAt]: mismo cálculo de encuadre
 * ("fit") + centro + rotación + estirado que usan esas dos funciones,
 * pero en vez de devolver un booleano o un cuadrilátero, resuelve
 * directamente qué punto de la TEXTURA (0,0 = esquina superior
 * izquierda, 1,1 = esquina inferior derecha) cae bajo el dedo.
 *
 * Único consumidor real: el gesto de pintar de la categoría "Distorsión"
 * (ver [DistortionGestureBridge] y el bloque `distortionBridge.active`
 * en el `pointerInput` principal) — necesita saber, para cada muestra
 * del trazo, sobre qué UV de la imagen cayó el dedo, para poder llamar a
 * `DistortionField.applyStroke` con esas coordenadas. Devuelve `null`
 * si el encuadre todavía no tiene tamaño válido (layout no medido) —
 * nunca si el punto cae fuera de la capa: a diferencia de
 * `hitTestLayerAt`, acá SÍ interesa devolver un UV (recortado a 0..1)
 * aunque el dedo se vaya un poco afuera del marco mientras arrastra,
 * para que el trazo no se "corte" justo en el borde de la imagen.
 */
internal fun screenPointToLayerUv(
    point: Offset,
    boxWidthPx: Float,
    boxHeightPx: Float,
    translateX: Float,
    translateY: Float,
    scaleVal: Float,
    rotationDeg: Float,
    parallaxFactor: Float,
    layerWidthPx: Int,
    layerHeightPx: Int,
    scaleXVal: Float = 1f,
    scaleYVal: Float = 1f,
    // Mismo motivo y mismo fix que en [layerBoundingQuadPx]: ver el KDoc
    // completo de [PerspectiveCameraMath.projectQuadCornersNdc].
    tiltXDeg: Float = 0f,
    tiltYDeg: Float = 0f,
    dollyZoom: Float = 0f,
    dollyRange: Float = PerspectiveCameraMath.DOLLY_RANGE,
    baseEyeZ: Float = PerspectiveCameraMath.BASE_EYE_Z
): Offset? {
    if (boxWidthPx <= 0f || boxHeightPx <= 0f || layerWidthPx <= 0 || layerHeightPx <= 0) return null

    // BUG REAL corregido — igual que en [layerBoundingQuadPx]: la fórmula
    // afín anterior (rotar+escalar) solo podía representar un rectángulo.
    // Con `tiltXDeg`/`tiltYDeg` distinto de 0 el cuadrilátero real que
    // dibuja GL es un TRAPECIO (ver el KDoc de
    // [PerspectiveCameraMath.projectQuadCornersNdc]), así que el trazo de
    // distorsión "caía" en el punto equivocado de la textura apenas había
    // tilt. La corrección: proyectar las 4 esquinas reales (mismo cálculo
    // que el marco de selección) y resolver la homografía plana exacta
    // (cuadrado unitario -> ese cuadrilátero) en vez de asumir un
    // rectángulo — ver [QuadHomography].
    val ndcCorners = PerspectiveCameraMath.projectQuadCornersNdc(
        translateX = translateX,
        translateY = translateY,
        scaleVal = scaleVal,
        scaleXVal = kotlin.math.abs(scaleXVal),
        scaleYVal = kotlin.math.abs(scaleYVal),
        rotationDeg = rotationDeg,
        tiltXDeg = tiltXDeg,
        tiltYDeg = tiltYDeg,
        parallaxFactor = parallaxFactor,
        dollyZoom = dollyZoom,
        dollyRange = dollyRange,
        baseEyeZ = baseEyeZ,
        imageWidthPx = layerWidthPx,
        imageHeightPx = layerHeightPx,
        viewportWidthPx = boxWidthPx,
        viewportHeightPx = boxHeightPx
    ) ?: return null
    // Orden de [PerspectiveCameraMath.projectQuadCornersNdc]: arriba-izq,
    // abajo-izq, arriba-der, abajo-der — [QuadHomography.fromUnitSquare]
    // necesita arriba-izq, arriba-der, abajo-der, abajo-izq (UV (0,0),
    // (1,0), (1,1), (0,1) en ese orden).
    val (topLeft, bottomLeft, topRight, bottomRight) = ndcCorners
    val coeffs = QuadHomography.fromUnitSquare(topLeft, topRight, bottomRight, bottomLeft)

    val ndcX = (point.x / boxWidthPx) * 2f - 1f
    val ndcY = 1f - (point.y / boxHeightPx) * 2f
    val uv = QuadHomography.mapPointToUv(coeffs, ndcX, ndcY) ?: return null
    var u = uv[0]
    var v = uv[1]
    // Capa volteada (flip horizontal/vertical, ver comentario sobre el
    // signo de scaleX/scaleY en hitTestLayerAt más abajo): el UV
    // también tiene que reflejarse, si no un trazo en una capa volteada
    // pintaría del lado equivocado de la imagen.
    if (scaleXVal < 0f) u = 1f - u
    if (scaleYVal < 0f) v = 1f - v
    return Offset(u.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
}

/**
 * Determina qué capa está "debajo" de un toque en el preview, para poder
 * seleccionarla tocándola directamente en el canvas — no solo desde su
 * fila en el timeline.
 *
 * Prueba la CAJA COMPLETA del sprite ya transformada (posición, escala y
 * rotación en el plano) — el mismo margen/rectángulo que dibuja el marco
 * violeta de selección (ver [layerBoundingQuadPx]), replicando la misma
 * geometría que usa el motor GL para el plano z=0. A propósito NO se
 * prueba contra el contenido real (alfa) del PNG: la capa se selecciona
 * por su "lienzo" completo, sin importar el tamaño, forma o cuánto margen
 * transparente tenga la imagen — así el criterio de selección es siempre
 * el mismo rectángulo que el usuario VE como marco, sin sorpresas, y sin
 * el costo (y la demora) de decodificar cada PNG para leer su canal alfa.
 *
 * [preferredLayerId] (la capa ya seleccionada) se revisa PRIMERO: si el
 * toque cae dentro de su caja, se respeta esa selección y se puede
 * mover, sin importar qué otra capa esté encima en ese mismo punto —
 * igual que "arrastrar por el marco" en cualquier editor. Solo si el
 * toque NO alcanza esa caja se hace el barrido normal de más arriba
 * (zIndex mayor) a más abajo, devolviendo la primera capa cuya caja
 * llega hasta ahí.
 *
 * *Nota de arquitectura (Etapa 7):* esta función SÍ llama
 * `layer.cameraTrack.frameAt(...)` directo, a diferencia de los demás
 * lugares de este archivo (que piden `viewModel.frameAt(...)`). Es
 * intencional: `hitTestLayerAt` es una función pura de nivel de archivo,
 * sin `viewModel` en su firma a propósito — recibe `layers` como
 * parámetro y no depende de nada más, lo que la hace fácil de testear
 * sola y barata de llamar en cada movimiento del dedo. Pedirle un
 * `EditorViewModel` solo para interpolar un frame sería acoplarla a algo
 * que no necesita — el objetivo de sacar `engine.*` de la UI es evitar
 * que la UI POSEA o DECIDA sobre objetos del motor (ver Etapa 3), no
 * prohibir que una función pura reciba modelos de dominio inmutables
 * (`Layer`) y calcule con ellos. Esta función no posee nada: recibe,
 * calcula, devuelve.
 */
internal fun hitTestLayerAt(
    tapOffset: Offset,
    boxWidthPx: Float,
    boxHeightPx: Float,
    layers: List<Layer>,
    playheadMs: Long,
    preferredLayerId: String? = null
): String? {
    if (boxWidthPx <= 0f || boxHeightPx <= 0f) return null

    // Del punto tocado (píxeles de pantalla, origen arriba-izquierda) a
    // coordenadas NDC (origen centro, rango -1..1, eje Y hacia arriba) —
    // el mismo espacio en el que vive la geometría que arma el GL.
    // (`viewportAspect` ya no hace falta acá arriba: ahora vive DENTRO de
    // [PerspectiveCameraMath.projectQuadCornersNdc], que lo recalcula a
    // partir de `boxWidthPx`/`boxHeightPx` — una sola fuente de verdad
    // para ese cálculo también en el hit-test, no una copia aparte.)
    val ndcX = (tapOffset.x / boxWidthPx) * 2f - 1f
    val ndcY = 1f - (tapOffset.y / boxHeightPx) * 2f

    fun isHit(layer: Layer): Boolean {
        if (!layer.visible || layer.locked || layer.widthPx <= 0 || layer.heightPx <= 0) return false
        val frame = layer.cameraTrack.frameAt(playheadMs)

        // BUG REAL corregido — mismo motivo y mismo fix que en
        // [layerBoundingQuadPx]/[screenPointToLayerUv]: la caja de
        // hit-test anterior era un RECTÁNGULO (rotado en Z, con
        // `depthCompensation` — ver ADR-007), pero `frame.tiltXDeg`/
        // `tiltYDeg` (que sí aplica [LayerDrawer.drawLayer], ver el KDoc
        // de [PerspectiveCameraMath.projectQuadCornersNdc]) convierte el
        // cuadrilátero real en un TRAPECIO — ningún rectángulo puede
        // representarlo, sin importar qué tan bien calibrado esté el
        // resto. La corrección: proyectar las 4 esquinas reales (mismo
        // cálculo que usa el marco violeta) y probar el toque contra ESE
        // cuadrilátero exacto, resolviendo su UV vía homografía plana
        // ([QuadHomography]) — "adentro" es simplemente `u,v` dentro de
        // `[0,1]`, igual de simple que antes pero ahora exacto también
        // con tilt. `frame.scaleX`/`scaleY` se pasan en valor absoluto
        // (ver comentario histórico más abajo, mismo motivo de siempre:
        // el signo solo importa para el flip visual, no para "¿cae
        // adentro?").
        val ndcCorners = PerspectiveCameraMath.projectQuadCornersNdc(
            translateX = frame.translateX,
            translateY = frame.translateY,
            scaleVal = frame.scale,
            scaleXVal = kotlin.math.abs(frame.scaleX),
            scaleYVal = kotlin.math.abs(frame.scaleY),
            rotationDeg = frame.rotationDeg,
            tiltXDeg = frame.tiltXDeg,
            tiltYDeg = frame.tiltYDeg,
            parallaxFactor = layer.parallaxFactor,
            dollyZoom = frame.dollyZoom,
            dollyRange = PerspectiveCameraMath.DOLLY_RANGE,
            baseEyeZ = PerspectiveCameraMath.BASE_EYE_Z,
            imageWidthPx = layer.widthPx,
            imageHeightPx = layer.heightPx,
            viewportWidthPx = boxWidthPx,
            viewportHeightPx = boxHeightPx
        ) ?: return false
        val (topLeft, bottomLeft, topRight, bottomRight) = ndcCorners
        val coeffs = QuadHomography.fromUnitSquare(topLeft, topRight, bottomRight, bottomLeft)
        val uv = QuadHomography.mapPointToUv(coeffs, ndcX, ndcY) ?: return false
        return uv[0] in 0f..1f && uv[1] in 0f..1f
    }

    if (preferredLayerId != null) {
        val preferred = layers.firstOrNull { it.id == preferredLayerId }
        if (preferred != null && isHit(preferred)) return preferred.id
    }

    for (layer in layers.sortedByDescending { it.zIndex }) {
        if (layer.id == preferredLayerId) continue // ya se probó arriba
        if (isHit(layer)) return layer.id
    }
    return null
}
