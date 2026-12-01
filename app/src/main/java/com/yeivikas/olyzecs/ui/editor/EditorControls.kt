package com.yeivikas.olyzecs.ui

import com.yeivikas.olyzecs.engine.audio.label
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import com.yeivikas.olyzecs.ui.theme.BrandPurpleLight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import com.yeivikas.olyzecs.R
import kotlin.math.sin

// ============================================================================
//  EditorControls.kt — Controles del editor: filas de opciones y sliders con botones de paso
// ============================================================================
//  ORIGEN: movido TAL CUAL desde `EditorScreen.kt` (Fase 3 del plan de ingeniería; ADR-022). Sin cambios de lógica.
//  Visibilidad: ReorderScopeOptionRow, RestoreOptionRow pasan de `private` a `internal` (se usan entre archivos del
//      paquete).
//  El paquete SIGUE siendo `com.yeivikas.olyzecs.ui` (la carpeta `editor/` es solo organización).
// ============================================================================

/**
 * Una fila de la mini-ventana "Restablecer": un ícono SVG que representa la
 * opción, pegado al nombre, y — pegado justo al lado, sin empujarlo al
 * borde derecho — un icono "i" pequeño. Un separador fino cierra la fila
 * (salvo la última, `showDivider = false`). Tocar el nombre aplica esa
 * opción puntual (`onSelect`) y cierra la ventana (`onDismiss`); tocar el
 * icono "i" expande/colapsa la descripción de ESTA fila (`isInfoExpanded` /
 * `onToggleInfo`), sin cerrar ni aplicar nada.
 *
 * CORREGIDO DE RAÍZ (v4): las dos versiones anteriores calculaban a mano,
 * en píxeles, dónde debía aparecer la descripción como un elemento
 * flotante aparte (primero con `onGloballyPositioned` sobre el ícono,
 * después sobre la fila) — y las dos veces terminó mal ubicada, corrida
 * hacia la fila de arriba, de forma consistente y reproducible. En vez de
 * seguir con cálculos manuales de coordenadas entre distintos
 * composables (frágil, difícil de verificar sin un dispositivo real), la
 * descripción ahora se dibuja DENTRO de esta misma fila cuando
 * `isInfoExpanded` es true — empujando las filas de abajo, como un
 * acordeón — así es estructuralmente imposible que aparezca en el lugar
 * equivocado: no hay ninguna coordenada que calcular, la descripción
 * directamente ES parte del layout de esta fila.
 */
@Composable
internal fun RestoreOptionRow(
    label: String,
    description: String,
    // Recurso drawable (uno de los `ic_*.xml` propios de la app), no un
    // `ImageVector` de Material Icons: ya nos quemamos una vez asumiendo
    // que "material-icons-core" trae el catálogo COMPLETO en estilo
    // Filled — no es así, solo trae un subconjunto reducido incluso ahí
    // (`Icons.Filled.RestartAlt` no existía y rompió el build de GitHub
    // Actions). Un ícono SVG propio del proyecto es 100% seguro: no
    // depende de qué versión de qué catálogo externo esté disponible. Sin
    // `@DrawableRes` a propósito — es solo una anotación de lint, no hace
    // falta para compilar, y evita agregar un import de
    // `androidx.annotation` que tampoco puedo verificar desde acá.
    icon: Int,
    showDivider: Boolean = true,
    isInfoExpanded: Boolean,
    onToggleInfo: () -> Unit,
    onDismiss: () -> Unit,
    onSelect: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    onSelect()
                    onDismiss()
                }
                .padding(vertical = 6.dp)
        ) {
            Icon(
                painter = painterResource(id = icon),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = Color.White.copy(alpha = 0.75f)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = onToggleInfo,
                modifier = Modifier.size(20.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = "Qué hace \"$label\"",
                    modifier = Modifier.size(14.dp),
                    tint = if (isInfoExpanded) {
                        BrandPurpleLight
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
        // La descripción, cuando está expandida: una franja angosta y
        // horizontal — no una tarjeta aparte — con su propio fondo sutil
        // para distinguirla del resto de la fila, pegada justo debajo del
        // nombre + ícono que la abrió. `AnimatedVisibility` la hace
        // aparecer/desaparecer con una transición suave en vez de un salto
        // brusco, sin agregar espacio muerto cuando está colapsada (altura
        // 0 real, no solo invisible).
        AnimatedVisibility(visible = isInfoExpanded) {
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            )
        }
    }
    if (showDivider) {
        HorizontalDivider()
    }
}

/**
 * Fila de opción para la mini-ventana "Reordenar" (Solo/Todos) — mismo
 * patrón visual que [RestoreOptionRow] (fila plana de ancho completo +
 * divisor fino), pero sin el ícono "i" de info/descripción expandible,
 * que ahí no aplica: "Solo" y "Todos" son autoexplicativos por su propio
 * nombre + ícono, no necesitan una descripción aparte.
 */
@Composable
internal fun ReorderScopeOptionRow(
    label: String,
    icon: Int,
    showDivider: Boolean = true,
    // Resalta la fila cuando representa un toggle "armado" (ver
    // "Restablecer" en la mini-ventana Reordenar) — mismo criterio de
    // acento activo/inactivo (BrandPurpleLight) que el resto de la app,
    // para que quede claro que el modo sigue prendido hasta elegir
    // Solo/Todos o tocarla de nuevo.
    isActive: Boolean = false,
    onSelect: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(vertical = 6.dp)
    ) {
        Icon(
            painter = painterResource(id = icon),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (isActive) BrandPurpleLight else Color.White.copy(alpha = 0.75f)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (isActive) BrandPurpleLight else Color.White
        )
    }
    if (showDivider) {
        HorizontalDivider()
    }
}


/**
 * Slider reutilizable con etiqueta y valor formateado arriba. `valueLabel`
 * permite mostrar el valor con un formato distinto al decimal por defecto
 * (p. ej. como mm:ss para duraciones, en los paneles de Audio y Export).
 *
 * Componente ÚNICO y compartido por TODAS las opciones de efectos de la
 * app (Básicos, Contorno, Resplandor, Presets, Sombra, Sombra relleno,
 * etc. en cada capa, más Recolor/3D/Cámara/Audio/Export) — más de 100
 * instancias en total. Por eso las 3 formas de ajuste que se agregaron acá
 * (arrastrar el carril, tocar (-)/(+) de precisión, o escribir el número a
 * mano) aparecen automáticamente en cada slide de cada opción de efecto
 * existente sin tener que tocar cada panel uno por uno.
 */
@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    valueLabel: (Float) -> String = { "%.2f".format(it) },
    // Paso que avanzan los botones de precisión (-)/(+) en cada extremo
    // del carril con cada toque. null = automático (1% del rango total),
    // que da un paso razonable tanto para rangos chicos (0f..1f -> 0.01)
    // como grandes (-180f..180f -> 3.6) sin que cada uno de los +100
    // llamados existentes tenga que declarar el suyo a mano.
    step: Float? = null,
    // A PEDIDO DEL USUARIO — BUG REAL corregido acá: el campo de edición
    // manual (tocar el número para escribirlo a mano) comparaba lo
    // tipeado contra `range` en la unidad CRUDA interna (p. ej. 0f..1f
    // para casi todo lo que se ve como "%"), pero `valueLabel` le muestra
    // al usuario ese mismo valor YA multiplicado por 100 ("83%"). Como el
    // clamp-en-vivo (ver `onValueChange` del campo, más abajo) se fijaba
    // en el 0..1 crudo, apenas el usuario tipeaba un segundo dígito
    // (p. ej. "8" después del "3" de "83") el número ya superaba 1 y el
    // campo se autocorregía a "1" de una — daba la sensación de que "solo
    // dejaba poner el 1". `displayScale` es el factor que convierte la
    // unidad cruda a la unidad que el usuario ve y tipea (100 para los
    // controles en "%", 1 por defecto para los que van en su propia
    // unidad como grados). El campo de edición, su límite mínimo/máximo y
    // el clamp-en-vivo ahora trabajan TODOS en esa escala visible — nunca
    // en la cruda — para que el máximo que se puede escribir a mano sea
    // siempre el mismo que ve el usuario en la etiqueta de arriba.
    displayScale: Float = 1f,
    onValueChange: (Float) -> Unit
) {
    val resolvedStep = remember(step, range) {
        step ?: (((range.endInclusive - range.start) / 100f).let { if (it > 0f) it else 0.01f })
    }
    // Rango en la escala VISIBLE (la que el usuario tipea a mano) —
    // p. ej. 0f..1f interno con displayScale=100f pasa a ser 0f..100f
    // acá, que es lo que corresponde comparar contra lo que el usuario
    // escribe.
    val displayRange = remember(range, displayScale) {
        (range.start * displayScale)..(range.endInclusive * displayScale)
    }
    var isEditingValue by remember { mutableStateOf(false) }
    var editingText by remember { mutableStateOf("") }
    val editFocusRequester = remember { FocusRequester() }
    // BUG REAL corregido acá — el que se venía arrastrando hace rato: sin
    // este flag, `onFocusChanged` (más abajo) confundía el aviso INICIAL
    // de "todavía no tengo foco" (que Compose dispara solo con que el
    // campo aparezca en pantalla, antes de que `requestFocus()` llegue a
    // correr) con un "perdí el foco real" — y cerraba el campo al toque,
    // en el mismo frame en que se abría. Con este flag solo se considera
    // "perdió el foco" (y recién ahí se aplica el valor y se cierra) la
    // transición DESPUÉS de haber tenido el foco de verdad; el primer
    // aviso (sin foco todavía) se ignora.
    var hasGainedFocus by remember { mutableStateOf(false) }

    fun commitEditingValue() {
        // Lo tipeado está en escala VISIBLE (displayScale) — hay que
        // volver a la escala cruda interna (dividiendo por displayScale)
        // antes de recortarlo a `range` y mandarlo a `onValueChange`.
        editingText.trim().replace(",", ".").toFloatOrNull()?.let { parsedDisplay ->
            onValueChange((parsedDisplay / displayScale).coerceIn(range))
        }
        isEditingValue = false
        hasGainedFocus = false
    }

    // BUG REAL corregido acá: esta Column no tenía `fillMaxWidth()`, así
    // que en cualquier panel donde el ancho no viniera ya forzado por un
    // padre con weight/fill (como pasa en el panel "Recolor", cuyo
    // contenedor usa CenterHorizontally sin fillMaxWidth explícito) el
    // Slider caía a su ancho mínimo de "wrap content" — se veía cortado
    // a la mitad o menos, en vez de ocupar todo el panel como antes.
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        // --- Título + valor. Tocar acá (tercera forma de ajustar, además
        // de arrastrar el carril y los botones (-)/(+)) abre un campo para
        // escribir el número exacto y aplicarlo de una — en vez de tener
        // que calibrarlo a mano arrastrando.
        if (isEditingValue) {
            // A PEDIDO DEL USUARIO — antes acá solo se avisaba CON TEXTO
            // ("Se ajustará a X") que lo escrito iba a recortarse recién al
            // tocar "aplicar", pero el recuadro seguía mostrando el número
            // crudo (p. ej. "1007" en un control de -180..180) hasta ese
            // momento. Ahora el recuadro se autocorrige en el momento: en
            // cuanto lo tipeado supera el máximo (o baja del mínimo) de ESE
            // control puntual, el propio campo pasa a mostrar el valor
            // límite numérico de una — no hace falta tocar "aplicar" para
            // verlo. `willClamp` ya no puede dispararse en este punto
            // (editingText siempre queda dentro de rango apenas se escribe
            // algo fuera de límite), así que el borde del campo se deja
            // siempre en el violeta normal.
            val fieldBorderColor = BrandPurpleLight
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("$label: ", style = MaterialTheme.typography.labelSmall)
                OutlinedTextField(
                    value = editingText,
                    // BUG REAL corregido acá — el que reportó el usuario
                    // ahora ("054364" en vez de "0.54364"): el campo
                    // aceptaba CUALQUIER texto sin filtrar (`{ editingText
                    // = it }` a secas) y encima usaba KeyboardType.Number,
                    // que en Android es "solo dígitos" — ni siquiera
                    // declara soporte de punto decimal a nivel de
                    // InputType, así que por más que el teclado dibuje una
                    // tecla ".", esa pulsación se descarta silenciosamente
                    // antes de llegar al campo. El usuario apretaba
                    // "0", ".", "5", "4"... y el punto simplemente
                    // desaparecía sin ningún aviso, dejando "054364" — un
                    // número sin sentido que a fin de cuentas se hubiera
                    // aplicado igual (recortado al rango) sin que nadie
                    // notara el error hasta ver el resultado final.
                    // Corregido en dos frentes, no solo el síntoma:
                    // 1) KeyboardType.Decimal en vez de Number — SÍ
                    //    declara soporte de separador decimal.
                    // 2) Un filtro propio acá, que no confía en que el
                    //    teclado del sistema haga lo correcto: solo deja
                    //    pasar dígitos, un signo "-" al principio y un
                    //    único separador decimal (coma o punto, ambos se
                    //    normalizan a punto) — cualquier otra tecla queda
                    //    afuera al instante, sin esperar a que el usuario
                    //    intente aplicar un valor roto.
                    onValueChange = { newText ->
                        val sanitized = buildString {
                            var seenDecimalSeparator = false
                            newText.forEachIndexed { index, c ->
                                when {
                                    c.isDigit() -> append(c)
                                    c == '-' && index == 0 -> append(c)
                                    (c == '.' || c == ',') && !seenDecimalSeparator -> {
                                        append('.')
                                        seenDecimalSeparator = true
                                    }
                                }
                            }
                        }
                        // A PEDIDO DEL USUARIO — acá es donde se corrige lo
                        // que pidió: apenas lo tipeado se pasa del máximo
                        // (o del mínimo) numérico de ESTE control puntual,
                        // el recuadro deja de mostrar el número crudo y
                        // pasa a mostrar directamente el valor límite, ya
                        // recortado. La comparación es contra
                        // `displayRange` (la escala VISIBLE, la misma que
                        // el usuario ve en la etiqueta de arriba — 0-100
                        // para los controles en "%", el rango tal cual
                        // para el resto) — NO contra `range` crudo. Ese
                        // era justo el bug reportado: en un control
                        // 0f..1f interno mostrado como "%", escribir "83"
                        // se comparaba contra el 1 crudo y se autocorregía
                        // al toque a "1", sin dejar poner un segundo
                        // dígito. Los valores DENTRO de rango se dejan tal
                        // cual los tipeó el usuario, sin tocarlos — así
                        // puede seguir editando/borrando dígitos con
                        // libertad mientras no se pase del límite visible.
                        val parsedDisplay = sanitized.toFloatOrNull()
                        editingText = if (parsedDisplay != null &&
                            (parsedDisplay < displayRange.start || parsedDisplay > displayRange.endInclusive)
                        ) {
                            formatEditableNumber(parsedDisplay.coerceIn(displayRange))
                        } else {
                            sanitized
                        }
                    },
                    singleLine = true,
                    // BUG REAL corregido acá (turno anterior) — el que
                    // reportó el usuario ("no se ven los números nada"):
                    // el campo no fijaba ningún color propio, así que
                    // dependía 100% de los valores por defecto de
                    // Material3 para OutlinedTextField — y en este tema
                    // oscuro a medida (OlyzeTheme en Theme.kt, con su
                    // propio darkColorScheme) esos valores por defecto no
                    // estaban dando contraste real contra el fondo: el
                    // texto quedaba ahí, pero prácticamente invisible.
                    // Ahora el color del texto, el cursor y los bordes se
                    // fijan a mano, sin depender de ninguna resolución
                    // automática de tema.
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = BrandPurpleLight,
                        // A PEDIDO DEL USUARIO: antes el borde siempre era
                        // del mismo violeta, aplicaras lo que aplicaras —
                        // escribir un número fuera del rango del slider
                        // (ej. "999" en un control de 0-100) no se veía
                        // distinto de escribir un valor válido, aunque
                        // `commitEditingValue()` lo fuera a recortar en
                        // silencio al aplicar. Ahora el borde se pone
                        // ámbar mientras el número escrito se vaya a
                        // ajustar — antes incluso de tocar "aplicar" — así
                        // nunca es una sorpresa lo que terminó guardado.
                        focusedBorderColor = fieldBorderColor,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    ),
                    // Decimal (no Number): Number en Android es
                    // "solo dígitos enteros", sin soporte de separador
                    // decimal a nivel de InputType — con eso, cualquier
                    // slider que necesite decimales (Difuminar, Contorno,
                    // Saturación, Zoom, etc. — la enorme mayoría) era
                    // imposible de escribir bien a mano. Decimal SÍ
                    // declara ese soporte.
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { commitEditingValue() }),
                    modifier = Modifier
                        // BUG REAL corregido acá — el que el usuario venía
                        // reportando como "los números se ven a la mitad":
                        // este campo tenía un `.height(44.dp)` FIJO y
                        // rígido. OutlinedTextField de Material3 necesita
                        // cierto alto mínimo real (su padding vertical
                        // interno + el alto de línea del texto) para
                        // dibujar el contenido completo — al forzarlo a un
                        // alto fijo más chico de lo que necesita, Compose
                        // no "achica" el texto para que quepa: RECORTA lo
                        // que sobra, literal, en píxeles. Por eso se veían
                        // los números cortados por arriba, siempre en la
                        // misma zona — no era un tema de color ni de
                        // fuente, era directamente contenido recortado por
                        // un contenedor demasiado bajo.
                        //
                        // `.heightIn(min = ...)` en vez de `.height(...)`:
                        // le da un piso, pero deja que el campo crezca
                        // hasta lo que en verdad necesite — nunca vuelve a
                        // poder ser más chico que el contenido que tiene
                        // que mostrar.
                        .heightIn(min = 52.dp)
                        .width(100.dp)
                        .focusRequester(editFocusRequester)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) {
                                hasGainedFocus = true
                            } else if (hasGainedFocus) {
                                // Recién acá es una pérdida de foco REAL
                                // (tocó afuera, cambió de panel, etc.) —
                                // no el aviso inicial de "todavía sin
                                // foco" que llega antes de requestFocus().
                                commitEditingValue()
                            }
                        }
                )
                // --- Botón "±" para rangos con valores negativos (Pan,
                // Rotación, Tilt, Dolly zoom, Exposición, Temperatura,
                // Tinte, Distorsión de lente, etc.): el teclado numérico
                // del sistema (KeyboardType.Decimal, ver arriba) NO trae
                // tecla de signo menos en la mayoría de los dispositivos
                // Android — sin esto, sería imposible escribir un valor
                // negativo a mano en esos sliders. Invierte el signo del
                // texto ya escrito, sin importar en qué parte del campo
                // esté el cursor.
                if (displayRange.start < 0f) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "±",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable {
                                editingText = if (editingText.startsWith("-")) {
                                    editingText.removePrefix("-")
                                } else if (editingText.isNotEmpty()) {
                                    "-$editingText"
                                } else {
                                    editingText
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                // A PEDIDO DEL USUARIO — este par de botones era el que
                // faltaba: antes solo había "aplicar", sin ninguna forma
                // de arrepentirse una vez abierto el campo salvo tocar
                // afuera (que además de por sí YA aplica, por el
                // `onFocusChanged` de arriba) — no había un "no, dejá todo
                // como estaba" explícito. "Cancelar" descarta `editingText`
                // sin tocar el valor real de la capa para nada (no llama
                // a `onValueChange` ni a `commitEditingValue`, solo cierra
                // el campo).
                // A PEDIDO DEL USUARIO — "cancelar" ahora lleva su × igual
                // que "aplicar" lleva su ✓, para que ambas acciones se
                // distingan de un vistazo por el símbolo y no solo por el
                // color/texto.
                Text(
                    "cancelar ✕",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.clickable {
                        isEditingValue = false
                        hasGainedFocus = false
                    }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    "aplicar ✓",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandPurpleLight,
                    modifier = Modifier.clickable { commitEditingValue() }
                )
            }
            // A PEDIDO DEL USUARIO — el aviso de texto que antes vivía acá
            // ("Se ajustará a X (límite del control)") queda de más: ya no
            // hace falta avisar DESPUÉS de tipear que el valor se va a
            // recortar, porque ahora (ver `onValueChange` del campo, más
            // arriba) el propio recuadro se autocorrige al límite numérico
            // de ESTE control en el momento en que se escribe algo fuera
            // de rango — el usuario ya lo ve ahí, sin un mensaje aparte.
            LaunchedEffect(Unit) { editFocusRequester.requestFocus() }
        } else {
            Text(
                "$label: ${valueLabel(value)}",
                style = MaterialTheme.typography.labelSmall,
                // BUG REAL corregido acá: tenía `clickable` ANTES de
                // `padding` invertido — `.padding(...).clickable(...)`
                // deja el padding POR FUERA del área clickeable en
                // Compose (el orden de modificadores importa: el que
                // está a la izquierda envuelve al de la derecha). Con ese
                // orden, el padding solo agregaba espacio visual — no
                // tocable — alrededor de un texto angosto tipo "Nitidez:
                // 0%", así que casi ningún toque real (que cae al lado
                // del texto, no pixel-perfecto sobre él) llegaba a
                // disparar el `clickable`. `clickable` PRIMERO en la
                // cadena hace que envuelva el padding + el texto, o sea
                // que el área tocable real incluye ese margen.
                modifier = Modifier
                    .clickable(enabled = enabled) {
                        // En escala visible (displayScale), no en la cruda —
                        // así lo que aparece al abrir el campo es el mismo
                        // número que el usuario ya está viendo en la etiqueta
                        // (p. ej. "83", no "0.83").
                        editingText = formatEditableNumber(value * displayScale)
                        isEditingValue = true
                    }
                    .padding(vertical = 4.dp, horizontal = 2.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            SliderStepButton(
                iconRes = R.drawable.ic_remove,
                contentDescription = "Disminuir $label",
                enabled = enabled && value > range.start,
                onClick = { onValueChange((value - resolvedStep).coerceIn(range)) }
            )
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
                enabled = enabled,
                modifier = Modifier.weight(1f)
            )
            SliderStepButton(
                iconRes = R.drawable.ic_add,
                contentDescription = "Aumentar $label",
                enabled = enabled && value < range.endInclusive,
                onClick = { onValueChange((value + resolvedStep).coerceIn(range)) }
            )
        }
    }
}

/**
 * Botón chico (-)/(+) en cada punta del carril de [LabeledSlider], para
 * quien prefiera precisión tocando en vez de arrastrar el slide. Círculo
 * translúcido a 28dp (por encima del mínimo de toque cómodo) — no usa
 * [IconButton] de Material3 para no heredar su padding/tamaño por defecto,
 * que en una fila junto al Slider quedaba desbalanceado.
 *
 * Con AUTO-REPETICIÓN al mantener apretado — mismo mecanismo que
 * [GridStepperButton]: el primer toque aplica un paso al instante, y si
 * el dedo se queda apretando más de ~380ms arranca a repetir a velocidad
 * tope constante (45ms entre pasos, sin rampa) hasta soltar. Antes este
 * botón solo usaba `clickable` normal, que dispara un solo paso por toque
 * sin importar cuánto tiempo se mantuviera apretado — mantenerlo NO
 * avanzaba corrido, había que tocar uno por uno.
 */
@Composable
private fun SliderStepButton(
    iconRes: Int,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    // Referencia siempre-actualizada a onClick — el gesto de auto-repeat
    // vive en un pointerInput de vida larga (keyed por `enabled`, no por
    // `onClick`, para que cada paso que dispara onClick() y cambia el
    // valor no reinicie el gesto a mitad de un apretón sostenido).
    val latestOnClick = rememberUpdatedState(onClick)
    var isPressed by remember { mutableStateOf(false) }
    val backgroundAlpha = when {
        !enabled -> 0.03f
        isPressed -> 0.16f
        else -> 0.08f
    }
    Box(
        modifier = Modifier
            .size(28.dp)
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
                                // BUG REAL corregido acá: antes esta pausa
                                // arrancaba en 380ms y se achicaba de a
                                // poco (x0.72 cada vuelta) hasta un piso de
                                // 45ms — son ~7 repeticiones y más de 1s
                                // hasta llegar a velocidad tope, así que
                                // sostener el botón se sentía como si
                                // "fuera tomando impulso" (un lag/rampa),
                                // en vez de repetir liviano de una. Ahora
                                // la única pausa larga es la PRIMERA (para
                                // que un toque simple y rápido dispare UN
                                // solo paso y no una ráfaga) — apenas esa
                                // pausa vence y arranca a repetir, salta
                                // directo al piso de velocidad y se queda
                                // ahí constante, sin rampa intermedia.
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
            tint = Color.White.copy(alpha = if (enabled) 0.9f else 0.35f),
            modifier = Modifier.size(14.dp)
        )
    }
}
