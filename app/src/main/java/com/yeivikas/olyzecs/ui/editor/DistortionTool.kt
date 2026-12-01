package com.yeivikas.olyzecs.ui

import android.graphics.Bitmap
import com.yeivikas.olyzecs.engine.audio.label
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.yeivikas.olyzecs.R
import com.yeivikas.olyzecs.engine.scene.Layer
import com.yeivikas.olyzecs.viewmodel.EditorViewModel
import com.yeivikas.olyzecs.engine.distortion.DistortionBrush
import com.yeivikas.olyzecs.engine.distortion.DistortionField
import com.yeivikas.olyzecs.engine.distortion.DistortionFreezeMask
import com.yeivikas.olyzecs.engine.distortion.DistortionToolType
import com.yeivikas.olyzecs.engine.distortion.distortionBrushRadiusUv
import com.yeivikas.olyzecs.engine.distortion.StretchAxis
import com.yeivikas.olyzecs.ui.effects.EffectSourceLoader
import com.yeivikas.olyzecs.ui.effects.EffectSources
import com.yeivikas.olyzecs.ui.effects.effectsDisplayDecodeLimit
import com.yeivikas.olyzecs.ui.effects.logEffectDecodeFailure
import com.yeivikas.olyzecs.ui.effects.rememberProgressiveRenderScheduler
import com.yeivikas.olyzecs.ui.editview.EditViewFit
import com.yeivikas.olyzecs.data.ImageDecoding
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.geometry.Offset
import kotlin.math.roundToInt
import kotlin.math.sin

// ============================================================================
//  DistortionTool.kt — Herramienta Distortion: panel, selector de herramienta y controles
// ============================================================================
//  ORIGEN: movido TAL CUAL desde `EditorScreen.kt` (Fase 3 del plan de ingeniería; ADR-022). Sin cambios de lógica.
//  El paquete SIGUE siendo `com.yeivikas.olyzecs.ui` (la carpeta `editor/` es solo organización).
// ============================================================================

/** Cuántos pasos de "deshacer por trazo" guarda como máximo [DistortionPanel] — de sobra para una sesión de edición real sin dejar crecer la memoria sin límite. */
private const val DISTORTION_MAX_UNDO_STEPS = 40

/**
 * Un botón del selector de herramientas de [DistortionPanel] — ícono +
 * etiqueta corta, resaltado si es la herramienta activa. Mismo look que
 * el resto de chips seleccionables de la app (borde + fondo tenue
 * cuando está activo).
 */
@Composable
private fun DistortionToolChip(
    iconRes: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
            .border(
                width = 1.dp,
                color = if (selected) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = if (selected) Color.White else Color.White.copy(alpha = 0.55f),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.55f),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
            lineHeight = 11.sp
        )
    }
}

/**
 * Última categoría de la pestaña "Efectos" del modo "Editando imagen"
 * (ver el mapa de índices de categorías de `EffectsPanel`, y [EditImageToolsHeader]
 * para las 3 pestañas de nivel superior): las 9 herramientas de
 * deformación de malla (Liquify) — ver `engine.distortion.*` para el
 * motor real detrás de cada una.
 *
 * A diferencia del resto de las categorías de "Efectos" (que ajustan la
 * imagen con sliders), acá la edición ocurre pintando directo sobre el
 * lienzo con el dedo — el gesto de UN dedo sobre el canvas principal se
 * redirige hacia acá vía [DistortionGestureBridge] mientras esta
 * categoría está activa (ver el bloque `distortionBridge.active` en el
 * `pointerInput` del canvas, en `EditorScreen`). Cada trazo:
 *  1. Al bajar el dedo ([DistortionGestureBridge.onStrokeStart]), guarda
 *     un snapshot de la malla actual en [undoStack] — "deshacer" restaura
 *     ese snapshot completo, así que cada pasada de dedo es UN paso de
 *     undo, no cada muestra individual.
 *  2. Mientras se arrastra ([onStrokeMove]), cada muestra llama a
 *     `DistortionField.applyStroke` sobre la malla en memoria y dispara
 *     una vista previa en vivo sobre un bitmap CHICO (liviano, sin lag),
 *     con throttle de ~60ms — mismo criterio que ya usa
 *     [Extrude3DPanel]/`LayerColorEditPanel` para no bloquear el hilo de
 *     gestos con trabajo pesado en cada evento.
 *  3. Al soltar el dedo ([onStrokeEnd]), se agenda un recálculo sobre el
 *     bitmap COMPLETO (alta resolución) con 500ms de debounce y se
 *     persiste como archivo nuevo — mismo mecanismo de guardado
 *     no-destructivo que el resto de "Efectos"/Recolor/3D
 *     (`EditorViewModel.previewLayerRecolor`/`commitLayerRecolor`,
 *     genéricos, reusados tal cual).
 *
 * "Restablecer todo" vuelve la malla a la identidad (imagen intacta) y
 * limpia el historial de deshacer/rehacer — no sale de la categoría,
 * solo descarta el trabajo de deformación hecho hasta ahora en esta
 * sesión.
 */
@Composable
internal fun DistortionPanel(
    layer: Layer,
    context: android.content.Context,
    viewModel: EditorViewModel,
    distortionBridge: DistortionGestureBridge,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()

    var liveBitmap by remember(layer.id) { mutableStateOf<Bitmap?>(null) }
    val sources = remember(layer.id) { EffectSources<Bitmap>() }

    // La malla vive en un `mutableStateOf` propio (no `mutableStateMapOf`
    // ni nada por el estilo: es un único objeto mutado en memoria y
    // reasignado por referencia cada vez que cambia, para que Compose
    // detecte la recomposición) — arranca en identidad (imagen intacta)
    // y se reconstruye entera solo si cambia de capa o de imagen base.
    var field by remember(layer.id) { mutableStateOf<DistortionField?>(null) }
    val freezeMask = remember(layer.id) { DistortionFreezeMask() }
    var freezeMaskVersion by remember(layer.id) { mutableStateOf(0) } // fuerza recomposición del overlay al pintar la máscara

    val undoStack = remember(layer.id) { mutableStateListOf<DistortionField>() }
    val redoStack = remember(layer.id) { mutableStateListOf<DistortionField>() }
    var canUndo by remember(layer.id) { mutableStateOf(false) }
    var canRedo by remember(layer.id) { mutableStateOf(false) }
    var hasAnyEdit by remember(layer.id) { mutableStateOf(false) }

    var selectedTool by remember(layer.id) { mutableStateOf(DistortionToolType.WARP) }
    var brushRadiusPercent by remember(layer.id) { mutableStateOf(18f) } // % del lado más corto de la imagen
    var brushHardness by remember(layer.id) { mutableStateOf(0.4f) }
    var brushIntensity by remember(layer.id) { mutableStateOf(0.6f) }
    var twirlClockwise by remember(layer.id) { mutableStateOf(true) }
    var stretchAxis by remember(layer.id) { mutableStateOf(StretchAxis.HORIZONTAL) }
    var bulgeOutward by remember(layer.id) { mutableStateOf(true) }
    var stretchOutward by remember(layer.id) { mutableStateOf(true) }
    var freezeModeActive by remember(layer.id) { mutableStateOf(false) }
    var freezeEraseMode by remember(layer.id) { mutableStateOf(false) }

    // Antes/después: mantener presionado el botón muestra la imagen SIN
    // deformar (la que había al entrar a la pestaña, o la ya guardada de
    // trazos anteriores confirmados) — ver el `Box` con `pointerInput` de
    // más abajo, junto al botón "Comparar".
    var showingBeforeCompare by remember(layer.id) { mutableStateOf(false) }

    // Estado del trazo en curso (vive fuera de los callbacks del bridge
    // para que `onStrokeMove` sepa cuál fue la muestra anterior).
    var strokeActive by remember(layer.id) { mutableStateOf(false) }
    var strokePrevU by remember(layer.id) { mutableStateOf<Float?>(null) }
    var strokePrevV by remember(layer.id) { mutableStateOf<Float?>(null) }
    var strokeAnchorU by remember(layer.id) { mutableStateOf<Float?>(null) }
    var strokeAnchorV by remember(layer.id) { mutableStateOf<Float?>(null) }


    val imageAspect = remember(layer.id, layer.widthPx, layer.heightPx) {
        if (layer.widthPx > 0 && layer.heightPx > 0) layer.widthPx.toFloat() / layer.heightPx.toFloat() else 1f
    }

    // Radio de pincel en UV normalizado por el LADO MÁS CORTO — ver
    // `DistortionBrush.radiusUv`. `brushRadiusPercent` es 0..100 tal
    // como lo ve el usuario en el slider. La conversión real (que
    // corrige por orientación de la imagen) vive en
    // `distortionBrushRadiusUv` (engine/distortion/DistortionModels.kt)
    // para poder testearla con JUnit — antes este cálculo se hacía acá
    // mismo sin ese ajuste, y el pincel quedaba hasta el doble de
    // grande de lo pedido en fotos apaisadas (aspect > 1).
    fun currentRadiusUv(): Float = distortionBrushRadiusUv(brushRadiusPercent, imageAspect)

    fun currentBrush(): DistortionBrush = DistortionBrush(
        tool = selectedTool,
        radiusUv = currentRadiusUv(),
        feather = brushHardness,
        intensity = brushIntensity,
        twirlClockwise = twirlClockwise,
        stretchAxis = stretchAxis,
        bulgeOutward = bulgeOutward,
        stretchOutward = stretchOutward,
        anchorU = strokeAnchorU,
        anchorV = strokeAnchorV
    )

    // Mismo criterio que Extrude3DPanel (ver su comentario grande): la
    // imagen base se decodifica UNA vez al entrar al panel para esta
    // capa (siempre la que estaba guardada al abrir), y la malla se
    // aplica siempre sobre esa MISMA base durante toda la sesión, sin
    // importar cuántas veces `sourceUri` cambie por los commits de
    // fondo (si no, cada commit re-decodificaría "la imagen ya
    // deformada" como si fuera la base, encadenando deformación sobre
    // deformación).
    LaunchedEffect(layer.id) {
        val small = withContext(Dispatchers.IO) {
            ImageDecoding.decodeSampledFromUri(context.contentResolver, layer.sourceUri, maxDimension = 640)
        }
        liveBitmap = small
        sources.publishQuick(small)
        field = DistortionField.identity(imageAspect)
        undoStack.clear()
        redoStack.clear()
        canUndo = false
        canRedo = false
        hasAnyEdit = false
        freezeMask.clear()
        freezeMaskVersion = 0
        // Resolución completa para el commit final (lo que se GUARDA de
        // verdad en la capa) — solo `liveBitmap` de arriba se achica, y
        // solo para que arrastrar el slider se sienta fluido en tiempo
        // real. Un límite acá capaba para siempre la calidad de la capa
        // apenas se aplicaba esta herramienta.
        EffectSourceLoader.loadRemaining(
            sources = sources,
            displayDecodeLimit = { context.effectsDisplayDecodeLimit(EditViewFit.FILL_FRACTION) },
            onDecodeFailure = ::logEffectDecodeFailure,
            decode = { maxDimension ->
                withContext(Dispatchers.IO) {
                    ImageDecoding.decodeSampledFromUri(context.contentResolver, layer.sourceUri, maxDimension = maxDimension)
                }
            }
        )
    }

    // Vista previa progresiva y guardado de ESTA ventana (ver [ProgressiveRenderScheduler]): arrastre sobre la copia
    // chica, reposo sobre la de pantalla y guardado SOLO desde la imagen completa.
    val scheduler = rememberProgressiveRenderScheduler(
        sources = sources,
        persistScope = viewModel.viewModelScope,
        render = { source, _ ->
            // Sin campo de distorsión aún no hay nada que mostrar ni guardar (igual que antes: `field ?: return`).
            val currentField = field
            if (currentField == null) null
            else viewModel.renderDistortion(source, currentField.snapshot(), source.width, source.height)
        },
        onPreview = { viewModel.previewLayerRecolor(layer.id, it) },
        onFinal = { viewModel.commitLayerRecolor(layer.id, it, source = "distortion") }
    )


    fun beginStroke(uv: Offset) {
        val currentField = field ?: return
        undoStack.add(currentField.snapshot())
        if (undoStack.size > DISTORTION_MAX_UNDO_STEPS) undoStack.removeAt(0)
        redoStack.clear()
        canUndo = true
        canRedo = false
        strokeActive = true
        strokePrevU = null
        strokePrevV = null
        strokeAnchorU = uv.x
        strokeAnchorV = uv.y

        if (freezeModeActive) {
            if (freezeEraseMode) {
                freezeMask.erase(uv.x, uv.y, currentRadiusUv(), brushHardness, imageAspect)
            } else {
                freezeMask.paint(uv.x, uv.y, currentRadiusUv(), brushHardness, imageAspect)
            }
            freezeMaskVersion++
            // Pintar la máscara no toca la malla — se cierra el "trazo"
            // recién abierto en undoStack sin haberlo usado, para no
            // dejar un paso de deshacer vacío que no cambia nada visual.
            undoStack.removeAt(undoStack.size - 1)
            canUndo = undoStack.isNotEmpty()
            return
        }

        currentField.applyStroke(
            currentBrush(), uv.x, uv.y, null, null, imageAspect,
            if (freezeMask.isEmpty()) null else freezeMask
        )
        strokePrevU = uv.x
        strokePrevV = uv.y
        hasAnyEdit = true
        scheduler.schedulePreview()
    }

    fun continueStroke(uv: Offset) {
        if (!strokeActive) return
        if (freezeModeActive) {
            if (freezeEraseMode) {
                freezeMask.erase(uv.x, uv.y, currentRadiusUv(), brushHardness, imageAspect)
            } else {
                freezeMask.paint(uv.x, uv.y, currentRadiusUv(), brushHardness, imageAspect)
            }
            freezeMaskVersion++
            return
        }
        val currentField = field ?: return
        currentField.applyStroke(
            currentBrush(), uv.x, uv.y, strokePrevU, strokePrevV, imageAspect,
            if (freezeMask.isEmpty()) null else freezeMask
        )
        strokePrevU = uv.x
        strokePrevV = uv.y
        scheduler.schedulePreview()
    }

    fun endStroke() {
        if (!strokeActive) return
        strokeActive = false
        strokePrevU = null
        strokePrevV = null
        strokeAnchorU = null
        strokeAnchorV = null
        if (!freezeModeActive) scheduler.scheduleCommit()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = field ?: return
        redoStack.add(current.snapshot())
        if (redoStack.size > DISTORTION_MAX_UNDO_STEPS) redoStack.removeAt(0)
        val restored = undoStack.removeAt(undoStack.size - 1)
        field = restored
        canUndo = undoStack.isNotEmpty()
        canRedo = true
        hasAnyEdit = !restored.isIdentity() || freezeMask.isEmpty().not()
        scheduler.schedulePreview()
        scheduler.scheduleCommit()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = field ?: return
        undoStack.add(current.snapshot())
        val restored = redoStack.removeAt(redoStack.size - 1)
        field = restored
        canUndo = true
        canRedo = redoStack.isNotEmpty()
        hasAnyEdit = true
        scheduler.schedulePreview()
        scheduler.scheduleCommit()
    }

    fun resetAll() {
        field = DistortionField.identity(imageAspect)
        undoStack.clear()
        redoStack.clear()
        canUndo = false
        canRedo = false
        hasAnyEdit = false
        freezeMask.clear()
        freezeMaskVersion++
        scheduler.schedulePreview()
        scheduler.scheduleCommit()
    }

    // Registro en el puente hacia el gesto del canvas (ver
    // [DistortionGestureBridge]) — mismo criterio que Extrude3DPanel:
    // mientras esta pestaña está en pantalla para esta capa, el canvas
    // de arriba deja de dibujar el marco/manijas normales con 1 dedo y
    // en cambio manda acá las muestras del trazo en UV.
    DisposableEffect(layer.id) {
        distortionBridge.active = true
        distortionBridge.onStrokeStart = { uv -> beginStroke(uv) }
        distortionBridge.onStrokeMove = { uv -> continueStroke(uv) }
        distortionBridge.onStrokeEnd = { endStroke() }
        // A PEDIDO DEL USUARIO: la barra superior (↩/↪) pasa a ser el
        // único control de deshacer/rehacer en pantalla — mientras esta
        // categoría esté activa, invoca DIRECTO a las funciones locales
        // `undo()`/`redo()` de acá arriba (dueñas reales del historial
        // de trazos), en vez de duplicar los botones abajo del panel
        // (ver el bloque eliminado, más abajo, donde antes vivían
        // `DistortionIconActionButton` "Deshacer"/"Rehacer").
        distortionBridge.onUndo = { undo() }
        distortionBridge.onRedo = { redo() }
        distortionBridge.canUndo = canUndo
        distortionBridge.canRedo = canRedo
        // Mismo criterio que onUndo/onRedo de arriba — ver el comentario
        // grande en `onResetRequested`, dentro de [DistortionGestureBridge].
        distortionBridge.onResetRequested = { resetAll() }
        // Publica la máscara para que el overlay del canvas principal
        // (ver el bloque `distortionBridge.freezeModeActive` en
        // EditorScreen) pueda pintarla — ver comentario grande en
        // [DistortionGestureBridge] sobre por qué es referencia +
        // contador de versión en vez de un valor inmutable.
        distortionBridge.freezeMask = freezeMask
        distortionBridge.freezeMaskVersion = freezeMaskVersion
        distortionBridge.freezeModeActive = freezeModeActive
        onDispose {
            distortionBridge.active = false
            distortionBridge.onStrokeStart = null
            distortionBridge.onStrokeMove = null
            distortionBridge.onStrokeEnd = null
            distortionBridge.onUndo = null
            distortionBridge.onRedo = null
            distortionBridge.canUndo = false
            distortionBridge.canRedo = false
            distortionBridge.onResetRequested = null
            distortionBridge.freezeMask = null
            distortionBridge.freezeModeActive = false
        }
    }
    // El `DisposableEffect` de arriba solo corre al entrar/salir de la
    // pestaña (key = layer.id) — estos dos `LaunchedEffect` mantienen el
    // bridge sincronizado en cada cambio posterior de `freezeMaskVersion`
    // (cada trazo de pintar/borrar máscara) y de `freezeModeActive`
    // (prender/apagar el switch "Congelar zona").
    LaunchedEffect(freezeMaskVersion) {
        distortionBridge.freezeMaskVersion = freezeMaskVersion
    }
    LaunchedEffect(freezeModeActive) {
        distortionBridge.freezeModeActive = freezeModeActive
    }
    // Mismo criterio: cada trazo cambia `canUndo`/`canRedo` (ver
    // `beginStroke`/`undo`/`redo`/`resetAll` arriba) y hay que
    // reflejarlo en el bridge para que el botón de la barra superior se
    // habilite/deshabilite en el momento correcto, no recién la próxima
    // vez que se entra/sale de esta categoría.
    LaunchedEffect(canUndo) {
        distortionBridge.canUndo = canUndo
    }
    LaunchedEffect(canRedo) {
        distortionBridge.canRedo = canRedo
    }

    // "Comparar antes/después": mantener presionado fuerza la vista
    // previa de vuelta a la imagen SIN deformar (identidad), soltar
    // vuelve a mostrar el estado actual de la malla.
    fun applyCompareState(showBefore: Boolean) {
        showingBeforeCompare = showBefore
        val small = liveBitmap ?: return
        if (showBefore) {
            coroutineScope.launch {
                val identity = DistortionField.identity(imageAspect)
                val rendered = viewModel.renderDistortion(small, identity, small.width, small.height)
                viewModel.previewLayerRecolor(layer.id, rendered)
            }
        } else {
            scheduler.schedulePreview()
        }
    }

    Column(modifier = modifier) {
        // BUG REAL corregido acá — mismo caso que [ColorBasicoFloatingWindow]/
        // [Basico3DFloatingWindow]/[EffectsPanel] (ver el comentario
        // grande en [ColorBasicoFloatingWindow] para el detalle
        // completo): los chips de herramienta, los toggles y los
        // sliders de acá abajo no dibujan el bitmap ni dependen de él —
        // `imageAspect` (usado para el pincel y para inicializar la
        // malla de distorsión) sale de `layer.widthPx`/`layer.heightPx`,
        // metadata de la capa disponible de una, nunca del bitmap
        // decodificado. Las únicas llamadas que sí usan `liveBitmap`/
        // `fullBitmap` (`scheduleLivePreview`/`scheduleCommit`/
        // `applyCompareState`, todas arriba) ya vuelven temprano si
        // todavía es null — así que sacar el `isLoading` de acá no deja
        // ningún camino sin proteger, solo evita el salto de tamaño en
        // dos pasos que se veía al abrir esta pestaña.
        // CORREGIDO en esta misma revisión, al pasar a vivir dentro de
        // [DistortionFloatingWindow]: este `Column` traía su PROPIO
        // `.weight(1f)` + `.verticalScroll(...)` porque, cuando esto se
        // montaba directo adentro de la ventana compartida de "Efecto"
        // (`EffectsPanel`, ver el comentario grande unas líneas más
        // arriba sobre por qué "Distorsión" era la ÚNICA que no compartía
        // el mismo molde), necesitaba resolver su propio scroll — el
        // contenedor de esa ventana compartida NO envolvía a Distorsión
        // en scroll (ver el `if/else` que existía ahí, ahora eliminado).
        // [FloatingToolWindow] es distinto: SIEMPRE envuelve su `content`
        // en su propio `.verticalScroll(...)` (ver su firma) — anidar
        // OTRO scroll (con `.weight(1f)` encima, que además necesita un
        // padre de altura acotada para tener sentido, y un contenedor con
        // scroll vertical le da altura NO acotada) es exactamente el bug
        // que el comentario original de esta función advertía evitar, solo
        // que en la dirección opuesta. `DistortionPanel` ya no se monta en
        // ningún otro lugar del proyecto (búsqueda hecha antes de este
        // cambio) — así que sacarle el scroll propio acá es seguro: ahora
        // depende enteramente del scroll de [FloatingToolWindow], igual
        // que ya hace cada categoría hoja de Contorno/Resplandor/Sombra/
        // Reflejo.
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                "Herramienta",
                color = Color.White.copy(alpha = 0.55f),
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DistortionToolChip(R.drawable.ic_distort_warp, "Cepillo", selectedTool == DistortionToolType.WARP) {
                    selectedTool = DistortionToolType.WARP; freezeModeActive = false
                }
                DistortionToolChip(R.drawable.ic_distort_sphere, "Esferizar", selectedTool == DistortionToolType.SPHERE) {
                    selectedTool = DistortionToolType.SPHERE; freezeModeActive = false
                }
                DistortionToolChip(R.drawable.ic_rotate, "Giro", selectedTool == DistortionToolType.TWIRL) {
                    selectedTool = DistortionToolType.TWIRL; freezeModeActive = false
                }
                DistortionToolChip(R.drawable.ic_distort_bulge, "Protuberancia", selectedTool == DistortionToolType.BULGE_PINCH) {
                    selectedTool = DistortionToolType.BULGE_PINCH; freezeModeActive = false
                }
                DistortionToolChip(R.drawable.ic_distort_splash, "Chapoteo", selectedTool == DistortionToolType.CIRCLE_SPLASH) {
                    selectedTool = DistortionToolType.CIRCLE_SPLASH; freezeModeActive = false
                }
                DistortionToolChip(R.drawable.ic_distort_anchor, "Tramo", selectedTool == DistortionToolType.STRETCH_ANCHOR) {
                    selectedTool = DistortionToolType.STRETCH_ANCHOR; freezeModeActive = false
                }
                DistortionToolChip(
                    if (stretchAxis == StretchAxis.HORIZONTAL) R.drawable.ic_resize_width else R.drawable.ic_resize_height,
                    "Estiramiento",
                    selectedTool == DistortionToolType.STRETCH_AXIS
                ) {
                    if (selectedTool == DistortionToolType.STRETCH_AXIS) {
                        // Tocar de nuevo la misma herramienta alterna el eje —
                        // evita necesitar un control aparte solo para elegir
                        // horizontal/vertical.
                        stretchAxis = if (stretchAxis == StretchAxis.HORIZONTAL) StretchAxis.VERTICAL else StretchAxis.HORIZONTAL
                    } else {
                        selectedTool = DistortionToolType.STRETCH_AXIS
                    }
                    freezeModeActive = false
                }
                DistortionToolChip(R.drawable.ic_distort_mirror, "Espejo", selectedTool == DistortionToolType.MIRROR) {
                    selectedTool = DistortionToolType.MIRROR; freezeModeActive = false
                }
                DistortionToolChip(R.drawable.ic_restore_all, "Reconstruir", selectedTool == DistortionToolType.RECONSTRUCT) {
                    selectedTool = DistortionToolType.RECONSTRUCT; freezeModeActive = false
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // --- Ajustes específicos de la herramienta activa (giro,
            // protuberancia/pellizco, estiramiento): un toggle chico de
            // dos estados, mismo patrón visual en los tres casos.
            when (selectedTool) {
                DistortionToolType.TWIRL -> {
                    DistortionDirectionToggle(
                        leftLabel = "Antihorario",
                        rightLabel = "Horario",
                        rightSelected = twirlClockwise,
                        onSelectRight = { twirlClockwise = it }
                    )
                }
                DistortionToolType.SPHERE, DistortionToolType.BULGE_PINCH -> {
                    DistortionDirectionToggle(
                        leftLabel = "Pellizco (adentro)",
                        rightLabel = "Protuberancia (afuera)",
                        rightSelected = bulgeOutward,
                        onSelectRight = { bulgeOutward = it }
                    )
                }
                DistortionToolType.STRETCH_AXIS -> {
                    DistortionDirectionToggle(
                        leftLabel = "Afinar",
                        rightLabel = "Alargar",
                        rightSelected = stretchOutward,
                        onSelectRight = { stretchOutward = it }
                    )
                }
                else -> {}
            }

            Spacer(modifier = Modifier.height(6.dp))

            LabeledSlider(
                label = "Tamaño del pincel",
                value = brushRadiusPercent,
                range = 2f..80f,
                valueLabel = { "${it.roundToInt()}%" }
            ) { brushRadiusPercent = it }

            LabeledSlider(
                label = "Dureza del borde",
                value = brushHardness,
                range = 0f..1f,
                valueLabel = { "${(it * 100).roundToInt()}%" },
                displayScale = 100f
            ) { brushHardness = it }

            LabeledSlider(
                label = "Intensidad / presión",
                value = brushIntensity,
                range = 0.02f..1f,
                valueLabel = { "${(it * 100).roundToInt()}%" },
                displayScale = 100f
            ) { brushIntensity = it }

            Spacer(modifier = Modifier.height(6.dp))

            // --- Máscara de "congelar zona" ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock_closed),
                    contentDescription = null,
                    tint = if (freezeModeActive) Color.White else Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "Congelar zona (protege del efecto)",
                    color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = freezeModeActive,
                    onCheckedChange = { freezeModeActive = it }
                )
            }
            if (freezeModeActive) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DistortionSmallActionButton(
                        label = "Pintar",
                        selected = !freezeEraseMode,
                        modifier = Modifier.weight(1f)
                    ) { freezeEraseMode = false }
                    DistortionSmallActionButton(
                        label = "Borrar",
                        selected = freezeEraseMode,
                        modifier = Modifier.weight(1f)
                    ) { freezeEraseMode = true }
                    DistortionSmallActionButton(
                        label = "Limpiar todo",
                        selected = false,
                        modifier = Modifier.weight(1f)
                    ) {
                        freezeMask.clear()
                        freezeMaskVersion++
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // --- Deshacer/Rehacer de Distorsión ELIMINADOS DE ACÁ A
            // PEDIDO DEL USUARIO: quedaban duplicados con el ↩/↪ de la
            // barra superior (ver el header de EditorScreen y
            // [DistortionGestureBridge].onUndo/onRedo/canUndo/canRedo,
            // más arriba en este archivo) — dos pares de flechas de
            // deshacer/rehacer visibles a la vez en la misma pantalla no
            // es un patrón profesional, así que ahora hay un solo
            // control: el de arriba, que mientras esta categoría esté
            // activa deshace/rehace trazos de Distorsión en vez del
            // historial "de proyecto". `undo()`/`redo()` siguen viviendo
            // acá (son las dueñas reales del historial), solo se
            // invocan desde la barra superior en vez de desde un botón
            // propio de este panel.

            // --- Comparar / restablecer todo ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(layer.id) {
                        detectTapGestures(
                            onPress = {
                                applyCompareState(true)
                                tryAwaitRelease()
                                applyCompareState(false)
                            }
                        )
                    },
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = if (showingBeforeCompare) 0.22f else 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (showingBeforeCompare) "Mostrando: original" else "Mantener para comparar",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                    .then(if (hasAnyEdit) Modifier.clickable { resetAll() } else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_restore_all),
                        contentDescription = null,
                        tint = if (hasAnyEdit) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Restablecer todo",
                        color = if (hasAnyEdit) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.3f),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

/** Toggle de dos opciones (izquierda/derecha) reutilizado por Giro/Esferizar-Protuberancia/Estiramiento en [DistortionPanel] — un solo componente, tres usos. */
@Composable
private fun DistortionDirectionToggle(
    leftLabel: String,
    rightLabel: String,
    rightSelected: Boolean,
    onSelectRight: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(9.dp))
    ) {
        listOf(leftLabel to false, rightLabel to true).forEach { (label, isRight) ->
            val active = isRight == rightSelected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (active) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSelectRight(isRight) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (active) Color.White else Color.White.copy(alpha = 0.5f),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

/** Botón chico de acción (Pintar/Borrar/Limpiar todo de la máscara de congelar en [DistortionPanel]). */
@Composable
private fun DistortionSmallActionButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = if (selected) 0.4f else 0.14f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** Botón de Deshacer/Rehacer de [DistortionPanel] — ELIMINADO A PEDIDO
 * DEL USUARIO junto con el `Row` que lo usaba (ver DistortionPanel, más
 * arriba): quedaba duplicado con el ↩/↪ de la barra superior, que ahora
 * cubre este mismo caso vía [DistortionGestureBridge].onUndo/onRedo. Se
 * deja este comentario en vez de borrar el bloque en silencio para que
 * quien busque "Deshacer" acá encuentre por qué ya no está.
 */
