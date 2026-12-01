package com.yeivikas.olyzecs.ui

import com.yeivikas.olyzecs.engine.audio.label
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.CornerRadius
import com.yeivikas.olyzecs.ui.theme.BrandPurpleLight
import com.yeivikas.olyzecs.ui.theme.SurfaceTintedElevated
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.sin

// ============================================================================
//  EditImageMenus.kt — Menús de edición de imagen (Efecto, Color y 3D): menús, elementos e iconos
// ============================================================================
//  ORIGEN: movido TAL CUAL desde `EditorScreen.kt` (Fase 3 del plan de ingeniería; ADR-022). Sin cambios de lógica.
//  Visibilidad: EditImage3DMenu, EditImageColorMenu, EditImageEffectsMenu, PurpleSweepTabLabel pasan de `private` a
//      `internal` (se usan entre archivos del paquete).
//  El paquete SIGUE siendo `com.yeivikas.olyzecs.ui` (la carpeta `editor/` es solo organización).
// ============================================================================

/**
 * Etiqueta de pestaña ("Color" / "3D" / "Efecto" en la barra superior,
 * en modo edición de imagen aislada) con efecto de "pintado" morado:
 * al activarse, el texto blanco se recolorea de IZQUIERDA A DERECHA con
 * el morado de marca, como si un pincel lo pasara por encima, en vez de
 * cambiar de color de golpe. Al desactivarse, el mismo barrido corre en
 * reversa (blanco "tapa" al morado de izquierda a derecha) para que la
 * transición sea simétrica y nunca se sienta un parpadeo.
 *
 * Implementación: dos `Text` idénticos superpuestos en un `Box` — uno
 * blanco de base, y uno morado encima recortado con `drawWithContent` +
 * `clipRect` a un ancho animado (`sweep * size.width`). Nada de
 * `Modifier.graphicsLayer(alpha=...)` ni animar el `Color` del propio
 * `Text`: eso pintaría todo el texto a la vez con un fundido, no un
 * barrido direccional — que es exactamente lo que se pidió.
 */
@Composable
internal fun PurpleSweepTabLabel(
    text: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val sweep by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "tabLabelPurpleSweep"
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        // Base blanca — siempre presente debajo del morado.
        Text(
            text,
            color = Color.White,
            fontWeight = if (isActive) FontWeight.Medium else FontWeight.Medium,
            style = MaterialTheme.typography.labelMedium
        )
        // Capa morada, recortada de izquierda a derecha según `sweep`.
        // `sweep == 0f` no se dibuja nada (recorte de ancho 0); en
        // `sweep == 1f` cubre el texto entero, igual que antes el color
        // sólido `BrandPurpleLight`.
        if (sweep > 0f) {
            Text(
                text,
                color = BrandPurpleLight,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.drawWithContent {
                    clipRect(right = size.width * sweep) {
                        this@drawWithContent.drawContent()
                    }
                }
            )
        }
    }
}

/**
 * Envoltorio de [Popup] para los tres menús angostos que cuelgan de
 * "Color" / "3D" / "Efecto" (ver [EditImageColorMenu] / [EditImage3DMenu]
 * / [EditImageEffectsMenu]): en vez de aparecer/desaparecer de golpe, la
 * ventana se ABRE "desde el pie" de su propia pestaña — crece hacia abajo
 * (`expandFrom = Alignment.Top`, así el borde de arriba, pegado al texto
 * que la abrió, queda fijo y todo el crecimiento pasa por debajo) y se
 * cierra con el mismo movimiento en reversa.
 *
 * A propósito el `Popup` sigue montado mientras `visibleState` no haya
 * terminado su transición de salida — si se desmontara apenas
 * `visible = false`, la animación de cierre nunca llegaría a verse.
 * Por eso el llamador ya NO debe envolver esto en un `if (show...)`:
 * este composable se llama SIEMPRE y es él mismo quien decide, con
 * `visibleState.currentState`, cuándo de verdad ya no hace falta montar
 * el `Popup`.
 */
@Composable
private fun AnimatedDropdownPopup(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = visible
    if (visibleState.currentState || visibleState.targetState) {
        Popup(
            popupPositionProvider = BelowAnchorCenteredPopupPositionProvider(gapPx = 8),
            onDismissRequest = onDismissRequest,
            properties = PopupProperties(focusable = false)
        ) {
            AnimatedVisibility(
                visibleState = visibleState,
                enter = fadeIn(animationSpec = tween(160)) + expandVertically(
                    animationSpec = tween(240),
                    expandFrom = Alignment.Top
                ),
                exit = fadeOut(animationSpec = tween(140)) + shrinkVertically(
                    animationSpec = tween(200),
                    shrinkTowards = Alignment.Top
                )
            ) {
                content()
            }
        }
    }
}

/** * "Efectos" era una pestaña más al lado de "Recolor"/"3D" (ver
 * EditImageToolsHeader) con una fila de chips (Fondo/Color/Contorno/...)
 * para elegir categoría, debajo del lienzo. Ahora esa fila desaparece:
 * el mismo selector de categoría vive ACÁ, en esta ventana angosta y
 * vertical que cuelga del texto "Efecto" de arriba — "una barra semi
 * gruesa vertical", como se pidió, con esquinas en punta (RectangleShape,
 * no redondeadas — se pidió explícitamente que no fuera "muy genérico") y
 * un ancho compacto, sin espacio de sobra.
 *
 * Solo se movió el SELECTOR — los sliders/ajustes de cada categoría
 * siguen exactamente donde estaban siempre, debajo del lienzo, dentro de
 * EffectsPanel: ningún control, valor por defecto ni lógica de cálculo
 * se tocó.
 *
 * A PEDIDO EXPLÍCITO: "Fondo", "Color" y "Presets" NO están en esta
 * lista — solo Contorno, Resplandor, Sombra, Reflejo y Distorsión.
 * "Color" (Nitidez/Saturación/Brillo/Contraste/Tono) en particular ya
 * no vive en "Efecto" en absoluto — se mudó entera a la pestaña
 * "Color" de arriba, como su opción "Básico" (ver
 * [ColorBasicoFloatingWindow]/[EditImageColorMenu]); acá abajo
 * `EffectsPanel` conserva su rama de ruteo por compatibilidad interna
 * de índices, pero esta lista nunca la ofrece — inalcanzable desde
 * esta ventana. El número junto a cada etiqueta es su índice REAL
 * dentro del mapa de índices de categorías (ver EffectsPanel) — se preserva
 * tal cual para no tocar el "when" que ya rutea cada categoría a sus
 * sliders.
 */
@Composable
internal fun EditImageEffectsMenu(
    // A PEDIDO DEL USUARIO — MULTI-VENTANA: "Contorno", "Resplandor",
    // "Sombra" y "Reflejo" ahora tienen cada una su propia ventana
    // flotante independiente (ver [ContornoFloatingWindow]/
    // [ResplandorFloatingWindow]/[SombraFloatingWindow]/
    // [ReflejoFloatingWindow]), así que más de un ítem de este menú
    // puede estar "activo" al mismo tiempo — por eso `selected` pasa de
    // un único `Int?` a un `Set<Int>`, mismo criterio que ya usa
    // [EditImageColorMenu] para "Recolor"/"Básico". Un ítem se pinta
    // resaltado si su índice está en el set; conjunto vacío = ninguno
    // resaltado (p.ej. recién abierto el menú, sin ninguna ventana de
    // "Efecto" abierta todavía).
    visible: Boolean,
    selected: Set<Int>,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val items = remember {
        listOf(
            EditImageEffectMenuItem("Contorno", 2) { tint -> EffectMenuOutlineIcon(tint) },
            EditImageEffectMenuItem("Resplandor", 3) { tint -> EffectMenuGlowIcon(tint) },
            EditImageEffectMenuItem("Sombra", 4) { tint -> EffectMenuShadowIcon(tint) },
            EditImageEffectMenuItem("Reflejo", 5) { tint -> EffectMenuReflectionIcon(tint) },
            EditImageEffectMenuItem("Distorsión", 7) { tint -> EffectMenuDistortionIcon(tint) }
        )
    }
    AnimatedDropdownPopup(visible = visible, onDismissRequest = onDismiss) {
        // A PEDIDO DEL USUARIO: nada de un ancho fijo arbitrario (150dp)
        // que deja hueco de sobra en las etiquetas cortas — mismo
        // criterio que ya usa el resto de los popups angostos de esta
        // pantalla (ver el comentario grande de "Restablecer", más
        // arriba en este archivo): `wrapContentWidth()` en el Surface +
        // `Modifier.width(IntrinsicSize.Min)` en el Column hacen que el
        // ancho real de la ventana sea el de su fila más ancha (ícono +
        // texto + paddings) y NADA más — ninguna fila queda con espacio
        // vacío a la derecha.
        Surface(
            modifier = Modifier
                .wrapContentWidth()
                .shadow(elevation = 10.dp, shape = RectangleShape),
            color = SurfaceTintedElevated,
            shape = RectangleShape,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
        ) {
            Column(
                modifier = Modifier
                    .width(IntrinsicSize.Min)
                    .padding(vertical = 4.dp)
            ) {
                items.forEachIndexed { position, item ->
                    val isActive = item.categoryIndex in selected
                    val tint = if (isActive) BrandPurpleLight else Color.White.copy(alpha = 0.9f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(item.categoryIndex)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        // Ícono PROPIO de esta categoría (ver arriba,
                        // EffectMenuOutlineIcon/EffectMenuGlowIcon/etc.) —
                        // pegado al texto, sin espacio de sobra entre
                        // los dos ni a la derecha de la etiqueta.
                        item.icon(tint)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            item.label,
                            color = tint,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Separador fino entre opciones — no después de la
                    // última, para no dejar un borde suelto pegado al
                    // fondo de la ventana.
                    if (position != items.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.08f))
                        )
                    }
                }
            }
        }
    }
}

/** Un ítem de [EditImageEffectsMenu]: su etiqueta, su índice REAL dentro
 * del mapa de índices de categorías (ver EffectsPanel — se preserva tal cual
 * para no tocar el "when" que ya rutea cada categoría a sus sliders), y
 * su ícono propio. */
private class EditImageEffectMenuItem(
    val label: String,
    val categoryIndex: Int,
    val icon: @Composable (Color) -> Unit
)

/**
 * Menú desplegable del texto "Color" de la barra superior (ver el Row
 * de "Izquierda" del topBar en EditorScreen, justo al lado de "Efecto").
 * A PEDIDO DEL USUARIO: mismo movimiento y MISMO lenguaje visual que
 * [EditImageEffectsMenu] — ventana angosta y vertical, esquinas en punta
 * (RectangleShape), ancho compacto sin espacio de sobra — pero para
 * "Recolor", que antes vivía como pestaña suelta en EditImageToolsHeader.
 * A PEDIDO DEL USUARIO, ahora tiene DOS opciones: "Básico" (Nitidez/
 * Saturación/Brillo/Contraste/Tono — ver [ColorBasicoFloatingWindow],
 * la categoría "Color" que antes vivía adentro de "Efecto") arriba de
 * "Recolor" — mismo criterio y mismo trato visual que [EditImage3DMenu]
 * ya usa para su propio "Básico"; a futuro se le pueden sumar más sin
 * tocar el resto de este composable (mismo criterio de lista de ítems
 * que ya usa EditImageEffectsMenu).
 */
@Composable
internal fun EditImageColorMenu(
    // A PEDIDO DEL USUARIO — MULTI-VENTANA: ya NO es un único `Int?` —
    // "Básico" y "Recolor" pueden estar las dos abiertas a la vez, así
    // que hace falta poder pintar las DOS como activas al mismo tiempo.
    // Conjunto vacío = ningún ítem se pinta como activo; cada
    // `categoryIndex` presente en el set se pinta resaltado.
    visible: Boolean,
    selected: Set<Int>,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val items = remember {
        listOf(
            // A PEDIDO DEL USUARIO: "Básico" va PRIMERO en la lista,
            // arriba de "Recolor" — mismo orden que pidió para esta
            // ventana. `categoryIndex = 1` es el mismo número que ya usa
            // `editImageColorOption` para esta opción (ver EditorScreen);
            // el orden de la lista es puramente visual y no tiene que
            // coincidir con el valor de `categoryIndex`.
            EditImageColorMenuItem("Básico", 1) { tint -> ColorMenuBasicoIcon(tint) },
            EditImageColorMenuItem("Recolor", 0) { tint -> ColorMenuRecolorIcon(tint) }
        )
    }
    AnimatedDropdownPopup(visible = visible, onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .wrapContentWidth()
                .shadow(elevation = 10.dp, shape = RectangleShape),
            color = SurfaceTintedElevated,
            shape = RectangleShape,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
        ) {
            Column(
                modifier = Modifier
                    .width(IntrinsicSize.Min)
                    .padding(vertical = 4.dp)
            ) {
                items.forEachIndexed { position, item ->
                    val isActive = selected.contains(item.categoryIndex)
                    val tint = if (isActive) BrandPurpleLight else Color.White.copy(alpha = 0.9f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(item.categoryIndex)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        item.icon(tint)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            item.label,
                            color = tint,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (position != items.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.08f))
                        )
                    }
                }
            }
        }
    }
}

/** Un ítem de [EditImageColorMenu]: su etiqueta, su índice interno (0 =
 * Recolor, 1 = Básico — mismos números que usa `editImageColorOption`
 * en EditorScreen para saber cuál ventana flotante mostrar; YA NO
 * rutea nada dentro de `LayerColorEditPanel` — ese panel dejó de
 * manejar tanto "Recolor" como "Básico" el día que ambos se
 * convirtieron en ventanas flotantes, ver su comentario "este panel ya
 * NO maneja..."), y su ícono propio. */
private class EditImageColorMenuItem(
    val label: String,
    val categoryIndex: Int,
    val icon: @Composable (Color) -> Unit
)

/**
 * Ícono de "Recolor" en [EditImageColorMenu]: una gota de pintura —
 * el glifo universal para "color" en herramientas de edición de imagen
 * (Figma, Procreate, Photoshop) — trazada a mano con Path/DrawScope,
 * mismo criterio que el resto de los glifos de este menú (ver
 * [EffectMenuOutlineIcon]/[EffectMenuGlowIcon]/etc., arriba): nítida en
 * cualquier densidad, sin depender de un drawable extra.
 */
@Composable
internal fun ColorMenuRecolorIcon(tint: Color, iconSize: Dp = 16.dp) {
    Canvas(modifier = Modifier.size(iconSize)) {
        val drop = Path().apply {
            moveTo(size.width * 0.5f, size.height * 0.04f)
            cubicTo(
                size.width * 0.90f, size.height * 0.42f,
                size.width * 0.84f, size.height * 0.78f,
                size.width * 0.5f, size.height * 0.96f
            )
            cubicTo(
                size.width * 0.16f, size.height * 0.78f,
                size.width * 0.10f, size.height * 0.42f,
                size.width * 0.5f, size.height * 0.04f
            )
            close()
        }
        drawPath(drop, color = tint)
        // Brillo interior sutil, cerca de la punta — evita que la gota
        // se vea como una silueta plana, mismo recurso que el resplandor
        // (núcleo + halo) usa en EffectMenuGlowIcon, arriba.
        drawCircle(
            color = Color.Black.copy(alpha = 0.18f),
            radius = size.minDimension * 0.16f,
            center = Offset(size.width * 0.40f, size.height * 0.40f)
        )
    }
}

/**
 * Ícono de "Básico" en [EditImageColorMenu]: tres controles deslizantes
 * horizontales con su perilla — el glifo universal para "ajustes
 * básicos" en herramientas de edición de imagen (mismo concepto que ya
 * usa el propio panel de adentro, [EffectsCategoryColor], con sus 5
 * sliders de Nitidez/Saturación/Brillo/Contraste/Tono), trazado a mano
 * con Path/DrawScope — mismo criterio que el resto de los glifos de
 * este menú (ver [ColorMenuRecolorIcon]/[Menu3DBasicCubeIcon], acá
 * cerca): nítida en cualquier densidad, sin depender de un drawable
 * extra.
 */
@Composable
internal fun ColorMenuBasicoIcon(tint: Color, iconSize: Dp = 16.dp) {
    Canvas(modifier = Modifier.size(iconSize)) {
        val trackY = listOf(size.height * 0.22f, size.height * 0.5f, size.height * 0.78f)
        // Las tres perillas quedan en posiciones distintas a lo largo de
        // su línea — mismo recurso visual que usa cualquier ecualizador
        // o panel de ajustes rápidos, para que de un vistazo se lea
        // "esto son controles", no una lista genérica de rayas.
        val knobX = listOf(size.width * 0.62f, size.width * 0.34f, size.width * 0.72f)
        val trackAlpha = 0.45f
        val strokeWidth = size.minDimension * 0.09f
        trackY.forEachIndexed { i, y ->
            drawLine(
                color = tint.copy(alpha = trackAlpha),
                start = Offset(size.width * 0.08f, y),
                end = Offset(size.width * 0.92f, y),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = tint,
                radius = size.minDimension * 0.14f,
                center = Offset(knobX[i], y)
            )
        }
    }
}

/**
 * Menú desplegable del texto "3D" de la barra superior (ver el Row de
 * "Izquierda" del topBar en EditorScreen, entre "Color" y "Efecto").
 * A PEDIDO DEL USUARIO: mismo movimiento y MISMO lenguaje visual que
 * [EditImageColorMenu]/[EditImageEffectsMenu] — ventana angosta y
 * vertical, esquinas en punta (RectangleShape), ancho compacto sin
 * espacio de sobra — pero para la extrusión 3D real (ver
 * [Basico3DFloatingWindow]), que antes vivía como pestaña suelta en
 * EditImageToolsHeader. Por ahora tiene una sola opción ("Básico");
 * a futuro se le pueden sumar más sin tocar el resto de este
 * composable (mismo criterio de lista de ítems que ya usan los otros
 * dos menús).
 */
@Composable
internal fun EditImage3DMenu(
    // `null` = ningún ítem se pinta como activo — mismo criterio que
    // [EditImageColorMenu]: el llamador (EditorScreen) solo pasa 0
    // cuando el usuario de verdad tocó "Básico" acá adentro Y la pestaña
    // activa sigue siendo la 1 (ver `editImage3DChosen` en EditorScreen).
    // Con una sola opción no hace falta el índice de categoría que sí
    // necesita EditImageEffectsMenu.
    visible: Boolean,
    selected: Int?,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val items = remember {
        listOf(
            // A PEDIDO DEL USUARIO: "Básico" y no "Basic 3D" — el "3D"
            // ya está implícito en el texto de arriba que abre este
            // menú, repetirlo acá adentro era redundante y además hacía
            // que la etiqueta más larga se recortara ("Bas...") en vez
            // de mostrarse completa.
            EditImage3DMenuItem("Básico", 0) { tint -> Menu3DBasicCubeIcon(tint) }
        )
    }
    AnimatedDropdownPopup(visible = visible, onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .wrapContentWidth()
                .shadow(elevation = 10.dp, shape = RectangleShape),
            color = SurfaceTintedElevated,
            shape = RectangleShape,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
        ) {
            Column(
                modifier = Modifier
                    .width(IntrinsicSize.Min)
                    .padding(vertical = 4.dp)
            ) {
                items.forEachIndexed { position, item ->
                    val isActive = selected == item.categoryIndex
                    val tint = if (isActive) BrandPurpleLight else Color.White.copy(alpha = 0.9f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(item.categoryIndex)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        item.icon(tint)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            item.label,
                            color = tint,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (position != items.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.08f))
                        )
                    }
                }
            }
        }
    }
}

/** Un ítem de [EditImage3DMenu]: su etiqueta, su índice REAL dentro de
 * `selectedTab` de LayerColorEditPanel (0 = Recolor, 1 = 3D — se
 * preserva tal cual para no tocar el "when" que ya rutea cada pestaña a
 * su panel), y su ícono propio. */
private class EditImage3DMenuItem(
    val label: String,
    val categoryIndex: Int,
    val icon: @Composable (Color) -> Unit
)

/**
 * Ícono de "Básico" en [EditImage3DMenu]: un cubo isométrico con sus
 * 3 caras visibles pintadas a distinta opacidad — misma "luz" ficticia
 * arriba-a-la-derecha que un cubo 3D real proyectaría — para que el
 * glifo se lea como volumen y no como un rombo plano. Trazado a mano
 * con Path/DrawScope, mismo criterio que el resto de los glifos de
 * estos menús (ver [ColorMenuRecolorIcon] arriba, o
 * [EffectMenuOutlineIcon]/etc. más abajo): nítido en cualquier
 * densidad, sin depender de un drawable extra.
 */
@Composable
internal fun Menu3DBasicCubeIcon(tint: Color, iconSize: Dp = 16.dp) {
    Canvas(modifier = Modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val top = Offset(w * 0.5f, h * 0.04f)
        val left = Offset(w * 0.08f, h * 0.30f)
        val right = Offset(w * 0.92f, h * 0.30f)
        val center = Offset(w * 0.5f, h * 0.54f)
        val bottomLeft = Offset(w * 0.08f, h * 0.72f)
        val bottomRight = Offset(w * 0.92f, h * 0.72f)
        val bottom = Offset(w * 0.5f, h * 0.96f)

        // Cara superior (rombo) — la más iluminada.
        val topFace = Path().apply {
            moveTo(top.x, top.y)
            lineTo(right.x, right.y)
            lineTo(center.x, center.y)
            lineTo(left.x, left.y)
            close()
        }
        // Cara izquierda — sombreada.
        val leftFace = Path().apply {
            moveTo(left.x, left.y)
            lineTo(center.x, center.y)
            lineTo(bottom.x, bottom.y)
            lineTo(bottomLeft.x, bottomLeft.y)
            close()
        }
        // Cara derecha — tono intermedio.
        val rightFace = Path().apply {
            moveTo(center.x, center.y)
            lineTo(right.x, right.y)
            lineTo(bottomRight.x, bottomRight.y)
            lineTo(bottom.x, bottom.y)
            close()
        }
        drawPath(leftFace, color = tint.copy(alpha = 0.45f))
        drawPath(rightFace, color = tint.copy(alpha = 0.70f))
        drawPath(topFace, color = tint)
    }
}

/**
 * Íconos de [EditImageEffectsMenu] — uno POR CATEGORÍA, no un ícono
 * genérico repetido cinco veces. Dibujados a mano con Canvas/DrawScope,
 * mismo criterio que el resto de los glifos de la app (ver
 * [ShadowModuleIcon]/[ReflectionModuleIcon] en EditorBottomBar.kt, o
 * [drawCheckGlyph]/[drawDeleteGlyph] más arriba en este mismo archivo):
 * nítidos en cualquier densidad, sin depender de un drawable extra.
 * "Sombra" y "Reflejo" repiten EXACTAMENTE el mismo lenguaje visual que
 * ya usan [ShadowModuleIcon]/[ReflectionModuleIcon] del cajón Módulos, para
 * que el mismo concepto se vea igual en toda la app.
 */
@Composable
internal fun EffectMenuOutlineIcon(tint: Color, iconSize: Dp = 16.dp) {
    // "Contorno": un TRAZO (stroke) alrededor de una forma, sin relleno
    // — el borde ES el efecto.
    Canvas(modifier = Modifier.size(iconSize)) {
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width * 0.16f, size.height * 0.16f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.68f, size.height * 0.68f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.14f, size.width * 0.14f),
            style = Stroke(width = size.minDimension * 0.16f)
        )
    }
}

@Composable
internal fun EffectMenuGlowIcon(tint: Color, iconSize: Dp = 16.dp) {
    // "Resplandor": núcleo sólido rodeado de anillos concéntricos que se
    // desvanecen hacia afuera — el halo de luz ES el efecto.
    Canvas(modifier = Modifier.size(iconSize)) {
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        drawCircle(color = tint.copy(alpha = 0.18f), radius = size.minDimension * 0.5f, center = center)
        drawCircle(color = tint.copy(alpha = 0.34f), radius = size.minDimension * 0.34f, center = center)
        drawCircle(color = tint, radius = size.minDimension * 0.18f, center = center)
    }
}

@Composable
internal fun EffectMenuShadowIcon(tint: Color, iconSize: Dp = 16.dp) {
    // "Sombra" — mismo glifo que ShadowModuleIcon en EditorBottomBar.kt:
    // objeto + su sombra proyectada, difusa, debajo.
    Canvas(modifier = Modifier.size(iconSize)) {
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width * 0.28f, 0f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.44f, size.height * 0.5f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.08f, size.width * 0.08f)
        )
        drawOval(
            color = tint.copy(alpha = 0.35f),
            topLeft = Offset(size.width * 0.08f, size.height * 0.74f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.84f, size.height * 0.20f)
        )
    }
}

@Composable
internal fun EffectMenuReflectionIcon(tint: Color, iconSize: Dp = 16.dp) {
    // "Reflejo" — mismo glifo que ReflectionModuleIcon en
    // EditorBottomBar.kt: forma arriba, línea de espejo, y su reflejo
    // invertido y atenuado debajo.
    Canvas(modifier = Modifier.size(iconSize)) {
        val topPath = Path().apply {
            moveTo(size.width * 0.5f, size.height * 0.05f)
            lineTo(size.width * 0.85f, size.height * 0.46f)
            lineTo(size.width * 0.15f, size.height * 0.46f)
            close()
        }
        drawPath(topPath, color = tint)
        drawLine(
            color = tint.copy(alpha = 0.5f),
            start = Offset(0f, size.height * 0.52f),
            end = Offset(size.width, size.height * 0.52f),
            strokeWidth = size.minDimension * 0.06f
        )
        val reflectionPath = Path().apply {
            moveTo(size.width * 0.5f, size.height * 0.95f)
            lineTo(size.width * 0.85f, size.height * 0.58f)
            lineTo(size.width * 0.15f, size.height * 0.58f)
            close()
        }
        drawPath(reflectionPath, color = tint.copy(alpha = 0.35f))
    }
}

@Composable
internal fun EffectMenuDistortionIcon(tint: Color, iconSize: Dp = 16.dp) {
    // "Distorsión": una línea ondulada (la malla ya deformada) sobre una
    // línea recta y tenue (la malla original, de referencia) — la
    // diferencia entre las dos ES el efecto.
    Canvas(modifier = Modifier.size(iconSize)) {
        val wavePath = Path().apply {
            moveTo(0f, size.height * 0.36f)
            cubicTo(
                size.width * 0.25f, size.height * 0.06f,
                size.width * 0.25f, size.height * 0.62f,
                size.width * 0.5f, size.height * 0.36f
            )
            cubicTo(
                size.width * 0.75f, size.height * 0.10f,
                size.width * 0.75f, size.height * 0.62f,
                size.width, size.height * 0.36f
            )
        }
        drawPath(wavePath, color = tint, style = Stroke(width = size.minDimension * 0.13f))
        drawLine(
            color = tint.copy(alpha = 0.35f),
            start = Offset(0f, size.height * 0.80f),
            end = Offset(size.width, size.height * 0.80f),
            strokeWidth = size.minDimension * 0.10f
        )
    }
}
