package com.yeivikas.olyzecs.ui

import android.content.Intent
import android.graphics.Bitmap
import com.yeivikas.olyzecs.api.scene.LayerApi
import com.yeivikas.olyzecs.api.camera.CameraApi
import com.yeivikas.olyzecs.api.audio.AudioApi
import com.yeivikas.olyzecs.engine.audio.gridStepMs
import com.yeivikas.olyzecs.engine.audio.label
import com.yeivikas.olyzecs.engine.audio.mergeCandidateAfter
import com.yeivikas.olyzecs.engine.audio.track
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
// NOTA: el proyecto solo trae `material-icons-core` (no `-extended`), y ese
// artefacto solo incluye el set completo de iconos en el estilo "Filled" —
// los otros estilos (Outlined, Rounded, etc.) traen apenas un puñado. Por
// eso el icono de ayuda usa `Icons.Filled.Info`, no `Icons.Outlined.Help`
// (ese no compila sin la dependencia extendida).
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

import com.yeivikas.olyzecs.ui.theme.ChromaKeyGreen
import com.yeivikas.olyzecs.ui.theme.BrandPurpleDeep
import com.yeivikas.olyzecs.ui.theme.BrandPurpleLight
import com.yeivikas.olyzecs.ui.theme.SurfaceTintedElevated
import com.yeivikas.olyzecs.ui.theme.effectiveLayerColorStrong
import com.yeivikas.olyzecs.ui.theme.layerTrackColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import com.yeivikas.olyzecs.R
import com.yeivikas.olyzecs.engine.animation.EasingType
import com.yeivikas.olyzecs.engine.camera.CameraFrame
import com.yeivikas.olyzecs.api.render.RenderApi
import com.yeivikas.olyzecs.api.render.RenderApiImpl
import com.yeivikas.olyzecs.engine.scene.Layer
import com.yeivikas.olyzecs.viewmodel.EditorMessage
import com.yeivikas.olyzecs.viewmodel.EditorViewModel
import com.yeivikas.olyzecs.engine.timeline.TimelineEvent
import android.widget.Toast
import com.yeivikas.olyzecs.engine.distortion.DistortionFreezeMask
import com.yeivikas.olyzecs.ui.editview.EDIT_CHECKER_CELL_DP
import com.yeivikas.olyzecs.ui.editview.EditBackgroundButton
import com.yeivikas.olyzecs.ui.effects.EffectSourceLoader
import com.yeivikas.olyzecs.ui.effects.EffectSources
import com.yeivikas.olyzecs.ui.effects.EffectsPreviewSizing
import com.yeivikas.olyzecs.ui.effects.effectsDisplayDecodeLimit
import com.yeivikas.olyzecs.ui.effects.logEffectDecodeFailure
import com.yeivikas.olyzecs.ui.editview.EditViewFit
import com.yeivikas.olyzecs.ui.editview.EditViewportBackdrop
import com.yeivikas.olyzecs.ui.editview.EditViewSession
import com.yeivikas.olyzecs.ui.editview.rememberEditBackgroundState
import com.yeivikas.olyzecs.ui.editview.toBackdrop
import com.yeivikas.olyzecs.data.ImageDecoding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.hypot
import kotlin.math.atan2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onBackToProjects: () -> Unit,
    onImportClick: () -> Unit,
    onImportBackgroundClick: () -> Unit,
    onReplaceImageClick: (String) -> Unit,
    // Abre el selector de audio; [startMs] es el punto del timeline donde
    // arrancará el clip cargado (cursor, o el punto tocado con "+Clip") y
    // [targetTrackId] el carril que lo recibe (`null` = capa de audio nueva).
    onImportAudioClick: (startMs: Long, targetTrackId: String?) -> Unit,
    /** Abre el selector de archivos para reemplazar el audio de un clip existente (botón de la cabecera de la ventana ampliada). */
    onReplaceAudioSourceClick: (clipId: String) -> Unit = {},
    // Elegir una foto para una casilla de elenco/personajes (0..3) del
    // panel "Información del proyecto" — mismo patrón que
    // onReplaceImageClick, pero con índice de casilla en vez de layerId.
    onPickCastPhotoClick: (Int) -> Unit = {},
    // FASE 4.2-R5 (Parte R5.7 del prompt maestro R5 — "API wiring real"):
    // dependencias explícitas hacia EliNer API para los dominios ya
    // migrados desde acá (ver R5.1/R5.2/R5.3 en
    // docs/fases/FASE_4_2_INTEGRITY_ELINER_BOUNDARY.md). Quedan
    // nullable con default `null` a propósito — NO por indecisión, sino
    // para que ningún llamador existente (tests, previews de Compose,
    // cualquier otro composable que arme un `EditorScreen` sin conocer
    // todavía estas APIs) se rompa por un parámetro nuevo obligatorio.
    // Si vienen `null`, cada call site migrado cae de vuelta al camino
    // directo a `viewModel` que ya existía antes de esta fase — nunca un
    // camino roto o silenciosamente no-op.
    layerApi: LayerApi? = null,
    cameraApi: CameraApi? = null,
    audioApi: AudioApi? = null
) {
    val state by viewModel.uiState.collectAsState()
    // Estado de preparación del audio de cada clip (preparando / reintentando / falló): llega del trabajo de fondo, no de ediciones.
    val audioSourceStates by viewModel.audioSourceStates.collectAsState()
    val context = LocalContext.current
    // Usado únicamente para lanzar las llamadas `suspend` de EliNer API
    // (LayerApi/CameraApi/AudioApi) desde callbacks de Compose que no son
    // `suspend` — mismo patrón estándar de Compose que ya se usa en el
    // resto de este archivo (`rememberCoroutineScope()`), acá centralizado
    // una sola vez arriba de todo porque hace falta desde varios call
    // sites distintos del árbol de este composable.
    val eliNerScope = rememberCoroutineScope()

    // Aviso elegante y puntual cuando la línea de tiempo deja de poder
    // expandirse sola (llegó a las 3 horas) — se dispara UNA vez por cada
    // vez que se entra en ese estado (ver TimelineDurationManager), nunca
    // en bucle mientras el playhead siga pegado al final.
    LaunchedEffect(viewModel) {
        viewModel.timelineEvents.collect { event ->
            when (event) {
                TimelineEvent.MaxDurationReached -> {
                    Toast.makeText(
                        context,
                        "Llegaste a la duración máxima del proyecto (3 horas)",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    // Avisos puntuales del editor: algo que el usuario inició y no se pudo completar no debe fallar en silencio.
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            when (message) {
                is EditorMessage.AudioImportFailed -> Toast.makeText(
                    context,
                    context.getString(R.string.audio_import_failed, message.displayName),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    // Papelera de capas — ver LayerTrashScreen.kt.
    var showLayerTrashDialog by remember { mutableStateOf(false) }
    // Ventana que abre el "+" debajo del master en el timeline — todavía
    // vacía a propósito, es el punto de entrada para agregar pistas nuevas
    // al playlist una vez que se defina qué tipos va a soportar.
    var showAddTrackDialog by remember { mutableStateOf(false) }
    // A PEDIDO EXPLÍCITO DEL USUARIO: los carriles de audio son
    // seleccionables en el timeline (ver AudioTrackRow), igual que una capa
    // — pero el audio NUNCA es un `Layer` (ver el comentario grande en
    // `AudioTrack.trackOrder`), así que su selección no vive en
    // `state.selectedLayerId` sino acá, como un id de UI aparte (`null` =
    // ningún carril), mutuamente excluyente con la selección de capas
    // (seleccionar una capa lo apaga, y viceversa — ver `selectLayerAndSync`
    // y los `viewModel.clearSelection()` de más abajo).
    var selectedAudioTrackId by remember { mutableStateOf<String?>(null) }
    // Clip de audio elegido DENTRO del carril (selección por clip: solo el
    // elegido muestra borde y, con loop, las líneas para estirarlo). Se limpia
    // al tocar la fila o el carril vacío (ver `onSelectAudioTrack`).
    var selectedAudioClipId by remember { mutableStateOf<String?>(null) }
    var layerPendingDelete by remember { mutableStateOf<Layer?>(null) }
    // Mismo patrón exacto que `layerPendingDelete` de arriba, para un
    // carril de audio (guarda su id) — ver el AlertDialog correspondiente
    // más abajo (junto al de `layerPendingDelete`) y el KDoc de
    // `onRemoveAudioRequest` sobre el bug real que esto corrige.
    var audioTrackPendingDelete by remember { mutableStateOf<String?>(null) }
    // Clip de audio (por id) a la espera de confirmar su eliminación desde el menú
    // del clip. Mismo patrón que `layerPendingDelete`/`audioTrackPendingDelete`:
    // el menú solo lo marca y el borrado real ocurre al confirmar en el diálogo.
    var audioClipPendingDelete by remember { mutableStateOf<String?>(null) }
    // Mini-ventana que abre la manija "restablecer" (arriba, centro) del
    // marco de edición: en vez de resetear todo de una — antes no había
    // forma de, por ejemplo, enderezar el ángulo sin perder un ancho
    // estirado a propósito — deja elegir EXACTAMENTE qué se restablece.
    var showRestoreOptionsMenu by remember { mutableStateOf(false) }
    // --- Reordenar manijas del marco de edición (manija nueva "lateral
    // izquierda, medio", ver [HandlePosition]/[LayerHandleRole]) ---
    // `handleOrderGlobal`: orden que usa cualquier capa sin un orden
    // propio guardado (alcance "Todos"). `handleOrderPerLayer`: overrides
    // por-capa (alcance "Solo aquí"), tienen prioridad sobre el global.
    var handleOrderGlobal by remember { mutableStateOf(DEFAULT_HANDLE_ORDER) }
    var handleOrderPerLayer by remember { mutableStateOf<Map<String, Map<HandlePosition, LayerHandleRole>>>(emptyMap()) }
    // Mini-ventana "Solo aquí" / "Todos" que abre la manija de reordenar.
    var showReorderScopeMenu by remember { mutableStateOf(false) }
    // "Armado" por la opción "Restablecer" de esa misma mini-ventana:
    // restablecer el orden a [DEFAULT_HANDLE_ORDER] necesita saber el
    // MISMO alcance que reordenar a mano (¿solo esta capa, o todas?) —
    // así que "Restablecer" no aplica nada por sí sola, solo arma este
    // flag y deja el mensaje de abajo pidiendo elegir "Solo" o "Todos"
    // para completar la acción con ese alcance. Se apaga solo al cerrar
    // la mini-ventana (ver LaunchedEffect más abajo), así nunca queda
    // "pegado" armado si el usuario cierra sin elegir nada.
    var restoringHandleOrder by remember { mutableStateOf(false) }
    LaunchedEffect(showReorderScopeMenu) {
        if (!showReorderScopeMenu) restoringHandleOrder = false
    }
    // Trae a estas variables locales lo que haya quedado guardado en el
    // proyecto (ver [EditorViewModel.handleOrderGlobal]/[handleOrderPerLayer]
    // y [ProjectStorage]) apenas termina de cargar. Antes esto nunca pasaba
    // — `handleOrderGlobal`/`handleOrderPerLayer` de acá arriba arrancaban
    // siempre en su valor por defecto y el guardado en disco (que sí existía
    // del lado de ProjectStorage/EditorViewModel) jamás se leía de vuelta.
    // `handleOrderGlobal.isEmpty()` en el estado guardado significa "nunca
    // se reordenó nada" (ver comentario en ProjectModels.kt), así que en ese
    // caso se deja el default en vez de pisarlo con un mapa vacío.
    LaunchedEffect(state.isLoadingProject) {
        if (!state.isLoadingProject) {
            handleOrderGlobal = if (state.handleOrderGlobal.isEmpty()) {
                DEFAULT_HANDLE_ORDER
            } else {
                decodeHandleOrder(state.handleOrderGlobal)
            }
            handleOrderPerLayer = decodeHandleOrderPerLayer(state.handleOrderPerLayer)
        }
    }
    // Modo reordenar activo: mientras es true, el canvas queda
    // "congelado" (nada de mover/rotar/escalar la capa ni cambiar de
    // selección) y las 7 manijas intercambiables se pueden arrastrar
    // unas sobre otras. `reorderDraftOrder` es el borrador en vivo — no
    // se aplica de verdad (a `handleOrderGlobal`/`handleOrderPerLayer`)
    // hasta tocar el ícono de check.
    var reorderMode by remember { mutableStateOf(false) }
    var reorderScope by remember { mutableStateOf<HandleReorderScope?>(null) }
    var reorderDraftOrder by remember { mutableStateOf<Map<HandlePosition, LayerHandleRole>?>(null) }
    // Mientras se arrastra una manija sobre otra: de qué posición salió
    // y dónde está el dedo ahora mismo, para dibujar una "manija fantasma"
    // que lo sigue (ver Canvas de dibujo, más abajo).
    var reorderDragFromPosition by remember { mutableStateOf<HandlePosition?>(null) }
    var reorderDragOffset by remember { mutableStateOf(Offset.Zero) }
    // A pedido: tocar la × (rol DELETE) mientras el modo reordenar está
    // activo ya NO cancela de una — solo abre este diálogo de
    // confirmación ("¿Cancelar el reordenamiento?" Sí/No). El draft
    // (`reorderDraftOrder`) se mantiene intacto hasta que el usuario
    // confirme; si toca "No"/afuera, sigue reordenando como si nada.
    var showCancelReorderConfirm by remember { mutableStateOf(false) }

    // Orden vigente (ya resuelto: por-capa si existe, si no el global) para una capa dada.
    fun effectiveHandleOrder(layerId: String): Map<HandlePosition, LayerHandleRole> =
        handleOrderPerLayer[layerId] ?: handleOrderGlobal

    // --- Mismo reemplazo de flechas subir/bajar que ya se hizo en el
    // panel de acciones del timeline (TimelineView.kt): acá abajo, en el
    // panel legado "Capas", conviven las MISMAS dos acciones nuevas
    // (renombrar / cambiar color) para que ambos paneles se comporten
    // igual — nada de que un panel tenga las flechas viejas y el otro no. ---
    var layerPendingRename by remember { mutableStateOf<Layer?>(null) }
    // --- Cuentagotas (ver LayerDialogs.kt → LayerColorPickerDialog): el
    // color que se "chupa" vive en lo que dibuja el renderer del preview,
    // así que el pedido/resultado tiene que pasar por acá.
    //
    // FASE 4.3 (RENDER BOUNDARY — "wiring productivo de RenderApi"): antes
    // esta variable era `PixelColorSource?` directo — el `RenderApi` ya
    // existía (contrato + implementación + tests) pero NINGÚN consumidor
    // real lo usaba todavía, el único (este cuentagotas) seguía hablando
    // con `PixelColorSource` sin pasar por él. Ahora `EditorScreen`
    // construye el `RenderApiImpl` real acá mismo, en el momento en que
    // `GLPreview` entrega la instancia de `PixelColorSource` (respaldada
    // por `GLRenderer`, vía `AndroidGLRenderHost` — ver sus KDoc para esa
    // parte del boundary, sin cambios) — es el Composition Root correcto
    // para esto: el único lugar del proyecto donde existe una superficie
    // GL viva para componer un `RenderApi` real (ver KDoc de
    // `EliNerApiImpl.render`, que documenta exactamente este mismo motivo
    // para por qué `EliNerApiImpl` no se compone en un lugar más "alto"
    // como `MainActivity`). La UI sigue sin conocer `GLRenderer`: conoce
    // `RenderApi` (dominio) y, a través de él, `PixelColorSource`
    // (capacidad) — nunca la clase concreta.
    var renderApi by remember { mutableStateOf<RenderApi?>(null) }
    // AUDITORÍA — "flash verde de milisegundos al reabrir un proyecto":
    // `state.isLoadingProject` (ver EditorViewModel) pasa a `false` apenas
    // termina el decode en CPU de las imágenes — NO cuando esas texturas ya
    // están subidas a la GPU y pintadas de verdad en pantalla (eso pasa
    // después, en el hilo de render de GLSurfaceView, y puede tardar uno o
    // varios frames con un fondo pesado). Ocultar el overlay verde de carga
    // apenas `isLoadingProject` se apaga dejaba una ventana corta pero real
    // donde se veía el `glClearColor` verde de "lienzo vacío" (ver
    // `LayerDrawer.ensureInitialized`) porque la textura real todavía no
    // estaba lista. `canvasFullyPainted` recién pasa a `true` con el aviso
    // real del renderer (`onAllVisibleLayersPainted`, ver GLPreview/
    // GLRenderer) — el overlay de carga se mantiene hasta ESE momento, no
    // hasta que el ViewModel termine con su parte.
    var canvasFullyPainted by remember { mutableStateOf(false) }
    // Cada vez que arranca una carga nueva (abrir este proyecto, o volver a
    // "Mis proyectos" y reabrir otro) hay que volver a esperar el primer
    // pintado real — sin este reset, reabrir un proyecto DESPUÉS de ver el
    // primero ya pintado saltaría directo a `true` y el bug reaparecería.
    LaunchedEffect(state.isLoadingProject) {
        if (state.isLoadingProject) canvasFullyPainted = false
    }
    // Qué capa está esperando un color del cuentagotas ahora mismo (null = nadie).
    var eyedropperActiveForLayerId by remember { mutableStateOf<String?>(null) }
    // Resultado listo para que la fila de esa capa lo recoja y reabra su
    // diálogo de color con este color ya cargado. Se limpia apenas la fila
    // lo consume (ver onConsumeEyedropperResult más abajo).
    var eyedropperPickedColor by remember { mutableStateOf<Pair<String, Int>?>(null) }
    // --- Cuentagotas en vivo (arrastrar para previsualizar, ver overlay
    // más abajo): posición actual del dedo sobre el preview (en px de
    // vista, coordenadas locales del Box del canvas) y el color que se
    // está leyendo AHORA MISMO en esa posición, mientras el dedo sigue
    // apoyado — todavía no es el color elegido, solo lo que se ve dentro
    // de la lupa en tiempo real. null = no hay dedo apoyado. ---
    var eyedropperTouchPos by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var eyedropperLiveArgb by remember { mutableStateOf<Int?>(null) }
    var layerPendingColorChange by remember { mutableStateOf<Layer?>(null) }

    // --- Guías inteligentes de alineación (centrado): igual que
    // Figma/Photoshop/CapCut, SIEMPRE activas (no dependen del switch
    // "Snap" de la cuadrícula manual, que es una herramienta aparte —
    // ver [snapTranslateToGrid]) mientras se arrastra o redimensiona
    // una capa. `activeSnapGuideXPx`/`activeSnapGuideYPx` son la
    // posición (en px de pantalla, dentro del Box del canvas) de la
    // línea vertical/horizontal a resaltar AHORA MISMO — null = ese eje
    // no está enganchado en este instante, no se dibuja nada. Se
    // recalculan en cada muestra del gesto (ver [computeAlignmentSnap])
    // y se limpian (= null) al soltar el dedo, para que la línea
    // desaparezca apenas termina el gesto — es un overlay TRANSITORIO,
    // nunca una cuadrícula persistente.
    var activeSnapGuideXPx by remember { mutableStateOf<Float?>(null) }
    var activeSnapGuideYPx by remember { mutableStateOf<Float?>(null) }
    // Igual que arriba pero para la manija de ROTAR: grados (0, 15, 30…)
    // al que está enganchada la rotación ahora mismo, o null si no está
    // cerca de ningún múltiplo de 15°. Alimenta el HUD numérico flotante
    // (ver el Text() junto al resto de HUDs de gesto, más abajo).
    var activeRotationSnapDeg by remember { mutableStateOf<Float?>(null) }

    val selectedLayer = viewModel.currentSelectedLayer()
    val currentFrame = selectedLayer?.let { viewModel.frameAt(it, state.playheadMs) }
    var isFullscreen by remember { mutableStateOf(false) }
    // --- Qué panel de la barra Keyframes/Control/Módulos está abierto ahora
    // mismo (null = ninguno, se ve el timeline normal). Tocar la pestaña ya
    // abierta la cierra; tocar otra distinta cambia a esa. ---
    var expandedBottomSection by remember { mutableStateOf<BottomBarSection?>(null) }
    // La ventana ampliada del audio cubre la barra Módulos/Control/Keyframes mientras está abierta.
    var audioDetailOpen by remember { mutableStateOf(false) }

    // --- Panel de "Información del proyecto" (título, sinopsis, créditos):
    // reemplaza TODA la zona de abajo (regla + capas + barra
    // Keyframes/Control/Módulos), no se superpone parcial como
    // expandedBottomSection — por eso es un booleano aparte y no un cuarto
    // valor de BottomBarSection. Ver el ícono en la barra de arriba
    // (ic_project_info, a la izquierda de la cuadrícula) y ProjectInfoPanel
    // en EditorBottomBar.kt.
    var showProjectInfoPanel by remember { mutableStateOf(false) }

    // --- Preview en vivo del audio de fondo (independiente del pipeline de export).
    // La UI ya no posee el AudioPreviewPlayer ni decide play/pause/seek —
    // solo avisa al ViewModel que uno de estos tres valores cambió; quién
    // reproduce y cómo es responsabilidad del motor (ver
    // EditorViewModel.syncAudioPreview / .updateAudioPreviewVolume).
    // FASE 1 (carril con varios clips, ver AudioClip.kt): antes observaba
    // dos campos sueltos de un único clip (`sourceUri`/`muted`); ahora
    // observa el CARRIL completo — cualquier cambio real (archivo,
    // mute, trim, agregar/quitar un clip) dispara un resync, porque
    // `syncAudioPreview` decide por sí mismo, con el estado más fresco
    // posible, cuál clip está activo bajo el cabezal en este instante
    // (ver `AudioTrack.activeClipAt`).
    LaunchedEffect(state.isPlaying, state.audioTracks) {
        viewModel.syncAudioPreview(context)
    }
    // El volumen sí se aplica en caliente sin reiniciar la reproducción.
    LaunchedEffect(state.audioTracks) {
        viewModel.updateAudioPreviewVolume(context)
    }
    // Atrás del sistema (gesto o botón físico de Android): ver el
    // BackHandler más abajo, movido después de `exitEditMode()` y compañía
    // porque los necesita — Kotlin no permite referenciar en un scope de
    // función local una variable/función declarada más adelante en el
    // mismo cuerpo, ni siquiera desde dentro de un lambda.


    // Parpadeo del ícono de grabar: solo se anima de verdad mientras
    // isCapturing es true (grabando en serio); en los otros dos estados
    // (apagado / armado en rojo fijo) el alpha se queda en 1f.
    val recordBlink by rememberInfiniteTransition(label = "recordBlink").animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(animation = tween(450), repeatMode = RepeatMode.Reverse),
        label = "recordBlinkAlpha"
    )
    // Además del ícono, el FONDO del botón también pulsa en rojo — mucho
    // más notorio que solo el ícono parpadeando, para que sea inconfundible.
    val recordGlow by rememberInfiniteTransition(label = "recordGlow").animateFloat(
        initialValue = 0.15f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(animation = tween(450), repeatMode = RepeatMode.Reverse),
        label = "recordGlowAlpha"
    )

    // Valores del "keyframe en edición" para la capa seleccionada. Al
    // tocar cualquier capa (en el panel de arriba) esto cambia de
    // inmediato: cada capa tiene sus propios valores de cámara Y de look
    // cinematográfico, completamente independientes entre sí.
    //
    // Mientras se está GRABANDO, la key NO incluye el playhead (que
    // avanza solo) para que un gesto en curso no se reinicie a mitad de
    // camino cada 16ms; solo se reinicia al cambiar de capa o al
    // arrancar/parar la grabación. Fuera de grabación, sí se reinicia al
    // mover el playhead manualmente (comportamiento normal de edición).
    // "Ancla" de sincronización con el modelo: se recalcula EXPLÍCITAMENTE
    // solo en los momentos en que los sliders/el gesto SÍ deben "saltar" a
    // leer el keyframe actual — cambiar de capa seleccionada, un undo/redo,
    // o mover el playhead a mano estando FUERA de grabación. Activar o
    // desactivar el modo Grabar NO la toca: así la pose que se dejó
    // ajustada con los sliders (o arrastrando la imagen) antes de grabar
    // se conserva intacta al presionar el botón rojo, en vez de saltar de
    // vuelta al valor del keyframe existente en ese punto — o al neutro,
    // si todavía no había ninguno — que es justo lo que pasaba antes.
    var syncTick by remember { mutableStateOf(0) }

    var translateX by remember { mutableStateOf(currentFrame?.translateX ?: 0f) }
    var translateY by remember { mutableStateOf(currentFrame?.translateY ?: 0f) }
    var scale by remember { mutableStateOf(currentFrame?.scale ?: 1f) }
    var rotation by remember { mutableStateOf(currentFrame?.rotationDeg ?: 0f) }
    var alpha by remember { mutableStateOf(currentFrame?.alpha ?: 1f) }
    var tiltX by remember { mutableStateOf(currentFrame?.tiltXDeg ?: 0f) }
    var tiltY by remember { mutableStateOf(currentFrame?.tiltYDeg ?: 0f) }
    var focusBlur by remember { mutableStateOf(currentFrame?.focusBlur ?: 0f) }
    var dollyZoom by remember { mutableStateOf(currentFrame?.dollyZoom ?: 0f) }
    // Estirado independiente de ancho/alto — manijas "estirar ancho"
    // (lateral derecha) y "estirar alto" (inferior central) del modo
    // "Edición > Imagen". Ver el comentario completo en CameraFrame.kt.
    var scaleX by remember { mutableStateOf(currentFrame?.scaleX ?: 1f) }
    var scaleY by remember { mutableStateOf(currentFrame?.scaleY ?: 1f) }

    // Relee el keyframe real del modelo y lo vuelca a los sliders; también
    // avanza syncTick, que el pointerInput del preview usa para saber
    // cuándo debe "olvidarse" del gesto en curso (mismo criterio, un solo
    // lugar de verdad).
    //
    // [keepEditViewTransform]: dentro del modo edición, posición y escala son de la VISTA (centrada y ajustada
    // al visor), no de la capa; si deshacer/rehacer o mover el playhead las repusieran desde el modelo, la
    // imagen saltaría a su tamaño de proyecto en mitad de la edición. Sin valor por defecto a propósito: cada
    // llamador debe decidirlo explícitamente.
    fun syncSlidersFromModel(keepEditViewTransform: Boolean) {
        val frame = viewModel.currentSelectedLayer()?.let { viewModel.frameAt(it, state.playheadMs) }
        if (!keepEditViewTransform) {
            translateX = frame?.translateX ?: 0f
            translateY = frame?.translateY ?: 0f
            scale = frame?.scale ?: 1f
        }
        rotation = frame?.rotationDeg ?: 0f
        alpha = frame?.alpha ?: 1f
        tiltX = frame?.tiltXDeg ?: 0f
        tiltY = frame?.tiltYDeg ?: 0f
        focusBlur = frame?.focusBlur ?: 0f
        dollyZoom = frame?.dollyZoom ?: 0f
        scaleX = frame?.scaleX ?: 1f
        scaleY = frame?.scaleY ?: 1f
        syncTick++
    }

    // Los dos mini-menús flotantes que cuelgan de las manijas del marco de
    // edición — "Restablecer" (RESTORE) y "Solo aquí" / "Todos"
    // (reordenar) — vivían cada uno con su propio booleano independiente,
    // sin coordinarse entre sí. Resultado: si abrías uno y después tocabas
    // la manija de otro, los dos quedaban abiertos a la vez y se
    // superponían en pantalla (un mini-menú literalmente encima del otro),
    // en vez de comportarse como en cualquier editor serio — donde abrir
    // un menú cierra el que estuviera abierto antes. Esta función central
    // se llama justo antes de abrir cualquiera de los dos, para que como
    // máximo haya uno abierto en todo momento. (La manija "esquina sup.
    // izquierda", antes un mini-menú con la única opción "Editar", ahora
    // es un lápiz que entra directo a modo edición sin ventana intermedia
    // — ver [enterEditModeForSelectedLayer] — así que ya no forma parte de
    // este grupo de mini-menús flotantes.)
    fun closeFloatingLayerMenus() {
        showReorderScopeMenu = false
        showRestoreOptionsMenu = false
    }

    // --- Modo edición dedicado (por-capa) ---
    // Id de la capa que está en "modo edición" aislado: se activa desde el
    // lápiz de la manija "esquina sup. izquierda" del marco de edición
    // (ver [enterEditModeForSelectedLayer], sin ventana intermedia).
    // Mientras esté seteado (no-null) y coincida con la capa seleccionada:
    //  - el GLPreview solo dibuja ESA capa (el resto desaparece del
    //    canvas, ver `getLayers` de GLPreview más abajo).
    //  - esa capa se muestra centrada y ajustada al visor (translateX/Y a
    //    0,0 y `scale` al valor de EditViewFit). Posición y escala originales
    //    quedan en `editViewSession` y se devuelven tal cual al salir; mientras
    //    tanto son valores de la VISTA, nunca de la capa (ver `commitLiveFrame`
    //    y `syncSlidersFromModel(keepEditViewTransform)`).
    //  - aparece el panel inferior de edición (por ahora vacío — "cáscara"
    //    lista para que una futura actualización le agregue los ajustes y
    //    parámetros de edición de imagen profesional pedidos).
    var editModeLayerId by remember { mutableStateOf<String?>(null) }
    // A PEDIDO DEL USUARIO: "Efectos" (antes una pestaña más al lado de
    // "Recolor"/"3D" en EditImageToolsHeader, con su fila de chips
    // Fondo/Color/Contorno/... debajo) ahora se dispara con el texto
    // "Efecto" de ACÁ ARRIBA, al lado del título del proyecto en la barra
    // superior — ver el Row de "Izquierda" del topBar, más abajo. Como ese
    // botón vive en un composable distinto (el topBar) del que consume la
    // categoría elegida (LayerColorEditPanel → EffectsPanel, mucho más
    // abajo en este archivo), el estado tiene que vivir en el ancestro
    // común de los dos — este mismo EditorScreen — en vez de local a
    // cualquiera de las dos puntas, como estaba antes.
    // --- Ventanas de edición de imagen: MULTI-VENTANA ---
    // A PEDIDO DEL USUARIO (arreglo profesional del bug reportado con
    // captura): antes existía un único valor "activo" (`editImageToolsTab`
    // + `editImageColorOption`, ambos de un solo slot) que representaba
    // "qué ventana está abierta ahora" — como solo puede haber UN valor
    // a la vez, abrir una ventana SIEMPRE cerraba cualquier otra que
    // estuviera abierta, aunque el usuario no hubiera tocado su × para
    // cerrarla. Eso es lo que el usuario reportó: "solo permite una sola
    // ventana... y no dos o más".
    //
    // Ahora cada ventana flotante (Recolor, Color Básico, 3D Básico) y el
    // panel de Efectos tienen su PROPIO flag `Boolean`, totalmente
    // independiente de los demás. Abrir una no toca el estado de las
    // otras, así que el usuario puede tener dos, tres o las cuatro
    // abiertas al mismo tiempo — depende solo de cuántas vaya tocando —,
    // cada una se cierra por separado con su propia × sin afectar al
    // resto, y todas conviven arrastrables sobre el canvas (con
    // `initialOffset` escalonado más abajo para que no nazcan tapándose
    // una a otra exactamente en el mismo punto).
    var recolorWindowOpen by remember(editModeLayerId) { mutableStateOf(false) }
    var colorBasicoWindowOpen by remember(editModeLayerId) { mutableStateOf(false) }
    var basico3DWindowOpen by remember(editModeLayerId) { mutableStateOf(false) }
    // A PEDIDO DEL USUARIO: "Contorno" y "Resplandor" ahora tienen cada
    // una su PROPIA ventana flotante, con el mismo criterio que
    // Recolor/Color Básico/3D Básico de acá arriba — independientes
    // entre sí y de la ventana compartida de "Efecto" (que, tras las
    // sucesivas extracciones de Sombra, Reflejo y Distorsión más abajo,
    // ya no cubre NINGUNA categoría de las que este mismo menú ofrece —
    // solo sigue existiendo para Fondo/Color/Presets, inalcanzables desde
    // acá). ACLARACIÓN EXPLÍCITA DEL USUARIO (para no repetir el error de "Recolor"/
    // "Básico" con Color): esto NO saca "Contorno" ni "Resplandor" del
    // menú desplegable "Efecto" de la barra superior — siguen siendo
    // dos ítems de ESE menú (ver EditImageEffectsMenu), tal cual
    // "Recolor"/"Básico" lo son del menú "Color". Lo único que cambia es
    // qué pasa al tocarlos: en vez de compartir la ventana genérica de
    // "Efecto", cada uno dispara la suya propia.
    var contornoWindowOpen by remember(editModeLayerId) { mutableStateOf(false) }
    var resplandorWindowOpen by remember(editModeLayerId) { mutableStateOf(false) }
    // A PEDIDO EXPLÍCITO DEL USUARIO — misma idea que Contorno/Resplandor
    // de arriba, ahora para "Sombra": ventana propia, independiente de la
    // compartida (que, tras la extracción de Reflejo y Distorsión más
    // abajo, ya no cubre ninguna categoría accesible desde este menú). A
    // diferencia de Contorno/Resplandor (una sola categoría hoja cada
    // una), "Sombra" agrupa 3 variantes (Sombra / Sombra relleno / Sombra
    // contacto, ver `sombraSubCategories` en EffectsPanel) — su ventana
    // trae su PROPIO segundo nivel de sub-pestañas adentro (ver
    // [SombraFloatingWindow]), no una sola categoría hoja como las otras
    // dos.
    var sombraWindowOpen by remember(editModeLayerId) { mutableStateOf(false) }
    // Mismo criterio, para "Reflejo" — también agrupa varias variantes
    // (Reflejo / Light wrap / Luz global), así que trae su propio segundo
    // nivel de sub-pestañas adentro, igual que Sombra.
    var reflejoWindowOpen by remember(editModeLayerId) { mutableStateOf(false) }
    // Mismo criterio, para "Distorsión" — a diferencia de las otras
    // cuatro, no agrupa varias variantes de un mismo concepto (sigue
    // siendo UNA sola categoría, con su propio motor de pintura de
    // máscara/gestos), así que su ventana es más simple: solo envuelve
    // [DistortionPanel] tal cual, sin un segundo nivel de sub-pestañas.
    var distortionWindowOpen by remember(editModeLayerId) { mutableStateOf(false) }
    // --- BUG REAL corregido (reportado con captura: "las ventanas de
    // preset se sobreponen... que respete profesionalmente"): antes las
    // tres ventanas flotantes (Recolor / Color Básico / 3D Básico)
    // compartían el mismo `zIndex(20f)` fijo en el Box de más abajo,
    // donde se instancian — así que el orden entre ellas tres dependía
    // solo del orden en que están ESCRITAS en el código, nunca de cuál
    // tocó el usuario último. El popup de "Presets" de cada una (ver
    // [FloatingWindowPresetsControl]) es un `Popup` real de Android —
    // siempre se dibuja por encima de TODO en la Activity, sin importar
    // ningún `zIndex` de Compose — así que tocar "Presets" en una
    // ventana que el usuario consideraba "de atrás" hacía que su popup
    // tapara a una ventana "de adelante": se veía roto.
    //
    // La corrección real: cada ventana tiene ahora su PROPIO `zIndex`
    // (ver `recolorWindowZIndex`/`colorBasicoWindowZIndex`/
    // `basico3DWindowZIndex`, acá abajo) en vez de uno fijo compartido.
    // `floatingWindowZOrderCounter` es el contador global de "quién fue
    // tocada más recientemente" — CUALQUIER toque sobre una ventana (ver
    // `onInteracted` en [FloatingToolWindow]) le asigna el próximo
    // número de este contador, trayéndola al frente de las otras dos.
    // Arranca en 14f (por encima del mayor valor inicial de las DIEZ
    // ventanas, 9f — Recolor/Color Básico/3D Básico/Contorno/Resplandor/
    // Sombra/Reflejo/Distorsión/Zoom X/Reverb, ver más abajo —
    // el margen sobrante se conserva a propósito) para que la PRIMERA
    // vez que el usuario toque cualquiera de ellas, quede garantizado
    // que pasa al frente —
    // sin ese margen, tocar la que ya nació con el valor inicial más alto
    // no cambiaría nada visible la primera vez.
    var floatingWindowZOrderCounter by remember { mutableStateOf(14f) }
    // Valores iniciales escalonados (0f/1f/2f) para preservar el orden
    // de apilado de siempre — Recolor atrás, Color Básico en el medio,
    // 3D Básico adelante — mientras el usuario no interactuó todavía con
    // ninguna. `remember(editModeLayerId)` (igual que los `*WindowOpen`
    // de acá arriba) para que una capa nueva no herede el orden de
    // apilado de la capa anterior.
    var recolorWindowZIndex by remember(editModeLayerId) { mutableStateOf(0f) }
    var colorBasicoWindowZIndex by remember(editModeLayerId) { mutableStateOf(1f) }
    var basico3DWindowZIndex by remember(editModeLayerId) { mutableStateOf(2f) }
    // Mismo criterio que las tres de arriba, para "Contorno" y
    // "Resplandor" — valores iniciales 3f/4f, siguiendo la cadena
    // (0/1/2 ya ocupados), y el contador global de más abajo
    // (`floatingWindowZOrderCounter`) arranca en 5f en vez de 3f para
    // que siga garantizado que el primer toque a CUALQUIERA de las
    // cinco ventanas la traiga al frente.
    var contornoWindowZIndex by remember(editModeLayerId) { mutableStateOf(3f) }
    var resplandorWindowZIndex by remember(editModeLayerId) { mutableStateOf(4f) }
    // Mismo criterio, para "Sombra" — valor inicial 5f, siguiendo la
    // cadena (0/1/2/3/4 ya ocupados).
    var sombraWindowZIndex by remember(editModeLayerId) { mutableStateOf(5f) }
    // Mismo criterio, para "Reflejo" — valor inicial 6f, siguiendo la
    // cadena (0/1/2/3/4/5 ya ocupados).
    var reflejoWindowZIndex by remember(editModeLayerId) { mutableStateOf(6f) }
    // Mismo criterio, para "Distorsión" — valor inicial 7f, siguiendo la
    // cadena (0/1/2/3/4/5/6 ya ocupados).
    var distortionWindowZIndex by remember(editModeLayerId) { mutableStateOf(7f) }
    // --- "Zoom X" (categoría "Cámara" del cajón de Módulos — ver
    // ZoomXWheel.kt/ZoomXFloatingWindow.kt) — MISMO mecanismo de
    // ventana flotante propia que las ocho de arriba, con UNA diferencia
    // deliberada: `remember(selectedLayer?.id)`, no
    // `remember(editModeLayerId)`. Las ocho ventanas de arriba viven
    // DENTRO del modo "Editar" aislado (`enterEditModeForSelectedLayer`,
    // más arriba) — un modo especial que además resetea `translateX`/
    // `translateY` a 0 al entrar. Zoom X se abre directo desde el cajón
    // de Módulos, con solo tener una capa seleccionada (mismo criterio
    // que el joystick de la pestaña "Control", que tampoco exige ese
    // modo) — exigir "Editar" acá sería una talanquera sin sentido, y
    // heredar el reseteo de translate sería un efecto secundario no
    // pedido. Valor inicial de zIndex, 8f, siguiendo la cadena
    // (0..7f ya ocupados por las otras ocho).
    var zoomXWindowOpen by remember(selectedLayer?.id) { mutableStateOf(false) }
    var zoomXWindowZIndex by remember(selectedLayer?.id) { mutableStateOf(8f) }
    // Preferencia del switch "Transición gradual" (ver ZoomXWheel.kt) —
    // por capa, igual que las dos de arriba: cambiar de capa vuelve a
    // "apagado" en vez de arrastrar la preferencia de la capa anterior.
    var zoomXGradualFadeEnabled by remember(selectedLayer?.id) { mutableStateOf(false) }
    // Ventana del Reverb del CARRIL de audio seleccionado (ver ReverbFloatingWindow.kt). A diferencia de las de arriba, su
    // estado va ligado al carril (`selectedAudioTrackId`), no a la capa: cada carril carga sus propios módulos, y cambiar de
    // carril cierra la ventana en vez de mostrar el Reverb de otro. zIndex inicial 9f: sigue la cadena (0..8f ya ocupados).
    var reverbWindowOpen by remember(selectedAudioTrackId) { mutableStateOf(false) }
    var reverbWindowZIndex by remember(selectedAudioTrackId) { mutableStateOf(9f) }
    // BUG REAL corregido (reportado con captura: las ventanas flotantes y
    // sus íconos minimizados "se pierden" al arrastrarlos hacia los
    // costados). Causa raíz real: ningún arrastre — ni el de la ventana
    // abierta (cabecera) ni el del ícono ya minimizado — tenía jamás un
    // límite en el eje X, y en Y solo existía un piso (`coerceAtLeast(0f)`,
    // para no tapar el header) pero ningún techo. `offsetPx` podía crecer
    // o decrecer sin ningún freno hasta quedar fuera del área visible,
    // sin ninguna forma de recuperarlo arrastrando de vuelta porque el
    // dedo del usuario también sale del área arrastrable.
    //
    // La corrección real mide el tamaño VERDADERO del área donde viven
    // las tres ventanas (el Box exterior de más abajo, después del
    // `padding` del Scaffold) con `onSizeChanged`, y ese tamaño real
    // -no un valor adivinado ni el ancho/alto completo de pantalla,
    // que no coincide con esta área cuando el timeline ocupa parte de
    // ella- es lo que [FloatingToolWindow] usa para recortar `offsetPx`
    // en AMBOS ejes, con techo y piso, en cada arrastre (ventana abierta
    // e ícono minimizado) y al asentarse. Ver `floatingWindowAreaSizePx`
    // pasado a cada llamador, más abajo, y su uso dentro de
    // [FloatingToolWindow].
    var floatingWindowAreaSizePx by remember { mutableStateOf(IntSize.Zero) }
    var effectsWindowOpen by remember(editModeLayerId) { mutableStateOf(false) }
    // BUG REAL evitado a propósito antes de que existiera: "Contorno",
    // "Resplandor", "Sombra" y "Reflejo" (ventanas propias, ver más
    // abajo) y esta ventana compartida (que a esta altura ya solo cubre
    // "Distorsión") arman TODAS el mismo
    // `ImageEffectsParams` — un solo paquete con outline+glow+sombra+
    // reflejo+etc. que se renderiza junto sobre la imagen base cada vez
    // que se hace commit (ver `currentParams()`/`applyLivePreviewAndScheduleCommit`
    // dentro de EffectsPanel). Si cada ventana tuviera su PROPIO
    // `EffectsControlsState` (como tenía `EffectsPanel` antes, con
    // `rememberEffectsControlsState(layer.id)` local), cerrar/abrir o
    // usar dos de estas ventanas a la vez haría que el commit de una
    // "pisara" con sus propios valores por defecto (0) los efectos que
    // la OTRA ya tenía aplicados — por ejemplo, tocar el resplandor
    // borraría el contorno ya puesto, sin que el usuario tocara nada de
    // contorno. Por eso el estado se levanta ACÁ, una sola vez por capa,
    // y se pasa por parámetro a las tres (ver `EffectsPanel`/
    // `LayerColorEditPanel`, más abajo, y las nuevas
    // [ContornoFloatingWindow]/[ResplandorFloatingWindow]) en vez de que
    // cada una cree la suya.
    val effectsCtrl = rememberEffectsControlsState(editModeLayerId)
    // A PEDIDO DEL USUARIO — MULTI-VENTANA: mismo motivo que
    // `effectsCtrl` de acá arriba — ver el comentario grande junto a los
    // parámetros `ctrl`/`liveBitmap`/`fullBitmap` en la firma de
    // [EffectsPanel] para el porqué completo. La base "plana" de la capa
    // (antes decodificada por separado dentro de cada `EffectsPanel`) se
    // carga UNA sola vez acá, apenas se entra en modo edición de esta
    // capa — así "Contorno", "Resplandor", "Sombra", "Reflejo" y la
    // ventana compartida de "Distorsión" parten siempre de la MISMA
    // base, sin importar en qué orden el usuario abra cada una.
    // Las tres versiones de la imagen (chica para arrastrar, de pantalla para reposar, completa para guardar) que
    // comparten TODAS las ventanas de efectos de esta sesión. Ver [EffectSources] y [ProgressiveRenderScheduler].
    val effectsSources = remember(editModeLayerId) { EffectSources<Bitmap>() }
    LaunchedEffect(effectsSources) {
        val layerForEffects = selectedLayer
        if (editModeLayerId != null && layerForEffects != null && editModeLayerId == layerForEffects.id) {
            val sourceUri = layerForEffects.sourceUri
            suspend fun decode(maxDimension: Int): Bitmap? = withContext(Dispatchers.IO) {
                ImageDecoding.decodeSampledFromUri(context.contentResolver, sourceUri, maxDimension = maxDimension)
            }
            effectsSources.publishQuick(decode(EffectsPreviewSizing.QUICK_MAX_DIMENSION))
            EffectSourceLoader.loadRemaining(
                sources = effectsSources,
                displayDecodeLimit = { context.effectsDisplayDecodeLimit(EditViewFit.FILL_FRACTION) },
                onDecodeFailure = ::logEffectDecodeFailure,
                decode = { maxDimension -> decode(maxDimension) }
            )
        } else {
            // Sin capa en edición no habrá imagen completa: quien la espere se libera y no guarda nada.
            effectsSources.completeFull(null)
        }
    }
    // `editImageEffectsCategory`: índice de categoría dentro del
    // mapa de índices de categorías (ver EffectsPanel) — antes vivía adentro de
    // EffectsPanel. A PEDIDO DEL USUARIO — MULTI-VENTANA: ahora que
    // "Contorno" (2), "Resplandor" (3), "Sombra" (4) y "Reflejo" (5)
    // tienen cada una su propia ventana (ver `contornoWindowOpen`/
    // `resplandorWindowOpen`/`sombraWindowOpen`/`reflejoWindowOpen`,
    // arriba), esta variable solo respalda la ventana COMPARTIDA — la
    // única categoría "de sliders sobre `ctrl`" que de verdad la sigue
    // usando es "Fondo" (0); "Color" (1) y "Presets" (6) también tienen
    // su rama en el `when` por compatibilidad de índices pero no se
    // ofrecen desde ningún menú (ver el KDoc de [EditImageEffectsMenu]);
    // "Distorsión" (7) usa esta misma variable para SU chequeo
    // (`selectedEffectsTopCategory == 7`, ver más abajo) pero no rutea
    // por el `when` de sliders — tiene su panel propio completo. El
    // `onSelect` de EditImageEffectsMenu (ver el topBar, más abajo)
    // intercepta 2, 3, 4 y 5 ANTES de llegar acá, así que esta variable
    // nunca vuelve a valer ninguno de esos cuatro.
    //
    // Arranca en 0 ("Fondo") — CORREGIDO en esta misma revisión, por
    // SEGUNDA vez: primero estaba en 4 ("Sombra"), se corrigió a 5
    // ("Reflejo") cuando "Sombra" se mudó a su propia ventana, y ahora
    // "Reflejo" TAMBIÉN se mudó — persiguiendo "la próxima categoría
    // disponible" cada vez que se extrae una más es frágil y se rompe de
    // nuevo con la próxima extracción. "Fondo" (0) es la única opción que
    // NUNCA va a dejar de ser válida acá: es una de las tres
    // (Fondo/Color/Presets) que la arquitectura ya declaró que jamás
    // tendrán ventana propia (ver el KDoc de [EditImageEffectsMenu]) — un
    // valor por defecto elegido así no vuelve a quedar obsoleto con cada
    // categoría nueva que se extraiga.
    var editImageEffectsCategory by remember(editModeLayerId) { mutableStateOf(5) }
    // A PEDIDO DEL USUARIO: el menú NO debe abrir con una opción ya
    // pintada como elegida — "Reflejo" es el valor por defecto que se
    // usa para las sliders de abajo mientras el usuario no tocó nada,
    // pero eso es un detalle interno, no algo que el usuario "eligió".
    // Este flag separa las dos cosas: solo se pone en `true` cuando el
    // usuario de verdad toca una opción del menú (ver EditImageEffectsMenu
    // más abajo) — hasta entonces, el menú se dibuja sin ningún ítem
    // resaltado, aunque `editImageEffectsCategory` ya tenga un valor.
    var editImageEffectsCategoryChosen by remember(editModeLayerId) { mutableStateOf(false) }
    // Si el menú desplegable de "Efecto" (ver EditImageEffectsMenu) está
    // abierto ahora mismo.
    var showEditImageEffectsMenu by remember { mutableStateOf(false) }
    // A PEDIDO DEL USUARIO: mismo movimiento que "Efecto" pero para
    // "Recolor" — el texto "Color" acá arriba, al lado de "Efecto", abre
    // EditImageColorMenu (misma ventana angosta vertical) en vez de
    // dejar "Recolor" como pestaña suelta en EditImageToolsHeader. Esa
    // ventana tiene DOS opciones ahora ("Básico" y "Recolor", ver
    // EditImageColorMenu); el diseño sigue dejando lugar para sumar más
    // sin tocar esto de nuevo. Si el menú desplegable de "Color" está
    // abierto ahora mismo.
    var showEditImageColorMenu by remember { mutableStateOf(false) }
    // A PEDIDO DEL USUARIO: mientras la ventana flotante de "Recolor" está
    // en pantalla (ver RecolorFloatingWindow, mucho más abajo en este archivo — la
    // misma condición exacta que se usa para dibujarlo), el canvas verde
    // debe aprovechar TODO el alto disponible — igual que si se hubiera
    // tocado el botón de pantalla completa — para que el personaje se vea
    // más grande, ocupando el ancho real del canvas, en vez de quedar
    // encogido al 46% de alto de siempre con la línea de tiempo ocupando
    // el resto (que en "Recolor" ya no tiene ningún panel abajo que
    // mostrar). Es una condición DERIVADA, no un `mutableStateOf` propio:
    // se recalcula sola en cada recomposición a partir de las mismas
    // variables que ya deciden si RecolorFloatingWindow se dibuja, así que
    // nunca puede desincronizarse de él.
    val recolorFloatingWindowVisible = editModeLayerId != null && selectedLayer != null &&
        editModeLayerId == selectedLayer.id && recolorWindowOpen
    // Mismo criterio que `recolorFloatingWindowVisible` de acá arriba,
    // pero para la OTRA opción de la pestaña "Color" — "Básico"
    // (Nitidez/Saturación/Brillo/Contraste/Tono, ver
    // [ColorBasicoFloatingWindow] más abajo en este archivo). A PEDIDO
    // DEL USUARIO ya NO son mutuamente excluyentes: cada una tiene su
    // propio flag (`recolorWindowOpen` / `colorBasicoWindowOpen`), así
    // que pueden estar las dos dibujadas juntas en pantalla al mismo
    // tiempo si el usuario abrió ambas.
    val colorBasicoFloatingWindowVisible = editModeLayerId != null && selectedLayer != null &&
        editModeLayerId == selectedLayer.id && colorBasicoWindowOpen
    // El botón de pantalla completa (ver más abajo, `onClick = {
    // isFullscreen = !isFullscreen }`) sigue funcionando igual, tocado a
    // mano, en cualquier pestaña — este flag combinado es solo lo que
    // decide el ALTO del canvas y si la línea de tiempo se dibuja, sin
    // pisar el estado real de `isFullscreen` (así que salir de "Recolor"
    // vuelve exactamente al tamaño que tenía antes, sin haber "activado"
    // pantalla completa de verdad).
    //
    // BUG REAL corregido acá — el que reportó el usuario con captura:
    // antes esta condición solo miraba `recolorFloatingWindowVisible` (que
    // exige, además de estar en la pestaña "Color", haber elegido de
    // verdad una opción adentro). Resultado: al
    // entrar en modo edición aislado (check/lápiz de la manija Editar) y
    // quedarse en "Color" SIN elegir nada todavía, o al pasar a "3D"/
    // "Efecto" (que nunca ponen `recolorFloatingWindowVisible` en `true`,
    // ver su definición arriba), el canvas se quedaba SIEMPRE en su alto
    // chico de siempre (`fillMaxHeight(0.46f)`, ver más abajo) — dejando
    // el timeline (pista "Master" + capas) y la barra Keyframes/Control/
    // Módulos ocupando la mitad de abajo de la pantalla, aunque ya no
    // tuvieran ninguna función real ahí (estás editando UNA imagen
    // aislada, no el proyecto entero). En "3D"/"Efecto" con una opción
    // ya elegida ese hueco quedaba disimulado por el panel opaco de
    // `LayerColorEditPanel` (ver el comentario "tapa TODO lo de abajo",
    // más abajo en este archivo) — pero el canvas de arriba seguía sin
    // crecer para aprovechar ese espacio recién liberado. Ahora
    // `editModeLayerId != null` alcanza por sí solo: estar en modo
    // edición aislado (sin importar en qué pestaña, ni si ya se eligió
    // algo adentro) siempre le da al canvas el 100% del alto disponible.
    val canvasFillsScreen = isFullscreen || recolorFloatingWindowVisible || editModeLayerId != null
    // A PEDIDO DEL USUARIO: mismo movimiento, ahora para "3D" — el texto
    // "3D" acá arriba, al lado de "Color", abre EditImage3DMenu (misma
    // ventana angosta vertical) en vez de dejar "3D" como pestaña suelta
    // en EditImageToolsHeader (que ahora queda vacía de pestañas
    // sueltas). Por ahora esa ventana tiene una sola opción ("Básico");
    // mismo criterio que "Color", deja lugar para sumar más sin
    // tocar esto de nuevo. Si el menú desplegable de "3D" está abierto
    // ahora mismo.
    var showEditImage3DMenu by remember { mutableStateOf(false) }
    // `basico3DWindowOpen` ya se declaró más arriba junto con las demás
    // ventanas (`recolorWindowOpen`, `colorBasicoWindowOpen`,
    // `effectsWindowOpen`) — mismo flag independiente, no se resalta
    // como elegido hasta que el usuario de verdad lo toca acá adentro.
    // Posición y escala que la vista de edición toma prestadas de la capa (ver EditViewSession): se devuelven
    // intactas al salir, para que en el canvas la imagen quede con el mismo tamaño y en el mismo sitio y solo se
    // vea la edición ya aplicada.
    var editViewSession by remember { mutableStateOf<EditViewSession?>(null) }
    // Fondo de la vista de edición: preferencia del usuario (tablero, negro, blanco, color del lienzo…). Solo
    // afecta a la vista previa, nunca al lienzo ni a la exportación — ver PreviewBackdrop.
    val editBackgroundState = rememberEditBackgroundState()
    var showEditBackgroundColorPicker by remember { mutableStateOf(false) }
    val editCheckerCellPx = with(LocalDensity.current) { EDIT_CHECKER_CELL_DP.dp.roundToPx() }
    val editBackdrop = remember(editBackgroundState.settings, editCheckerCellPx) {
        editBackgroundState.settings.toBackdrop(editCheckerCellPx)
    }
    // Fondo que ve el visor según el modo. UNA sola regla (EditViewportBackdrop) para el renderer y para el
    // contenedor que rodea a la superficie GL: así no puede asomar un color distinto al entrar al modo edición.
    val viewportBackdrop = EditViewportBackdrop.effective(isEditing = editModeLayerId != null, editBackdrop = editBackdrop)
    // ARREGLADO junto con `showCancelEditModeConfirm` de abajo: el
    // `sourceUri` que tenía la capa ANTES de entrar en modo edición, para
    // poder devolverla ahí si el usuario cancela con la × en vez de
    // confirmar con el check (ver `enterEditModeForSelectedLayer` y
    // `cancelEditMode`, más abajo). Antes cancelar no guardaba este dato
    // y por lo tanto no podía revertir nada — el recoloreo/3D/efecto ya
    // aplicado por `commitLayerRecolor` quedaba puesto igual.
    var editModeOriginalSourceUri by remember { mutableStateOf<android.net.Uri?>(null) }
    // A pedido, mismo criterio que `showCancelReorderConfirm`: tocar la ×
    // mientras la capa está en modo edición aislado ya NO sale de una —
    // primero avisa, con un diálogo, que la edición no se va a aplicar
    // (los ajustes de Recolor/3D hechos en esta sesión de edición se
    // pierden al salir así, a diferencia del check de la manija Editar,
    // que sí confirma). El usuario recién sale del modo edición si
    // confirma "Sí, salir"; si toca "No", sigue editando tal cual estaba.
    var showCancelEditModeConfirm by remember { mutableStateOf(false) }
    // BUG REAL corregido acá — el que reportó el usuario: el botón "←"
    // de la barra superior (más abajo, `onClick = { viewModel.saveNow {
    // onBackToProjects() } }`) navegaba SIEMPRE directo a "Mis proyectos"
    // sin importar en qué estaba la pantalla — ni siquiera revisaba si
    // había una capa en modo edición aislado ([editModeLayerId]) abierta
    // encima. Resultado: estando en "modo editar" (el panel Recolor/3D/
    // Efectos de una capa aislada), tocar "←" saltaba TODO —ni siquiera
    // pasaba primero por la pantalla base del proyecto (el timeline con
    // Keyframes/Control/Módulos)— e iba directo a la lista de proyectos,
    // como si "atrás" y "salir del proyecto entero" fueran la misma
    // acción. Ahora ese botón primero revisa `editModeLayerId`: si hay
    // una capa en edición aislada, "←" cierra ESE panel (vuelve a la
    // pantalla base del proyecto, sin abandonarlo) en vez de saltar
    // directo afuera — y si hubo cambios reales en esta sesión, este
    // flag dispara el diálogo de confirmación de abajo antes de cerrar.
    var showBackDuringEditModeConfirm by remember { mutableStateOf(false) }
    // A PEDIDO DEL USUARIO — antes, tocar "←" (o el gesto/botón físico de
    // atrás) estando en la pantalla BASE del proyecto (sin ninguna capa
    // en modo edición aislado encima) guardaba y salía directo a "Mis
    // proyectos" sin preguntar nada — ver `viewModel.saveNow {
    // onBackToProjects() }`, más abajo. Ahora, si hubo cambios reales en
    // esta sesión (`viewModel.hasUnsavedChanges()`), primero aparece este
    // diálogo — tipo aviso profesional, tres opciones claras: "Guardar y
    // salir", "Salir sin guardar" (descarta lo hecho en esta sesión,
    // vuelve el proyecto a como estaba al abrirlo) o "Cancelar" (se queda
    // editando). Si NO hubo cambios, sale directo sin molestar con una
    // pregunta que no tendría sentido.
    var showExitSaveConfirm by remember { mutableStateOf(false) }

    // Puente hacia Extrude3DPanel — ver [Extrude3DGestureBridge]. Un solo
    // objeto estable durante toda la vida de la pantalla (no depende de
    // layer.id ni de nada): quien cambia es qué callbacks tiene adentro,
    // no el objeto en sí.
    val extrude3DBridge = remember { Extrude3DGestureBridge() }
    // Puente hacia DistortionPanel — ver [DistortionGestureBridge].
    val distortionBridge = remember { DistortionGestureBridge() }

    // Sale del modo edición y devuelve la capa a su posición original.
    // Usar SOLO desde la rama de CONFIRMAR (check de la manija Editar):
    // no toca el bitmap/sourceUri de la capa, porque el recoloreo/3D/
    // efecto de esta sesión ya quedó escrito a disco por
    // `commitLayerRecolor` durante la edición — confirmar es simplemente
    // "dejar lo que ya está aplicado y volver al canvas principal".
    fun exitEditMode() {
        val session = editViewSession
        if (session != null) {
            translateX = session.originalTranslateX
            translateY = session.originalTranslateY
            scale = session.originalScale
        }
        editModeLayerId = null
        editViewSession = null
        editModeOriginalSourceUri = null
    }

    // Atrás del sistema (gesto o botón físico de Android — mecanismo
    // TOTALMENTE SEPARADO del IconButton "←" de la barra superior, que
    // tiene su propio onClick más abajo): mismo bug que el usuario ya
    // había reportado para ese botón, y que se arregló ahí — pero no
    // acá. Este BackHandler solo revisaba `isFullscreen`, sin mirar para
    // nada `editModeLayerId`, así que el gesto/botón de atrás del sistema
    // seguía saltando SIEMPRE directo a "Mis proyectos" aunque hubiera
    // una capa en modo edición aislado abierta encima — el mismo salto
    // de pantalla que "se come" la vista base del proyecto, solo que por
    // esta otra puerta en vez de por el botón visual. Ahora sigue
    // exactamente la misma lógica que el botón "←" (ver su comentario
    // grande, más abajo, junto a `showBackDuringEditModeConfirm`): si hay
    // una capa en edición aislada, primero cierra ESE panel (con el mismo
    // diálogo de confirmación si hubo cambios reales) en vez de salir del
    // proyecto. Va DESPUÉS de `exitEditMode()` (y no donde estaba antes,
    // más arriba en el archivo) porque la necesita, junto con
    // `editModeLayerId`/`editModeOriginalSourceUri`/
    // `showBackDuringEditModeConfirm` — Kotlin no permite referenciar en
    // un cuerpo de función una variable/función local declarada más
    // adelante en ese mismo cuerpo, ni siquiera desde dentro de un lambda.
    GuardedBackHandler(enabled = true) {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            val layerBeingEdited = editModeLayerId
            if (layerBeingEdited != null) {
                val currentUri = state.layers.find { it.id == layerBeingEdited }?.sourceUri
                val hasChanges = currentUri != editModeOriginalSourceUri
                if (hasChanges) {
                    showBackDuringEditModeConfirm = true
                } else {
                    exitEditMode()
                }
            } else if (viewModel.hasUnsavedChanges()) {
                showExitSaveConfirm = true
            } else {
                viewModel.saveNow { onBackToProjects() }
            }
        }
    }

    // ARREGLADO A PEDIDO: cancelar (×) ahora sí descarta lo hecho en esta
    // sesión de edición, en vez de compartir la misma función que
    // confirmar (ver el comentario grande en `LayerHandleRole.DELETE`,
    // más abajo, y en `EditorViewModel.revertLayerEditSession`). Devuelve
    // la capa a su `sourceUri` original ANTES de reponer la posición y
    // cerrar el modo edición, para que el diálogo "los cambios no se van
    // a aplicar" sea verdad.
    fun cancelEditMode() {
        val layerId = editModeLayerId
        val originalUri = editModeOriginalSourceUri
        if (layerId != null && originalUri != null) {
            viewModel.revertLayerEditSession(layerId, originalUri)
        }
        exitEditMode()
    }

    // Entra en modo edición para la capa actualmente seleccionada:
    // guarda su posición real, la centra en el canvas (0,0) y activa el
    // aislamiento (solo esa capa visible).
    //
    // BUG REAL ENCONTRADO: esta función se llama desde el gesto de la
    // manija "Editar" dentro de un `Modifier.pointerInput(Unit) { ... }`
    // (ver más abajo, dentro de `hitsRole(LayerHandleRole.EDIT)`). Como
    // ese pointerInput usa `Unit` como key, su corrutina se lanza UNA
    // sola vez y nunca se vuelve a crear mientras la pantalla siga
    // montada — así que el lambda que llama a esta función quedó
    // "congelado" apuntando a la versión de esta función (y de lo que
    // cerraba) que existía en el primer render. Antes, esta función
    // leía `selectedLayer` (el `val` de arriba, NO protegido con
    // `rememberUpdatedState`), y como ese `val` no se actualiza dentro
    // de un closure viejo, terminaba usando SIEMPRE la capa que estaba
    // seleccionada en el momento en que la pantalla se montó, sin
    // importar qué capa esté seleccionada ahora. Resultado: el botón
    // "Editar" tocaba una capa vieja/inexistente y el modo edición se
    // cerraba solo de inmediato (o no pasaba nada si en ese momento no
    // había ninguna capa seleccionada) — el bug de "hay que salir y
    // volver a entrar para que funcione" que reportó el usuario, porque
    // reentrar recompone todo de cero y relanza el pointerInput con un
    // `selectedLayer` fresco.
    //
    // Arreglo: recibir la capa como parámetro en vez de leerla del
    // closure. El único call site (la manija "Editar") ya tiene a mano
    // una versión SIEMPRE fresca vía `latestSelectedLayerForDrag`
    // (`rememberUpdatedState`), así que se le pasa esa en vez de
    // depender de este `selectedLayer` desactualizado.
    fun enterEditModeForSelectedLayer(sel: Layer?) {
        val layer = sel ?: return
        // Valores de origen de la vista de edición: se capturan ANTES de tocar nada para devolverlos al salir.
        val session = EditViewSession(translateX, translateY, scale)
        editModeOriginalSourceUri = layer.sourceUri
        // A PEDIDO DEL USUARIO: guarda el checkpoint de Deshacer/Rehacer
        // "de proyecto" ACÁ, ANTES de aislar la capa — ver el comentario
        // grande en EditorViewModel.beginLayerEditSession. Tiene que ser
        // el primer paso, antes de que cualquier slider de Recolor/3D/
        // Efectos/Distorsión toque `sourceUri`, para que el snapshot
        // capture la imagen ORIGINAL.
        viewModel.beginLayerEditSession(layer.id)
        translateX = 0f
        translateY = 0f
        // Ajuste provisional (imagen "contain" al 90 % del visor, corregida por la profundidad de la capa): evita
        // un frame con la imagen a su tamaño de proyecto mientras el visor, que pasa a ocupar toda la pantalla,
        // aún no se midió. El valor exacto (con estiramiento y rotación) lo aplica el efecto de ajuste al
        // conocer el tamaño real del visor.
        val provisionalFit = EditViewFit.provisionalScale(layer.parallaxFactor)
        scale = provisionalFit
        session.markFitApplied(provisionalFit)
        editViewSession = session
        editModeLayerId = layer.id
    }

    // Cambiar de capa o deshacer/rehacer siempre resincroniza, incluso si
    // en ese instante se está grabando (son ediciones explícitas del
    // usuario, no el mero paso del tiempo).
    LaunchedEffect(state.selectedLayerId, state.undoRedoTick) {
        // Selección de capa y de carril de audio son excluyentes: si el ViewModel dejó una capa seleccionada
        // (p. ej. deshacer/rehacer restaura `selectedLayerId`), el carril de audio deja de estar seleccionado.
        if (state.selectedLayerId != null) selectedAudioTrackId = null
        // Mismo criterio para el modo edición dedicado: es por-capa, así
        // que cambiar de selección (desde el timeline, undo/redo, etc.)
        // lo cierra en vez de dejarlo aislando una capa que ya no está
        // seleccionada. Va ANTES de resincronizar: si la selección cambió,
        // la posición/escala locales de la vista de edición no valen para
        // la capa nueva y deben reponerse desde el modelo.
        if (editModeLayerId != null && editModeLayerId != state.selectedLayerId) {
            editModeLayerId = null
            editViewSession = null
            editModeOriginalSourceUri = null
        }
        syncSlidersFromModel(keepEditViewTransform = editModeLayerId != null)
        // Mismo criterio para el modo reordenar manijas: es por-capa
        // (el "alcance aquí" apunta a la capa que estaba seleccionada
        // cuando se abrió), así que cambiar de selección lo cierra sin
        // aplicar nada, en vez de dejarlo reordenando a ciegas una capa
        // que ya no es la que se ve en pantalla.
        showReorderScopeMenu = false
        reorderMode = false
        reorderScope = null
        reorderDraftOrder = null
        reorderDragFromPosition = null
    }

    // --- ARREGLADO: "selecciono una capa y de inmediato otra, por una
    // fracción de segundo se ve algo raro (un resto de la capa anterior)
    // que desaparece al terminar de cargar la capa seleccionada" — la
    // causa era que seleccionar desde el timeline o el panel de capas
    // solo llamaba a viewModel.selectLayer(id) y dejaba que el
    // LaunchedEffect de arriba resincronizara translateX/Y/scale/etc.
    // LaunchedEffect corre en una corrutina que arranca DESPUÉS de que
    // esta composición ya se dibujó — así que había SIEMPRE un frame de
    // por medio donde selectedLayer ya era la capa NUEVA pero
    // translateX/Y/scale/rotation todavía tenían los valores de la capa
    // VIEJA: el marco de selección y el override en vivo del GLPreview
    // (que combina el id de la capa ya seleccionada con esos valores
    // viejos) dibujaban la capa nueva en la posición/escala de la
    // anterior durante ese único frame — el "flash" reportado. Este
    // wrapper hace exactamente lo mismo que ya hacía el tap directo sobre
    // el preview (más arriba en este archivo): selecciona Y resincroniza
    // en el mismo tramo síncrono, sin esperar a la corrutina.
    fun selectLayerAndSync(layerId: String) {
        selectedAudioTrackId = null
        viewModel.selectLayer(layerId)
        syncSlidersFromModel(keepEditViewTransform = editModeLayerId == layerId)
    }
    // El scrubbing manual del playhead (arrastrar el scrubber o tocar el
    // timeline) resincroniza los sliders SOLO cuando no se está grabando
    // — durante la grabación el playhead avanza solo, 16ms en 16ms, y
    // resincronizar en cada tick reiniciaría el gesto en curso.
    LaunchedEffect(state.playheadMs) {
        if (!state.isRecording) syncSlidersFromModel(keepEditViewTransform = editModeLayerId != null)
    }
    // --- Guías de composición. Modelo GridShape (qué FORMA: rectángulo,
    // diagonal ↗, diagonal ↖, diagonal cruzada, redondo) + GridSpec
    // (columnas/filas, independientes entre sí). Ambos se guardan
    // SIEMPRE el último ajuste elegido — aunque el usuario apague la
    // cuadrícula, la forma y la densidad personalizadas quedan
    // recordadas para la próxima vez que la prenda, igual que Photoshop
    // o Figma recuerdan el espaciado de grilla. `gridEnabled` es el
    // on/off real, separado del valor — así el botón de arriba solo
    // abre/cierra el menú, y activar la cuadrícula pasa por elegir una
    // forma, tocar el switch, o mover cualquiera de los steppers.
    // BUG REAL corregido acá: estos 5 ajustes vivían solo como
    // `remember { mutableStateOf(...) }` — estado puro de composición,
    // nunca pasaba por el ViewModel ni se guardaba en project.json. Por
    // eso, al salir del proyecto (esta composable se descarta) y volver a
    // entrar (se crea una instancia nueva), la cuadrícula volvía siempre
    // a los defaults aunque el usuario la hubiera activado y ajustado.
    // Ahora se leen de `state` (restaurado desde disco al abrir el
    // proyecto, ver EditorViewModel) y cualquier cambio se manda de
    // vuelta con `viewModel.updateGridSettings(...)`, que ya dispara el
    // autoguardado — igual que el resto de los ajustes persistentes del
    // panel "Información del proyecto".
    val gridShape = remember(state.gridShapeName) {
        runCatching { GridShape.valueOf(state.gridShapeName) }.getOrDefault(GridShape.RECTANGLE)
    }
    val gridSpec = GridSpec(state.gridColumns, state.gridRows)
    val gridEnabled = state.gridEnabled
    val gridLineColorEnabled = state.gridLineColorEnabled
    val gridLineHue = state.gridLineHue
    val gridLineThicknessDp = state.gridLineThicknessDp
    val gridLineOpacity = state.gridLineOpacity
    val gridSnapEnabled = state.gridSnapEnabled
    var showGridMenu by remember { mutableStateOf(false) }
    // Instante (epoch ms) en que el Popup se cerró por última vez SOLO.
    // Existe por un problema real de Compose: cuando el usuario toca
    // afuera del Popup para cerrarlo, y ese "afuera" es justo el mismo
    // ícono que lo abrió, el toque dispara DOS cosas en la misma pasada:
    // el auto-dismiss del Popup (onDismissRequest) Y el onClick del
    // IconButton que está debajo — el resultado, sin este guard, es que
    // el menú se cierra y se vuelve a abrir en el mismo instante, y se ve
    // como si "no cerrara nunca" tocando el ícono. El guard: si el
    // Popup se acaba de auto-cerrar hace menos de 200ms, un click del
    // ícono que intente REABRIR se ignora esa única vez — pero cerrar
    // (cuando ya está abierto) nunca se bloquea, así que el ícono
    // siempre funciona como toggle real, comportamiento estándar en
    // cualquier app premium.
    var gridMenuAutoDismissedAtMs by remember { mutableStateOf(0L) }

    // --- Menú "Edición" (al lado del ícono Grabar, barra superior) ---
    // Mismo patrón toggle + guard de auto-dismiss que showGridMenu de
    // arriba: sin el guard, tocar el texto "Edición" para CERRAR el
    // Popup dispara también su propio onClick en la misma pasada (el
    // toque "afuera" que el Popup detecta es justo ese mismo texto) y
    // el menú parece no cerrarse nunca.
    var showEdicionMenu by remember { mutableStateOf(false) }
    var edicionMenuAutoDismissedAtMs by remember { mutableStateOf(0L) }
    // Estado de la única opción del menú por ahora ("Imagen"). Vive acá
    // (no en el ViewModel) porque todavía no dispara ningún efecto real
    // sobre el proyecto — es la casilla en sí, lista para que una
    // próxima actualización la conecte a lo que deba activar.
    var edicionImagenChecked by remember { mutableStateOf(false) }
    // Guarda un keyframe en el instante actual SOLO mientras el modo
    // Grabar está activo (state.isRecording) — igual que cualquier editor
    // profesional de cámara: fuera de grabación, mover la imagen o los
    // sliders NUNCA crea ni toca un keyframe. En cambio, actualiza la pose
    // ESTÁTICA de la capa (CameraTrack.baseFrame) — un concepto totalmente
    // aparte de la animación, que no aparece en la pista de keyframes y
    // que CameraTrack.frameAt() solo usa cuando la capa no tiene ninguna
    // animación armada. Así:
    //  - Capa sin animación: mover/ajustar queda guardado de verdad (no se
    //    pierde al cambiar de capa ni al cerrar el proyecto), sin que
    //    exista NINGÚN keyframe.
    //  - Capa YA animada con Grabar: seguís pudiendo "ensayar" el encuadre
    //    libremente sin grabar — como baseFrame se ignora en cuanto hay
    //    keyframes, tocarlo no tiene ningún efecto visual una vez que
    //    volvés a esa capa, y la animación existente queda intacta.
    fun commitLiveFrame() {
        // OJO: NO usar el `selectedLayer` de más arriba acá — ese es un
        // val "congelado" en el momento en que se compuso esta función,
        // y como el pointerInput(Unit) del preview lanza su corrutina UNA
        // sola vez y la mantiene corriendo para siempre (Compose nunca la
        // reinicia porque su key nunca cambia), la clausura que llega a
        // ejecutar commitLiveFrame() queda anclada a la capa que estaba
        // seleccionada la PRIMERA vez que se compuso la pantalla — sin
        // importar cuántas capas distintas selecciones después. Ese era
        // el bug real: mover una capa, seleccionar otra y arrastrarla en
        // realidad seguía escribiendo la posición sobre la primera capa
        // (que no se veía moverse porque estaba fuera de donde mirabas).
        // viewModel.currentSelectedLayer() lee el estado ACTUAL directo
        // del ViewModel en cada llamada, así que siempre apunta a la capa
        // realmente seleccionada en ese instante.
        val layer = viewModel.currentSelectedLayer() ?: return
        if (layer.locked) return
        // Dentro del modo edición, mover o hacer zoom a la imagen es un cambio de VISTA (para mirarla de cerca),
        // no un cambio de la capa: nunca se escribe al modelo ni se graba como keyframe. Al salir, la capa
        // conserva el tamaño y la posición que tenía en el canvas.
        if (editModeLayerId != null) return
        if (state.isRecording) {
            viewModel.addKeyframeToSelectedLayer(
                translateX, translateY, scale, rotation, alpha, tiltX, tiltY, focusBlur, dollyZoom, scaleX, scaleY, EasingType.EASE_IN_OUT
            )
        } else {
            viewModel.updateBaseFrameForSelectedLayer(
                translateX, translateY, scale, rotation, alpha, tiltX, tiltY, focusBlur, dollyZoom, scaleX, scaleY
            )
        }
    }

    // --- FASE 1 — joystick de Control conectado a movimiento real. -----
    // Toda la física de "vector del stick -> translateX/Y por frame" vive
    // ahora en JoystickLayerMover.kt, desacoplada de esta pantalla — acá
    // solo se conecta ese motor genérico con el estado puntual de ESTA
    // capa/pantalla (translateX/Y, el zoom vigente para el panLimit, si
    // hay capa editable, y cómo confirmar un keyframe). Ver el comentario
    // grande en JoystickLayerMover.kt para el detalle de qué resuelve cada
    // pieza y por qué está separada así.
    val joystickMover = rememberJoystickLayerMover(
        getTranslateX = { translateX },
        setTranslateX = { translateX = it },
        getTranslateY = { translateY },
        setTranslateY = { translateY = it },
        // Mismo `panLimit` proporcional al zoom que ya usan el paneo
        // táctil (línea ~3142) y el slider "Pan X/Y" — así el joystick
        // nunca puede empujar la capa más allá de donde el resto de los
        // gestos la dejarían llegar.
        panLimit = { 2f * maxOf(scale, scaleX, scaleY, 1f) },
        layerIsEditable = { viewModel.currentSelectedLayer()?.locked == false },
        commitFrame = { commitLiveFrame() }
    )

    // NOTA importante sobre el modo grabar: NO hay un temporizador que
    // capture keyframes cada cierto tiempo. El botón de grabar solo
    // "arma" el estado (círculo rojo) y hace avanzar el playhead solo;
    // el keyframe real únicamente se escribe cuando el usuario provoca
    // un cambio de verdad — un gesto sobre el preview (ver
    // pointerInput -> commitLiveFrame() más abajo) o mover un slider de
    // cámara (ver LabeledSlider -> commitLiveFrame() en la sección de
    // Cámara) — Y SOLO si el modo Grabar está activo. Con Grabar apagado,
    // esos mismos gestos y sliders siguen moviendo el preview con total
    // libertad (para ensayar), pero no tocan ningún keyframe.

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = Color.White,
        topBar = {
            // Barra superior CUSTOM (no el TopAppBar estándar de Material3):
            // se necesitan tres zonas alineadas contra el ANCHO TOTAL de la
            // pantalla — nombre a la izquierda, Grabar+Play en el centro
            // real de toda la barra (no solo del espacio libre entre
            // navigationIcon y actions, que es donde un TopAppBar de
            // Material3 centraría su title), y undo/redo/exportar a la
            // derecha. Un Box con fillMaxWidth() + Modifier.align() por
            // zona es la única forma de lograr ese centrado verdadero.
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // API 35+/36: borde a borde obligatorio. El `Surface` (con su color) se extiende
                        // DETRÁS de la barra de estado y este padding baja el contenido de la barra por
                        // debajo de ella (y del recorte/notch y de las barras laterales en horizontal).
                        // Va ANTES de `heightIn`: la altura mínima de 64 dp es la de la barra, no la de
                        // la barra + el inset. Scaffold mide la `topBar` ya con este padding, así que el
                        // contenido de abajo no necesita ajuste.
                        .windowInsetsPadding(
                            WindowInsets.systemBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                        )
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    // --- Izquierda: atrás + nombre del proyecto ---
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        IconButton(onClick = {
                            // Ver el comentario grande junto a
                            // `showBackDuringEditModeConfirm` (arriba, cerca
                            // de `editModeLayerId`) sobre el bug real que
                            // esto corrige: antes SIEMPRE navegaba a "Mis
                            // proyectos" sin mirar en qué estaba la
                            // pantalla.
                            val layerBeingEdited = editModeLayerId
                            if (layerBeingEdited != null) {
                                // Estamos en modo edición aislado (Recolor/
                                // 3D/Efectos de una sola capa) — "←" cierra
                                // ESE panel primero, nunca salta directo a
                                // Mis proyectos. Compara el sourceUri actual
                                // de la capa contra el que tenía ANTES de
                                // entrar (`editModeOriginalSourceUri`) para
                                // saber si de verdad hubo cambios en esta
                                // sesión — Recolor, 3D Y Efectos pasan los
                                // tres por `commitLayerRecolor`, que
                                // reescribe ese sourceUri en disco, así que
                                // esta comparación cubre cualquier ajuste
                                // real hecho en cualquiera de las tres
                                // pestañas, no solo una.
                                val currentUri = state.layers.find { it.id == layerBeingEdited }?.sourceUri
                                val hasChanges = currentUri != editModeOriginalSourceUri
                                if (hasChanges) {
                                    showBackDuringEditModeConfirm = true
                                } else {
                                    // Nada cambió en esta sesión — sale
                                    // directo, sin preguntar nada, a la
                                    // pantalla base del proyecto.
                                    exitEditMode()
                                }
                            } else if (viewModel.hasUnsavedChanges()) {
                                // Ya estábamos en la pantalla base del
                                // proyecto (sin ninguna capa en modo
                                // edición aislado abierta encima) y hubo
                                // cambios reales en esta sesión — antes de
                                // saltar a Mis proyectos, se pregunta.
                                showExitSaveConfirm = true
                            } else {
                                // Sin cambios reales desde que se abrió el
                                // proyecto — sale directo, sin preguntar
                                // nada de más.
                                viewModel.saveNow { onBackToProjects() }
                            }
                        }) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_back),
                                contentDescription = "Volver"
                            )
                        }
                        Column(
                            modifier = Modifier.clickable { showRenameDialog = true }
                        ) {
                            Text(
                                state.projectName,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            SaveStatusLabel(state.saveState)
                        }

                        // --- "Color": A PEDIDO DEL USUARIO, mismo
                        // movimiento que "Efecto" (ver comentario de acá
                        // abajo) pero para "Recolor" — antes era una
                        // pestaña más de EditImageToolsHeader, ahora
                        // vive acá arriba, al lado de "Efecto". Tocarlo
                        // despliega EditImageColorMenu (misma ventana
                        // angosta vertical que EditImageEffectsMenu), con
                        // "Básico" y "Recolor" como opciones — lugar
                        // ya preparado para sumar más sin tocar este
                        // bloque de nuevo.
                        if (editModeLayerId != null) {
                            Spacer(modifier = Modifier.width(14.dp))
                            Box {
                                // A PEDIDO DEL USUARIO — MULTI-VENTANA:
                                // "Color" se resalta (y se "pinta" de
                                // morado con el barrido izq→der de
                                // [PurpleSweepTabLabel]) si el menú está
                                // abierto O si CUALQUIERA de sus dos
                                // ventanas (Recolor / Básico) está
                                // abierta ahora mismo — las dos pueden
                                // estarlo a la vez, así que ya no hace
                                // falta comparar contra una única
                                // "pestaña activa".
                                PurpleSweepTabLabel(
                                    text = "Color",
                                    isActive = showEditImageColorMenu || recolorWindowOpen || colorBasicoWindowOpen,
                                    onClick = { showEditImageColorMenu = !showEditImageColorMenu }
                                )
                                // A PEDIDO DEL USUARIO: la ventana ya NO se
                                // monta/desmonta de golpe con este `if` —
                                // [EditImageColorMenu] se llama siempre y
                                // es ella la que decide, vía
                                // [AnimatedDropdownPopup], cuándo animar su
                                // apertura/cierre "desde el pie" de este
                                // mismo texto "Color".
                                EditImageColorMenu(
                                    visible = showEditImageColorMenu,
                                    // A PEDIDO DEL USUARIO — MULTI-VENTANA:
                                    // ambos ítems se pintan como
                                    // "elegidos" a la vez si el usuario
                                    // abrió las dos ventanas — por eso
                                    // `selected` ahora es un `Set`, no un
                                    // único valor.
                                    selected = buildSet {
                                        if (recolorWindowOpen) add(0)
                                        if (colorBasicoWindowOpen) add(1)
                                    },
                                    // Tocar una opción del menú ABRE esa
                                    // ventana (si ya estaba abierta, no
                                    // hace nada — cerrarla es trabajo de
                                    // la × de la propia ventana, no de
                                    // este menú) SIN tocar el estado de
                                    // la otra opción: así "Básico" y
                                    // "Recolor" pueden coexistir abiertas
                                    // al mismo tiempo, tal como pidió el
                                    // usuario.
                                    onSelect = { option ->
                                        if (option == 0) {
                                            recolorWindowOpen = true
                                        } else {
                                            colorBasicoWindowOpen = true
                                        }
                                    },
                                    onDismiss = { showEditImageColorMenu = false }
                                )
                            }
                        }

                        // --- "3D": mismo movimiento que "Color" y
                        // "Efecto" — antes era la otra pestaña suelta de
                        // EditImageToolsHeader, ahora vive acá arriba,
                        // entre "Color" y "Efecto". Tocarlo despliega
                        // EditImage3DMenu (misma ventana angosta vertical),
                        // con "Básico" como única opción por ahora —
                        // mismo criterio que "Color": lugar ya preparado
                        // para sumar más sin tocar este bloque de nuevo.
                        if (editModeLayerId != null) {
                            Spacer(modifier = Modifier.width(14.dp))
                            Box {
                                // A PEDIDO DEL USUARIO — MULTI-VENTANA:
                                // "3D" se resalta (con el mismo barrido
                                // morado izq→der) si su ventana está
                                // abierta, sin importar si "Color" o
                                // "Efecto" también lo están — ya no son
                                // excluyentes entre sí.
                                PurpleSweepTabLabel(
                                    text = "3D",
                                    isActive = showEditImage3DMenu || basico3DWindowOpen,
                                    onClick = { showEditImage3DMenu = !showEditImage3DMenu }
                                )
                                // Se llama siempre (ver comentario en el
                                // bloque de "Color" de acá arriba) — es
                                // [EditImage3DMenu] quien anima su propia
                                // apertura/cierre "desde el pie" de "3D".
                                EditImage3DMenu(
                                    visible = showEditImage3DMenu,
                                    // "Básico" se pinta como elegido acá
                                    // si su ventana flotante está
                                    // abierta ahora mismo.
                                    selected = if (basico3DWindowOpen) 0 else null,
                                    onSelect = {
                                        basico3DWindowOpen = true
                                    },
                                    onDismiss = { showEditImage3DMenu = false }
                                )
                            }
                        }

                        // --- "Efecto": A PEDIDO DEL USUARIO, movido acá
                        // arriba desde la fila de pestañas de abajo
                        // (Recolor/3D/Efectos, ver EditImageToolsHeader) —
                        // solo tiene sentido, y solo se muestra, DENTRO del
                        // modo edición de imagen aislada de una capa
                        // (editModeLayerId != null). Tocarlo despliega
                        // EditImageEffectsMenu (ventana angosta vertical)
                        // en vez de la fila de chips de antes — ese menú
                        // decide la CATEGORÍA (Contorno/Resplandor/Sombra/
                        // Reflejo/Distorsión); los sliders de cada una
                        // siguen exactamente donde estaban, abajo del
                        // lienzo, sin mover ni un control.
                        if (editModeLayerId != null) {
                            Spacer(modifier = Modifier.width(14.dp))
                            Box {
                                // A PEDIDO DEL USUARIO — MULTI-VENTANA:
                                // "Efecto" se resalta (con el mismo
                                // barrido morado izq→der) si su panel
                                // está abierto, sin importar si "Color" o
                                // "3D" también lo están.
                                PurpleSweepTabLabel(
                                    text = "Efecto",
                                    isActive = showEditImageEffectsMenu || effectsWindowOpen ||
                                        contornoWindowOpen || resplandorWindowOpen || sombraWindowOpen ||
                                        reflejoWindowOpen || distortionWindowOpen,
                                    // A PEDIDO DEL USUARIO — MULTI-VENTANA:
                                    // "Efecto" se resalta si CUALQUIERA de
                                    // sus ventanas está abierta ahora mismo
                                    // — la compartida (que a esta altura no
                                    // cubre NINGUNA categoría ofrecida por
                                    // este menú — solo Fondo/Color/Presets,
                                    // que se acceden por otro lado) o las
                                    // dedicadas de "Contorno"/"Resplandor"/
                                    // "Sombra"/"Reflejo"/"Distorsión" —
                                    // mismo criterio que ya usa "Color" con
                                    // Recolor/Básico.
                                    onClick = { showEditImageEffectsMenu = !showEditImageEffectsMenu }
                                )
                                // Se llama siempre (ver comentario en el
                                // bloque de "Color" de más arriba) — es
                                // [EditImageEffectsMenu] quien anima su
                                // propia apertura/cierre "desde el pie"
                                // de "Efecto".
                                EditImageEffectsMenu(
                                    visible = showEditImageEffectsMenu,
                                    // A PEDIDO DEL USUARIO — MULTI-VENTANA:
                                    // "Contorno", "Resplandor", "Sombra",
                                    // "Reflejo" y "Distorsión" se pintan
                                    // como elegidas según SU PROPIO flag de
                                    // ventana, no según la ventana
                                    // compartida — a esta altura, esa
                                    // compartida ya no cubre NINGUNA
                                    // categoría que este menú ofrezca
                                    // (Fondo/Color/Presets se acceden por
                                    // otro lado, sin pasar por acá).
                                    selected = buildSet {
                                        if (contornoWindowOpen) add(2)
                                        if (resplandorWindowOpen) add(3)
                                        if (sombraWindowOpen) add(4)
                                        if (reflejoWindowOpen) add(5)
                                        if (distortionWindowOpen) add(7)
                                        if (editImageEffectsCategoryChosen && effectsWindowOpen) {
                                            add(editImageEffectsCategory)
                                        }
                                    },
                                    // Tocar "Contorno"/"Resplandor"/
                                    // "Sombra"/"Reflejo"/"Distorsión" ABRE
                                    // su propia ventana dedicada, sin tocar
                                    // la compartida — así pueden convivir
                                    // las seis abiertas a la vez. La
                                    // compartida (Fondo/Color/Presets) ya
                                    // no se accede desde este menú en
                                    // absoluto — se dejó su rama (el
                                    // `else` de más abajo) por si en algún
                                    // momento alguna de esas tres necesita
                                    // volver a ofrecerse acá.
                                    onSelect = { index ->
                                        when (index) {
                                            2 -> contornoWindowOpen = true
                                            3 -> resplandorWindowOpen = true
                                            4 -> sombraWindowOpen = true
                                            5 -> reflejoWindowOpen = true
                                            7 -> distortionWindowOpen = true
                                            else -> {
                                                editImageEffectsCategory = index
                                                editImageEffectsCategoryChosen = true
                                                effectsWindowOpen = true
                                            }
                                        }
                                    },
                                    onDismiss = { showEditImageEffectsMenu = false }
                                )
                            }
                        }
                    }

                    // --- Centro real de la barra: Grabar + Play/Pausa ---
                    // OCULTO por completo en modo edición de imagen aislada
                    // (editModeLayerId != null, panel Recolor/3D/Efectos):
                    // "Edición" + su menú "Imagen", el círculo de Grabar,
                    // "Volver al principio" y Play/Pausa no aplican dentro
                    // de ese modo — se dejan libres para las próximas
                    // opciones de edición de imagen que vayan acá. Nada de
                    // esto se borró: vuelve a aparecer tal cual al salir
                    // del modo edición (editModeLayerId == null).
                    if (editModeLayerId == null) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        // --- "Edición": texto ancla del menú premium con
                        // la opción "Imagen" + su casilla. Envuelto en Box
                        // por la misma razón que el ícono de cuadrícula
                        // más abajo — el Popup necesita un ancla cuyas
                        // coordenadas en pantalla usar para aparecer justo
                        // debajo, centrado. Va ANTES del ícono Grabar (a
                        // su izquierda), tal como en la referencia.
                        Box {
                            Text(
                                "Edición",
                                color = if (showEdicionMenu) BrandPurpleLight else Color.White,
                                fontWeight = FontWeight.Medium,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (showEdicionMenu) {
                                            showEdicionMenu = false
                                        } else {
                                            val now = System.currentTimeMillis()
                                            if (now - edicionMenuAutoDismissedAtMs > 200) {
                                                showEdicionMenu = true
                                            }
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                            if (showEdicionMenu) {
                                EdicionMenu(
                                    imagenChecked = edicionImagenChecked,
                                    onImagenToggle = {
                                        edicionImagenChecked = !edicionImagenChecked
                                        // Apagar "Edición > Imagen" oculta las 7 manijas + la de
                                        // reordenar (ver Canvas de dibujo) — si el modo reordenar
                                        // seguía activo, se cierra también, para no dejar el
                                        // canvas "congelado" sin ninguna manija visible con la
                                        // que salir de ese modo.
                                        if (!edicionImagenChecked) {
                                            showReorderScopeMenu = false
                                            reorderMode = false
                                            reorderScope = null
                                            reorderDraftOrder = null
                                            reorderDragFromPosition = null
                                        }
                                    },
                                    onDismiss = {
                                        showEdicionMenu = false
                                        edicionMenuAutoDismissedAtMs = System.currentTimeMillis()
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        IconButton(
                            onClick = { viewModel.toggleRecording() },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.isCapturing) {
                                        Color(0xFFFF3B30).copy(alpha = recordGlow)
                                    } else {
                                        Color.White.copy(alpha = 0.12f)
                                    }
                                )
                        ) {
                            Icon(
                                painter = painterResource(
                                    id = if (state.isRecording) R.drawable.ic_record_active else R.drawable.ic_record_idle
                                ),
                                contentDescription = when {
                                    state.isCapturing -> "Detener grabación (grabando)"
                                    state.isRecording -> "Detener grabación (en espera)"
                                    else -> "Grabar movimiento de cámara"
                                },
                                tint = Color.Unspecified,
                                modifier = Modifier
                                    .size(20.dp)
                                    .alpha(if (state.isCapturing) recordBlink else 1f)
                            )
                        }

                        // ARREGLADO: se veía más pegado a "Volver al
                        // principio" que este a "Reproducir" — ambos
                        // Spacers medían 16dp en código, pero el círculo
                        // de Grabar/Retroceder es translúcido (apenas se
                        // nota su borde) mientras que el de Play es
                        // sólido y bien visible, así que a simple vista el
                        // hueco Grabar↔Retroceder se sentía más chico.
                        // 4dp extra acá empareja la sensación visual con
                        // el otro hueco, que ya estaba bien.
                        Spacer(modifier = Modifier.width(20.dp))

                        IconButton(
                            onClick = { viewModel.resetPlaybackState() },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_skip_to_start),
                                contentDescription = "Volver al principio",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        IconButton(
                            onClick = { viewModel.togglePlayback() },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                painter = painterResource(id = if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                                contentDescription = if (state.isPlaying) "Pausar" else "Reproducir",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    }

                    // --- Derecha: deshacer / rehacer / exportar ---
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        // --- Información del proyecto: título, sinopsis,
                        // créditos, etc. — como la descripción de un video
                        // de YouTube, pero del proyecto entero. Por ahora
                        // solo abre el panel vacío (ver ProjectInfoPanel en
                        // EditorBottomBar.kt); los campos del formulario se
                        // van armando en próximas actualizaciones. A
                        // propósito a la IZQUIERDA de la cuadrícula, como
                        // pediste.
                        //
                        // Igual que el grupo Edición/Grabar/Play de arriba:
                        // portapapeles (Información del proyecto) y
                        // cuadrícula quedan OCULTOS en modo edición de
                        // imagen aislada — no aplican ahí y dejan el hueco
                        // libre para las próximas opciones de ese modo.
                        // Deshacer/Rehacer/Exportar, más abajo, siguen
                        // siempre visibles.
                        if (editModeLayerId == null) {
                        IconButton(onClick = { showProjectInfoPanel = !showProjectInfoPanel }) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_project_info),
                                contentDescription = if (showProjectInfoPanel) "Cerrar información del proyecto" else "Información del proyecto",
                                tint = if (showProjectInfoPanel) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                        // --- Guías de composición (cuadrícula): al lado del
                        // ícono de deshacer (la flecha "regresar" del
                        // historial), como pediste — no junto a la flecha
                        // de volver a Mis proyectos.
                        //
                        // El ícono solo abre/cierra este menú (GridMenu,
                        // más abajo) — nunca prende ni apaga la cuadrícula
                        // directo al tocarlo. Envuelto en un Box porque el
                        // Popup necesita un "ancla" — un elemento cuyas
                        // coordenadas en pantalla use como referencia para
                        // aparecer justo debajo, centrado.
                        Box {
                            IconButton(onClick = {
                                if (showGridMenu) {
                                    // Ya está abierto: cerrar SIEMPRE
                                    // funciona, sin excepción — es la
                                    // mitad del toggle que nunca hay que
                                    // bloquear.
                                    showGridMenu = false
                                } else {
                                    // Va a abrir: solo se ignora si el
                                    // Popup se auto-cerró hace instantes
                                    // por este mismo toque "afuera" (ver
                                    // comentario de gridMenuAutoDismissedAtMs
                                    // más arriba).
                                    val now = System.currentTimeMillis()
                                    if (now - gridMenuAutoDismissedAtMs > 200) {
                                        showGridMenu = true
                                    }
                                }
                            }) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_grid),
                                    contentDescription = if (gridEnabled) "Cambiar cuadrícula de composición" else "Mostrar cuadrícula de composición",
                                    tint = if (gridEnabled) MaterialTheme.colorScheme.primary else Color.White
                                )
                            }
                            if (showGridMenu) {
                                GridMenu(
                                    enabled = gridEnabled,
                                    shape = gridShape,
                                    spec = gridSpec,
                                    lineColorEnabled = gridLineColorEnabled,
                                    lineHue = gridLineHue,
                                    lineThicknessDp = gridLineThicknessDp,
                                    lineOpacity = gridLineOpacity,
                                    snapEnabled = gridSnapEnabled,
                                    onShapeSelect = { newShape ->
                                        // Elegir una forma NO cierra el
                                        // menú (a diferencia de los viejos
                                        // presets de densidad): después de
                                        // elegir forma, lo más probable es
                                        // que el usuario quiera seguir
                                        // ajustando Columnas/Filas para
                                        // esa forma — cerrar de una lo
                                        // obligaría a reabrir el menú para
                                        // seguir afinando.
                                        viewModel.updateGridSettings(shapeName = newShape.name, enabled = true)
                                    },
                                    onAxisChange = { newSpec ->
                                        // Los steppers +/- son ajuste
                                        // fino: el menú se queda abierto
                                        // para poder seguir tocando sin
                                        // que se cierre en cada toque.
                                        viewModel.updateGridSettings(
                                            columns = newSpec.columns,
                                            rows = newSpec.rows,
                                            enabled = true
                                        )
                                    },
                                    onToggle = { viewModel.updateGridSettings(enabled = !gridEnabled) },
                                    onSnapToggle = { viewModel.updateGridSettings(snapEnabled = !gridSnapEnabled) },
                                    onLineColorToggle = { viewModel.updateGridSettings(lineColorEnabled = !gridLineColorEnabled) },
                                    onLineHueChange = { newHue -> viewModel.updateGridSettings(lineHue = newHue) },
                                    onThicknessChange = { newThickness -> viewModel.updateGridSettings(lineThicknessDp = newThickness) },
                                    onOpacityChange = { newOpacity -> viewModel.updateGridSettings(lineOpacity = newOpacity) },
                                    onDismiss = {
                                        showGridMenu = false
                                        gridMenuAutoDismissedAtMs = System.currentTimeMillis()
                                    }
                                )
                            }
                        }
                        }
                        // --- Papelera de capas: mismo criterio de
                        // visibilidad que Información/Cuadrícula (oculto en
                        // modo edición de imagen aislada) — siempre visible
                        // en el resto de la edición, con badge de cantidad
                        // cuando hay algo adentro. Ver LayerTrashScreen.kt.
                        //
                        // FASE 8-R5: la visibilidad y el número del badge
                        // usan `state.hasTrashedLayers`/`trashBadgeCount`
                        // (unión con `optimisticallyTrashedLayerIds`, ver
                        // su KDoc en EditorUiState) en vez de
                        // `state.trashedLayers` directo — es lo que hace
                        // que el ícono se encienda en el mismo instante en
                        // que la capa desaparece del lienzo, sin esperar
                        // el debounce + I/O del autoguardado. El contenido
                        // del panel (`items` más abajo) SÍ sigue leyendo
                        // `state.trashedLayers` sin cambios: ese dato
                        // recién puede mostrarse cuando está confirmado en
                        // disco (imagen real, tamaño real).
                        //
                        // `|| showLayerTrashDialog` a propósito: el panel
                        // (LayerTrashPanel, ver más abajo) se ancla a ESTE
                        // `Box` — si la papelera se queda vacía mientras
                        // el panel sigue abierto (p. ej. el usuario tocó
                        // "Vaciar papelera" desde adentro), el ícono ancla
                        // NO puede desaparecer de golpe o se llevaría el
                        // panel puesto con él, cortando en seco el estado
                        // "la papelera está vacía" que el panel mismo está
                        // mostrando en ese momento.
                        if (editModeLayerId == null && (state.hasTrashedLayers || showLayerTrashDialog)) {
                            Box {
                                IconButton(onClick = {
                                    viewModel.dismissTrashBanner()
                                    showLayerTrashDialog = true
                                }) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_delete),
                                        contentDescription = "Papelera de capas (${state.trashBadgeCount})",
                                        tint = Color.White
                                    )
                                }
                                if (state.hasTrashedLayers) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = (-4).dp, y = 4.dp)
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFE05C5C)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        // AJUSTE (a pedido, con captura): el número
                                        // se veía desplazado hacia arriba/derecha
                                        // dentro del círculo. `contentAlignment =
                                        // Alignment.Center` del Box ya centraba la
                                        // CAJA del texto correctamente — lo que se
                                        // veía desplazado era el propio glifo del
                                        // dígito DENTRO de esa caja, por el
                                        // "font padding" vertical que Android
                                        // agrega por default a todo texto (espacio
                                        // reservado para descendentes tipo g/y/p
                                        // que un dígito no tiene, así que el
                                        // número visualmente "flota" hacia arriba
                                        // dentro de su propia línea). Se
                                        // desactiva ese padding con
                                        // `PlatformTextStyle(includeFontPadding =
                                        // false)` — el fix estándar de Compose
                                        // para exactamente este caso (números/
                                        // íconos de un solo carácter en badges
                                        // circulares chicos), no un offset manual
                                        // a ojo que se rompería con otro tamaño de
                                        // fuente o de círculo.
                                        Text(
                                            text = if (state.trashBadgeCount > 9) "9+" else state.trashBadgeCount.toString(),
                                            color = Color.White,
                                            style = TextStyle(
                                                fontSize = 9.sp,
                                                lineHeight = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                                            )
                                        )
                                    }
                                }

                                // El panel se declara ACÁ, como hermano del
                                // `IconButton` dentro del mismo `Box` — es lo
                                // que le permite a `Popup` (adentro de
                                // LayerTrashPanel) anclarse exactamente a
                                // este ícono en vez de centrarse en la
                                // pantalla. Ver el comentario de diseño en
                                // LayerTrashPanel, en LayerTrashScreen.kt.
                                if (showLayerTrashDialog) {
                                    LayerTrashPanel(
                                        items = state.trashedLayers,
                                        totalSizeBytes = state.trashSizeBytes,
                                        onRestoreSelected = { ids -> viewModel.restoreLayersFromTrash(ids) },
                                        onDeleteSelected = { ids -> viewModel.deleteLayersFromTrashPermanently(ids) },
                                        onEmptyTrash = { viewModel.emptyTrash() },
                                        onDismiss = { showLayerTrashDialog = false }
                                    )
                                }
                            }
                        }
                        // A PEDIDO DEL USUARIO + ver comentario grande en
                        // `EditorViewModel.beginLayerEditSession`: ahora que
                        // el ↩/↪ general SÍ puede revertir una sesión de
                        // Recolor/3D/Efectos en curso (el checkpoint que
                        // esa función deja al entrar al panel), hay que
                        // evitar que el usuario lo toque MIENTRAS esa
                        // sesión sigue abierta con sliders a medio mover —
                        // eso dejaría la imagen revertida por debajo con
                        // los sliders todavía mostrando valores de la
                        // sesión "fantasma". Así que: dentro de modo
                        // edición aislado, el ↩/↪ general queda
                        // deshabilitado, EXCEPTO en la categoría
                        // "Distorsión", que sí tiene su propio historial
                        // por-trazo pensado para usarse ahí mismo, en
                        // vivo (ver distortionBridge.onUndo/onRedo).
                        val headerUndoEnabled = when {
                            distortionBridge.active -> distortionBridge.canUndo
                            editModeLayerId != null -> false
                            else -> state.undoAvailable
                        }
                        IconButton(
                            onClick = {
                                // A PEDIDO DEL USUARIO: un solo control de
                                // deshacer/rehacer en toda la pantalla — si
                                // la categoría "Distorsión" está activa
                                // ahora mismo (`distortionBridge.active`,
                                // ver DistortionPanel/DistortionGestureBridge),
                                // este botón deshace el ÚLTIMO TRAZO de
                                // distorsión en vez del historial "de
                                // proyecto" (transform/keyframes/orden).
                                // Ya no hay un segundo par de flechas propio
                                // de Distorsión más abajo — ver el bloque
                                // eliminado en DistortionPanel.
                                if (distortionBridge.active) {
                                    distortionBridge.onUndo?.invoke()
                                } else {
                                    viewModel.undo()
                                }
                            },
                            enabled = headerUndoEnabled
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_undo),
                                contentDescription = "Deshacer",
                                // Ícono a color fijo (rojo): `Unspecified` evita que un tinte lo pise. La
                                // atenuación del estado deshabilitado se aplica con alpha, no con el tinte.
                                tint = Color.Unspecified,
                                modifier = Modifier.alpha(if (headerUndoEnabled) 1f else 0.3f)
                            )
                        }
                        val headerRedoEnabled = when {
                            distortionBridge.active -> distortionBridge.canRedo
                            editModeLayerId != null -> false
                            else -> state.redoAvailable
                        }
                        IconButton(
                            onClick = {
                                if (distortionBridge.active) {
                                    distortionBridge.onRedo?.invoke()
                                } else {
                                    viewModel.redo()
                                }
                            },
                            enabled = headerRedoEnabled
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_redo),
                                contentDescription = "Rehacer",
                                // Ícono a color fijo (verde): ver nota en Deshacer.
                                tint = Color.Unspecified,
                                modifier = Modifier.alpha(if (headerRedoEnabled) 1f else 0.3f)
                            )
                        }
                        IconButton(
                            onClick = { showExportDialog = true },
                            enabled = state.layers.isNotEmpty()
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_export),
                                contentDescription = "Exportar video",
                                tint = if (state.layers.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
            }
        }
        // --- floatingActionButton eliminado: el "+" (importar imagen) y la
        // "F" (importar fondo) que vivían acá abajo a la derecha ahora están
        // dentro del diálogo "Agregar pista" (opción "Imagen"), para no
        // duplicar puntos de entrada — antes de esto había DOS "+": uno acá
        // y otro en la línea de tiempo, y eso confundía. ---
    ) { padding ->
        // --- Envoltorio nuevo (panel lateral izquierdo de "Recolor"): antes
        // esta Column ERA el contenido completo del Scaffold. Ahora va
        // envuelta en un Box, así el panel angosto de Recolor (ver
        // RecolorFloatingWindow más abajo, y su definición junto a
        // LayerColorEditPanel) puede dibujarse COMO HERMANO de toda esta
        // Column — cubriendo con `fillMaxHeight()` el alto REAL combinado
        // de preview + línea de tiempo, pegado al borde izquierdo de la
        // pantalla, sin desplazar ni recortar nada de lo que ya había.
        Box(
            modifier = Modifier
                .padding(padding)
                // API 36: con borde a borde el teclado ya no redimensiona la ventana, llega como inset IME.
                // `consumeWindowInsets(padding)` evita contar dos veces la barra de navegación (ya incluida
                // en `padding`) y `imePadding()` reproduce el "adjustResize" que esta pantalla tenía antes.
                .consumeWindowInsets(padding)
                .imePadding()
                .fillMaxSize()
                // BUG REAL corregido (ver el comentario grande sobre
                // `floatingWindowAreaSizePx`, junto a su declaración más
                // arriba): este es el área REAL — ya con el `padding` del
                // Scaffold restado — donde viven las tres ventanas
                // flotantes y sus íconos minimizados. Medirla acá, en el
                // mismo Box que las contiene, es lo único que le da a
                // [FloatingToolWindow] un límite verdadero contra el cual
                // recortar `offsetPx`, en vez de un número adivinado.
                .onSizeChanged { floatingWindowAreaSizePx = it }
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            // --- Preview FIJO: siempre visible, no se va con el scroll de los controles ---
            // --- Sincronización canvas -> timeline: tocar una imagen en el
            // preview selecciona su capa correspondiente abajo (antes solo
            // funcionaba al revés, tocando la fila del timeline). Va en un
            // pointerInput SEPARADO del de arrastrar/pellizcar de más
            // arriba — ambos conviven sobre el mismo Box sin pisarse,
            // mismo patrón ya usado en el resto de la app (ver
            // ColorWheelPicker en LayerDialogs.kt). Usa rememberUpdatedState
            // para leer siempre la lista de capas y el playhead MÁS
            // RECIENTES: la lambda de detectTapGestures se arma una sola
            // vez (key = Unit) y queda viva mientras dure la pantalla, así
            // que sin esto el hit-test terminaría comparando el toque
            // contra datos viejos — el mismo bug de closure obsoleto que
            // se corrigió antes en la lupa del selector de color.
            //
            // Selección + arrastre en un solo toque continuo, como
            // cualquier editor mobile profesional (CapCut, Canva): tocar
            // una capa DISTINTA la selecciona Y la deja arrastrar/
            // pellizcar/rotar de inmediato, sin soltar el dedo. La caja
            // de hit-test es el margen COMPLETO de la capa (ver
            // hitTestLayerAt), no su contenido pintado — así la selección
            // es siempre predecible sin importar la forma o el tamaño de
            // lo que se ve dentro del PNG. El pan/zoom/rotación de varios
            // dedos se calcula a mano
            // (centroide, distancia promedio, ángulo entre los primeros
            // dos dedos) en vez de reusar detectTransformGestures, porque
            // esa función arma su PROPIO ciclo de "primer toque" por
            // dentro — no se puede encadenar a mitad de un gesto que ya
            // empezamos a procesar nosotros mismos más arriba.
            val latestLayersForHitTest = rememberUpdatedState(state.layers)
            val latestPlayheadForHitTest = rememberUpdatedState(state.playheadMs)
            val latestSelectedLayerId = rememberUpdatedState(selectedLayer?.id)
            val latestSelectedLayerForDrag = rememberUpdatedState(selectedLayer)
            val hitTestBoxSize = remember { mutableStateOf(IntSize.Zero) }
            // Ajuste de la vista de edición: cuando el visor cambia de tamaño (entrar al modo edición, girar la
            // tablet, abrir el teclado) y el usuario aún no hizo zoom a mano, la imagen se reajusta. Si ya hizo
            // zoom, se respeta (ver EditViewSession.shouldApplyFit). No toca la capa del proyecto.
            LaunchedEffect(editModeLayerId, hitTestBoxSize.value, selectedLayer?.widthPx, selectedLayer?.heightPx) {
                val session = editViewSession ?: return@LaunchedEffect
                val layer = viewModel.currentSelectedLayer()?.takeIf { it.id == editModeLayerId }
                    ?: return@LaunchedEffect
                if (!session.shouldApplyFit(scale)) return@LaunchedEffect
                val viewport = hitTestBoxSize.value
                val fit = EditViewFit.fitScale(
                    imageWidthPx = layer.widthPx,
                    imageHeightPx = layer.heightPx,
                    viewportWidthPx = viewport.width,
                    viewportHeightPx = viewport.height,
                    scaleX = scaleX,
                    scaleY = scaleY,
                    rotationDeg = rotation,
                    parallaxFactor = layer.parallaxFactor
                ) ?: return@LaunchedEffect
                translateX = 0f
                translateY = 0f
                scale = fit
                session.markFitApplied(fit)
            }
            // Bandera siempre-actualizada de si el cuentagotas está
            // activo AHORA — necesaria para el guard de más abajo. Va en
            // rememberUpdatedState (no se lee `eyedropperActiveForLayerId`
            // directo) por el mismo motivo de siempre: este pointerInput
            // vive en una corrutina de larga vida (key = Unit) que no se
            // reinicia en cada recomposición, así que leerla directo
            // adentro daría un valor viejo "congelado" del momento en que
            // arrancó la corrutina.
            val latestEyedropperActive = rememberUpdatedState(eyedropperActiveForLayerId != null)
            // Bandera siempre-actualizada de si "Edición > Imagen" está
            // activada (ver menú EdicionMenu, arriba del ícono Grabar).
            // Mismo motivo que latestEyedropperActive: este pointerInput
            // vive en una corrutina de larga vida (key = Unit), así que
            // leer edicionImagenChecked directo adentro daría el valor
            // "congelado" del momento en que arrancó el gesto. Con esto
            // apagado, la capa sigue pudiéndose ARRASTRAR con un dedo
            // (mover de lugar), pero el pellizco de dos dedos NO
            // escala ni rota — queda "estática" salvo por la posición,
            // tal como pediste.
            val latestEdicionImagenEnabled = rememberUpdatedState(edicionImagenChecked)
            // Mismo motivo: mientras el modo reordenar manijas está
            // activo, el canvas queda "congelado" — este gesto de larga
            // vida necesita el valor MÁS RECIENTE de `reorderMode` para
            // bloquear selección/arrastre/pellizco de la capa (ver el
            // guard más abajo, justo antes del hit-test de selección
            // normal).
            val latestReorderModeEnabled = rememberUpdatedState(reorderMode)
            // Callback para "reemplazar imagen" del doble-tap — ver más
            // abajo, cerca de tapSlopPx. rememberUpdatedState por el mismo
            // motivo de siempre: esta lambda vive dentro del pointerInput
            // de larga vida (key = Unit).
            val latestOnReplaceImageClick = rememberUpdatedState(onReplaceImageClick)
            // Igual criterio: GLPreview.getLayers corre en el hilo de GL,
            // así que el filtro de "modo edición" (aislar una sola capa)
            // necesita leer el valor MÁS RECIENTE, no el que tenía la
            // composición cuando se creó el lambda.
            val latestEditModeLayerId = rememberUpdatedState(editModeLayerId)
            // --- Snap magnético a cuadrícula (ver bloque de arrastre más
            // abajo, cerca de "translateX = (translateX + ..."): mismos
            // 3 valores de grilla (gridEnabled/gridShape/gridSpec) que
            // arriba, pero envueltos en rememberUpdatedState porque el
            // pointerInput de este Box es de larga vida (key = Unit, no
            // se reinicia en cada recomposición) — leerlos directo acá
            // adentro daría el valor "congelado" del momento en que
            // arrancó el gesto, igual que con latestEdicionImagenEnabled.
            val latestGridEnabledForSnap = rememberUpdatedState(gridEnabled)
            val latestGridShapeForSnap = rememberUpdatedState(gridShape)
            val latestGridSpecForSnap = rememberUpdatedState(gridSpec)
            val latestGridSnapEnabledForSnap = rememberUpdatedState(gridSnapEnabled)
            // --- ADR-005, Fase F: el "slot" del preview ---
            // Este Box de afuera ocupa EXACTAMENTE el mismo espacio que
            // antes ocupaba el propio canvas (ancho completo + el resto
            // de la Column cuando `canvasFillsScreen`, o el 46% del alto
            // en el modo normal) — ese envoltorio de tamaño NO cambia con
            // esta fase, solo se mueve un nivel hacia afuera. Lo nuevo es
            // que ahora hace de "letterbox": pinta de negro el sobrante
            // cuando la forma real del Canvas del proyecto no llena el
            // slot (por ejemplo, un Canvas cuadrado dentro de un slot más
            // ancho que alto), en vez de dejar que el canvas de adentro
            // se estire fuera de su aspecto real.
            // AJUSTE (a pedido, con captura): el banner de la papelera
            // dejó de ser un ítem más de este Column con su propia fila
            // (eso exponía el fondo oscuro normal de la pantalla a los
            // costados de la pastilla, leyéndose como "otro header" no
            // deseado). Ahora es un HERMANO superpuesto dentro de este
            // mismo Box exterior, alineado arriba — flota directamente
            // sobre el lienzo verde, sin reservar ninguna fila propia. El
            // Box exterior de acá abajo pasó a encargarse únicamente del
            // tamaño (weight/fillMaxHeight, que solo tiene efecto como
            // hijo directo del Column); el que tenía fondo negro +
            // pointerInput de deseleccionar pasó a ser el hijo interno,
            // sin ningún otro cambio de comportamiento.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (canvasFillsScreen) Modifier.weight(1f)
                        else Modifier.fillMaxHeight(0.46f)
                    )
            ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    // --- ARREGLADO: tocar la franja negra de "letterbox"
                    // (fuera del rectángulo del Canvas real, cuando su
                    // aspecto no llena este slot — ver comentario de
                    // ADR-005/Fase F arriba) no hacía NADA: el marco
                    // morado de selección se quedaba pegado igual que el
                    // bug ya arreglado para un hueco vacío DENTRO del
                    // canvas (ver el otro `viewModel.clearSelection()`,
                    // más abajo en el `pointerInput` del Box hijo). Pasaba
                    // porque toda esa lógica de tap-para-deseleccionar
                    // vive en el `pointerInput` del Box de ADENTRO — un
                    // toque en esta franja negra, al caer fuera de sus
                    // límites de layout, nunca llega ahí. Mismo criterio
                    // (toque simple, no arrastre — `detectTapGestures` ya
                    // filtra eso por su cuenta), acá aplicado al slot de
                    // afuera: cualquier toque genuino sobre esta franja
                    // limpia la selección igual que tocar un hueco vacío
                    // adentro del lienzo.
                    .pointerInput(Unit) {
                        detectTapGestures {
                            selectedAudioTrackId = null
                            viewModel.clearSelection()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
            // --- ADR-005, Fase F: el Canvas real ---
            // Antes este Box heredaba el ancho/alto del slot de arriba
            // sin relación con el aspecto elegido al crear el proyecto —
            // el área de edición nunca tuvo, en ningún momento, la forma
            // del Canvas real (ver ADR-005, sección "Contexto"). Ahora
            // `.aspectRatio(state.canvas.aspect.ratio)` fuerza esa forma:
            // como el Box padre de arriba usa `contentAlignment` (no
            // `matchParentSize`), este hijo se mide con restricciones
            // SUELTAS (máximo = tamaño del slot, mínimo = 0), así que
            // `aspectRatio` puede elegir el lado correcto (ancho o alto)
            // para caber ENTERO dentro del slot sin deformarse, y
            // `contentAlignment = Alignment.Center` de arriba lo centra —
            // de ahí sale el letterboxing, sin cálculo manual aparte.
            //
            // Esto es seguro para el hit-test/arrastre de capas y para
            // GLPreview/la cuadrícula: todos ellos ya leen el tamaño real
            // y medido de este Box a través de `hitTestBoxSize`
            // (`.onSizeChanged` de acá abajo), nunca un valor fijo o
            // heredado del slot — así que si el Canvas achica este Box
            // por el letterboxing, hit-test/GLPreview/grid se adaptan
            // solos, sin tocar ese código (ver ADR-005, "Consecuencias").
            Box(
                modifier = Modifier
                    // AUDITORÍA — "carga escalonada / el lienzo cambia de
                    // tamaño solo al reabrir un proyecto" (a pedido
                    // explícito del cliente, con capturas): `state.canvas`
                    // arranca en el default de `EditorUiState`
                    // (1080×1920, formato REELS) y recién se actualiza al
                    // Canvas REAL guardado (p. ej. "IMAX") cuando
                    // `EditorViewModel.init` termina de leer el disco —
                    // ver `isLoadingProject`/`canvas` en el mismo `copy()`
                    // del bloque `init`, se actualizan siempre juntos y a
                    // la vez. Antes, `.aspectRatio(state.canvas.aspect.
                    // ratio)` se aplicaba SIEMPRE, sin condición: este Box
                    // se medía y se dibujaba con la forma del default
                    // (1080×1920) durante toda la carga —el overlay verde
                    // de "cargando" (ver `canvasFullyPainted` más abajo)
                    // tapaba el CONTENIDO, pero no el CONTORNO: el
                    // rectángulo en sí ya tenía la forma equivocada— y
                    // recién tomaba la forma correcta cuando `state.canvas`
                    // se actualizaba, un instante después. Ese cambio de
                    // forma, con el overlay puesto, es exactamente el
                    // "primero carga chico, después grande" que se ve a
                    // simple vista al reabrir un proyecto guardado en un
                    // formato distinto del default (como "IMAX").
                    //
                    // Mientras `isLoadingProject` sigue en `true`, este Box
                    // llena el slot completo (`fillMaxSize()`) en vez de
                    // adoptar una forma específica — ninguna forma
                    // "genérica de carga" sugiere un formato equivocado,
                    // porque no sugiere ningún formato. Apenas
                    // `isLoadingProject` pasa a `false`, `state.canvas` YA
                    // es el real (mismo `copy()`, nunca llega uno sin el
                    // otro) — así que el único cambio de forma que el
                    // usuario puede llegar a percibir es UNO solo, directo
                    // al formato final correcto, nunca "el chico, después
                    // el grande".
                    .let { base ->
                        // En modo edición el verde ya no es "el lienzo" sino el fondo de trabajo: ocupa toda el área
                        // (sin franjas negras) y la imagen se ajusta a ella (ver EditViewFit). Fuera del modo
                        // edición se conserva la forma exacta del lienzo del proyecto.
                        if (state.isLoadingProject || editModeLayerId != null) base.fillMaxSize()
                        else base.aspectRatio(state.canvas.aspect.ratio)
                    }
                    .background(Color(EditViewportBackdrop.behindSurfaceArgb(editModeLayerId != null, editBackdrop)))
                    .onSizeChanged { hitTestBoxSize.value = it }
                    .pointerInput(Unit) {
                        // Doble-tap para reemplazar imagen: estas dos
                        // variables viven ACÁ afuera (no adentro del
                        // bloque de awaitEachGesture, que se reinicia en
                        // cada ciclo de gesto) para poder comparar el
                        // toque de un gesto contra el toque del gesto
                        // ANTERIOR y así detectar el segundo tap. Funciona
                        // con "Edición > Imagen" activada o apagada, tal
                        // como se pidió.
                        var lastImageTapAtMs = 0L
                        var lastImageTapLayerId: String? = null
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // --- ARREGLADO: con el cuentagotas activo, este
                            // mismo toque es del overlay de arriba (ver
                            // "Cuentagotas: overlay..." más abajo en el
                            // árbol), NO de seleccionar/arrastrar una capa.
                            // Antes, como este Box usa
                            // `requireUnconsumed = false` a propósito (para
                            // no pelearse con otros gestos), terminaba
                            // procesando el toque IGUAL aunque el overlay ya
                            // lo hubiera consumido — por eso, al usar el
                            // cuentagotas sobre una imagen, esa imagen
                            // quedaba seleccionada y se arrastraba en vez de
                            // solo tomar el color. Ahora se sale de una,
                            // sin tocar nada del gesto, y se lo deja
                            // enteramente al overlay del cuentagotas.
                            if (latestEyedropperActive.value) return@awaitEachGesture

                            // --- Si hay un mini-menú flotante abierto (Editar /
                            // Restablecer / Solo aquí-Todos), este gesto del
                            // canvas se ignora por completo. Motivo: el
                            // `awaitFirstDown(requireUnconsumed = false)` de
                            // arriba, a propósito, NO chequea si Compose ya
                            // consumió el toque más arriba (para no pelearse
                            // con otros gestos) — así que, sin este freno, un
                            // toque en un elemento de Compose DENTRO de esos
                            // paneles (como el ícono "i" de "Restablecer")
                            // también dispara la detección de manijas de acá
                            // abajo. Si las manijas están muy juntas
                            // (personaje chico / muy alejado en zoom), ese
                            // mismo toque puede caer dentro del radio de una
                            // manija real y alternarla — cerrando el panel
                            // entero en vez de solo tocar el ícono "i" (el bug
                            // reportado: "toco el ícono de descripción y no
                            // sale nada, se cierra la ventana"). Mientras
                            // cualquiera de estos dos paneles esté abierto,
                            // la única forma de interactuar es a través de su
                            // propia UI de Compose, no del canvas de abajo.
                            // (La manija "esquina sup. izquierda" ya no abre
                            // ningún panel — entra directo a modo edición al
                            // tocarla — así que no participa de este freno.)
                            if (showReorderScopeMenu || showRestoreOptionsMenu) {
                                return@awaitEachGesture
                            }

                            // --- Modo orbital 3D (pestaña "3D" del modo
                            // edición dedicado activa — ver
                            // [Extrude3DGestureBridge]): gesto COMPLETAMENTE
                            // aparte del de abajo, con return temprano,
                            // porque acá nunca hay nada más que hacer con el
                            // toque — nunca cambia de capa (el aislamiento
                            // del modo edición ya deja una sola visible),
                            // nunca hay manijas (no se dibujan, ver el
                            // `if` del marco más arriba) y nunca dispara el
                            // doble-tap de reemplazar imagen. Un dedo (o el
                            // centroide de varios) orbita el cuerpo 3D;
                            // desde el segundo dedo en adelante, además,
                            // pellizcar sigue agrandando/achicando la capa
                            // igual que en cualquier otro modo ("que sí
                            // funcione el zoom con los dedos") y el giro
                            // entre los dos dedos mueve la Rotación Z.
                            if (extrude3DBridge.active) {
                                down.consume()
                                var prevCentroid: Offset? = null
                                var prevSpan: Float? = null
                                var prevAngle: Float? = null
                                var prevPressedCount = 0
                                var lastCommitAtMs = 0L
                                var pendingCommit = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break

                                    var sumX = 0f; var sumY = 0f
                                    for (c in pressed) { sumX += c.position.x; sumY += c.position.y }
                                    val centroid = Offset(sumX / pressed.size, sumY / pressed.size)
                                    val fingerCountChanged = pressed.size != prevPressedCount

                                    if (prevCentroid != null && !fingerCountChanged) {
                                        val boxWidth = size.width.toFloat().coerceAtLeast(1f)
                                        val boxHeight = size.height.toFloat().coerceAtLeast(1f)
                                        val panDx = centroid.x - prevCentroid.x
                                        val panDy = centroid.y - prevCentroid.y
                                        // Sensibilidad proporcional al tamaño
                                        // del canvas: recorrerlo entero de
                                        // lado a lado gira 180°, el mismo
                                        // recorrido que el rango completo de
                                        // los sliders — se siente
                                        // "1 a 1" con el dedo en vez de un
                                        // número mágico fijo en px.
                                        val dxDeg = (panDx / boxWidth) * 180f
                                        val dyDeg = (panDy / boxHeight) * 180f
                                        extrude3DBridge.onOrbitDrag?.invoke(dxDeg, dyDeg)

                                        if (pressed.size >= 2) {
                                            var sumDist = 0f
                                            for (c in pressed) sumDist += hypot(c.position.x - centroid.x, c.position.y - centroid.y)
                                            val span = sumDist / pressed.size
                                            val ps = prevSpan
                                            if (ps != null && ps > 1f) {
                                                scale = (scale * (span / ps)).coerceIn(MIN_LAYER_SCALE, MAX_LAYER_SCALE)
                                            }
                                            prevSpan = span

                                            val a = pressed[0].position
                                            val b = pressed[1].position
                                            val angle = Math.toDegrees(
                                                atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())
                                            ).toFloat()
                                            val pa = prevAngle
                                            if (pa != null) {
                                                var deltaAngle = angle - pa
                                                if (deltaAngle > 180f) deltaAngle -= 360f
                                                if (deltaAngle < -180f) deltaAngle += 360f
                                                extrude3DBridge.onTwistDrag?.invoke(deltaAngle)
                                            }
                                            prevAngle = angle
                                        } else {
                                            prevSpan = null
                                            prevAngle = null
                                        }

                                        pendingCommit = true
                                        val now = System.currentTimeMillis()
                                        if (now - lastCommitAtMs >= 120L) {
                                            commitLiveFrame(); lastCommitAtMs = now; pendingCommit = false
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    } else if (fingerCountChanged) {
                                        prevSpan = null
                                        prevAngle = null
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                    prevCentroid = centroid
                                    prevPressedCount = pressed.size
                                }
                                if (pendingCommit) commitLiveFrame()
                                return@awaitEachGesture
                            }

                            // --- Categoría "Distorsión" activa (dentro de "Efectos"
                            // — ver [DistortionGestureBridge] y DistortionPanel): mismo
                            // criterio de gesto aparte con return temprano que el
                            // bloque de arriba, pero con la mitad opuesta del reparto
                            // de dedos — acá 1 SOLO dedo pinta un trazo (el motor de
                            // deformación necesita un camino continuo, no un
                            // centroide de varios dedos), y desde el 2do dedo en
                            // adelante el gesto pasa a mover/escalar/rotar la capa
                            // con total libertad (pellizco + giro entre dos dedos),
                            // exactamente como en cualquier otro modo — así el
                            // usuario puede alejar el zoom para pintar una zona
                            // grande sin tener que salir del pincel activo.
                            //
                            // ARREGLADO: antes este bloque capturaba CUALQUIER primer
                            // toque como inicio de trazo, sin revisar si cayó sobre una
                            // de las 8 manijas del marco (✓ confirmar, × cancelar,
                            // flechas de resize, restaurar, reordenar) — esas manijas
                            // quedaban invisibles para el gesto (parecían "bloqueadas",
                            // el toque nunca llegaba al bloque de manijas de más abajo).
                            // Ahora se prueban las 8 posiciones PRIMERO (mismo cálculo
                            // de encuadre que usa el marco real, vía
                            // [layerBoundingQuadPx]) y, si el toque cae en alguna, este
                            // bloque no consume nada y deja caer el gesto al manejo de
                            // manijas normal de más abajo — pintar solo se activa si el
                            // toque no fue sobre ninguna manija.
                            if (distortionBridge.active) {
                                val editLayerForHandles = latestSelectedLayerForDrag.value
                                val touchedAHandle = if (editLayerForHandles == null) {
                                    false
                                } else {
                                    val corners = layerBoundingQuadPx(
                                        translateX = translateX,
                                        translateY = translateY,
                                        scaleVal = scale,
                                        rotationDeg = rotation,
                                        parallaxFactor = editLayerForHandles.parallaxFactor,
                                        layerWidthPx = editLayerForHandles.widthPx,
                                        layerHeightPx = editLayerForHandles.heightPx,
                                        boxWidthPx = size.width.toFloat(),
                                        boxHeightPx = size.height.toFloat(),
                                        scaleXVal = scaleX,
                                        scaleYVal = scaleY,
                                        tiltXDeg = tiltX,
                                        tiltYDeg = tiltY,
                                        dollyZoom = dollyZoom
                                    )
                                    if (corners != null && corners.size == 4) {
                                        // Mismo recorte ("clamp") que usan el
                                        // dibujo real y el hit-test principal
                                        // de más abajo (ver [clampedHandleSlots])
                                        // — así una manija que el usuario ve
                                        // pegada al borde de la pantalla se
                                        // detecta acá en su posición VISIBLE
                                        // real, no en la posición geométrica
                                        // cruda de la capa (que puede estar
                                        // fuera de pantalla). MISMA constante
                                        // que el resto de los 3 sitios — ver
                                        // [HANDLE_BADGE_CLAMP_MARGIN_DP].
                                        val marginPx = HANDLE_BADGE_CLAMP_MARGIN_DP.toPx()
                                        val slots = clampedHandleSlots(
                                            corners,
                                            Size(size.width.toFloat(), size.height.toFloat()),
                                            marginPx
                                        ).values
                                        val touchRadiusPx = 20.dp.toPx()
                                        slots.any { (down.position - it).getDistance() <= touchRadiusPx }
                                    } else {
                                        false
                                    }
                                }
                                if (!touchedAHandle) {
                                    down.consume()
                                    var isPainting = false
                                    var prevSpan: Float? = null
                                    var prevAngle: Float? = null
                                    var prevPressedCount = 0
                                    var lastCommitAtMs = 0L
                                    val editLayerForUv = latestSelectedLayerForDrag.value
                                    fun mapToUv(pos: Offset): Offset? {
                                        val l = editLayerForUv ?: return null
                                        return screenPointToLayerUv(
                                            point = pos,
                                            boxWidthPx = size.width.toFloat(),
                                            boxHeightPx = size.height.toFloat(),
                                            translateX = translateX,
                                            translateY = translateY,
                                            scaleVal = scale,
                                            rotationDeg = rotation,
                                            parallaxFactor = l.parallaxFactor,
                                            layerWidthPx = l.widthPx,
                                            layerHeightPx = l.heightPx,
                                            scaleXVal = scaleX,
                                            scaleYVal = scaleY,
                                            tiltXDeg = tiltX,
                                            tiltYDeg = tiltY,
                                            dollyZoom = dollyZoom
                                        )
                                    }
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) break

                                        if (pressed.size == 1) {
                                            val uv = mapToUv(pressed[0].position)
                                            if (prevPressedCount != 1) {
                                                // Recién queda (o arranca) un solo dedo:
                                                // se cierra cualquier trazo anterior (por
                                                // si se venía de pellizcar con 2 dedos) y
                                                // arranca uno nuevo.
                                                if (isPainting) distortionBridge.onStrokeEnd?.invoke()
                                                if (uv != null) {
                                                    distortionBridge.onStrokeStart?.invoke(uv)
                                                    isPainting = true
                                                }
                                            } else if (uv != null && isPainting) {
                                                distortionBridge.onStrokeMove?.invoke(uv)
                                            }
                                            prevSpan = null
                                            prevAngle = null
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        } else {
                                            if (isPainting) {
                                                distortionBridge.onStrokeEnd?.invoke()
                                                isPainting = false
                                            }
                                            var sumX = 0f; var sumY = 0f
                                            for (c in pressed) { sumX += c.position.x; sumY += c.position.y }
                                            val centroid = Offset(sumX / pressed.size, sumY / pressed.size)
                                            if (prevPressedCount == pressed.size) {
                                                var sumDist = 0f
                                                for (c in pressed) sumDist += hypot(c.position.x - centroid.x, c.position.y - centroid.y)
                                                val span = sumDist / pressed.size
                                                val ps = prevSpan
                                                if (ps != null && ps > 1f) {
                                                    scale = (scale * (span / ps)).coerceIn(MIN_LAYER_SCALE, MAX_LAYER_SCALE)
                                                }
                                                prevSpan = span

                                                val a = pressed[0].position
                                                val b = pressed[1].position
                                                val angle = Math.toDegrees(
                                                    atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())
                                                ).toFloat()
                                                val pa = prevAngle
                                                if (pa != null) {
                                                    var deltaAngle = angle - pa
                                                    if (deltaAngle > 180f) deltaAngle -= 360f
                                                    if (deltaAngle < -180f) deltaAngle += 360f
                                                    rotation += deltaAngle
                                                }
                                                prevAngle = angle

                                                val now = System.currentTimeMillis()
                                                if (now - lastCommitAtMs >= 120L) {
                                                    commitLiveFrame(); lastCommitAtMs = now
                                                }
                                            } else {
                                                prevSpan = null
                                                prevAngle = null
                                            }
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        }
                                        prevPressedCount = pressed.size
                                    }
                                    if (isPainting) distortionBridge.onStrokeEnd?.invoke()
                                    commitLiveFrame()
                                    return@awaitEachGesture
                                }
                            }

                            val boxSize = hitTestBoxSize.value
                            // --- ARREGLADO (reemplaza el "congelado" total
                            // de antes): mientras el modo "Editando imagen"
                            // está activo (`editModeLayerId`), el hit-test
                            // de toques se restringe a SOLO esa capa — las
                            // demás (aunque no se dibujen, ver `getLayers`
                            // de GLPreview) quedan afuera de la lista que
                            // se le pasa a `hitTestLayerAt`, así que un
                            // toque nunca puede "encontrar" otra capa ni el
                            // fondo se confunde con una selección real. Con
                            // esto, `hitLayerId` de acá para abajo solo
                            // puede ser la capa editada o `null` (hueco
                            // vacío) — nunca otra capa — así que TODO el
                            // código de selección/arrastre/pellizco/giro de
                            // más abajo puede seguir funcionando SIN
                            // cambios y sin riesgo de saltar a otra capa ni
                            // salir del modo: sigue operando siempre sobre
                            // la misma capa aislada, con la misma libertad
                            // de gestos que una capa normal (pedido
                            // explícito: "esto es muy limitado, devuelve
                            // esa flexibilidad").
                            val editIdForHitTest = latestEditModeLayerId.value
                            val hitTestLayers = if (editIdForHitTest != null) {
                                latestLayersForHitTest.value.filter { it.id == editIdForHitTest }
                            } else {
                                latestLayersForHitTest.value
                            }
                            val hitLayerId = hitTestLayerAt(
                                tapOffset = down.position,
                                boxWidthPx = boxSize.width.toFloat(),
                                boxHeightPx = boxSize.height.toFloat(),
                                layers = hitTestLayers,
                                playheadMs = latestPlayheadForHitTest.value,
                                preferredLayerId = latestSelectedLayerId.value
                            )

                            // --- Manijas de "Edición > Imagen" (6 por capa,
                            // ver EdicionMenu arriba del ícono Grabar): se
                            // prueban ANTES que la selección/arrastre normal
                            // de más abajo, y SOLO contra la capa YA
                            // seleccionada — tocar una manija nunca cambia
                            // de capa, siempre actúa sobre la que se estaba
                            // editando. Si el modo está apagado no hay
                            // manijas dibujadas (ver el Canvas más abajo),
                            // así que tampoco deben responder a toques acá.
                            //
                            // A PEDIDO EXPLÍCITO DEL USUARIO — BUG VISUAL
                            // corregido (reportado con captura): estas 8
                            // manijas son indispensables en el canvas
                            // PRINCIPAL (línea de tiempo) — eso queda 100%
                            // sin tocar. Pero dentro del modo edición
                            // aislado de una capa (`editModeLayerId` —
                            // la ventana de pantalla completa con las
                            // pestañas Color/3D/Efecto), esas mismas 8
                            // manijas se reordenan de otra forma (ver los
                            // paneles flotantes de esa vista) y quedaban
                            // superpuestas sobre el marco, viéndose
                            // "sucias" — el pedido explícito fue: ahí
                            // adentro, marco limpio (solo el rectángulo
                            // azul, ver el Canvas de dibujo más abajo) y
                            // nada de manijas para tocar.
                            // `latestEditModeLayerId.value == null` es
                            // justo "no estoy en esa vista aislada" — con
                            // eso solo, ni se prueban estas 8
                            // manijas ni [hitsRole] de acá abajo puede
                            // dispararse, así que el toque cae directo al
                            // arrastre/pellizco genérico de más abajo,
                            // exactamente como cualquier hueco vacío del
                            // canvas.
                            if (latestEdicionImagenEnabled.value && latestEditModeLayerId.value == null) {
                                val sel = latestSelectedLayerForDrag.value
                                if (sel != null && !sel.locked) {
                                    val handleCorners = layerBoundingQuadPx(
                                        translateX = translateX,
                                        translateY = translateY,
                                        scaleVal = scale,
                                        rotationDeg = rotation,
                                        parallaxFactor = sel.parallaxFactor,
                                        layerWidthPx = sel.widthPx,
                                        layerHeightPx = sel.heightPx,
                                        boxWidthPx = boxSize.width.toFloat(),
                                        boxHeightPx = boxSize.height.toFloat(),
                                        scaleXVal = scaleX,
                                        scaleYVal = scaleY,
                                        tiltXDeg = tiltX,
                                        tiltYDeg = tiltY,
                                        dollyZoom = dollyZoom
                                    )
                                    if (handleCorners != null && handleCorners.size == 4) {
                                        // El centro real de la capa (para las
                                        // matemáticas de rotar/escalar más
                                        // abajo) tiene que seguir siendo el
                                        // geométrico de verdad — NUNCA se
                                        // recorta, a diferencia de las 8
                                        // manijas (ver comentario grande junto
                                        // a [clampedHandleSlots]): rotar/
                                        // escalar necesita el centro real de
                                        // la capa, sea cual sea, esté o no
                                        // visible en pantalla.
                                        val centerPx = Offset(
                                            (handleCorners[0].x + handleCorners[2].x) / 2f,
                                            (handleCorners[0].y + handleCorners[2].y) / 2f
                                        )
                                        val touchRadiusPx = 20.dp.toPx()
                                        fun hits(p: Offset) = (down.position - p).getDistance() <= touchRadiusPx

                                        // --- Único mapa con las 8 posiciones físicas (las 7
                                        // intercambiables de siempre + la que antes era la fija de
                                        // reordenar) — antes había TRES copias de este mismo mapa
                                        // repetidas más abajo (una para el arrastre de reordenar,
                                        // otra para resolver `hitsRole`); unificarlas en una sola
                                        // evita que agregar esta 8va posición dependa de mantener
                                        // sincronizadas copias sueltas.
                                        //
                                        // ARREGLADO A PEDIDO (captura real: manijas que
                                        // "desaparecen" cerca del borde de la pantalla) — ahora pasa
                                        // por [clampedHandleSlots] para que la posición donde se
                                        // detecta el toque coincida SIEMPRE con la posición donde
                                        // realmente se dibuja la manija (ver el Canvas de dibujo,
                                        // más abajo, que usa la misma función Y LA MISMA
                                        // constante — [HANDLE_BADGE_CLAMP_MARGIN_DP] — para el
                                        // margen; antes este sitio usaba solo el "colchón" (16dp)
                                        // sin sumar el radio+anillo real del badge, un desfase
                                        // real entre dónde se ve la manija y dónde había que
                                        // tocarla).
                                        val marginPx = HANDLE_BADGE_CLAMP_MARGIN_DP.toPx()
                                        val slotOffsets = clampedHandleSlots(
                                            handleCorners,
                                            Size(boxSize.width.toFloat(), boxSize.height.toFloat()),
                                            marginPx
                                        )

                                        // Dónde vive AHORA la manija de reordenar (rol REORDER):
                                        // el borrador en vivo si ya se está reordenando, si no el
                                        // orden guardado (por-capa o global). Si por algún motivo
                                        // el orden vigente no tuviera el rol REORDER asignado a
                                        // ninguna posición (no debería pasar, `DEFAULT_HANDLE_ORDER`
                                        // siempre lo incluye), cae a `leftMid` como red de
                                        // seguridad.
                                        val orderForReorderLookup = if (reorderMode) (reorderDraftOrder ?: effectiveHandleOrder(sel.id)) else effectiveHandleOrder(sel.id)
                                        val reorderPos = orderForReorderLookup.entries.firstOrNull { it.value == LayerHandleRole.REORDER }?.key
                                        val reorderHandleOffset = reorderPos?.let { slotOffsets[it] } ?: slotOffsets.getValue(HandlePosition.LEFT_MID)
                                        // Dónde vive AHORA la manija "eliminar capa" (rol DELETE,
                                        // el ícono ×): se usa más abajo para que, SOLO mientras el
                                        // modo reordenar está activo, esta misma × sirva para
                                        // CANCELAR el reordenamiento en vez de borrar la capa (ver
                                        // el bloque justo después del confirmar/abrir de la manija
                                        // de reordenar). Fuera del modo reordenar, la × sigue
                                        // funcionando exactamente igual que siempre — ver
                                        // `hitsRole(LayerHandleRole.DELETE)` más abajo.
                                        val deletePos = orderForReorderLookup.entries.firstOrNull { it.value == LayerHandleRole.DELETE }?.key
                                        val deleteHandleOffset = deletePos?.let { slotOffsets[it] }

                                        // La manija de reordenar es SIEMPRE la primera en probarse
                                        // — dondequiera que esté ahora mismo — y su función cambia
                                        // según el modo:
                                        // - Modo apagado: abre la mini-ventana "Solo aquí"/"Todos".
                                        // - Modo prendido: es una manija MÁS del sistema de
                                        //   intercambio (ver comentario grande más arriba, junto a
                                        //   `leftMid`) — puede recibir un TAP simple (confirma el
                                        //   borrador y sale del modo, ícono check de siempre) o un
                                        //   ARRASTRE (la intercambia de posición con otra manija,
                                        //   sin confirmar ni salir, igual que las otras 7).
                                        //   ARREGLADO A PEDIDO ("activado el reordenamiento, unos
                                        //   milisegundos apretando el ícono Reordenar/check y no se
                                        //   puede arrastrar como los otros"): antes CUALQUIER toque
                                        //   acá confirmaba de una en el `down`, sin esperar a ver si
                                        //   el dedo se movía — por eso nunca llegaba a dispararse el
                                        //   arrastre. Ahora se sigue el MISMO patrón que el bloque de
                                        //   arrastre genérico de más abajo: se espera a soltar el
                                        //   dedo y recién ahí, según si hubo desplazamiento real o
                                        //   no, se decide entre confirmar (tap) o intercambiar
                                        //   (arrastre).
                                        if (hits(reorderHandleOffset)) {
                                            down.consume()
                                            if (reorderMode) {
                                                val startSlot = reorderPos
                                                reorderDragFromPosition = startSlot
                                                reorderDragOffset = down.position
                                                var released = down.position
                                                while (true) {
                                                    val ev = awaitPointerEvent()
                                                    val pr = ev.changes.filter { it.pressed }
                                                    if (pr.isEmpty()) break
                                                    released = pr[0].position
                                                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                                    reorderDragOffset = released
                                                }
                                                reorderDragFromPosition = null

                                                if ((released - down.position).getDistance() <= touchRadiusPx) {
                                                    // TAP simple (se soltó donde mismo): confirma el
                                                    // borrador de siempre, comportamiento sin cambios.
                                                    val draft = reorderDraftOrder
                                                    if (draft != null) {
                                                        when (reorderScope) {
                                                            HandleReorderScope.ONLY_HERE -> {
                                                                handleOrderPerLayer = handleOrderPerLayer + (sel.id to draft)
                                                                // Persiste en el proyecto (ver comentario grande
                                                                // junto a encodeHandleOrder/decodeHandleOrder,
                                                                // más arriba) — antes este confirmar solo tocaba
                                                                // la variable local de esta pantalla.
                                                                viewModel.updateHandleOrder("ONLY_HERE", sel.id, encodeHandleOrder(draft))
                                                            }
                                                            HandleReorderScope.ALL -> {
                                                                handleOrderGlobal = draft
                                                                // BUG REAL ENCONTRADO: si esta capa ya tenía
                                                                // su propio orden guardado con "Solo", elegir
                                                                // "Todos" actualizaba el global para las DEMÁS
                                                                // capas, pero esta — la que se estaba editando
                                                                // en ese momento — seguía mostrando su viejo
                                                                // orden "Solo" de antes, porque ese override
                                                                // por-capa sigue ganando por prioridad en
                                                                // `effectiveHandleOrder` (línea ~231). El
                                                                // usuario elegía "Todos" y no veía ningún
                                                                // cambio en la imagen donde estaba parado —
                                                                // parecía que no había funcionado. Se saca el
                                                                // override de ESTA capa para que vuelva a usar
                                                                // el global recién actualizado, y así el
                                                                // cambio se vea de inmediato acá también, no
                                                                // solo en las demás.
                                                                handleOrderPerLayer = handleOrderPerLayer - sel.id
                                                                // Persiste ambos cambios: el nuevo global, y que
                                                                // esta capa deje de tener su propio override
                                                                // (mismo motivo que el BUG REAL de acá arriba).
                                                                viewModel.updateHandleOrder("ALL", null, encodeHandleOrder(draft))
                                                                viewModel.restoreHandleOrder("ONLY_HERE", sel.id)
                                                            }
                                                            null -> {}
                                                        }
                                                    }
                                                    reorderMode = false
                                                    reorderDraftOrder = null
                                                    reorderScope = null
                                                    reorderDragFromPosition = null
                                                } else if (startSlot != null) {
                                                    // ARRASTRE real: intercambia de posición dentro del
                                                    // borrador, igual que el resto de las manijas — el
                                                    // modo reordenar sigue activo, nada se confirma.
                                                    val endSlot = slotOffsets.entries
                                                        .filter { it.key != startSlot }
                                                        .firstOrNull { (released - it.value).getDistance() <= touchRadiusPx }
                                                        ?.key
                                                    if (endSlot != null) {
                                                        val draft = reorderDraftOrder ?: effectiveHandleOrder(sel.id)
                                                        val roleA = draft[startSlot]
                                                        val roleB = draft[endSlot]
                                                        if (roleA != null && roleB != null) {
                                                            reorderDraftOrder = draft + mapOf(startSlot to roleB, endSlot to roleA)
                                                        }
                                                    }
                                                }
                                            } else {
                                                if (showReorderScopeMenu) {
                                                    showReorderScopeMenu = false
                                                } else {
                                                    closeFloatingLayerMenus()
                                                    showReorderScopeMenu = true
                                                }
                                            }
                                            return@awaitEachGesture
                                        }

                                        if (reorderMode) {
                                            // Pedido explícito: mientras el modo reordenar está
                                            // activo, la × que normalmente elimina la capa (rol
                                            // DELETE) pasa a funcionar como CANCELAR. ACTUALIZADO A
                                            // PEDIDO: ya no cancela de una al primer toque — ahora
                                            // solo abre un diálogo de confirmación flotante
                                            // ("¿Cancelar el reordenamiento?", Sí/No). El borrador
                                            // (`reorderDraftOrder`) se descarta recién si el usuario
                                            // confirma (ver diálogo `showCancelReorderConfirm`, más
                                            // abajo); si no confirma, el modo reordenar sigue
                                            // exactamente como estaba, sin perder nada. Se prueba
                                            // ANTES del arrastre genérico de abajo (mismo criterio
                                            // que la manija de reordenar/confirmar, unas líneas
                                            // arriba) para que tocar la × acá sea una acción
                                            // instantánea (abrir el diálogo), no el inicio de un
                                            // arrastre — no tendría sentido "arrastrar" un botón de
                                            // cancelar. Fuera del modo reordenar esta misma posición
                                            // vuelve a su función normal de siempre (ver
                                            // `hitsRole(LayerHandleRole.DELETE)`, más abajo).
                                            if (deleteHandleOffset != null && hits(deleteHandleOffset)) {
                                                down.consume()
                                                showCancelReorderConfirm = true
                                                return@awaitEachGesture
                                            }
                                            // Modo reordenar activo: el canvas queda "congelado" —
                                            // este gesto SOLO puede arrastrar una de las 8 manijas
                                            // (las 7 de siempre + la de reordenar, ahora también
                                            // intercambiable) sobre otra para intercambiarlas de
                                            // lugar (en el borrador `reorderDraftOrder`, todavía sin
                                            // aplicar), nada más — ni mover/rotar/escalar la capa, ni
                                            // cambiar de selección.
                                            val startSlot = slotOffsets.entries.firstOrNull { hits(it.value) }?.key
                                            if (startSlot != null) {
                                                down.consume()
                                                reorderDragFromPosition = startSlot
                                                reorderDragOffset = down.position
                                                var released = down.position
                                                while (true) {
                                                    val ev = awaitPointerEvent()
                                                    val pr = ev.changes.filter { it.pressed }
                                                    if (pr.isEmpty()) break
                                                    released = pr[0].position
                                                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                                    reorderDragOffset = released
                                                }
                                                reorderDragFromPosition = null
                                                val endSlot = slotOffsets.entries
                                                    .filter { it.key != startSlot }
                                                    .firstOrNull { (released - it.value).getDistance() <= touchRadiusPx }
                                                    ?.key
                                                if (endSlot != null) {
                                                    val draft = reorderDraftOrder ?: effectiveHandleOrder(sel.id)
                                                    val roleA = draft[startSlot]
                                                    val roleB = draft[endSlot]
                                                    if (roleA != null && roleB != null) {
                                                        reorderDraftOrder = draft + mapOf(startSlot to roleB, endSlot to roleA)
                                                    }
                                                }
                                            }
                                            return@awaitEachGesture
                                        }

                                        // Fuera del modo reordenar: qué manija física hace qué
                                        // función depende del orden vigente (por-capa si existe,
                                        // si no el global — ver [effectiveHandleOrder]). El resto
                                        // del bloque de abajo queda EXACTAMENTE igual que antes —
                                        // solo cambió CÓMO se decide a qué función corresponde cada
                                        // toque, nunca la función en sí.
                                        val liveOrder = effectiveHandleOrder(sel.id)
                                        fun hitsRole(role: LayerHandleRole): Boolean {
                                            val pos = liveOrder.entries.firstOrNull { it.value == role }?.key ?: return false
                                            val offset = slotOffsets[pos] ?: return false
                                            return hits(offset)
                                        }

                                        when {
                                            hitsRole(LayerHandleRole.RESTORE) -> {
                                                // Superior, medio: abre la mini-ventana "Restablecer
                                                // transformación" con las 6 opciones (Todo / Rotación /
                                                // Eje / Zoom / Ancho / Alto) en vez de resetear todo de
                                                // una — así el usuario elige exactamente qué corregir
                                                // (p. ej. enderezar el ángulo sin perder un ancho
                                                // estirado a propósito). La lógica de cada opción vive
                                                // en el diálogo, más abajo en este archivo.
                                                down.consume()
                                                closeFloatingLayerMenus()
                                                showRestoreOptionsMenu = true
                                                return@awaitEachGesture
                                            }
                                            hitsRole(LayerHandleRole.DELETE) -> {
                                                // Esquina sup. derecha (por defecto): eliminar la
                                                // capa. ARREGLADO: antes borraba directo con
                                                // viewModel.removeLayer(sel.id), sin avisar — la
                                                // ÚNICA vía de borrado que no pedía confirmación en
                                                // toda la app, justo la más fácil de tocar sin
                                                // querer (una esquina del marco, en pleno gesto de
                                                // edición). Ahora dispara el mismo diálogo "¿Eliminar
                                                // esta capa?" (Cancelar/Eliminar) que ya usa el
                                                // ícono de borrar de la barra de cada capa, más
                                                // abajo en el timeline — mismo criterio en los dos
                                                // lugares donde se puede borrar una capa.
                                                //
                                                // ACTUALIZADO A PEDIDO: mientras la capa está en
                                                // modo edición aislado (`editModeLayerId == sel.id`,
                                                // ver `enterEditModeForSelectedLayer`), esta misma X
                                                // deja de borrar y pasa a funcionar como "Cancelar"
                                                // — sale del modo edición SIN guardar (a diferencia
                                                // del check de la manija Editar, que sí confirma).
                                                // Fuera de modo edición, la X sigue siendo
                                                // exactamente "eliminar capa", sin cambios.
                                                //
                                                // ACTUALIZADO A PEDIDO (2): igual que la × del modo
                                                // reordenar, ya no sale del modo edición de una al
                                                // primer toque — antes abre un diálogo avisando que
                                                // la edición no se va a aplicar, y recién sale si el
                                                // usuario confirma (ver `showCancelEditModeConfirm`,
                                                // diálogo más abajo).
                                                down.consume()
                                                if (latestEditModeLayerId.value == sel.id) {
                                                    showCancelEditModeConfirm = true
                                                } else {
                                                    layerPendingDelete = sel
                                                }
                                                return@awaitEachGesture
                                            }
                                            hitsRole(LayerHandleRole.EDIT) -> {
                                                // Esquina sup. izquierda: al
                                                // tocarla por primera vez
                                                // entra directo a modo
                                                // edición de la capa (sin
                                                // ventana ni menú intermedio
                                                // — ver comentario anterior).
                                                // ACTUALIZADO a pedido: esta
                                                // misma manija ahora hace
                                                // doble función — mientras
                                                // la capa YA está en modo
                                                // edición, el ícono cambia a
                                                // un check (ver
                                                // `drawGlyphForRole`/
                                                // `isEditingThisLayer` en el
                                                // Canvas de dibujo más abajo)
                                                // y tocarla otra vez CONFIRMA
                                                // y sale del modo — reemplaza
                                                // al chip "Editando imagen X"
                                                // que se sacó de la cabecera
                                                // de la imagen (pedido
                                                // explícito: "en lugar del
                                                // ícono editar cambie a un
                                                // check... para guardar esa
                                                // imagen editada").
                                                down.consume()
                                                closeFloatingLayerMenus()
                                                if (latestEditModeLayerId.value == sel.id) {
                                                    exitEditMode()
                                                } else {
                                                    enterEditModeForSelectedLayer(sel)
                                                }
                                                return@awaitEachGesture
                                            }
                                            hitsRole(LayerHandleRole.ROTATE) -> {
                                                // Esquina inf. izquierda: girar arrastrando alrededor del centro de la capa.
                                                //
                                                // ARREGLADO: la dirección estaba invertida — arrastrar
                                                // hacia un lado giraba la capa hacia el lado contrario.
                                                // Causa real: `angle`/`deltaAngle` se calculan con
                                                // atan2 sobre coordenadas de PANTALLA (Y crece hacia
                                                // abajo), lo que da un ángulo que crece en sentido
                                                // HORARIO al arrastrar el dedo en sentido horario. Pero
                                                // `rotation` se renderiza (LayerDrawer/GLRenderer y el
                                                // propio cálculo del marco de selección más abajo, en
                                                // NDC con Y hacia arriba) con la convención contraria:
                                                // un `rotation` positivo gira la capa en sentido
                                                // ANTIHORARIO en pantalla. Sumar `deltaAngle` directo a
                                                // `rotation` mezclaba ambas convenciones sin
                                                // compensar, y el resultado era un giro en espejo del
                                                // gesto del dedo. La resta (en vez de la suma) es
                                                // exactamente esa compensación: ahora arrastrar en
                                                // sentido horario gira la capa en sentido horario, y
                                                // viceversa — el dedo y la imagen giran para el mismo
                                                // lado, como en cualquier editor (CapCut, Canva, etc.).
                                                down.consume()
                                                var prevAngle = Math.toDegrees(
                                                    atan2((down.position.y - centerPx.y).toDouble(), (down.position.x - centerPx.x).toDouble())
                                                ).toFloat()
                                                var lastCommitAtMs = 0L
                                                var pendingCommit = false
                                                while (true) {
                                                    val ev = awaitPointerEvent()
                                                    val pr = ev.changes.filter { it.pressed }
                                                    if (pr.isEmpty()) break
                                                    val p = pr[0].position
                                                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                                    val angle = Math.toDegrees(
                                                        atan2((p.y - centerPx.y).toDouble(), (p.x - centerPx.x).toDouble())
                                                    ).toFloat()
                                                    var deltaAngle = angle - prevAngle
                                                    if (deltaAngle > 180f) deltaAngle -= 360f
                                                    if (deltaAngle < -180f) deltaAngle += 360f
                                                    val rawRotation = normalizeRotationDeg(rotation - deltaAngle)
                                                    // --- Snap de ángulo cada 15° (0°, 15°,
                                                    // 30°...) — mismo estándar que Figma/
                                                    // Sketch/Illustrator, ver
                                                    // [snapRotationToFifteenDegrees]. El HUD
                                                    // numérico (Text flotante junto al resto
                                                    // de HUDs de gesto, más abajo) muestra el
                                                    // múltiplo enganchado mientras dure.
                                                    val (snappedRotation, snappedDeg) = snapRotationToFifteenDegrees(rawRotation)
                                                    rotation = snappedRotation
                                                    activeRotationSnapDeg = snappedDeg
                                                    prevAngle = angle
                                                    pendingCommit = true
                                                    val now = System.currentTimeMillis()
                                                    if (now - lastCommitAtMs >= 120L) {
                                                        commitLiveFrame(); lastCommitAtMs = now; pendingCommit = false
                                                    }
                                                }
                                                if (pendingCommit) commitLiveFrame()
                                                activeRotationSnapDeg = null
                                                return@awaitEachGesture
                                            }
                                            hitsRole(LayerHandleRole.RESIZE_UNIFORM) -> {
                                                // Esquina inf. derecha: agrandar/achicar arrastrando (alternativa al
                                                // pellizco de dos dedos, que sigue funcionando exactamente igual que antes).
                                                down.consume()
                                                var prevDist = (down.position - centerPx).getDistance().coerceAtLeast(1f)
                                                var lastCommitAtMs = 0L
                                                var pendingCommit = false
                                                while (true) {
                                                    val ev = awaitPointerEvent()
                                                    val pr = ev.changes.filter { it.pressed }
                                                    if (pr.isEmpty()) break
                                                    val p = pr[0].position
                                                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                                    val dist = (p - centerPx).getDistance().coerceAtLeast(1f)
                                                    val rawScale = (scale * (dist / prevDist)).coerceIn(MIN_LAYER_SCALE, MAX_LAYER_SCALE)
                                                    prevDist = dist

                                                    // --- Guías inteligentes al redimensionar
                                                    // (ver [computeAlignmentSnapForResize] en
                                                    // AlignmentGuides.kt): el centro de la capa
                                                    // NO se mueve acá, lo que se engancha es el
                                                    // BORDE. Se prueba cada eje por separado
                                                    // contra el `rawScale` recién calculado —
                                                    // como el resize uniforme escala ambos ejes
                                                    // con el MISMO factor (para no deformar la
                                                    // proporción), si los dos ejes piden un
                                                    // ajuste a la vez se usa el que requiera el
                                                    // cambio más chico de escala.
                                                    val boxWidthPxUniform = boxSize.width.toFloat()
                                                    val boxHeightPxUniform = boxSize.height.toFloat()
                                                    val (halfWPxRaw, halfHPxRaw) = layerAabbHalfExtentsPx(
                                                        imageWidthPx = sel.widthPx,
                                                        imageHeightPx = sel.heightPx,
                                                        scale = rawScale,
                                                        scaleX = scaleX,
                                                        scaleY = scaleY,
                                                        rotationDeg = rotation,
                                                        boxWidthPx = boxWidthPxUniform,
                                                        boxHeightPx = boxHeightPxUniform
                                                    )
                                                    val snapThresholdPxUniform = ALIGNMENT_SNAP_THRESHOLD_DP.dp.toPx()
                                                    val (snappedHalfW, lineX) = computeAlignmentSnapForResize(
                                                        halfWPxRaw, centerPx.x, boxWidthPxUniform, snapThresholdPxUniform
                                                    )
                                                    val (snappedHalfH, lineY) = computeAlignmentSnapForResize(
                                                        halfHPxRaw, centerPx.y, boxHeightPxUniform, snapThresholdPxUniform
                                                    )
                                                    val scaleFromX = if (lineX != null && halfWPxRaw != 0f) rawScale * (snappedHalfW / halfWPxRaw) else null
                                                    val scaleFromY = if (lineY != null && halfHPxRaw != 0f) rawScale * (snappedHalfH / halfHPxRaw) else null
                                                    var finalScale = rawScale
                                                    var guideX: Float? = null
                                                    var guideY: Float? = null
                                                    when {
                                                        scaleFromX != null && scaleFromY != null -> {
                                                            if (kotlin.math.abs(scaleFromX - rawScale) <= kotlin.math.abs(scaleFromY - rawScale)) {
                                                                finalScale = scaleFromX; guideX = lineX
                                                            } else {
                                                                finalScale = scaleFromY; guideY = lineY
                                                            }
                                                        }
                                                        scaleFromX != null -> { finalScale = scaleFromX; guideX = lineX }
                                                        scaleFromY != null -> { finalScale = scaleFromY; guideY = lineY }
                                                    }
                                                    scale = finalScale.coerceIn(MIN_LAYER_SCALE, MAX_LAYER_SCALE)
                                                    activeSnapGuideXPx = guideX
                                                    activeSnapGuideYPx = guideY

                                                    pendingCommit = true
                                                    val now = System.currentTimeMillis()
                                                    if (now - lastCommitAtMs >= 120L) {
                                                        commitLiveFrame(); lastCommitAtMs = now; pendingCommit = false
                                                    }
                                                }
                                                if (pendingCommit) commitLiveFrame()
                                                activeSnapGuideXPx = null
                                                activeSnapGuideYPx = null
                                                return@awaitEachGesture
                                            }
                                            hitsRole(LayerHandleRole.RESIZE_WIDTH) -> {
                                                // Lateral derecha, medio: estirar/apretar solo el ANCHO.
                                                //
                                                // ARREGLADO: antes se trabajaba siempre con
                                                // valores ABSOLUTOS (kotlin.math.abs) de la
                                                // distancia al centro, y el resultado se
                                                // recortaba con .coerceIn(MIN_LAYER_SCALE,
                                                // MAX_LAYER_SCALE) — ambos SIEMPRE positivos.
                                                // Eso significaba que, por más que se arrastrara
                                                // la manija hacia (y más allá) del centro, scaleX
                                                // nunca podía cruzar 0 ni volverse negativo: se
                                                // quedaba pegado en MIN_LAYER_SCALE (una capa
                                                // angosta) sin nunca voltear la imagen. Pedido
                                                // explícito: al ACHICAR (arrastrar la manija hacia
                                                // y más allá del centro), la capa tiene que
                                                // VOLTEARSE horizontalmente (flip), como en
                                                // cualquier editor (CapCut, Canva, etc.) — el motor
                                                // de render ya soporta esto de forma nativa, un
                                                // scaleX negativo en la matriz de escala GL
                                                // produce exactamente un flip horizontal
                                                // (LayerDrawer.kt, Matrix.scaleM).
                                                //
                                                // La solución: en vez de una razón INCREMENTAL
                                                // cuadro-a-cuadro sobre valores absolutos, se usa
                                                // una razón sobre la posición X con signo,
                                                // relativa al punto donde se agarró la manija
                                                // (baseDx, siempre del lado derecho > 0 al
                                                // empezar). Mientras el dedo sigue del lado
                                                // derecho del centro, la razón es positiva
                                                // (estira/achica normal, igual que antes). Al
                                                // cruzar el centro hacia la izquierda, la razón se
                                                // vuelve negativa y scaleX pasa a negativo — ahí
                                                // ocurre el flip. La MAGNITUD sigue recortada
                                                // entre MIN_LAYER_SCALE y MAX_LAYER_SCALE (para
                                                // que el motor nunca reciba una escala 0), solo
                                                // que ahora el SIGNO queda libre.
                                                down.consume()
                                                val scaleXAtGrab = scaleX
                                                val rawBaseDx = down.position.x - centerPx.x
                                                val baseDx = if (kotlin.math.abs(rawBaseDx) < 1f) {
                                                    if (rawBaseDx >= 0f) 1f else -1f
                                                } else rawBaseDx
                                                var lastCommitAtMs = 0L
                                                var pendingCommit = false
                                                val boxWidthPxW = boxSize.width.toFloat()
                                                val boxHeightPxW = boxSize.height.toFloat()
                                                while (true) {
                                                    val ev = awaitPointerEvent()
                                                    val pr = ev.changes.filter { it.pressed }
                                                    if (pr.isEmpty()) break
                                                    val p = pr[0].position
                                                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                                    val currentDx = p.x - centerPx.x
                                                    val ratioSigned = currentDx / baseDx
                                                    val rawScaleX = scaleXAtGrab * ratioSigned
                                                    val mag = kotlin.math.abs(rawScaleX).coerceIn(MIN_LAYER_SCALE, MAX_LAYER_SCALE)

                                                    // --- Guía inteligente al estirar el ancho:
                                                    // el borde que sigue al dedo (derecho o,
                                                    // tras cruzar el centro con el flip,
                                                    // izquierdo — ver `draggedSide`) se engancha
                                                    // al centro/bordes del lienzo. Se resuelve
                                                    // con dos muestras porque, con rotación, el
                                                    // semi-ancho no es puramente proporcional a
                                                    // `mag` — ver [solveScaleMagnitudeForTargetHalfExtent].
                                                    val (halfWAtMag, _) = layerAabbHalfExtentsPx(
                                                        imageWidthPx = sel.widthPx, imageHeightPx = sel.heightPx,
                                                        scale = scale, scaleX = mag, scaleY = scaleY,
                                                        rotationDeg = rotation, boxWidthPx = boxWidthPxW, boxHeightPx = boxHeightPxW
                                                    )
                                                    val probeMagW = mag + 0.05f
                                                    val (halfWAtProbe, _) = layerAabbHalfExtentsPx(
                                                        imageWidthPx = sel.widthPx, imageHeightPx = sel.heightPx,
                                                        scale = scale, scaleX = probeMagW, scaleY = scaleY,
                                                        rotationDeg = rotation, boxWidthPx = boxWidthPxW, boxHeightPx = boxHeightPxW
                                                    )
                                                    val draggedSide = if (currentDx >= 0f) 1f else -1f
                                                    val (snappedHalfExtent, lineX) = computeAlignmentSnapForResize(
                                                        draggedSide * halfWAtMag, centerPx.x, boxWidthPxW, ALIGNMENT_SNAP_THRESHOLD_DP.dp.toPx()
                                                    )
                                                    val finalMag = if (lineX != null) {
                                                        solveScaleMagnitudeForTargetHalfExtent(
                                                            currentMag = mag,
                                                            currentHalfExtentPx = halfWAtMag,
                                                            probeMag = probeMagW,
                                                            probeHalfExtentPx = halfWAtProbe,
                                                            targetHalfExtentPx = kotlin.math.abs(snappedHalfExtent)
                                                        ).coerceIn(MIN_LAYER_SCALE, MAX_LAYER_SCALE)
                                                    } else mag
                                                    scaleX = if (rawScaleX >= 0f) finalMag else -finalMag
                                                    activeSnapGuideXPx = lineX
                                                    activeSnapGuideYPx = null

                                                    pendingCommit = true
                                                    val now = System.currentTimeMillis()
                                                    if (now - lastCommitAtMs >= 120L) {
                                                        commitLiveFrame(); lastCommitAtMs = now; pendingCommit = false
                                                    }
                                                }
                                                if (pendingCommit) commitLiveFrame()
                                                activeSnapGuideXPx = null
                                                return@awaitEachGesture
                                            }
                                            hitsRole(LayerHandleRole.RESIZE_HEIGHT) -> {
                                                // Inferior, medio: estirar/apretar solo el ALTO.
                                                // Mismo criterio y mismo motivo que en `rightMid`
                                                // arriba (ver comentario completo ahí): ahora
                                                // ACHICAR más allá del centro voltea la capa
                                                // verticalmente (scaleY negativo = flip vertical
                                                // en el motor GL), en vez de quedar pegado en el
                                                // piso de escala sin voltear nunca.
                                                down.consume()
                                                val scaleYAtGrab = scaleY
                                                val rawBaseDy = down.position.y - centerPx.y
                                                val baseDy = if (kotlin.math.abs(rawBaseDy) < 1f) {
                                                    if (rawBaseDy >= 0f) 1f else -1f
                                                } else rawBaseDy
                                                var lastCommitAtMs = 0L
                                                var pendingCommit = false
                                                val boxWidthPxH = boxSize.width.toFloat()
                                                val boxHeightPxH = boxSize.height.toFloat()
                                                while (true) {
                                                    val ev = awaitPointerEvent()
                                                    val pr = ev.changes.filter { it.pressed }
                                                    if (pr.isEmpty()) break
                                                    val p = pr[0].position
                                                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                                    val currentDy = p.y - centerPx.y
                                                    val ratioSigned = currentDy / baseDy
                                                    val rawScaleY = scaleYAtGrab * ratioSigned
                                                    val mag = kotlin.math.abs(rawScaleY).coerceIn(MIN_LAYER_SCALE, MAX_LAYER_SCALE)

                                                    // --- Guía inteligente al estirar el alto —
                                                    // mismo criterio que RESIZE_WIDTH (ver el
                                                    // comentario completo ahí); acá interesa el
                                                    // segundo valor del par (semi-ALTO), no el
                                                    // primero.
                                                    val halfHAtMag = layerAabbHalfExtentsPx(
                                                        imageWidthPx = sel.widthPx, imageHeightPx = sel.heightPx,
                                                        scale = scale, scaleX = scaleX, scaleY = mag,
                                                        rotationDeg = rotation, boxWidthPx = boxWidthPxH, boxHeightPx = boxHeightPxH
                                                    ).second
                                                    val probeMagH = mag + 0.05f
                                                    val halfHAtProbe = layerAabbHalfExtentsPx(
                                                        imageWidthPx = sel.widthPx, imageHeightPx = sel.heightPx,
                                                        scale = scale, scaleX = scaleX, scaleY = probeMagH,
                                                        rotationDeg = rotation, boxWidthPx = boxWidthPxH, boxHeightPx = boxHeightPxH
                                                    ).second
                                                    val draggedSide = if (currentDy >= 0f) 1f else -1f
                                                    val (snappedHalfExtent, lineY) = computeAlignmentSnapForResize(
                                                        draggedSide * halfHAtMag, centerPx.y, boxHeightPxH, ALIGNMENT_SNAP_THRESHOLD_DP.dp.toPx()
                                                    )
                                                    val finalMag = if (lineY != null) {
                                                        solveScaleMagnitudeForTargetHalfExtent(
                                                            currentMag = mag,
                                                            currentHalfExtentPx = halfHAtMag,
                                                            probeMag = probeMagH,
                                                            probeHalfExtentPx = halfHAtProbe,
                                                            targetHalfExtentPx = kotlin.math.abs(snappedHalfExtent)
                                                        ).coerceIn(MIN_LAYER_SCALE, MAX_LAYER_SCALE)
                                                    } else mag
                                                    scaleY = if (rawScaleY >= 0f) finalMag else -finalMag
                                                    activeSnapGuideYPx = lineY
                                                    activeSnapGuideXPx = null

                                                    pendingCommit = true
                                                    val now = System.currentTimeMillis()
                                                    if (now - lastCommitAtMs >= 120L) {
                                                        commitLiveFrame(); lastCommitAtMs = now; pendingCommit = false
                                                    }
                                                }
                                                if (pendingCommit) commitLiveFrame()
                                                activeSnapGuideYPx = null
                                                return@awaitEachGesture
                                            }
                                        }
                                    }
                                }
                            }

                            // --- Canvas "congelado" durante el modo
                            // reordenar manijas: ya se probaron arriba la
                            // manija fija de reordenar/confirmar y las 7
                            // manijas intercambiables (si el toque cayó
                            // sobre alguna, ya se resolvió con su propio
                            // return más arriba). Un toque en cualquier
                            // OTRO lugar del canvas — la imagen, el fondo,
                            // otra capa — no debe hacer nada mientras este
                            // modo sigue activo: nada de seleccionar,
                            // mover, escalar ni rotar, tal como se pidió
                            // ("que solo en esa imagen se pueda configurar
                            // y reorganizar los iconos").
                            if (latestReorderModeEnabled.value) {
                                down.consume()
                                return@awaitEachGesture
                            }

                            // --- BUG REAL ENCONTRADO Y ARREGLADO (versión
                            // anterior de este mismo arreglo): la primera
                            // vez que se atacó este bug, la solución fue
                            // "congelar" el canvas entero mientras
                            // `editModeLayerId != null` (mismo criterio que
                            // el modo reordenar, ver arriba) — bloqueaba
                            // CUALQUIER gesto, incluido mover/pellizcar/
                            // girar la propia capa aislada, dejando solo
                            // las manijas como única forma de tocarla. Eso
                            // sí evitaba "escaparse" del modo edición, pero
                            // sacrificaba toda la libertad de gestos que
                            // pedía el usuario ("muy limitado, devuelve esa
                            // flexibilidad"). Ya NO hace falta ese freno:
                            // ahora que `hitTestLayers` (arriba) restringe
                            // el hit-test a solo la capa aislada, `hitLayerId`
                            // nunca puede apuntar a otra capa mientras este
                            // modo está activo — así que el código de
                            // selección/arrastre/pellizco/giro de más abajo
                            // puede correr TAL CUAL (sin este guard) y sigue
                            // operando siempre sobre la misma capa, nunca
                            // cambia de selección ni sale del modo. Lo único
                            // que sí seguía haciendo falta tapar es el "tocar
                            // un hueco vacío deselecciona todo" (ver
                            // `viewModel.clearSelection()` más abajo, ahora
                            // con el mismo guard `editIdForHitTest == null`).

                            // --- ARREGLADO: antes, tocar una capa DISTINTA
                            // a la seleccionada solo la seleccionaba y
                            // "drenaba" (consumía sin hacer nada) el resto
                            // de ese mismo toque continuo — había que
                            // LEVANTAR el dedo y volver a tocar para recién
                            // ahí poder moverla. En la práctica, un
                            // toque-y-arrastre normal (sin levantar el
                            // dedo) sobre una capa distinta no hacía
                            // NADA visible: ni parecía seleccionarla ni
                            // moverla — exactamente el bug reportado. Ahora
                            // seleccionar y arrastrar viven en el MISMO
                            // toque continuo, como cualquier editor mobile
                            // (CapCut, Canva, etc.): se selecciona la capa
                            // nueva Y ADEMÁS se sincronizan translateX/Y/
                            // scale/rotation/etc. leyendo su keyframe
                            // ACTUAL del modelo ahí mismo (sin esperar al
                            // LaunchedEffect(state.selectedLayerId), que es
                            // asíncrono y llegaría un frame tarde), para
                            // que el arrastre que sigue abajo ya opere
                            // sobre los valores correctos de la capa recién
                            // elegida desde el primer movimiento del dedo.
                            var layer = latestSelectedLayerForDrag.value
                            if (hitLayerId != null && hitLayerId != latestSelectedLayerId.value) {
                                viewModel.selectLayer(hitLayerId)
                                val newLayer = latestLayersForHitTest.value.firstOrNull { it.id == hitLayerId }
                                val newFrame = newLayer?.let { viewModel.frameAt(it, latestPlayheadForHitTest.value) }
                                translateX = newFrame?.translateX ?: 0f
                                translateY = newFrame?.translateY ?: 0f
                                scale = newFrame?.scale ?: 1f
                                rotation = newFrame?.rotationDeg ?: 0f
                                alpha = newFrame?.alpha ?: 1f
                                tiltX = newFrame?.tiltXDeg ?: 0f
                                tiltY = newFrame?.tiltYDeg ?: 0f
                                focusBlur = newFrame?.focusBlur ?: 0f
                                dollyZoom = newFrame?.dollyZoom ?: 0f
                                scaleX = newFrame?.scaleX ?: 1f
                                scaleY = newFrame?.scaleY ?: 1f
                                syncTick++
                                layer = newLayer
                            }

                            // El toque cayó sobre la capa YA seleccionada,
                            // sobre la que se acaba de seleccionar recién
                            // arriba, o no tocó ninguna capa (para poder
                            // pellizcar aunque el dedo arranque en un hueco
                            // vacío del canvas): mover/pellizcar/rotar con
                            // libertad.
                            if (layer != null && layer.locked) return@awaitEachGesture

                            var previousCentroid: Offset? = null
                            var previousSpan: Float? = null
                            var previousAngle: Float? = null
                            var previousPressedCount = 0
                            // --- Snap magnético SIN trabas: `rawTranslateX/Y`
                            // acumulan la posición REAL que pide el dedo,
                            // frame a frame, ignorando por completo si hubo
                            // snap o no — es la misma cuenta de siempre
                            // (translateX + delta), solo que ahora vive
                            // aparte. `translateX`/`translateY` (el estado
                            // real de Compose) pasan a ser el resultado de
                            // aplicarle el snap a ese valor crudo, SOLO
                            // para mostrar/guardar.
                            //
                            // Por qué hacía falta: la primera versión
                            // snappeaba directo sobre `translateX` y volvía
                            // a sumarle el delta del dedo la vuelta
                            // siguiente. Mientras la capa quedaba pegada a
                            // una línea, el dedo se seguía moviendo por
                            // afuera de esa imantación — pero el próximo
                            // delta se sumaba sobre el valor YA imantado,
                            // no sobre dónde el dedo estaba de verdad. Eso
                            // hacía que el desenganche se sintiera tarde,
                            // brusco o directamente no pasara ("no engancha
                            // aunque pase cerca" / "tiembla o salta al
                            // soltar", justo lo reportado). Con la cuenta
                            // cruda aparte, el desenganche se decide SIEMPRE
                            // contra la posición real del dedo, así que es
                            // instantáneo y estable en cualquier dirección.
                            var rawTranslateX = translateX
                            var rawTranslateY = translateY
                            // --- Distancia total recorrida por el dedo desde
                            // que bajó, para poder distinguir un TOQUE real
                            // (deselecciona si cayó en un hueco vacío) de un
                            // pellizco/paneo que arrancó en ese mismo hueco
                            // vacío (no debe deseleccionar nada, solo mover
                            // la capa ya seleccionada). Ver uso más abajo.
                            var totalMovementPx = 0f
                            // --- Menos lag durante el arrastre: escribir
                            // en el ViewModel (que dispara recomposición
                            // de TODA la lista de capas + programa
                            // autoguardado) en CADA evento de movimiento
                            // del dedo es innecesario — el feedback visual
                            // durante el arrastre ya viene de las
                            // variables locales (translateX, etc.) vía
                            // getLiveOverride, no de esta escritura. Se
                            // persiste como mucho cada ~50ms mientras se
                            // mueve, y siempre una vez más al soltar el
                            // dedo, para no perder la posición final.
                            var lastCommitAtMs = 0L
                            var pendingCommit = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                var sumX = 0f
                                var sumY = 0f
                                for (c in pressed) {
                                    sumX += c.position.x
                                    sumY += c.position.y
                                }
                                val centroid = Offset(sumX / pressed.size, sumY / pressed.size)

                                val prevCentroid = previousCentroid
                                // --- ARREGLADO: "al hacer zoom (pellizco) y
                                // soltar, la capa se sube/baja un poco". Al
                                // soltar un pellizco los dos dedos casi
                                // nunca se levantan en el MISMO evento — uno
                                // se levanta un instante antes que el otro.
                                // En ese evento intermedio la cantidad de
                                // dedos apoyados cambia de 2 a 1, y el
                                // centroide se recalcula con un solo punto:
                                // salta de golpe a la posición de ESE dedo
                                // suelto, aunque ningún dedo se haya movido
                                // realmente. Ese salto de centroide se
                                // traducía directo en un salto de
                                // translateX/Y — justo el bug reportado.
                                // Ahora, si la cantidad de dedos cambió
                                // desde el evento anterior, este frame SOLO
                                // actualiza la base (centroide/separación/
                                // ángulo) sin aplicar ningún delta; el
                                // seguimiento normal retoma recién en el
                                // próximo evento, ya con una base
                                // consistente para esa nueva cantidad de
                                // dedos.
                                val fingerCountChanged = pressed.size != previousPressedCount
                                if (prevCentroid != null && !fingerCountChanged) {
                                    val boxWidth = size.width.toFloat().coerceAtLeast(1f)
                                    val boxHeight = size.height.toFloat().coerceAtLeast(1f)
                                    val panDx = centroid.x - prevCentroid.x
                                    val panDy = centroid.y - prevCentroid.y
                                    totalMovementPx += hypot(panDx, panDy)
                                    // --- Base cruda: SIEMPRE sigue al dedo
                                    // 1:1, nunca se ve afectada por un snap
                                    // anterior (ver comentario grande más
                                    // arriba, junto a la declaración de
                                    // rawTranslateX/Y).
                                    //
                                    // CORREGIDO: el límite de paneo (antes
                                    // fijo en ±2f) ahora es proporcional al
                                    // zoom actual de la capa (`scale`,
                                    // `scaleX`, `scaleY`) — con la fórmula
                                    // vieja, una vez la imagen estaba muy
                                    // agrandada (zoom alto), la mitad de la
                                    // imagen quedaba permanentemente fuera de
                                    // alcance: no había forma de arrastrar lo
                                    // suficiente para llegar a ver el borde
                                    // de arriba (o abajo/costados), por más
                                    // que se siguiera arrastrando — el
                                    // `.coerceIn(-2f, 2f)` cortaba el
                                    // recorrido mucho antes de llegar. Con
                                    // `panLimit` creciendo junto con el zoom,
                                    // siempre queda suficiente margen para
                                    // panear hasta cualquier borde de la
                                    // imagen, sin importar cuán zoomeada
                                    // esté. En `scale = 1` (sin zoom, el caso
                                    // de siempre) da exactamente 2f — mismo
                                    // comportamiento que antes, cero cambios
                                    // para el caso normal.
                                    val panLimit = 2f * maxOf(scale, scaleX, scaleY, 1f)
                                    rawTranslateX = (rawTranslateX + (panDx / boxWidth) * 2f).coerceIn(-panLimit, panLimit)
                                    rawTranslateY = (rawTranslateY - (panDy / boxHeight) * 2f).coerceIn(-panLimit, panLimit)

                                    // --- Snap magnético a la cuadrícula (ver
                                    // [snapTranslateToGrid]): solo con una
                                    // capa realmente seleccionada (`layer`,
                                    // no un paneo que arrancó en un hueco
                                    // vacío), la cuadrícula activa Y el
                                    // switch "Snap" del menú prendido —
                                    // ambos, no alcanza con uno solo (ver
                                    // comentario en GridMenu). Si no hay
                                    // snap posible/activo, `translateX/Y`
                                    // (lo que se ve y se guarda) queda
                                    // directo en el valor crudo — exactamente
                                    // el comportamiento de siempre, capa
                                    // pegada al dedo sin ningún desvío.
                                    // Umbral de 14dp — perceptible al ojo
                                    // como "imán", sin sentirse pegajoso ni
                                    // trabar el arrastre libre normal.
                                    if (layer != null) {
                                        // --- AABB real de la capa (con
                                        // rotación/escala actuales) para
                                        // poder ofrecer sus 3 puntos de
                                        // referencia por eje (borde
                                        // inicial, centro, borde final) —
                                        // ver [layerAabbHalfExtentsPx].
                                        // Se calcula UNA vez y se
                                        // reutiliza tanto para las guías
                                        // inteligentes (siempre activas)
                                        // como para la cuadrícula manual
                                        // (si está prendida), justo abajo.
                                        val (halfWidthPx, halfHeightPx) = layerAabbHalfExtentsPx(
                                            imageWidthPx = layer.widthPx,
                                            imageHeightPx = layer.heightPx,
                                            scale = scale,
                                            scaleX = scaleX,
                                            scaleY = scaleY,
                                            rotationDeg = rotation,
                                            boxWidthPx = boxWidth,
                                            boxHeightPx = boxHeight
                                        )

                                        // 1) Guías inteligentes de
                                        // alineación al centro/bordes del
                                        // LIENZO — SIEMPRE activas, sin
                                        // gate de ningún switch (ver
                                        // comentario grande en
                                        // AlignmentGuides.kt sobre por qué
                                        // es independiente de la
                                        // cuadrícula manual de más abajo).
                                        val alignSnap = computeAlignmentSnapForDrag(
                                            translateX = rawTranslateX,
                                            translateY = rawTranslateY,
                                            parallaxFactor = layer.parallaxFactor,
                                            halfWidthPx = halfWidthPx,
                                            halfHeightPx = halfHeightPx,
                                            boxWidthPx = boxWidth,
                                            boxHeightPx = boxHeight,
                                            snapThresholdPx = ALIGNMENT_SNAP_THRESHOLD_DP.dp.toPx()
                                        )
                                        activeSnapGuideXPx = alignSnap.guideLineXPx
                                        activeSnapGuideYPx = alignSnap.guideLineYPx

                                        // 2) Cuadrícula manual (si está
                                        // prendida): mismo comportamiento
                                        // de siempre, ahora aplicada SOBRE
                                        // el resultado ya alineado por (1)
                                        // en vez de sobre el valor crudo —
                                        // así ambos sistemas conviven sin
                                        // pisarse ni pelearse por el
                                        // mismo eje.
                                        if (latestGridEnabledForSnap.value && latestGridSnapEnabledForSnap.value) {
                                            val (snappedX, snappedY) = snapTranslateToGrid(
                                                translateX = alignSnap.translateX,
                                                translateY = alignSnap.translateY,
                                                parallaxFactor = layer.parallaxFactor,
                                                halfWidthPx = halfWidthPx,
                                                halfHeightPx = halfHeightPx,
                                                boxWidthPx = boxWidth,
                                                boxHeightPx = boxHeight,
                                                shape = latestGridShapeForSnap.value,
                                                spec = latestGridSpecForSnap.value,
                                                snapThresholdPx = 14.dp.toPx()
                                            )
                                            translateX = snappedX
                                            translateY = snappedY
                                        } else {
                                            translateX = alignSnap.translateX
                                            translateY = alignSnap.translateY
                                        }
                                    } else {
                                        translateX = rawTranslateX
                                        translateY = rawTranslateY
                                        activeSnapGuideXPx = null
                                        activeSnapGuideYPx = null
                                    }

                                    if (pressed.size >= 2) {
                                        // --- Zoom con dos dedos: pedido
                                        // explícito de que funcione SIEMPRE,
                                        // esté o no activo "Edición >
                                        // Imagen" — antes todo este bloque
                                        // (escala Y rotación) estaba atado a
                                        // `latestEdicionImagenEnabled.value`,
                                        // así que con el modo apagado el
                                        // pellizco no hacía nada más que
                                        // panear. Ahora el ACERCAR/ALEJAR
                                        // con los dedos queda desacoplado de
                                        // ese modo — funciona siempre que
                                        // haya 2+ dedos — mientras que la
                                        // ROTACIÓN con dos dedos sigue
                                        // exclusivamente detrás de "Edición
                                        // > Imagen" activado, tal como se
                                        // pidió ("nada de que jire, solo
                                        // zoom" con el modo apagado). Ningún
                                        // otro gesto (manijas, iconos) se ve
                                        // afectado: siguen dependiendo del
                                        // modo igual que antes.
                                        var sumDist = 0f
                                        for (c in pressed) {
                                            sumDist += hypot(c.position.x - centroid.x, c.position.y - centroid.y)
                                        }
                                        val span = sumDist / pressed.size
                                        val prevSpan = previousSpan
                                        if (prevSpan != null && prevSpan > 1f) {
                                            scale = (scale * (span / prevSpan)).coerceIn(MIN_LAYER_SCALE, MAX_LAYER_SCALE)
                                        }
                                        previousSpan = span

                                        // A PEDIDO EXPLÍCITO DEL USUARIO —
                                        // dentro del modo edición aislado de
                                        // una capa (`editModeLayerId` — ver
                                        // el comentario grande sobre las 8
                                        // manijas, más arriba en este mismo
                                        // `pointerInput`) el pellizco con dos
                                        // dedos tiene que ser SOLO zoom +
                                        // mover, "sin girar ni estirar ni
                                        // nada" — nunca girar, esté o no
                                        // prendida "Edición > Imagen" (esa
                                        // opción es del canvas PRINCIPAL, no
                                        // de esta vista aislada). Se agrega
                                        // `latestEditModeLayerId.value ==
                                        // null` a la condición de siempre —
                                        // si estamos en esa vista, cae
                                        // directo al mismo `else` que ya
                                        // limpiaba `previousAngle` cuando el
                                        // modo está apagado, así que un
                                        // futuro reingreso al canvas
                                        // principal no arrastra un ángulo
                                        // "viejo" de esta vista.
                                        if (latestEdicionImagenEnabled.value && latestEditModeLayerId.value == null) {
                                            val a = pressed[0].position
                                            val b = pressed[1].position
                                            val angle = Math.toDegrees(
                                                atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())
                                            ).toFloat()
                                            val prevAngle = previousAngle
                                            if (prevAngle != null) {
                                                var deltaAngle = angle - prevAngle
                                                if (deltaAngle > 180f) deltaAngle -= 360f
                                                if (deltaAngle < -180f) deltaAngle += 360f
                                                rotation = normalizeRotationDeg(rotation + deltaAngle)
                                            }
                                            previousAngle = angle
                                        } else {
                                            // "Edición > Imagen" apagada:
                                            // se limpia la base de ángulo
                                            // para que, si se activa a
                                            // mitad de gesto, no salte con
                                            // un delta viejo — el zoom de
                                            // arriba sigue funcionando
                                            // igual, esto solo afecta a la
                                            // rotación.
                                            previousAngle = null
                                        }
                                    } else {
                                        // Un solo dedo: no se toca escala
                                        // ni rotación, solo se deja avanzar
                                        // el paneo de más arriba. Se limpia
                                        // la base de span/ángulo para que,
                                        // si se agrega un segundo dedo, no
                                        // salte con un delta viejo.
                                        previousSpan = null
                                        previousAngle = null
                                    }

                                    pendingCommit = true
                                    val now = System.currentTimeMillis()
                                    if (now - lastCommitAtMs >= 120L) {
                                        commitLiveFrame()
                                        lastCommitAtMs = now
                                        pendingCommit = false
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                } else if (fingerCountChanged) {
                                    // Cambió la cantidad de dedos: solo
                                    // resetear la base de pellizco (span/
                                    // ángulo), nunca aplicar delta acá.
                                    previousSpan = null
                                    previousAngle = null
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                                previousCentroid = centroid
                                previousPressedCount = pressed.size
                            }
                            // Se soltó el dedo: garantizar que la posición
                            // final quede guardada aunque haya caído
                            // dentro de la "ventana" sin persistir.
                            if (pendingCommit) commitLiveFrame()
                            // Se acabó el gesto de arrastre: apagar las
                            // guías de alineación — son un overlay
                            // transitorio, no deben quedar pegadas en
                            // pantalla después de soltar el dedo.
                            activeSnapGuideXPx = null
                            activeSnapGuideYPx = null

                            // --- ARREGLADO: tocar un espacio vacío del
                            // canvas (sin ninguna capa debajo del dedo) no
                            // hacía NADA — el marco de selección se quedaba
                            // ahí pegado hasta elegir otra capa desde el
                            // timeline. Pedido explícito: un toque simple
                            // (no un pellizco/paneo, que sigue funcionando
                            // igual que antes) sobre un hueco vacío tiene
                            // que quitar el marco. Umbral de 8dp de
                            // movimiento total para diferenciar "toque" de
                            // "arrastre que arrancó en un hueco vacío".
                            //
                            // Excepción agregada a pedido: mientras el modo
                            // "Editando imagen" está activo
                            // (`editIdForHitTest != null`, ver arriba), un
                            // toque en un hueco vacío CERCA de la capa
                            // aislada no debe deseleccionarla ni sacar al
                            // usuario del modo — solo la "X"/check de la
                            // manija Editar hace eso (ver `exitEditMode()`
                            // en `hitsRole(LayerHandleRole.EDIT)`).
                            val tapSlopPx = 8.dp.toPx()
                            if (hitLayerId == null && totalMovementPx < tapSlopPx && editIdForHitTest == null) {
                                selectedAudioTrackId = null
                                viewModel.clearSelection()
                            }

                            // --- Doble-tap para reemplazar imagen: un toque
                            // genuino (no arrastre — mismo umbral tapSlopPx
                            // de arriba) sobre una capa, dos veces seguidas
                            // en menos de 300ms, abre el selector de
                            // imágenes para esa capa. Funciona con
                            // "Edición > Imagen" prendida o apagada — se
                            // pidió explícitamente que no dependa de ese
                            // modo. Reusa el mismo selector nativo
                            // (ActivityResultContracts.OpenDocument, ver
                            // MainActivity.onReplaceImageClick) que ya usa
                            // el botón "Reemplazar imagen" del panel de
                            // propiedades — en Android 13+ eso ya abre el
                            // Selector de Fotos moderno de Google (mismo
                            // look que la galería nativa), así que no hace
                            // falta construir una ventana propia para esto.
                            if (hitLayerId != null && totalMovementPx < tapSlopPx) {
                                val tappedLayer = latestLayersForHitTest.value.firstOrNull { it.id == hitLayerId }
                                if (tappedLayer != null && !tappedLayer.locked) {
                                    val nowMs = System.currentTimeMillis()
                                    val isDoubleTap = hitLayerId == lastImageTapLayerId &&
                                        (nowMs - lastImageTapAtMs) < 300L
                                    if (isDoubleTap) {
                                        lastImageTapAtMs = 0L
                                        lastImageTapLayerId = null
                                        latestOnReplaceImageClick.value(hitLayerId)
                                    } else {
                                        lastImageTapAtMs = nowMs
                                        lastImageTapLayerId = hitLayerId
                                    }
                                }
                            }
                        }
                    }
            ) {
                // --- Cuadrícula de composición rasterizada a bitmap (ver
                // comentario completo en [rasterizeGridBitmap]): se
                // recalcula SOLO cuando algo de la cuadrícula (forma,
                // columnas/filas, color, grosor) o el tamaño del lienzo
                // cambian de verdad — las keys de `remember` NO incluyen
                // nada que cambie en cada frame de arrastre de una capa
                // (translateX/Y/scale no son keys acá), así que mover o
                // escalar una capa normal no re-rasteriza nada.
                val gridDensity = androidx.compose.ui.platform.LocalDensity.current
                val gridBitmap = remember(
                    gridEnabled,
                    gridShape,
                    gridSpec,
                    gridLineColorEnabled,
                    gridLineHue,
                    gridLineThicknessDp,
                    gridLineOpacity,
                    hitTestBoxSize.value
                ) {
                    if (!gridEnabled) {
                        null
                    } else {
                        rasterizeGridBitmap(
                            widthPx = hitTestBoxSize.value.width,
                            heightPx = hitTestBoxSize.value.height,
                            shape = gridShape,
                            spec = gridSpec,
                            color = gridLineDrawColor(gridLineColorEnabled, gridLineHue, gridLineOpacity),
                            strokeWidthPx = with(gridDensity) { gridLineThicknessDp.dp.toPx() }
                        )
                    }
                }
                GLPreview(
                    // HOTFIX (bug real reportado: "borro una capa, edito una
                    // imagen, y al volver las OTRAS capas quedan
                    // transparentes"): [getLayers] SIEMPRE tiene que devolver
                    // el set REAL y COMPLETO de capas vivas del proyecto —
                    // NUNCA filtrado por el modo edición aislado. GLRenderer
                    // usa este mismo lambda para decidir qué texturas GPU
                    // "siguen perteneciendo a una capa viva" y podar
                    // (`glDeleteTextures`) las que no (ver FASE 3.1 §4.5,
                    // corrección del memory leak de capas eliminadas). Antes,
                    // este lambda filtraba a SOLO la capa en edición mientras
                    // `editModeLayerId != null` — GLRenderer no tiene forma de
                    // distinguir "esta capa se filtró temporalmente de la
                    // vista aislada" de "esta capa se eliminó del proyecto":
                    // para ese código, ambos casos se ven IDÉNTICOS. Resultado
                    // real: cada vez que se entraba al modo edición aislado,
                    // GLRenderer borraba la textura GPU de TODAS las demás
                    // capas, creyendo que se habían eliminado — y al volver a
                    // la pantalla principal, esas capas quedaban sin textura
                    // (invisibles/"transparentes") hasta que algo más
                    // disparara un re-decode.
                    //
                    // El aislamiento visual real ("que se centre... y que
                    // todas desaparezca que solo quede esa imagen") sigue
                    // intacto: se logra únicamente filtrando
                    // [getRenderSnapshot] (más abajo), que es la lista de la
                    // que GLRenderer.onDrawFrame decide qué DIBUJAR en este
                    // frame — un concepto completamente distinto de "qué
                    // capas existen" (que es lo que debe responder
                    // [getLayers]).
                    getLayers = { viewModel.uiState.value.layers },
                    // FASE 3.1.3-R3 — misma instancia de LayerGpuCommitGate
                    // que EditorViewModel adquiere alrededor de sus
                    // mutaciones relevantes de identidad de Layer (ver el
                    // comentario "FASE 3.1.3-R3" en EditorViewModel.kt y
                    // el KDoc de LayerGpuCommitGate). Referencia estable:
                    // el ViewModel vive más que cualquier recomposición de
                    // esta pantalla, así que no hace falta envolverla en
                    // `remember`/lambda para "seguir" cambios — el objeto
                    // en sí nunca cambia.
                    commitGate = viewModel.layerGpuCommitGate,
                    // FASE 2 / HOTFIX — a diferencia de [getLayers] (arriba,
                    // ahora SIN filtrar a propósito — ver el comentario largo
                    // ahí), ACÁ SÍ corresponde filtrar por el modo edición
                    // aislado: esta lista es la que GLRenderer.onDrawFrame usa
                    // para decidir qué DIBUJAR este frame (el aislamiento
                    // visual real), no qué recursos GPU siguen vivos.
                    getRenderSnapshot = {
                        val full = viewModel.currentRenderSnapshot()
                        val editId = latestEditModeLayerId.value
                        if (editId != null) {
                            full.copy(layers = full.layers.filter { it.id == editId })
                        } else {
                            full
                        }
                    },
                    getPlayheadMs = { viewModel.uiState.value.playheadMs },
                    // La cuadrícula viaja como una textura de fondo más —
                    // GLRenderer la dibuja PRIMERO, antes que las capas
                    // reales, así queda detrás de cualquier imagen (ver
                    // comentario en rasterizeGridBitmap y en
                    // GLRenderer.onDrawFrame).
                    getGridBitmap = { gridBitmap },
                    // Fondo de trabajo solo en modo edición; el resto del tiempo, el verde del lienzo de siempre.
                    getBackdrop = { viewportBackdrop },
                    getLiveOverride = {
                        // ARREGLADO: acá antes se capturaba `selectedLayer`
                        // directo (un `val` normal, congelado en los valores
                        // que tenía la ÚLTIMA composición). GLSurfaceView
                        // corre en su propio hilo de render, en su propio
                        // reloj, completamente desacoplado del hilo de UI/
                        // Compose — puede llamar a este lambda en cualquier
                        // instante, incluso a mitad de un cambio de capa.
                        // Seleccionar una capa nueva actualiza
                        // translateX/Y/scale/... de inmediato (son
                        // MutableState, el cambio es visible al toque), pero
                        // `selectedLayer` (el id de la capa "vieja") solo se
                        // refresca cuando Compose recompone — eso pasa
                        // DESPUÉS, en el próximo frame. Resultado: por uno o
                        // más frames, el hilo de render veía el id de la
                        // capa VIEJA combinado con la transformación de la
                        // capa NUEVA, y dibujaba la capa vieja saltando a la
                        // posición/escala de la nueva — el "flash" de la
                        // otra capa reportado. `latestSelectedLayerForDrag`
                        // (definido más arriba, ya usado para el hit-test de
                        // drag por esta misma razón) es un State cuyo
                        // `.value` se lee en el momento exacto de la
                        // llamada, no al crear el lambda — así el id y la
                        // transformación quedan siempre sincronizados sin
                        // importar en qué instante exacto dispare el hilo
                        // de GL.
                        latestSelectedLayerForDrag.value?.let {
                            it.id to CameraFrame(translateX, translateY, scale, rotation, alpha, tiltX, tiltY, focusBlur, dollyZoom, scaleX, scaleY)
                        }
                    },
                    onRendererReady = { renderApi = RenderApiImpl(it) },
                    onAllVisibleLayersPainted = { canvasFullyPainted = true }
                )
                if (state.isImporting) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                // AUDITORÍA — "flash verde de milisegundos al reabrir un
                // proyecto": ver el comentario grande junto a
                // `canvasFullyPainted` más arriba. El overlay verde de carga
                // ahora se sostiene hasta que el renderer confirma el primer
                // pintado real (`canvasFullyPainted`), no solo hasta que el
                // ViewModel termina de decodificar en CPU
                // (`state.isLoadingProject`) — cualquiera de los dos que
                // siga pendiente mantiene el overlay puesto, tapando el
                // `glClearColor` verde de "lienzo vacío" mientras la GPU
                // termina de subir las texturas.
                if (state.isLoadingProject || !canvasFullyPainted) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(ChromaKeyGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                // --- Marco de la capa seleccionada: el rectángulo COMPLETO
                // que ocupa (mismo criterio que hitTestLayerAt), sin
                // importar cuánto de eso se vea transparente. Pedido
                // explícito: que quede claro hasta dónde "abarca" la
                // imagen para tocar/arrastrar, no solo lo pintado. Usa los
                // valores EN VIVO (translateX, scale, etc., no el frame
                // guardado del modelo) para que el marco siga el dedo
                // durante el arrastre sin quedar un frame atrás.
                //
                // Excepción a pedido explícito: mientras la pestaña "3D"
                // del modo edición está activa (extrude3DBridge.active,
                // ver [Extrude3DGestureBridge] y Extrude3DPanel), este
                // marco y sus 6 manijas NO se dibujan — el canvas queda
                // limpio, solo la imagen, y el gesto de arrastre/pellizco
                // pasa a orbitar/pellizcar el cuerpo 3D en vez de mover/
                // escalar la capa (ver el branch `if (extrude3DBridge.
                // active)` al principio del pointerInput, más abajo). ---
                if (selectedLayer != null && !selectedLayer.locked && !extrude3DBridge.active) {
                    val boxSize = hitTestBoxSize.value
                    val corners = layerBoundingQuadPx(
                        translateX = translateX,
                        translateY = translateY,
                        scaleVal = scale,
                        rotationDeg = rotation,
                        parallaxFactor = selectedLayer.parallaxFactor,
                        layerWidthPx = selectedLayer.widthPx,
                        layerHeightPx = selectedLayer.heightPx,
                        boxWidthPx = boxSize.width.toFloat(),
                        boxHeightPx = boxSize.height.toFloat(),
                        scaleXVal = scaleX,
                        scaleYVal = scaleY,
                        tiltXDeg = tiltX,
                        tiltYDeg = tiltY,
                        dollyZoom = dollyZoom
                    )
                    if (corners != null && corners.size == 4) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val frameColor = BrandPurpleLight
                            val strokeW = 2.dp.toPx()
                            // BUG REAL corregido — reportado con captura por
                            // el usuario ("los iconos están como que
                            // sueltos"): esta línea de contorno se dibujaba
                            // con las 4 esquinas CRUDAS de [corners], sin
                            // pasar por [clampedHandleSlots] — la misma
                            // función que SÍ usan las manijas (ver más abajo)
                            // para no desaparecer cerca del borde del
                            // Canvas. Con una capa muy escalada/acercada
                            // (esquinas reales bien afuera del viewport),
                            // el resultado eran dos cosas completamente
                            // desconectadas entre sí: una línea recta yendo
                            // directo hacia la esquina real (bien lejos,
                            // fuera de pantalla, cruzando el lienzo entero
                            // en diagonal) y, aparte, un círculo de manija
                            // "clavado" cerca del borde visible — exactamente
                            // el síntoma de la captura. Corrección: la línea
                            // de contorno ahora se traza sobre las MISMAS 4
                            // esquinas ya recortadas ([frameCornerSlots]) que
                            // usan las manijas más abajo — línea y manija
                            // quedan garantizadas coincidentes siempre,
                            // nunca una cosa por un lado y otra por otro.
                            val frameCornerSlots = clampedHandleSlots(
                                corners,
                                size,
                                HANDLE_BADGE_CLAMP_MARGIN_DP.toPx()
                            )
                            val frameCorners = listOf(
                                frameCornerSlots.getValue(HandlePosition.TOP_LEFT),
                                frameCornerSlots.getValue(HandlePosition.TOP_RIGHT),
                                frameCornerSlots.getValue(HandlePosition.BOTTOM_RIGHT),
                                frameCornerSlots.getValue(HandlePosition.BOTTOM_LEFT)
                            )
                            for (i in frameCorners.indices) {
                                val start = frameCorners[i]
                                val end = frameCorners[(i + 1) % frameCorners.size]
                                drawLine(frameColor, start, end, strokeW)
                            }
                            // --- Guías inteligentes de alineación (ver
                            // AlignmentGuides.kt): overlay TRANSITORIO —
                            // solo se dibuja algo mientras
                            // activeSnapGuideXPx/YPx no son null, es
                            // decir, mientras el gesto de arrastre/resize
                            // en curso está enganchado al centro/borde
                            // del lienzo (se limpian a null al soltar el
                            // dedo, ver los `pointerInput` de más arriba).
                            drawAlignmentGuideLines(
                                guideLineXPx = activeSnapGuideXPx,
                                guideLineYPx = activeSnapGuideYPx,
                                strokeWidthPx = 1.5.dp.toPx()
                            )
                            // --- 7 manijas intercambiables + 1 manija fija
                            // de reordenar (lateral izquierda, medio) —
                            // SOLO con "Edición > Imagen" activada (ver
                            // menú EdicionMenu, arriba del ícono Grabar).
                            // Con la opción apagada, la capa sigue
                            // mostrando su marco (para saber hasta dónde
                            // abarca y poder arrastrarla), pero sin
                            // manijas — la imagen queda "estática" salvo
                            // por la posición, tal como se pidió. Mismo
                            // criterio de esquinas que layerBoundingQuadPx:
                            // [0]=arriba-izq [1]=arriba-der [2]=abajo-der
                            // [3]=abajo-izq. Qué función dibuja cada una de
                            // las 7 manijas intercambiables depende del
                            // orden vigente (ver [HandlePosition]/
                            // [LayerHandleRole]/[effectiveHandleOrder]) —
                            // el mismo orden que usa el hit-test de gestos
                            // más arriba, así que el ícono que se ve
                            // siempre corresponde a la función real.
                            //
                            // A PEDIDO EXPLÍCITO DEL USUARIO — BUG VISUAL
                            // corregido (reportado con captura, comparado
                            // contra una vista limpia de referencia): estas
                            // 8 manijas son indispensables en el canvas
                            // PRINCIPAL y ahí siguen exactamente igual, sin
                            // tocar nada — el pedido fue específico sobre
                            // la ventana de modo edición AISLADO de una capa
                            // (`editModeLayerId` — la que muestra las
                            // pestañas Color/3D/Efecto a pantalla completa):
                            // ahí esas mismas 8 manijas se ven "sucias"
                            // superpuestas al marco, porque sus funciones ya
                            // se reordenan de otra forma en esa vista (los
                            // paneles flotantes de Color/3D/Efecto). Con
                            // `editModeLayerId == null` sumado a la
                            // condición de siempre, el marco (las 4 líneas
                            // de arriba, sin condición) se sigue dibujando
                            // en las DOS vistas — es lo único que debe verse
                            // dentro del modo aislado, un rectángulo azul
                            // limpio — pero las manijas en sí solo se
                            // dibujan fuera de él, en el canvas principal.
                            if (edicionImagenChecked && editModeLayerId == null) {
                                val badgeRadius = 11.dp.toPx()
                                val badgeRing = 1.6.dp.toPx()
                                val glyphStroke = 1.6.dp.toPx()

                                fun DrawScope.drawBadge(center: Offset, ringColor: Color, glyph: DrawScope.(Offset, Float, Color, Float) -> Unit) {
                                    drawCircle(Color.White, badgeRadius, center)
                                    drawCircle(ringColor, badgeRadius, center, style = Stroke(width = badgeRing))
                                    glyph(center, badgeRadius, ringColor, glyphStroke)
                                }

                                // Mientras se está reordenando, se dibuja el borrador en vivo
                                // (`reorderDraftOrder`); si no, el orden ya guardado (por-capa
                                // si existe, si no el global).
                                val order = if (reorderMode) (reorderDraftOrder ?: effectiveHandleOrder(selectedLayer.id)) else effectiveHandleOrder(selectedLayer.id)
                                // Esta capa es la que está en modo edición aislado ahora mismo —
                                // determina si la manija EDIT se dibuja como lápiz o como check
                                // (ver [drawGlyphForRole]).
                                val isEditingSelectedLayer = editModeLayerId == selectedLayer.id
                                // Acento de la manija de reordenar (rol REORDER): morado activo
                                // mientras el modo está prendido, el mismo frameColor que el
                                // resto si está apagado — mismo criterio "activo vs. inactivo"
                                // que el resto de la app. Se calcula antes del bucle porque el
                                // rol REORDER ahora se dibuja DENTRO de él (ver más abajo).
                                val reorderAccent = if (reorderMode) BrandPurpleLight else frameColor
                                // --- Único mapa con las 8 posiciones — ANTES `leftMid` (rol
                                // REORDER) vivía afuera de este mapa, en un badge aparte que
                                // nunca participaba del intercambio. ARREGLADO A PEDIDO ("todos
                                // rotan y cambian al arrastrar pero este no se mueve, quiero que
                                // también se reordene"): ahora es una posición más del mismo
                                // mapa, así que se dibuja con el MISMO bucle de abajo — y, al ser
                                // parte del mismo `slotOffsets` que usa el gesto de arrastre (ver
                                // más arriba, en el pointerInput), se puede arrastrar cualquier
                                // otra manija encima suyo (o ella a cualquier otra posición)
                                // exactamente igual que las otras 7.
                                //
                                // ARREGLADO A PEDIDO (captura real: manijas que "desaparecen"
                                // cerca del borde de la pantalla — el `Canvas` recorta cualquier
                                // cosa dibujada fuera de su propio tamaño) — ver el comentario
                                // grande junto a [clampedHandleSlots]. MISMA constante que los
                                // otros 3 sitios — [HANDLE_BADGE_CLAMP_MARGIN_DP] — así el punto
                                // donde se dibuja el badge y el punto donde se detecta el toque
                                // (ver el `pointerInput`, más arriba) son SIEMPRE el mismo. Reusa
                                // [frameCornerSlots] (ya calculado arriba para la línea de
                                // contorno) en vez de volver a llamar a [clampedHandleSlots] con
                                // los mismos argumentos — una sola fuente también a nivel de
                                // instancia, no solo de fórmula.
                                val slotOffsets = frameCornerSlots
                                for ((pos, center) in slotOffsets) {
                                    val role = order[pos] ?: continue
                                    if (reorderMode && pos == reorderDragFromPosition) {
                                        // Manija que se está arrastrando ahora mismo: se deja
                                        // tenue en su lugar de origen — la copia "de verdad" que
                                        // sigue al dedo se dibuja aparte, más abajo.
                                        drawCircle(Color.White.copy(alpha = 0.35f), badgeRadius, center)
                                        drawCircle(frameColor.copy(alpha = 0.35f), badgeRadius, center, style = Stroke(width = badgeRing))
                                    } else if (role == LayerHandleRole.REORDER) {
                                        // Rol especial: no pasa por [drawGlyphForRole] — ícono
                                        // check/swap propio, según el modo, con su propio acento
                                        // (mismo criterio que tenía el badge fijo de antes, ahora
                                        // aplicado a la posición que le toque en cada momento).
                                        drawBadge(center, reorderAccent) { c, r, col, sw ->
                                            if (reorderMode) drawCheckGlyph(c, r, col, sw) else drawSwapGlyph(c, r, col, sw)
                                        }
                                    } else {
                                        // isCancelIntent: mientras el modo reordenar está
                                        // activo, TODAS las manijas visibles (incluida la
                                        // DELETE) están en modo reordenar, así que la manija
                                        // DELETE funciona como "cancelar" (ver × dentro de
                                        // este bucle, hitsRole más arriba) — se dibuja el
                                        // círculo con × en vez de la papelera. Fuera de
                                        // reordenar, sigue el criterio de siempre: cancela
                                        // solo si ESTA capa es la que está en modo edición
                                        // aislado ahora mismo.
                                        val isCancelIntent = reorderMode || isEditingSelectedLayer
                                        drawBadge(center, frameColor) { c, r, col, sw -> drawGlyphForRole(role, c, r, col, sw, isEditingSelectedLayer, isCancelIntent) }
                                    }
                                }

                                // Manija fantasma: mientras se arrastra una manija para
                                // reordenar, sigue al dedo con su mismo ícono, para que se
                                // sienta "agarrada" (incluida la de reordenar/confirmar, ahora
                                // que también se puede arrastrar).
                                if (reorderMode) {
                                    val draggedFrom = reorderDragFromPosition
                                    val draggedRole = if (draggedFrom != null) order[draggedFrom] else null
                                    if (draggedRole == LayerHandleRole.REORDER) {
                                        // Mientras se arrastra, el modo reordenar siempre está
                                        // prendido acá adentro (este bloque entero vive dentro de
                                        // `if (reorderMode)`), así que el ícono en vivo siempre es
                                        // el check.
                                        drawBadge(reorderDragOffset, reorderAccent) { c, r, col, sw -> drawCheckGlyph(c, r, col, sw) }
                                    } else if (draggedRole != null) {
                                        // Mismo criterio que arriba: dentro de este bloque
                                        // `reorderMode` siempre es true, así que si se está
                                        // arrastrando la manija DELETE, la "manija fantasma"
                                        // también debe mostrar el círculo con × (cancelar),
                                        // nunca la papelera.
                                        drawBadge(reorderDragOffset, frameColor) { c, r, col, sw -> drawGlyphForRole(draggedRole, c, r, col, sw, isEditingSelectedLayer, isCancelIntent = true) }
                                    }
                                }
                            }
                        }

                        // --- Panel del mini-menú (manija de función
                        // "menú"): mismo look premium (Surface elevada +
                        // borde sutil) que EdicionMenu/GridMenu, para que
                        // se sienta de la misma familia visual que el
                        // resto de la app. Anclada en px absolutos a
                        // dondequiera que esté la manija con función
                        // "menú" AHORA MISMO (puede no ser ya la esquina
                        // sup. izquierda, si se reordenó — ver
                        // [effectiveHandleOrder]), no a un composable —
                        // porque la manija que la abre vive dentro del
                        // Canvas de arriba, no en el árbol de Compose.
                        // ARREGLADO (4): el ajuste anterior (radio+anillo del
                        // ícono + 10dp) todavía dejaba un hueco visible y
                        // grande en pantalla (confirmado por captura real
                        // del usuario) — el panel se veía "flotando",
                        // separado del ícono, en vez de colgar pegado a su
                        // pie. Se baja el margen extra de 10dp a 3dp (un
                        // hairline, apenas perceptible, para no tapar el
                        // propio ícono) y el eje X pasa de -4dp a
                        // -menuBadgeRadius, para que el ícono quede
                        // asentado justo sobre la esquina sup. izquierda
                        // del panel — "al pie del ícono", como se pidió —
                        // en vez de varios dp a su derecha.
                        // MISMA constante que los otros 3 sitios —
                        // [HANDLE_BADGE_CLAMP_MARGIN_DP] — así el panel
                        // cuelga siempre del pie de la manija tal como se
                        // la ve, nunca de una posición geométrica cruda
                        // que podría estar fuera de pantalla.
                        val anchorDensity = LocalDensity.current
                        val anchorSlots = clampedHandleSlots(
                            corners,
                            Size(boxSize.width.toFloat(), boxSize.height.toFloat()),
                            with(anchorDensity) { HANDLE_BADGE_CLAMP_MARGIN_DP.toPx() }
                        )
                        val topMidAnchor = anchorSlots.getValue(HandlePosition.TOP_MID)
                        val leftMidAnchor = anchorSlots.getValue(HandlePosition.LEFT_MID)
                        val anchorOrder = if (reorderMode) (reorderDraftOrder ?: effectiveHandleOrder(selectedLayer.id)) else effectiveHandleOrder(selectedLayer.id)
                        // Ancla de la manija "Restablecer" (por defecto la
                        // superior, medio — pero puede haberse reordenado),
                        // para que la mini-ventana de Restablecer salga
                        // colgando de su pie, como se pidió, en vez de
                        // aparecer centrada en toda la pantalla.
                        val restoreHandleAnchor = anchorOrder.entries
                            .firstOrNull { it.value == LayerHandleRole.RESTORE }
                            ?.key?.let { anchorSlots[it] } ?: topMidAnchor
                        // Ancla de la manija de reordenar/confirmar (rol REORDER) — igual
                        // criterio que `restoreHandleAnchor`: ya no es siempre `leftMidAnchor`,
                        // porque ahora esa manija también se puede arrastrar a otra posición.
                        // Usada por la mini-ventana "Solo aquí"/"Todos" más abajo.
                        val reorderHandleAnchor = anchorOrder.entries
                            .firstOrNull { it.value == LayerHandleRole.REORDER }
                            ?.key?.let { anchorSlots[it] } ?: leftMidAnchor

                        // --- Scrim invisible para "tocar afuera y
                        // cerrar" los 2 paneles restantes (Restablecer /
                        // Solo aquí-Todos): el freno de más arriba, en el
                        // pointerInput del canvas (`if (showReorderScopeMenu
                        // || showRestoreOptionsMenu) return@awaitEachGesture`),
                        // hace que CUALQUIER toque sobre el canvas se
                        // ignore por completo mientras uno de estos dos
                        // esté abierto — a propósito, para no confundir un
                        // toque cercano con el de una manija real (ver el
                        // comentario de ese freno). El problema real
                        // reportado: eso dejaba SIN NINGUNA forma de
                        // cerrar el panel salvo eligiendo una de sus
                        // propias opciones — tocar "afuera" (que es
                        // exactamente lo que ese freno ignora) no hacía
                        // nada. Este Box, del tamaño de todo el canvas, se
                        // dibuja DESPUÉS del marco/manijas pero ANTES de
                        // los paneles de abajo — en Compose, lo que se
                        // dibuja último es lo que recibe el toque primero,
                        // así que los paneles (dibujados encima de este
                        // scrim) siguen recibiendo sus propios toques con
                        // total normalidad, y cualquier toque que caiga
                        // FUERA de ellos cae en este scrim y los cierra —
                        // mismo comportamiento estándar que "tocar afuera
                        // para cerrar" en cualquier Popup/menú. (La manija
                        // "esquina sup. izquierda" ya no abre ningún panel
                        // — ver [enterEditModeForSelectedLayer] — así que
                        // ya no participa acá.)
                        if (showReorderScopeMenu || showRestoreOptionsMenu) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(showReorderScopeMenu, showRestoreOptionsMenu) {
                                        detectTapGestures {
                                            showReorderScopeMenu = false
                                            showRestoreOptionsMenu = false
                                        }
                                    }
                            )
                        }

                        // --- Mini-ventana "Restablecer" (manija superior,
                        // medio): colgando del pie de su propio ícono en el
                        // marco de edición, con el mismo criterio de anclaje
                        // que el menú de "Editar" (arriba) y "Solo aquí" /
                        // "Todos" (abajo) — nunca centrada en toda la
                        // pantalla. Deja elegir exactamente qué restablecer
                        // en vez de resetear todo de una, con 6 opciones
                        // puntuales:
                        //   • Todo      → rotación + ancho + alto (deja posición y zoom intactos)
                        //   • Rotación  → solo el ángulo
                        //   • Eje       → ancho Y alto juntos, sin tocar la rotación
                        //   • Zoom      → solo el tamaño general (`scale`)
                        //   • Ancho     → solo el estirado horizontal
                        //   • Alto      → solo el estirado vertical
                        // Cada opción cierra la ventana y aplica el cambio de inmediato.
                        if (edicionImagenChecked && showRestoreOptionsMenu) {
                            val anchor = restoreHandleAnchor
                            val menuBadgeRadius = 11.dp
                            val menuBadgeRing = 1.6.dp
                            // CORREGIDO DE RAÍZ (v4): los dos intentos anteriores
                            // calculaban a mano, en píxeles, dónde debía aparecer
                            // la mini-ventana de descripción de cada opción
                            // (con `onGloballyPositioned` + `Popup`) — y las dos
                            // veces terminó mal ubicada, corrida hacia la fila de
                            // arriba, de forma consistente. En vez de seguir
                            // peleando con ese cálculo manual (que depende de
                            // mecanismos internos de Compose difíciles de
                            // predecir en este entorno sin poder probar en un
                            // dispositivo real), la descripción ahora se abre
                            // DENTRO de la propia fila — empujando las filas de
                            // abajo hacia abajo, como un acordeón — en vez de
                            // ser un elemento flotante aparte. Así es
                            // estructuralmente imposible que quede mal ubicada:
                            // no hay coordenadas que calcular, porque la
                            // descripción directamente ES parte del layout de
                            // esa fila en el árbol de Compose.
                            var expandedRestoreInfo by remember { mutableStateOf<String?>(null) }
                            Box(
                                modifier = Modifier
                                    .offset {
                                        // Nace pegado al pie del icono (`anchor.y +
                                        // radio + anillo + 3dp`), con el borde
                                        // izquierdo casi alineado al icono
                                        // (`anchor.x - radio`) y creciendo hacia
                                        // la derecha desde ahí.
                                        IntOffset(
                                            (anchor.x - menuBadgeRadius.toPx()).roundToInt(),
                                            (anchor.y + (menuBadgeRadius + menuBadgeRing).toPx() + 3.dp.toPx()).roundToInt()
                                        )
                                    }
                            ) {
                                // El separador (`HorizontalDivider`) entre filas
                                // por diseño de Material3 SIEMPRE se estira hasta
                                // el ancho máximo disponible, sin importar qué tan
                                // angosto sea el texto de al lado. Con
                                // `Modifier.width(IntrinsicSize.Min)` en el
                                // `Column`, el ancho real del panel pasa a ser el
                                // de su fila más ancha, y RECIÉN dentro de ESE
                                // ancho — no de un máximo arbitrario — es que el
                                // separador y cada fila se estiran. Sin sobrante.
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = SurfaceTintedElevated,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                                    modifier = Modifier
                                        .wrapContentWidth()
                                        .widthIn(max = 260.dp)
                                        .shadow(elevation = 10.dp, shape = RoundedCornerShape(20.dp))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .width(IntrinsicSize.Min)
                                            .padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            "Restablecer",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        RestoreOptionRow(
                                            label = "Todo",
                                            icon = R.drawable.ic_restore_all,
                                            description = "Rotación, ancho y alto — la posición y el zoom no se tocan",
                                            isInfoExpanded = expandedRestoreInfo == "Todo",
                                            onToggleInfo = {
                                                expandedRestoreInfo = if (expandedRestoreInfo == "Todo") null else "Todo"
                                            },
                                            onDismiss = { showRestoreOptionsMenu = false }
                                        ) {
                                            rotation = 0f
                                            scaleX = 1f
                                            scaleY = 1f
                                            commitLiveFrame()
                                        }
                                        RestoreOptionRow(
                                            label = "Rotación",
                                            icon = R.drawable.ic_rotate,
                                            description = "Solo el ángulo de giro",
                                            isInfoExpanded = expandedRestoreInfo == "Rotación",
                                            onToggleInfo = {
                                                expandedRestoreInfo = if (expandedRestoreInfo == "Rotación") null else "Rotación"
                                            },
                                            onDismiss = { showRestoreOptionsMenu = false }
                                        ) {
                                            rotation = 0f
                                            commitLiveFrame()
                                        }
                                        RestoreOptionRow(
                                            label = "Eje",
                                            icon = R.drawable.ic_move_both_axes,
                                            description = "Ancho y alto juntos, sin tocar la rotación",
                                            isInfoExpanded = expandedRestoreInfo == "Eje",
                                            onToggleInfo = {
                                                expandedRestoreInfo = if (expandedRestoreInfo == "Eje") null else "Eje"
                                            },
                                            onDismiss = { showRestoreOptionsMenu = false }
                                        ) {
                                            scaleX = 1f
                                            scaleY = 1f
                                            commitLiveFrame()
                                        }
                                        RestoreOptionRow(
                                            label = "Zoom",
                                            icon = R.drawable.ic_zoom,
                                            description = "Solo el tamaño general de la capa",
                                            isInfoExpanded = expandedRestoreInfo == "Zoom",
                                            onToggleInfo = {
                                                expandedRestoreInfo = if (expandedRestoreInfo == "Zoom") null else "Zoom"
                                            },
                                            onDismiss = { showRestoreOptionsMenu = false }
                                        ) {
                                            scale = 1f
                                            commitLiveFrame()
                                        }
                                        RestoreOptionRow(
                                            label = "Ancho",
                                            icon = R.drawable.ic_resize_width,
                                            description = "Solo el estirado horizontal",
                                            isInfoExpanded = expandedRestoreInfo == "Ancho",
                                            onToggleInfo = {
                                                expandedRestoreInfo = if (expandedRestoreInfo == "Ancho") null else "Ancho"
                                            },
                                            onDismiss = { showRestoreOptionsMenu = false }
                                        ) {
                                            scaleX = 1f
                                            commitLiveFrame()
                                        }
                                        RestoreOptionRow(
                                            label = "Alto",
                                            icon = R.drawable.ic_resize_height,
                                            description = "Solo el estirado vertical",
                                            showDivider = false,
                                            isInfoExpanded = expandedRestoreInfo == "Alto",
                                            onToggleInfo = {
                                                expandedRestoreInfo = if (expandedRestoreInfo == "Alto") null else "Alto"
                                            },
                                            onDismiss = { showRestoreOptionsMenu = false }
                                        ) {
                                            scaleY = 1f
                                            commitLiveFrame()
                                        }
                                        // "Cerrar" (Text clickeable, esquina inferior
                                        // derecha) SACADO: ya no tiene sentido con el
                                        // scrim de "tocar afuera para cerrar" agregado
                                        // en el canvas — dejarlo era un botón
                                        // redundante que ya no cumplía ninguna función
                                        // que tocar afuera no cumpliera también.
                                    }
                                }
                            }
                        }

                        // --- Mini-ventana "Reordenar" (Solo / Todos —
                        // manija de reordenar, lateral izquierda, medio):
                        // ARREGLADO DE RAÍZ — antes cada opción era una
                        // "pill" individual (fondo redondeado propio,
                        // `RoundedCornerShape(20.dp)` + `.background(...)`)
                        // flotando suelta dentro del panel, sin título,
                        // así que se veía como dos botones sueltos en vez
                        // de una ventana de opciones — inconsistente con
                        // "Restablecer" (arriba), que es la referencia de
                        // estilo "premium" real de la app: filas PLANAS
                        // de ancho completo, separadas por un divisor
                        // fino, bajo un título en negrita. Ahora sigue
                        // exactamente ese mismo patrón — mismo tamaño de
                        // Surface/Column/título que Restablecer — para
                        // que ambas ventanas se sientan de la misma
                        // familia visual. "Solo" guarda el nuevo orden
                        // únicamente para esta capa; "Todos" lo guarda
                        // como el orden por defecto de cualquier capa que
                        // no tenga ya uno propio (ver
                        // [handleOrderPerLayer]/[handleOrderGlobal]).
                        // Elegir cualquiera de las dos entra directo al
                        // modo reordenar — no hace falta un paso aparte de
                        // "confirmar el alcance", el check de la manija
                        // más abajo ya cumple ese rol para el REORDEN en
                        // sí. Excepción: con "Restablecer" (3ra opción,
                        // más abajo) armada, "Solo"/"Todos" dejan de
                        // entrar a reordenar a mano y en cambio aplican
                        // el orden default de una — ver
                        // [restoringHandleOrder].
                        if (edicionImagenChecked && showReorderScopeMenu) {
                            // ARREGLADO: antes hardcodeado a `leftMidAnchor` — ahora que la
                            // manija de reordenar también se puede arrastrar a otra posición
                            // (ver arriba), esta mini-ventana tiene que colgar de DONDE ESTÉ
                            // ahora mismo, no siempre del lateral izquierdo.
                            val anchor = reorderHandleAnchor
                            val menuBadgeRadius = 11.dp
                            val menuBadgeRing = 1.6.dp
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (anchor.x - menuBadgeRadius.toPx()).roundToInt(),
                                            (anchor.y + (menuBadgeRadius + menuBadgeRing).toPx() + 3.dp.toPx()).roundToInt()
                                        )
                                    }
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = SurfaceTintedElevated,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                                    modifier = Modifier
                                        .wrapContentWidth()
                                        .widthIn(max = 260.dp)
                                        .shadow(elevation = 10.dp, shape = RoundedCornerShape(20.dp))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .width(IntrinsicSize.Min)
                                            .padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            "Reordenar",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        ReorderScopeOptionRow(
                                            label = "Solo",
                                            // Ícono SVG referenciado a lo que
                                            // hace: una sola imagen, para
                                            // "afecta nada más que la capa
                                            // actual".
                                            icon = R.drawable.ic_image_placeholder,
                                            showDivider = true
                                        ) {
                                            if (restoringHandleOrder) {
                                                // "Restablecer" + "Solo": fuerza
                                                // el orden default SOLO para esta
                                                // capa — un override explícito
                                                // (no solo borrar el override
                                                // existente), porque el global
                                                // puede no ser el default si ya
                                                // se reordenó con "Todos" antes.
                                                handleOrderPerLayer = handleOrderPerLayer + (selectedLayer.id to DEFAULT_HANDLE_ORDER)
                                                viewModel.updateHandleOrder("ONLY_HERE", selectedLayer.id, encodeHandleOrder(DEFAULT_HANDLE_ORDER))
                                                restoringHandleOrder = false
                                                showReorderScopeMenu = false
                                            } else {
                                                reorderDraftOrder = effectiveHandleOrder(selectedLayer.id)
                                                reorderScope = HandleReorderScope.ONLY_HERE
                                                reorderMode = true
                                                showReorderScopeMenu = false
                                            }
                                        }
                                        ReorderScopeOptionRow(
                                            label = "Todos",
                                            // Ícono SVG: varias capas
                                            // apiladas, para "afecta a
                                            // cualquier imagen del canvas,
                                            // no solo esta".
                                            icon = R.drawable.ic_layers,
                                            showDivider = true
                                        ) {
                                            if (restoringHandleOrder) {
                                                // "Restablecer" + "Todos": vuelve
                                                // el global al default Y borra
                                                // cualquier override por-capa —
                                                // un restablecimiento de verdad,
                                                // no solo "de acá en más", para
                                                // que ninguna capa se quede con
                                                // un orden custom viejo dando
                                                // vueltas.
                                                // Persiste el restablecimiento total ANTES de vaciar la
                                                // variable local: se necesitan las claves de
                                                // `handleOrderPerLayer` (capas con override "Solo") para
                                                // borrar también esos overrides del lado del ViewModel —
                                                // [EditorViewModel.restoreHandleOrder] con alcance "ALL"
                                                // solo resetea el global (ver su comentario), así que acá
                                                // se completa el reseteo real capa por capa.
                                                handleOrderPerLayer.keys.forEach { layerId ->
                                                    viewModel.restoreHandleOrder("ONLY_HERE", layerId)
                                                }
                                                viewModel.restoreHandleOrder("ALL", null)
                                                handleOrderGlobal = DEFAULT_HANDLE_ORDER
                                                handleOrderPerLayer = emptyMap()
                                                restoringHandleOrder = false
                                                showReorderScopeMenu = false
                                            } else {
                                                reorderDraftOrder = effectiveHandleOrder(selectedLayer.id)
                                                reorderScope = HandleReorderScope.ALL
                                                reorderMode = true
                                                showReorderScopeMenu = false
                                            }
                                        }
                                        // --- "Restablecer" (3ra opción, pedida
                                        // explícitamente): NO restablece nada
                                        // por sí sola al tocarla — solo "arma"
                                        // el modo restablecer (toggle) y deja un
                                        // mensaje de ayuda pegado debajo pidiendo
                                        // elegir "Solo" o "Todos" arriba, porque
                                        // restablecer el orden necesita el MISMO
                                        // alcance que reordenar a mano: ¿reset
                                        // nada más que esta capa, o el default
                                        // global de todas? Tocarla de nuevo
                                        // desarma el modo (toggle real, no un
                                        // botón de un solo sentido).
                                        ReorderScopeOptionRow(
                                            label = "Restablecer",
                                            icon = R.drawable.ic_restore_all,
                                            showDivider = false,
                                            isActive = restoringHandleOrder
                                        ) {
                                            restoringHandleOrder = !restoringHandleOrder
                                        }
                                        AnimatedVisibility(visible = restoringHandleOrder) {
                                            Text(
                                                "Selecciona Solo o Todos para restablecer el orden por defecto",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // --- Overlay de "congelar zona" de la categoría "Distorsión"
                // (ver [DistortionGestureBridge] y DistortionPanel): mientras
                // el modo de pintar máscara está activo, se pinta un tinte
                // semitransparente sobre la zona protegida — mismo criterio
                // de transformación (encuadre + centro + rotación) que el
                // marco de selección de arriba, para que el tinte quede
                // pegado a la imagen sin importar pan/zoom/rotación. Se
                // dibuja como una grilla de celdas (misma resolución que
                // [DistortionFreezeMask.gridResolution]) en vez de un solo
                // color plano, así el borde difuminado del pincel
                // ("dureza del borde") se nota en el tinte, no solo en el
                // resultado final.
                if (distortionBridge.active && distortionBridge.freezeModeActive && selectedLayer != null) {
                    // Se lee acá (no dentro del Canvas) para que la
                    // recomposición dependa explícitamente del contador de
                    // versión — mutar la máscara in-place no dispara nada
                    // por sí solo, así que se captura en un `val` para que
                    // Compose registre la lectura de este State antes de
                    // entrar al bloque de dibujo.
                    val mask = distortionBridge.freezeMask
                    val maskVersionTick = distortionBridge.freezeMaskVersion
                    if (mask != null) {
                        val boxSize = hitTestBoxSize.value
                        val overlayCorners = layerBoundingQuadPx(
                            translateX = translateX,
                            translateY = translateY,
                            scaleVal = scale,
                            rotationDeg = rotation,
                            parallaxFactor = selectedLayer.parallaxFactor,
                            layerWidthPx = selectedLayer.widthPx,
                            layerHeightPx = selectedLayer.heightPx,
                            boxWidthPx = boxSize.width.toFloat(),
                            boxHeightPx = boxSize.height.toFloat(),
                            scaleXVal = scaleX,
                            scaleYVal = scaleY,
                            tiltXDeg = tiltX,
                            tiltYDeg = tiltY,
                            dollyZoom = dollyZoom
                        )
                        if (overlayCorners != null && overlayCorners.size == 4) {
                            key(maskVersionTick) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val topLeft = overlayCorners[0]
                                val topRight = overlayCorners[1]
                                val bottomRight = overlayCorners[2]
                                val bottomLeft = overlayCorners[3]
                                val res = mask.gridResolution()
                                val tint = Color(0xFFFF3B30) // rojo "protegido" — mismo lenguaje visual que máscaras de otras apps de edición.
                                for (j in 0 until res) {
                                    val v0 = j.toFloat() / res
                                    val v1 = (j + 1).toFloat() / res
                                    for (i in 0 until res) {
                                        val u0 = i.toFloat() / res
                                        val amount = mask.sample((u0 + 0.5f / res), (v0 + 0.5f / res))
                                        if (amount <= 0.02f) continue
                                        val u1 = (i + 1).toFloat() / res
                                        // Bilineal manual entre las 4 esquinas del cuadrilátero de
                                        // la capa (topLeft/topRight/bottomLeft/bottomRight) — mismo
                                        // principio que layerBoundingQuadPx usa para las manijas,
                                        // aplicado acá a cada celda de la máscara en vez de a las
                                        // 4 esquinas de la imagen entera.
                                        fun lerpQuad(u: Float, v: Float): Offset {
                                            val top = androidx.compose.ui.geometry.Offset(
                                                topLeft.x + (topRight.x - topLeft.x) * u,
                                                topLeft.y + (topRight.y - topLeft.y) * u
                                            )
                                            val bottom = androidx.compose.ui.geometry.Offset(
                                                bottomLeft.x + (bottomRight.x - bottomLeft.x) * u,
                                                bottomLeft.y + (bottomRight.y - bottomLeft.y) * u
                                            )
                                            return androidx.compose.ui.geometry.Offset(
                                                top.x + (bottom.x - top.x) * v,
                                                top.y + (bottom.y - top.y) * v
                                            )
                                        }
                                        val p00 = lerpQuad(u0, v0)
                                        val p10 = lerpQuad(u1, v0)
                                        val p11 = lerpQuad(u1, v1)
                                        val p01 = lerpQuad(u0, v1)
                                        val path = androidx.compose.ui.graphics.Path().apply {
                                            moveTo(p00.x, p00.y)
                                            lineTo(p10.x, p10.y)
                                            lineTo(p11.x, p11.y)
                                            lineTo(p01.x, p01.y)
                                            close()
                                        }
                                        drawPath(path, color = tint, alpha = (amount * 0.45f).coerceIn(0f, 0.45f))
                                    }
                                }
                            }
                            }
                        }
                    }
                }


                // --- SACADO A PEDIDO: el chip "Editando imagen X" de la
                // cabecera de la imagen se eliminó. La salida del modo
                // edición aislado ya no depende de este chip — ahora la
                // misma manija "Editar" (esquina donde esté asignada,
                // según [effectiveHandleOrder]) hace de botón "confirmar/
                // guardar": mientras la capa está en modo edición, esa
                // manija dibuja un check en vez del lápiz (ver
                // `isEditingSelectedLayer` en el Canvas de manijas, más
                // arriba, y `drawGlyphForRole`) y tocarla llama a
                // `exitEditMode()` (ver `hitsRole(LayerHandleRole.EDIT)`,
                // más arriba en el gesto del canvas) — un solo ícono que
                // alterna "entrar"/"confirmar y salir", sin texto ni chip
                // aparte tapando la imagen.

                // --- Guías de composición: ahora se dibujan DETRÁS de las
                // capas (ver `gridBitmap`/`getGridBitmap` más arriba y
                // GLRenderer.onDrawFrame) en vez de como overlay de
                // Compose por encima de todo — por eso ya no hay un
                // Canvas acá. Sigue siendo solo del editor, NUNCA se
                // exporta al video (GLRenderer del exportador no recibe
                // getGridBitmap).

                // --- El botón de capas se movió a la esquina inferior
                // izquierda, junto a la barra de tiempo del timeline (ver
                // más abajo, donde está TimelineView) — antes vivía acá
                // arriba tapando parte del preview. ---

                // El hint "Arrastra · pellizca · gira con 2 dedos" se quitó
                // a pedido — quedaba redundante una vez que el usuario ya
                // conoce el gesto. Se conserva el aviso de "Capa bloqueada",
                // que sí es información que cambia y vale la pena mostrar.
                if (selectedLayer != null && selectedLayer.locked) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            "Capa bloqueada",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }


                // --- Cuentagotas: overlay que aparece ENCIMA de todo el
                // preview mientras se espera el toque. ANTES: un solo tap
                // ya elegía el color, sin poder ver antes qué se estaba
                // tocando ni corregir el dedo si apuntaba mal ("solo hay
                // una oportunidad para seleccionar el color dando un
                // click"). AHORA: al apoyar el dedo aparece una lupa
                // circular pegada arriba del punto tocado que muestra EN
                // VIVO el color de esa posición (se actualiza en cada
                // movimiento, sin soltar); recién al levantar el dedo se
                // confirma ese último color como elegido. Si el dedo se
                // levanta fuera del canvas (offset inválido) o se cancela
                // el gesto, no se confirma nada — solo se sale del modo
                // cuentagotas. ---
                if (eyedropperActiveForLayerId != null) {
                    val targetLayerId = eyedropperActiveForLayerId
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f))
                            .pointerInput(targetLayerId) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    var lastPos = down.position
                                    eyedropperTouchPos = lastPos
                                    renderApi?.pixelColor?.requestPixelColor(
                                        lastPos.x.roundToInt(),
                                        lastPos.y.roundToInt()
                                    ) { argb -> eyedropperLiveArgb = argb }

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: break
                                        if (change.pressed) {
                                            change.consume()
                                            lastPos = change.position
                                            eyedropperTouchPos = lastPos
                                            renderApi?.pixelColor?.requestPixelColor(
                                                lastPos.x.roundToInt(),
                                                lastPos.y.roundToInt()
                                            ) { argb -> eyedropperLiveArgb = argb }
                                        } else {
                                            // Dedo levantado: confirma el ÚLTIMO color
                                            // visto en la lupa como el elegido.
                                            val layerId = targetLayerId
                                            if (layerId != null) {
                                                renderApi?.pixelColor?.requestPixelColor(
                                                    lastPos.x.roundToInt(),
                                                    lastPos.y.roundToInt()
                                                ) { argb ->
                                                    eyedropperPickedColor = layerId to argb
                                                    eyedropperActiveForLayerId = null
                                                    eyedropperTouchPos = null
                                                    eyedropperLiveArgb = null
                                                }
                                            } else {
                                                eyedropperActiveForLayerId = null
                                                eyedropperTouchPos = null
                                                eyedropperLiveArgb = null
                                            }
                                            break
                                        }
                                    }
                                }
                            }
                    ) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 16.dp),
                            color = Color.Black.copy(alpha = 0.7f),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    if (eyedropperTouchPos == null)
                                        "Tocá y arrastrá sobre la imagen para elegir el color"
                                    else
                                        "Soltá para elegir este color",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "Cancelar",
                                    color = BrandPurpleLight,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.clickable {
                                        eyedropperActiveForLayerId = null
                                        eyedropperTouchPos = null
                                        eyedropperLiveArgb = null
                                    }
                                )
                            }
                        }

                        // --- Lupa flotante: sigue al dedo en tiempo real,
                        // desplazada hacia arriba para no quedar tapada por
                        // el dedo/mano. Muestra el color leído AHORA en un
                        // círculo grande + su código hex, con una línea guía
                        // que baja hasta el punto exacto que se está
                        // tocando (para no perder precisión aunque la lupa
                        // esté offset). ---
                        val touchPos = eyedropperTouchPos
                        if (touchPos != null) {
                            val liveColor = eyedropperLiveArgb?.let { Color(it) } ?: Color.Gray
                            val density = androidx.compose.ui.platform.LocalDensity.current
                            val loupeOffsetPx = with(density) { 96.dp.toPx() }
                            val loupeCenterY = (touchPos.y - loupeOffsetPx).coerceAtLeast(
                                with(density) { 90.dp.toPx() }
                            )
                            // Línea guía entre la lupa y el punto tocado.
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawLine(
                                    color = Color.White.copy(alpha = 0.8f),
                                    start = androidx.compose.ui.geometry.Offset(touchPos.x, loupeCenterY),
                                    end = touchPos,
                                    strokeWidth = with(density) { 1.5.dp.toPx() }
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .offset {
                                        androidx.compose.ui.unit.IntOffset(
                                            (touchPos.x - with(density) { 44.dp.toPx() }).roundToInt(),
                                            (loupeCenterY - with(density) { 44.dp.toPx() }).roundToInt()
                                        )
                                    }
                                    .size(88.dp)
                                    .clip(CircleShape)
                                    .background(liveColor)
                                    .border(3.dp, Color.White, CircleShape)
                            )
                            Surface(
                                modifier = Modifier
                                    .offset {
                                        androidx.compose.ui.unit.IntOffset(
                                            (touchPos.x - with(density) { 50.dp.toPx() }).roundToInt(),
                                            (loupeCenterY + with(density) { 50.dp.toPx() }).roundToInt()
                                        )
                                    },
                                color = Color.Black.copy(alpha = 0.7f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "#" + String.format("%06X", (eyedropperLiveArgb ?: 0) and 0xFFFFFF),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // --- HUD de snap de rotación: badge chico arriba al
                // centro del lienzo, SOLO visible mientras la manija
                // ROTATE está enganchada a un múltiplo de 15° (ver
                // [snapRotationToFifteenDegrees] y el `pointerInput` de
                // la manija ROTATE, más arriba, que llena/limpia
                // `activeRotationSnapDeg`). A propósito FUERA del `if
                // (eyedropperActiveForLayerId != null)` de arriba — nada
                // que ver con el cuentagotas, tiene que verse siempre que
                // se esté rotando, cuentagotas activo o no.
                val rotationSnapDeg = activeRotationSnapDeg
                if (rotationSnapDeg != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp),
                        color = Color.Black.copy(alpha = 0.7f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "${rotationSnapDeg.toInt()}°",
                            color = ALIGNMENT_GUIDE_COLOR,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            } // fin Box interior (Canvas real, ver ADR-005 Fase F)
            } // fin Box interior (fondo negro + deseleccionar, antes era el único Box exterior)
            // --- Aviso proactivo de papelera (ver LayerTrashScreen.kt): no
            // bloqueante, aparece una sola vez por episodio (regla completa
            // en EditorUiState.showTrashRecoveryBanner). Hermano superpuesto
            // de los dos Box de arriba, alineado arriba — flota sobre el
            // lienzo en vez de reservar su propia fila (ver el comentario
            // grande más arriba, donde se armó este Box exterior nuevo).
            if (state.showTrashRecoveryBanner) {
                TrashRecoveryBanner(
                    itemCount = state.trashedLayers.size,
                    onView = {
                        viewModel.dismissTrashBanner()
                        showLayerTrashDialog = true
                    },
                    onDismiss = { viewModel.dismissTrashBanner() },
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
            // Selector del fondo de trabajo: solo mientras se edita una capa. Va al final del Box para quedar
            // por encima de la imagen y siempre accesible.
            if (editModeLayerId != null) {
                EditBackgroundButton(
                    settings = editBackgroundState.settings,
                    onCycle = editBackgroundState::cycle,
                    onSelect = editBackgroundState::select,
                    onPickCustom = { showEditBackgroundColorPicker = true },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                )
            }
            } // fin Box exterior (solo tamaño: weight/fillMaxHeight, ver ADR-005 Fase F)

            if (!canvasFillsScreen) {

            // --- Timeline visual: una pista por capa con keyframes arrastrables ---
            // ANTES: este Box (y el TimelineView de adentro) tenían un tope
            // FIJO de 220dp (heightIn max=220dp), mientras que el Box
            // "relleno" de más abajo (línea ~807, placeholder del panel
            // Cámara/Look/Audio/Tiempo comentado) usaba weight(1f) — se
            // quedaba con TODO el espacio sobrante de la pantalla sin
            // importar cuánto necesitara realmente el timeline. Resultado:
            // apenas había 3-4 capas, el timeline llegaba a su tope de
            // 220dp y necesitaba scroll interno para llegar al "+", pero
            // como el relleno de abajo es EXACTAMENTE el mismo morado
            // sólido (BrandPurpleDeep), todo ese scroll pendiente se veía
            // como una sola pared uniforme tapando las capas y el "+" —
            // no había ningún panel invisible tapando nada, era solo mal
            // reparto de espacio entre estos dos hermanos.
            //
            // Ahora el timeline usa weight(1f) — se lleva el espacio
            // sobrante real de la pantalla (compartido con el relleno de
            // abajo, ver su propio comentario), así que en la gran mayoría
            // de los casos entran ruler + master + varias capas + el "+"
            // sin necesitar scroll para nada; solo con MUCHAS capas entra a
            // tallar el scroll interno de TimelineView, y en ese caso sí
            // hay contenido real de sobra (no una pared vacía).
            //
            // --- Envoltorio nuevo para el panel "Información del
            // proyecto": antes el Box de acá abajo (con weight(1f)) y
            // EditorBottomBar eran hermanos sueltos dentro de la Column de
            // toda la pantalla — cada uno con su propio pedazo de alto,
            // pero SIN un padre en común que abarcara los dos juntos, así
            // que no había forma de poner un panel que tapara am
            // BOS a la vez de punta a punta (el pedido: "desde la barra de
            // playhead hasta el borde de abajo de la pantalla", ruler +
            // capas + la barra Keyframes/Control/Módulos, todo junto). Ahora
            // ese Box exterior es el padre común: adentro, una Column
            // nueva reproduce EXACTAMENTE el mismo reparto de alto que
            // había antes (timeline con weight(1f) + EditorBottomBar con
            // su alto fijo) — mismo resultado visual cuando el panel está
            // cerrado — y al lado, como hermano de esa Column dentro del
            // mismo Box, va el panel nuevo, que al ocupar fillMaxSize()
            // cubre justo ese alto combinado.
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            // El timeline ocupa TODO el alto (hasta el borde inferior) y la
            // barra Módulos/Control/Keyframes se SUPERPONE solo sobre el área
            // de pistas: la columna de capas (cabeceras) sigue visible y
            // continúa hasta abajo, en vez de cortarse con un hueco.
            Box(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                TimelineView(
                    layers = state.layers,
                    // Ver comentario en TimelineView.kt: sin esto, el
                    // reordenamiento por arrastre "regresaba" a su lugar
                    // anterior al soltar el dedo, porque `setLayerZIndex`
                    // muta el zIndex de los mismos objetos Layer sin
                    // cambiar la referencia de forma que Compose lo note.
                    revision = state.revision,
                    selectedLayerId = state.selectedLayerId,
                    playheadMs = state.playheadMs,
                    projectDurationMs = state.projectDurationMs,
                    onSeek = { viewModel.seekTo(it) },
                    onSelectLayer = { selectLayerAndSync(it) },
                    onRetimeKeyframe = { layerId, oldMs, newMs -> viewModel.retimeKeyframe(layerId, oldMs, newMs) },
                    onToggleLayerVisibility = { layerId ->
                        // FASE 4.2-R5 (R5.1 del prompt maestro R5): antes
                        // esto llamaba directo a
                        // `viewModel.toggleLayerVisibility(layerId)`. El
                        // gesto de UI ("tocar el ícono de ojo") sigue
                        // siendo un toggle por diseño — TimelineView no
                        // conoce el valor deseado, solo la intención de
                        // invertir — pero la MUTACIÓN real ahora pasa por
                        // `LayerApi.setVisible(id, valorAbsoluto)`, nunca
                        // por un segundo `toggle*` que duplicaría la
                        // decisión (ver regla de R5.1: "la UI debe conocer
                        // el estado deseado"). El valor absoluto deseado
                        // se resuelve acá mismo, a partir del MISMO
                        // `state.layers` que ya se le pasa a TimelineView
                        // dos líneas más arriba — una sola fuente de
                        // verdad, sin leer nada por otro lado.
                        val current = state.layers.find { it.id == layerId }
                        if (layerApi != null && current != null) {
                            eliNerScope.launch { layerApi.setVisible(layerId, !current.visible) }
                        } else {
                            viewModel.toggleLayerVisibility(layerId)
                        }
                    },
                    onToggleLayerLock = { layerId ->
                        val current = state.layers.find { it.id == layerId }
                        if (layerApi != null && current != null) {
                            eliNerScope.launch { layerApi.setLocked(layerId, !current.locked) }
                        } else {
                            viewModel.toggleLayerLock(layerId)
                        }
                    },
                    onToggleLayerOrderLock = { layerId ->
                        val current = state.layers.find { it.id == layerId }
                        if (layerApi != null && current != null) {
                            eliNerScope.launch { layerApi.setOrderLocked(layerId, !current.orderLocked) }
                        } else {
                            viewModel.toggleLayerOrderLock(layerId)
                        }
                    },
                    onRenameLayer = { layerId, newName -> viewModel.renameLayer(layerId, newName) },
                    onChangeLayerColor = { layerId, colorArgb, useBW -> viewModel.setLayerCustomColor(layerId, colorArgb, useBW) },
                    onChangeLayerGradient = { layerId, startArgb, endArgb, angleDegrees, isRadial, useBW -> viewModel.setLayerGradient(layerId, startArgb, endArgb, angleDegrees, isRadial, useBW) },
                    onResetLayerColor = { layerId -> viewModel.resetLayerColor(layerId) },
                    // "Multicolor": un solo checkpoint de undo para el grupo
                    // entero + degradado repartido entre las capas marcadas
                    // (ver EditorViewModel.setLayersGradient), en vez de
                    // pintar el mismo degradado completo en cada capa por
                    // separado.
                    onChangeMultipleLayersColor = { layerIds, colorArgb, useBW -> viewModel.setLayersCustomColor(layerIds, colorArgb, useBW) },
                    onChangeMultipleLayersGradient = { layerIds, startArgb, endArgb, angleDegrees, isRadial, useBW, colorSpace -> viewModel.setLayersGradient(layerIds, startArgb, endArgb, angleDegrees, isRadial, useBW, colorSpace) },
                    onResetMultipleLayersColor = { layerIds -> viewModel.resetLayersColor(layerIds) },
                    onRequestEyedropper = { layerId -> eyedropperActiveForLayerId = layerId },
                    eyedropperResult = eyedropperPickedColor,
                    onConsumeEyedropperResult = { eyedropperPickedColor = null },
                    // FASE 4.2-R5 (R5.1/R5.18 del prompt maestro R5) —
                    // DECISIÓN DE ALCANCE, no un olvido: se evaluó migrar
                    // esto a `layerApi.reorderLayer(id, newZIndex)`, pero
                    // ese contrato pide un `newZIndex` ABSOLUTO, mientras
                    // que el gesto de arrastre del timeline solo produce
                    // `steps` (un delta relativo) — no existe un
                    // "newZIndex deseado" nativo en este call site. Forzar
                    // la conversión acá (leer `state.layers` para calcular
                    // `newZIndex = current.zIndex - steps` y mandarlo a la
                    // API, que small internamente lo vuelve a convertir a
                    // `steps` para llegar al `reorderTrack` real del
                    // ViewModel — ver `EditorViewModel.setLayerZIndex`)
                    // sería un doble round-trip sobre el mismo estado
                    // vivo, con más riesgo de desfasaje entre el
                    // `state.layers` de esta recomposición y el estado
                    // real en el momento en que la corrutina corre, sin
                    // ningún beneficio real de desacoplamiento — exactamente
                    // el tipo de "wrapper inútil" que R5.18/R5.22 piden
                    // evitar. `reorderTrack(trackId, steps)` ya es, por
                    // diseño, una operación nativa de gesto de UI — se
                    // deja tal cual, apuntando directo al ViewModel.
                    //
                    // Generalizado de `onReorderLayer` (solo capas) a
                    // `onReorderTrack` (capas + audio, mismo `trackId` que
                    // ya usa `TimelineView` — `Layer.id` o `AudioTrack.id`)
                    // — BUG REAL corregido: la fila de audio no participaba
                    // de este gesto en absoluto, quedaba fija en la
                    // playlist mientras las capas de imagen sí se podían
                    // reordenar arrastrando (reportado con capturas de
                    // pantalla).
                    onReorderTrack = { trackId, steps -> viewModel.reorderTrack(trackId, steps) },
                    onDeleteLayerRequest = { layer -> layerPendingDelete = layer },
                    onScrubStart = { viewModel.beginScrub() },
                    // Mismo estado que el botón principal Reproducir/Pausar de la barra superior.
                    isPlaying = state.isPlaying,
                    onScrubEnd = { viewModel.endScrub() },
                    // Toque simple sobre el cabezal de la ventana ampliada del audio: solo reproduce (pausar: botón principal).
                    onPlay = { viewModel.startPlayback() },
                    onAddTrackClick = { showAddTrackDialog = true },
                    audioTracks = state.audioTracks,
                    selectedAudioTrackId = selectedAudioTrackId,
                    onSelectAudioTrack = { trackId ->
                        selectedAudioTrackId = trackId
                        selectedAudioClipId = null
                        viewModel.clearSelection()
                    },
                    // Un clip se soltó en su carril u en otro carril de audio: se mueve y el carril destino y el
                    // clip pasan a ser la selección (el destino pudo ser otro carril, o el de origen dejó de existir).
                    onAudioClipMove = { clipId, destTrackId, startMs ->
                        viewModel.moveAudioClip(clipId, destTrackId, startMs)
                        // Igual que `onSelectAudioTrack`: elegir un carril de audio deja sin elegir la capa de imagen
                        // (el arrastre ya no selecciona al empezar, así que esto es lo único que la limpia).
                        viewModel.clearSelection()
                        selectedAudioTrackId = destTrackId
                        selectedAudioClipId = clipId
                    },
                    // BUG REAL corregido acá (reportado con captura de
                    // pantalla: "elimina directo sin aviso, sin ventana
                    // diciéndote que vas a eliminar la capa, y así es como
                    // funcionan las otras capas"): antes esto borraba el
                    // audio DIRECTO, sin pasar por ningún diálogo — a
                    // diferencia de cualquier capa de imagen, que sí pasa por
                    // `layerPendingDelete` (ver `onDeleteLayerRequest` arriba)
                    // antes de borrar de verdad. Ahora sigue el MISMO patrón
                    // exacto: el ícono de basura solo marca la intención
                    // (`audioTrackPendingDelete = trackId`), y el borrado real
                    // recién ocurre si el usuario confirma en el `AlertDialog`
                    // de más abajo.
                    onRemoveAudioRequest = { trackId -> audioTrackPendingDelete = trackId },
                    // Edición de CLIPS dentro de cada carril (estirar bordes,
                    // copiar/duplicar/eliminar/pegar/cargar) — ver
                    // `AudioClipEditActions`. Una por carril: rejilla,
                    // selección de tiempo y destino de "+Clip"/pegar
                    // dependen del carril.
                    audioClipActionsFor = { track ->
                        AudioClipEditActions(
                            onLengthChange = { clipId, lengthMs -> viewModel.setAudioClipLength(clipId, lengthMs) },
                            onLeftEdgeChange = { clipId, deltaMs -> viewModel.moveAudioClipLeftEdge(clipId, deltaMs) },
                            // Solo el clip elegido de ESTE carril: un clip elegido
                            // en otro carril no debe contar acá.
                            selectedClipId = selectedAudioClipId?.takeIf { track.clip(it) != null },
                            onSelectClip = { clipId -> selectedAudioClipId = clipId },
                            onCopy = { clipId -> viewModel.copyAudioClip(clipId) },
                            gridMs = track.gridStepMs,
                            gridBpm = track.gridBpm,
                            gridStep = track.gridStep,
                            onGridChange = { bpm, step -> viewModel.setAudioGrid(track.id, bpm, step) },
                            timeSelection = state.audioTimeSelection?.takeIf { it.trackId == track.id }?.range,
                            onSelectClipRange = { clipId -> viewModel.selectAudioClipRange(clipId) },
                            onSelectRangeAtPlayhead = { viewModel.selectAudioRangeAtPlayhead(track.id) },
                            onTimeSelectionChange = { s, e -> viewModel.selectAudioTimeRange(track.id, s, e) },
                            onTimeRangeOp = { op -> viewModel.applyAudioTimeRangeOp(op) },
                            onClearTimeSelection = { viewModel.clearAudioTimeSelection() },
                            onCut = { clipId -> viewModel.cutAudioClip(clipId) },
                            onDuplicate = { clipId -> viewModel.duplicateAudioClip(clipId) },
                            onDelete = { clipId -> audioClipPendingDelete = clipId },
                            // "Renombrar" del menú del clip: solo ESE clip (el lápiz de la fila es del carril).
                            onRenameClip = { clipId, newName -> viewModel.renameAudioClip(clipId, newName) },
                            onPasteAtPlayhead = { viewModel.pasteAudioClipAtPlayhead(track.id) },
                            onImportClipAt = { startMs -> onImportAudioClick(startMs, track.id) },
                            onSplit = { clipId -> viewModel.splitAudioClipAtPlayhead(clipId) },
                            onToggleReverse = { clipId -> viewModel.toggleAudioReverse(context, clipId) },
                            onTrimToSelections = { clipId, selections -> viewModel.trimAudioClipToSelections(clipId, selections) },
                            onToggleNormalize = { clipId -> viewModel.toggleAudioNormalize(context, clipId) },
                            onMergeWithNext = { clipId -> viewModel.mergeAudioClipWithNext(clipId) },
                            canMergeWithNext = { clipId -> track.mergeCandidateAfter(clipId) != null },
                            onToggleMute = { clipId -> viewModel.toggleAudioMute(clipId) },
                            onToggleLoop = { clipId -> viewModel.toggleAudioLoop(clipId) },
                            onFadeChange = { clipId, fadeInMs, fadeOutMs -> viewModel.setAudioFade(clipId, fadeInMs, fadeOutMs) },
                            onTrackVolumeIconTap = { trackId -> viewModel.tapAudioTrackVolumeIcon(trackId) },
                            onTrackVolumeChange = { trackId, volume -> viewModel.setAudioTrackVolume(trackId, volume) },
                            onTrackPanChange = { trackId, pan -> viewModel.setAudioTrackPan(trackId, pan) },
                            onReplaceSource = { clipId -> onReplaceAudioSourceClick(clipId) },
                            hasClipboard = state.audioClipClipboard != null,
                            playheadMs = state.playheadMs,
                            sourceStates = audioSourceStates,
                            onRetrySource = { clipId -> viewModel.retryAudioSource(clipId) }
                        )
                    },
                    // --- Las acciones reales del panel de audio (ver
                    // AudioTrackRow.kt/AudioClip.kt) — mismo patrón exacto
                    // que `onRenameLayer`/`onChangeLayerColor`/etc. de
                    // abajo, con el id del carril: nombre/color/orden son
                    // identidad de cada CARRIL.
                    // El lápiz de la fila renombra el CARRIL completo, nunca un clip.
                    onRenameAudio = { trackId, newName -> viewModel.renameAudioTrack(trackId, newName) },
                    onChangeAudioColor = { trackId, colorArgb, useBW -> viewModel.setAudioCustomColor(trackId, colorArgb, useBW) },
                    onChangeAudioGradient = { trackId, startArgb, endArgb, angle, isRadial, useBW ->
                        viewModel.setAudioGradient(trackId, startArgb, endArgb, angle, isRadial, useBW)
                    },
                    onResetAudioColor = { trackId -> viewModel.resetAudioColor(trackId) },
                    onToggleAudioOrderLock = { trackId -> viewModel.toggleAudioOrderLock(trackId) },
                    // --- Ver el comentario grande en TimelineRow/
                    // LayerActionAccordion (TimelineView.kt): mientras
                    // cualquiera de las tres pestañas de abajo (Keyframes/
                    // Control/Módulos) está abierta, el panel de opciones de
                    // cada capa (lápiz/paleta/ojo/candados/basura) tiene
                    // que dejar de abrirse "al costado" — ahí mismo es
                    // donde vive el panel de la pestaña abierta (ver
                    // SectionPlaceholderPanel más abajo) y quedaba tapado.
                    // expandedBottomSection ya es la única fuente de
                    // verdad de "qué pestaña está abierta" (null = ninguna),
                    // así que este booleano es simplemente esa pregunta.
                    isBottomPanelExpanded = expandedBottomSection != null,
                    bottomInset = BOTTOM_BAR_HEIGHT,
                    audioPreview = rememberAudioClipPreviewControls(viewModel, state.audioClipPreview?.loopEnabled == true),
                    onAudioDetailOpenChange = { open ->
                        audioDetailOpen = open
                        // Un panel de Módulos/Control/Keyframes abierto se dibuja POR ENCIMA del timeline
                        // (es su hermano con zIndex 5): taparía la ventana. Se cierra al abrirla.
                        if (open) expandedBottomSection = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                )

                // --- El ícono de capas + flecha (y el menú "Multicolor" que
                // se abre al tocarlo) ya NO vive acá: se movió DENTRO de
                // TimelineView (ver TimelineView.kt), porque esa función
                // necesita leer y modificar el color de TODAS las capas a
                // la vez — algo que TimelineView ya podía hacer con sus
                // propios parámetros (onChangeLayerColor, onChangeLayerGradient,
                // onResetLayerColor), sin tener que subir ese estado hasta
                // acá y volver a bajarlo. Antes vivía en este archivo porque
                // el viejo panel emergente de capas era más simple y no
                // necesitaba nada de eso.

                // --- Panel vacío de Keyframes / Control / Módulos: se
                // superpone al timeline (master + capas) cuando una de las
                // tres pestañas de abajo está activa, PERO nunca tapa la
                // regla de tiempo de arriba ni la barra de pestañas de
                // abajo — el padding(top = RULER_HEIGHT, start =
                // LABEL_COLUMN_WIDTH) recorta exactamente ese hueco, mismos
                // valores que ya usan TimelineView y EditorBottomBar, así
                // los tres quedan perfectamente alineados sin duplicar
                // números a mano. Vive DENTRO de este mismo Box (el que ya
                // tiene el alto real del timeline vía weight(1f)), así su
                // borde inferior cae justo, sin espacio de más, donde
                // empieza EditorBottomBar.
                expandedBottomSection?.let { section ->
                    SectionPlaceholderPanel(
                        section = section,
                        onClose = { expandedBottomSection = null },
                        // --- Ver comentario completo en
                        // SectionPlaceholderPanel/ControlImageOptionsPanel
                        // (EditorBottomBar.kt): por ahora TODAS las capas
                        // son de imagen, así que esto es simplemente "hay
                        // una capa seleccionada" — se deja explícito acá
                        // (en vez de un `true` fijo adentro del panel)
                        // para que el día que existan capas de otro tipo
                        // esto se pueda filtrar por tipo real sin tocar
                        // EditorBottomBar.kt.
                        hasImageLayerSelected = selectedLayer != null,
                        // El cajón de Módulos muestra la lista del tipo de capa seleccionado (audio o imagen).
                        modulesTarget = modulesTargetFor(
                            selectedAudioTrackId = selectedAudioTrackId,
                            selectedLayerId = state.selectedLayerId,
                            existingAudioTrackIds = state.audioTracks.map { it.id }
                        ),
                        onJoystickDirectionChange = { x, y ->
                            joystickMover.setDirection(x, y)
                        },
                        onZoomXModuleClick = { zoomXWindowOpen = true },
                        onReverbModuleClick = {
                            // Cargar el módulo en el carril (si aún no lo tiene) y mostrar su ventana.
                            selectedAudioTrackId?.let { viewModel.addReverb(it) }
                            reverbWindowOpen = true
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = LABEL_COLUMN_WIDTH, top = RULER_HEIGHT, bottom = BOTTOM_BAR_HEIGHT)
                            .zIndex(5f)
                    )
                }
            }

            // --- Cabecera de secciones Keyframes / Control / Módulos ---
            // Antes acá solo había un relleno morado sólido de 16dp para
            // cerrar el borde inferior del timeline. Ahora ese espacio pasa
            // a ser esta barra de navegación entre paneles: arranca justo
            // donde termina la columna de miniaturas de las capas (nunca
            // desde el borde izquierdo de la pantalla — el hueco de la
            // izquierda deja ver el mismo relleno morado de fondo), y ofrece
            // tres secciones — Módulos a la izquierda, Control al medio,
            // Keyframes a la derecha — cada una abre su cajón
            // (Keyframes todavía es un marcador "Próximamente").
            if (!audioDetailOpen) {
                EditorBottomBar(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
                    selectedSection = expandedBottomSection,
                    onKeyframesClick = {
                        expandedBottomSection = if (expandedBottomSection == BottomBarSection.KEYFRAMES) null
                            else BottomBarSection.KEYFRAMES
                    },
                    onControlClick = {
                        expandedBottomSection = if (expandedBottomSection == BottomBarSection.CONTROL) null
                            else BottomBarSection.CONTROL
                    },
                    onModulesClick = {
                        expandedBottomSection = if (expandedBottomSection == BottomBarSection.MODULES) null
                            else BottomBarSection.MODULES
                    }
                )
            }
            } // fin del Box interno (timeline + EditorBottomBar superpuesta)

            // --- Panel "Editando imagen": tapa TODO lo de abajo (ruler +
            // capas + la barra Keyframes/Control/Módulos) de punta a punta,
            // mismo patrón que ProjectInfoPanel arriba — Box hermano de la
            // Column (timeline+bottombar) dentro de este mismo Box
            // exterior con weight(1f), así su fillMaxSize() cubre
            // exactamente ese alto combinado completo, sin dejar nada
            // asomado abajo ni arriba. Sin padding, sin borde amarillo
            // (eso era tu marcador en la referencia, no un color real
            // pedido) — mismo morado oscuro sólido que el resto de
            // ventanas de la app (SurfaceTintedElevated).
            // Chequeo explícito con `!= null` (no `selectedLayer?.id`) a
            // propósito acá: LayerColorEditPanel de abajo necesita un
            // Layer no-nulo, y Kotlin solo puede "smart cast" selectedLayer
            // como no-nulo dentro de este bloque si la condición lo
            // verifica de forma DIRECTA — comparar `selectedLayer?.id` no
            // alcanza para que el compilador lo infiera, aunque en la
            // práctica sea imposible que este bloque corra con
            // selectedLayer null (editModeLayerId ya no sería igual a
            // null.id). Este fue justo el error real que rompió el build
            // (`Argument type mismatch: actual type is 'Layer?', but
            // 'Layer' was expected`).
            // A PEDIDO DEL USUARIO — MULTI-VENTANA: "Recolor" y "Básico"
            // (Color) ya NO usan esta ventana de abajo — sus ajustes viven
            // enteros en sendas ventanas flotantes (ver RecolorFloatingWindow
            // y ColorBasicoFloatingWindow, más arriba en este mismo Box).
            // Esta ventana de abajo ahora se controla con su PROPIO flag
            // independiente (`effectsWindowOpen`), igual que las demás —
            // ya no depende de "qué pestaña esté activa", así que puede
            // seguir abierta al mismo tiempo que Recolor/Básico/3D.
            if (editModeLayerId != null && selectedLayer != null && editModeLayerId == selectedLayer.id && effectsWindowOpen) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(10f),
                    color = SurfaceTintedElevated
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LayerColorEditPanel(
                            layer = selectedLayer,
                            viewModel = viewModel,
                            extrude3DBridge = extrude3DBridge,
                            effectsCategory = editImageEffectsCategory,
                            onEffectsCategoryChange = { editImageEffectsCategory = it },
                            ctrl = effectsCtrl,
                            sources = effectsSources
                        )
                        // A PEDIDO DEL USUARIO: ahora que este panel puede
                        // convivir con Recolor/Básico/3D abiertos a la vez,
                        // necesita su propia forma de cerrarse — antes
                        // "se cerraba" nada más porque el usuario pasaba a
                        // otra pestaña de un slot único que ya no existe.
                        IconButton(
                            onClick = { effectsWindowOpen = false },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .zIndex(11f)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_close),
                                contentDescription = "Cerrar Efecto",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            // --- Panel "Información del proyecto": tapa TODO lo de abajo
            // (regla, capas, barra Keyframes/Control/Módulos) de punta a
            // punta, con animación de acordeón — se despliega desde arriba
            // hacia abajo al abrir (expandVertically, anclado arriba) y se
            // retrae hacia arriba al cerrar (shrinkVertically, mismo
            // ancla). Dos formas de cerrar, como pediste: la X de adentro
            // del panel (ver ProjectInfoPanel) y tocar de nuevo este mismo
            // ícono en la barra de arriba (ic_project_info) — ambas
            // terminan en lo mismo, showProjectInfoPanel = false, así que
            // ninguna de las dos necesita lógica extra acá.
            // BUG REAL DE COMPILACIÓN corregido (esto es lo que rompió el
            // build en GitHub Actions): `AnimatedVisibility` no es una sola
            // función — Compose declara varias versiones con el mismo
            // nombre (la genérica, y otras que son extensión de
            // ColumnScope/RowScope). Acá este Box está anidado DENTRO de la
            // Column general de toda la pantalla (más arriba en este mismo
            // archivo), así que esa ColumnScope sigue "alcanzable" como
            // receptor implícito aunque el Box esté en el medio. El
            // compilador encontró esa versión de ColumnScope como
            // candidata y no supo decidir automáticamente por la genérica,
            // así que pedía un receptor explícito ("cannot be called in
            // this context with an implicit receiver"). La solución real
            // es nombrar el paquete completo acá, así no hay ninguna
            // ambigüedad posible: SIEMPRE la versión genérica, sea cual
            // sea el anidado de Column/Box a su alrededor.
            androidx.compose.animation.AnimatedVisibility(
                visible = showProjectInfoPanel,
                enter = expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = tween(durationMillis = 320)
                ) + fadeIn(animationSpec = tween(durationMillis = 220)),
                exit = shrinkVertically(
                    shrinkTowards = Alignment.Top,
                    animationSpec = tween(durationMillis = 280)
                ) + fadeOut(animationSpec = tween(durationMillis = 160)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .zIndex(10f)
            ) {
                ProjectInfoPanel(
                    onClose = { showProjectInfoPanel = false },
                    title = state.projectName,
                    onTitleChange = { viewModel.renameProject(it) },
                    releaseYear = state.releaseYear,
                    onReleaseYearChange = { viewModel.updateReleaseYear(it) },
                    genre = state.genre,
                    onGenreChange = { viewModel.updateGenre(it) },
                    durationMinutes = state.infoDurationMinutes,
                    onDurationMinutesChange = { viewModel.updateInfoDurationMinutes(it) },
                    castPhotoFiles = state.castPhotoFiles,
                    onPickCastPhoto = onPickCastPhotoClick,
                    onRemoveCastPhoto = { viewModel.removeCastPhoto(it) },
                    modifier = Modifier.fillMaxSize()
                )
            }
            } // fin del Box exterior (timeline+bottombar normal, o panel de info encima)

            } // fin if (!canvasFillsScreen)
        } // fin de la Column (preview + línea de tiempo), ahora hija del Box de abajo

        // --- Ventanas flotantes de edición: Recolor / Color Básico / 3D ---
        // A PEDIDO DEL USUARIO — ARREGLO PROFESIONAL DEL BUG REPORTADO CON
        // CAPTURA ("solo permite una sola ventana... y no dos o más"):
        // las tres ventanas de acá abajo son HERMANAS entre sí y de la
        // Column de preview+timeline, dentro de este mismo Box — cada una
        // se dibuja o no según su PROPIO flag independiente
        // (`recolorWindowOpen`, `colorBasicoWindowOpen`,
        // `basico3DWindowOpen`), sin ningún estado compartido de un solo
        // slot que las obligue a excluirse entre sí. Resultado: el
        // usuario puede tener dos, o las tres, abiertas y visibles al
        // mismo tiempo — tantas como vaya tocando —, cada una arrastrable
        // y cerrable por separado con su propia ×, exactamente como un
        // host de plugins de audio flotantes (FL Studio, VST) donde cada
        // plugin es su propia ventana independiente.
        //
        // Para que dos o tres ventanas recién abiertas no nazcan tapándose
        // exactamente en el mismo punto (esquina superior izquierda), cada
        // una arranca con un offset ligeramente escalonado — el usuario
        // puede arrastrar cualquiera a cualquier otra parte del canvas
        // apenas se abre, esto es solo el punto de partida.
        val floatingWindowBaseOffsetPx = with(androidx.compose.ui.platform.LocalDensity.current) {
            Offset(20.dp.toPx(), 90.dp.toPx())
        }
        val floatingWindowStaggerPx = with(androidx.compose.ui.platform.LocalDensity.current) {
            Offset(28.dp.toPx(), 28.dp.toPx())
        }
        // Un solo registro, compartido por las tres ventanas (Recolor /
        // Color Básico / 3D Básico) — ver el comentario grande sobre
        // [FloatingWindowMinimizedRegistry] para el porqué: es lo que le
        // permite a cada una, al minimizarse, esquivar a las otras dos
        // en vez de quedar apiladas en el mismo ícono.
        val floatingWindowMinimizedRegistry = remember { FloatingWindowMinimizedRegistry() }

        if (recolorFloatingWindowVisible) {
            // `selectedLayer` es nullable — `recolorFloatingWindowVisible`
            // ya exige que no lo sea (ver su definición, más arriba en
            // este archivo), pero el compilador no puede probarlo a
            // través de un `val` booleano ya calculado, así que se
            // resuelve con `?.let` acá en vez de forzar con `!!`.
            selectedLayer?.let { layer ->
                RecolorFloatingWindow(
                    layer = layer,
                    context = context,
                    viewModel = viewModel,
                    initialOffset = floatingWindowBaseOffsetPx,
                    onClose = { recolorWindowOpen = false },
                    onInteracted = {
                        floatingWindowZOrderCounter += 1f
                        recolorWindowZIndex = floatingWindowZOrderCounter
                    },
                    minimizedRegistry = floatingWindowMinimizedRegistry,
                    containerSizePx = floatingWindowAreaSizePx,
                    modifier = Modifier.zIndex(20f + recolorWindowZIndex)
                )
            }
        }

        if (colorBasicoFloatingWindowVisible) {
            // Mismo motivo que en el bloque de "Recolor" de acá arriba:
            // `?.let` en vez de `!!`. Offset escalonado una vez respecto
            // al de "Recolor" para que, si el usuario abre las dos juntas,
            // no aparezcan exactamente superpuestas.
            selectedLayer?.let { layer ->
                ColorBasicoFloatingWindow(
                    layer = layer,
                    context = context,
                    viewModel = viewModel,
                    initialOffset = floatingWindowBaseOffsetPx + floatingWindowStaggerPx,
                    onClose = { colorBasicoWindowOpen = false },
                    onInteracted = {
                        floatingWindowZOrderCounter += 1f
                        colorBasicoWindowZIndex = floatingWindowZOrderCounter
                    },
                    minimizedRegistry = floatingWindowMinimizedRegistry,
                    containerSizePx = floatingWindowAreaSizePx,
                    modifier = Modifier.zIndex(20f + colorBasicoWindowZIndex)
                )
            }
        }

        if (editModeLayerId != null && selectedLayer != null &&
            editModeLayerId == selectedLayer.id && basico3DWindowOpen
        ) {
            // Offset escalonado dos veces respecto al de "Recolor" — si
            // el usuario abre las tres ventanas juntas, cada una nace en
            // un punto distinto del canvas.
            Basico3DFloatingWindow(
                layer = selectedLayer,
                context = context,
                viewModel = viewModel,
                extrude3DBridge = extrude3DBridge,
                initialOffset = floatingWindowBaseOffsetPx + floatingWindowStaggerPx + floatingWindowStaggerPx,
                onClose = { basico3DWindowOpen = false },
                onInteracted = {
                    floatingWindowZOrderCounter += 1f
                    basico3DWindowZIndex = floatingWindowZOrderCounter
                },
                minimizedRegistry = floatingWindowMinimizedRegistry,
                containerSizePx = floatingWindowAreaSizePx,
                modifier = Modifier.zIndex(20f + basico3DWindowZIndex)
            )
        }

        if (editModeLayerId != null && selectedLayer != null &&
            editModeLayerId == selectedLayer.id && contornoWindowOpen
        ) {
            // Offset escalonado tres veces respecto al de "Recolor" —
            // sigue la misma cadena de las tres ventanas de arriba.
            ContornoFloatingWindow(
                layer = selectedLayer,
                viewModel = viewModel,
                ctrl = effectsCtrl,
                sources = effectsSources,
                initialOffset = floatingWindowBaseOffsetPx +
                    floatingWindowStaggerPx + floatingWindowStaggerPx + floatingWindowStaggerPx,
                onClose = { contornoWindowOpen = false },
                onInteracted = {
                    floatingWindowZOrderCounter += 1f
                    contornoWindowZIndex = floatingWindowZOrderCounter
                },
                minimizedRegistry = floatingWindowMinimizedRegistry,
                containerSizePx = floatingWindowAreaSizePx,
                modifier = Modifier.zIndex(20f + contornoWindowZIndex)
            )
        }

        if (editModeLayerId != null && selectedLayer != null &&
            editModeLayerId == selectedLayer.id && resplandorWindowOpen
        ) {
            // Offset escalonado cuatro veces — última de la cadena.
            ResplandorFloatingWindow(
                layer = selectedLayer,
                viewModel = viewModel,
                ctrl = effectsCtrl,
                sources = effectsSources,
                initialOffset = floatingWindowBaseOffsetPx +
                    floatingWindowStaggerPx + floatingWindowStaggerPx + floatingWindowStaggerPx + floatingWindowStaggerPx,
                onClose = { resplandorWindowOpen = false },
                onInteracted = {
                    floatingWindowZOrderCounter += 1f
                    resplandorWindowZIndex = floatingWindowZOrderCounter
                },
                minimizedRegistry = floatingWindowMinimizedRegistry,
                containerSizePx = floatingWindowAreaSizePx,
                modifier = Modifier.zIndex(20f + resplandorWindowZIndex)
            )
        }

        if (editModeLayerId != null && selectedLayer != null &&
            editModeLayerId == selectedLayer.id && sombraWindowOpen
        ) {
            // Offset escalonado cinco veces — sigue la misma cadena.
            SombraFloatingWindow(
                layer = selectedLayer,
                viewModel = viewModel,
                ctrl = effectsCtrl,
                sources = effectsSources,
                initialOffset = floatingWindowBaseOffsetPx +
                    floatingWindowStaggerPx + floatingWindowStaggerPx + floatingWindowStaggerPx +
                    floatingWindowStaggerPx + floatingWindowStaggerPx,
                onClose = { sombraWindowOpen = false },
                onInteracted = {
                    floatingWindowZOrderCounter += 1f
                    sombraWindowZIndex = floatingWindowZOrderCounter
                },
                minimizedRegistry = floatingWindowMinimizedRegistry,
                containerSizePx = floatingWindowAreaSizePx,
                modifier = Modifier.zIndex(20f + sombraWindowZIndex)
            )
        }

        if (editModeLayerId != null && selectedLayer != null &&
            editModeLayerId == selectedLayer.id && reflejoWindowOpen
        ) {
            // Offset escalonado seis veces — sigue la misma cadena.
            ReflejoFloatingWindow(
                layer = selectedLayer,
                viewModel = viewModel,
                ctrl = effectsCtrl,
                sources = effectsSources,
                initialOffset = floatingWindowBaseOffsetPx +
                    floatingWindowStaggerPx + floatingWindowStaggerPx + floatingWindowStaggerPx +
                    floatingWindowStaggerPx + floatingWindowStaggerPx + floatingWindowStaggerPx,
                onClose = { reflejoWindowOpen = false },
                onInteracted = {
                    floatingWindowZOrderCounter += 1f
                    reflejoWindowZIndex = floatingWindowZOrderCounter
                },
                minimizedRegistry = floatingWindowMinimizedRegistry,
                containerSizePx = floatingWindowAreaSizePx,
                modifier = Modifier.zIndex(20f + reflejoWindowZIndex)
            )
        }

        if (editModeLayerId != null && selectedLayer != null &&
            editModeLayerId == selectedLayer.id && distortionWindowOpen
        ) {
            // Offset escalonado siete veces — sigue la misma cadena.
            DistortionFloatingWindow(
                layer = selectedLayer,
                context = context,
                viewModel = viewModel,
                distortionBridge = distortionBridge,
                initialOffset = floatingWindowBaseOffsetPx +
                    floatingWindowStaggerPx + floatingWindowStaggerPx + floatingWindowStaggerPx +
                    floatingWindowStaggerPx + floatingWindowStaggerPx + floatingWindowStaggerPx +
                    floatingWindowStaggerPx,
                onClose = { distortionWindowOpen = false },
                onInteracted = {
                    floatingWindowZOrderCounter += 1f
                    distortionWindowZIndex = floatingWindowZOrderCounter
                },
                minimizedRegistry = floatingWindowMinimizedRegistry,
                containerSizePx = floatingWindowAreaSizePx,
                modifier = Modifier.zIndex(20f + distortionWindowZIndex)
            )
        }

        if (selectedLayer != null && zoomXWindowOpen) {
            // "Zoom X" — a diferencia de las ocho ventanas de arriba, NO
            // depende de `editModeLayerId` (ver el comentario grande
            // donde se declaró `zoomXWindowOpen`, más arriba en este
            // archivo). Lambdas desacopladas apuntando a las MISMAS
            // variables locales `scale`/`alpha`/`commitLiveFrame()` que
            // ya alimentan al joystick y al pellizco de dos dedos — un
            // solo punto de verdad para "cuál es el zoom vigente de la
            // capa", nunca un estado paralelo propio de este módulo (ver
            // el comentario grande en ZoomXFloatingWindow.kt).
            //
            // Offset escalonado ocho veces — sigue la misma cadena que
            // las otras ocho ventanas.
            ZoomXFloatingWindow(
                getScale = { scale },
                setScale = { scale = it },
                getAlpha = { alpha },
                setAlpha = { alpha = it },
                layerIsEditable = { selectedLayer.locked == false },
                commitFrame = { commitLiveFrame() },
                gradualFadeEnabled = zoomXGradualFadeEnabled,
                onGradualFadeEnabledChange = { zoomXGradualFadeEnabled = it },
                initialOffset = floatingWindowBaseOffsetPx +
                    floatingWindowStaggerPx + floatingWindowStaggerPx + floatingWindowStaggerPx +
                    floatingWindowStaggerPx + floatingWindowStaggerPx + floatingWindowStaggerPx +
                    floatingWindowStaggerPx + floatingWindowStaggerPx,
                onClose = { zoomXWindowOpen = false },
                onInteracted = {
                    floatingWindowZOrderCounter += 1f
                    zoomXWindowZIndex = floatingWindowZOrderCounter
                },
                minimizedRegistry = floatingWindowMinimizedRegistry,
                containerSizePx = floatingWindowAreaSizePx,
                modifier = Modifier.zIndex(20f + zoomXWindowZIndex)
            )
        }

        // "Reverb" del carril de audio seleccionado. TODA su lógica de visibilidad vive en [ReverbWindowHost] (a propósito: este
        // cuerpo ya es enorme y el verificador de Android rechaza la clase si crece — ver el comentario de ese archivo).
        ReverbWindowHost(
            visible = reverbWindowOpen,
            audioTracks = state.audioTracks,
            selectedTrackId = selectedAudioTrackId,
            onParamsChange = viewModel::setReverbParams,
            onPresetSelected = viewModel::applyReverbPreset,
            onEnabledChange = viewModel::setReverbEnabled,
            onDelete = viewModel::removeReverb,
            initialOffset = floatingWindowBaseOffsetPx + floatingWindowStaggerPx * 9f,
            onClose = { reverbWindowOpen = false },
            onInteracted = {
                floatingWindowZOrderCounter += 1f
                reverbWindowZIndex = floatingWindowZOrderCounter
            },
            minimizedRegistry = floatingWindowMinimizedRegistry,
            containerSizePx = floatingWindowAreaSizePx,
            modifier = Modifier.zIndex(20f + reverbWindowZIndex)
        )

        // A PEDIDO EXPLÍCITO DEL USUARIO: la zona de "Eliminar" — un solo
        // ejemplar, compartido por las ocho ventanas (mismo criterio que
        // `floatingWindowMinimizedRegistry` arriba) — vive acá, como
        // hermana directa de las ocho.
        //
        // BUG REAL corregido (reportado con captura: "la bola flotante
        // al ubicarse encima del ícono eliminar va por detrás, debería
        // ir por encima"): esto tenía `zIndex(1000f)` — a propósito de
        // no quedar tapada por ninguna ventana, pero eso hacía que
        // GANARA incluso contra el propio ícono que se arrastra HACIA
        // ella, justo cuando más importa verlo (a punto de soltar). Se
        // baja a 15f — por debajo del `zIndex` base de las tres
        // ventanas (`20f + orden de toque`, ver dónde se instancian) —
        // y el ícono que se arrastra activamente sube el SUYO muy por
        // encima de esto mientras dura el arrastre (ver
        // `isDraggingThisBadge` dentro de [FloatingToolWindow]), así que
        // siempre se ve por encima de la zona sin importar dónde ande
        // el contador de "orden de toque" de las tres ventanas.
        FloatingWindowDeleteDropZone(
            minimizedRegistry = floatingWindowMinimizedRegistry,
            modifier = Modifier.zIndex(15f)
        )
        } // fin del Box exterior (preview + línea de tiempo, y las ventanas flotantes de Color/Básico/3D encima)
    }

    if (showRenameDialog) {
        RenameProjectDialog(
            initialName = state.projectName,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                viewModel.renameProject(newName)
            }
        )
    }

    // El panel de la papelera (LayerTrashPanel) ya NO se declara acá: ahora
    // vive anclado al propio ícono que lo abre, como hermano del
    // `IconButton` dentro de su mismo `Box` — ver ese bloque más arriba, en
    // la sección de íconos del toolbar. Queda este comentario para que
    // nadie, al buscar "showLayerTrashDialog", asuma que falta el call site:
    // no falta, se movió a propósito para que el panel pueda anclarse a su
    // ícono en vez de centrarse en la pantalla.

    // El diálogo queda abierto mientras el usuario lo pidió explícitamente
    // O mientras haya una exportación en curso / un resultado pendiente de
    // ver — así, si se cierra por error mientras exporta, el progreso
    // sigue siendo accesible tocando el ícono de exportar de nuevo.
    if (showExportDialog || state.exportProgress != null) {
        ExportDialog(
            projectName = state.projectName,
            canvas = state.canvas,
            quality = state.exportQuality,
            dimensionsPx = viewModel.currentExportDimensions(),
            onQualityChange = { viewModel.setExportQuality(it) },
            exportProgress = state.exportProgress,
            onStartExport = { fileName -> viewModel.exportVideo(context, fileName) },
            onShare = { outputFile ->
                val uri = FileProvider.getUriForFile(
                    context, "${context.packageName}.fileprovider", outputFile
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Compartir video"))
            },
            onDismiss = {
                showExportDialog = false
                viewModel.clearExportState()
            },
            onCancelExport = { viewModel.cancelExport() }
        )
    }

    if (showAddTrackDialog) {
        AddTrackDialog(
            onDismiss = { showAddTrackDialog = false },
            onImportImageClick = {
                showAddTrackDialog = false
                onImportClick()
            },
            onImportAudioClick = {
                showAddTrackDialog = false
                // Capa de audio nueva: su primer clip arranca en el cursor.
                onImportAudioClick(state.playheadMs, null)
            }
        )
    }

    layerPendingRename?.let { layer ->
        RenameLayerDialog(
            initialName = layer.name,
            accentColor = effectiveLayerColorStrong(layer),
            onDismiss = { layerPendingRename = null },
            onConfirm = { newName ->
                layerPendingRename = null
                viewModel.renameLayer(layer.id, newName)
            }
        )
    }

    layerPendingColorChange?.let { layer ->
        LayerColorPickerDialog(
            initialColorArgb = layer.customColorArgb,
            initialGradientStartArgb = layer.customGradientStartArgb,
            initialGradientEndArgb = layer.customGradientEndArgb,
            initialUseGradient = layer.useGradientColor,
            initialGradientAngleDegrees = layer.gradientAngleDegrees,
            initialGradientIsRadial = layer.gradientIsRadial,
            initialBlackAndWhiteMode = layer.useBlackAndWhiteMode,
            fallbackColorArgb = layerTrackColor(layer.colorIndex).toArgb(),
            onDismiss = { layerPendingColorChange = null },
            onSelectColor = { colorArgb, useBW ->
                layerPendingColorChange = null
                viewModel.setLayerCustomColor(layer.id, colorArgb, useBW)
            },
            onSelectGradient = { startArgb, endArgb, angleDegrees, isRadial, useBW, _ ->
                layerPendingColorChange = null
                viewModel.setLayerGradient(layer.id, startArgb, endArgb, angleDegrees, isRadial, useBW)
            },
            onReset = { viewModel.resetLayerColor(layer.id) }
        )
    }

    layerPendingDelete?.let { layer ->
        // HALLAZGO DE AUDITORÍA: un proyecto nunca se guarda con 0 capas
        // (ver el guard `if (layers.isEmpty())` en
        // EditorViewModel.persistNow y en ProjectStorage.saveProject,
        // ambos deliberados) — pero hasta ahora este diálogo no lo sabía:
        // dejaba borrar la última capa igual, mostrando "esta acción no
        // se puede deshacer" y cerrando el diálogo como si el borrado
        // hubiera quedado firme. En los hechos, el próximo autoguardado
        // con 0 capas es un no-op silencioso — el usuario ve la capa
        // desaparecer en esta sesión, pero al reabrir el proyecto (otro
        // día, tras un reinicio del proceso) la capa "vuelve sola", sin
        // ningún aviso: la promesa del diálogo ("no se puede deshacer")
        // termina siendo falsa justo en este caso.
        //
        // La corrección se hace ACÁ, en el punto donde el usuario decide,
        // no en el guardado: si es la única capa que queda, se muestra un
        // diálogo informativo (sin opción de "Eliminar") explicando por
        // qué, en vez de dejar avanzar hacia un borrado que después no se
        // sostiene. Mismo criterio que usan editores comparables (nunca
        // dejan el lienzo completamente vacío) y coherente con que
        // "Mis proyectos" ya ofrece "Eliminar proyecto" como la vía real
        // para vaciar todo un proyecto.
        if (state.layers.size <= 1) {
            AlertDialog(
                shape = RectangleShape,
                onDismissRequest = { layerPendingDelete = null },
                title = { Text("No se puede eliminar la última capa") },
                text = {
                    Text("Un proyecto necesita al menos una capa. Si querés vaciarlo por completo, eliminá el proyecto entero desde \"Mis proyectos\".")
                },
                confirmButton = {
                    TextButton(onClick = { layerPendingDelete = null }) {
                        Text("Entendido")
                    }
                }
            )
        } else {
        AlertDialog(
            shape = RectangleShape,
            onDismissRequest = { layerPendingDelete = null },
            title = { Text("¿Eliminar esta capa?") },
            text = {
                Text("\"${layer.name}\" se va a borrar junto con todos sus keyframes y ajustes de look. Esta acción no se puede deshacer.")
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeLayer(layer.id)
                    layerPendingDelete = null
                }) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { layerPendingDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
        }
    }

    // BUG REAL corregido acá (reportado con captura de pantalla: "elimina
    // directo sin aviso, sin ventana diciéndote que vas a eliminar la
    // capa, y así es como funcionan las otras capas") — mismo patrón
    // EXACTO que `layerPendingDelete` arriba, sin la variante de "última
    // capa" (un proyecto SÍ puede quedarse sin audio; a diferencia de las
    // capas de imagen, no hay ningún guard en `ProjectStorage`/
    // `EditorViewModel` que lo impida).
    audioTrackPendingDelete?.let { pendingTrackId ->
        val pendingTrack = state.audioTracks.track(pendingTrackId)
        val firstClipName = pendingTrack?.label ?: "Audio"
        val otherClips = ((pendingTrack?.clips?.size ?: 1) - 1).coerceAtLeast(0)
        AlertDialog(
            shape = RectangleShape,
            onDismissRequest = { audioTrackPendingDelete = null },
            title = { Text("¿Eliminar esta capa de audio?") },
            text = {
                Text(
                    "\"$firstClipName\"" + (if (otherClips > 0) " y $otherClips clip(s) más" else "") +
                        " se va a borrar del proyecto junto con su volumen, recorte, bucle y desvanecidos " +
                        "configurados. Esta acción no se puede deshacer."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (selectedAudioTrackId == pendingTrackId) selectedAudioTrackId = null
                    viewModel.removeAudioTrack(pendingTrackId)
                    audioTrackPendingDelete = null
                }) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { audioTrackPendingDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Confirmación al eliminar UN clip de audio desde su menú (antes borraba
    // directo, a diferencia de las capas). El diálogo vive en su propio
    // composable (`AudioClipDeleteDialog`): `EditorScreen` ya es una función
    // enorme y cada variable local nueva la acerca al límite de registros del
    // compilador de Android (ver ADR-AUDIO-CLIP-EN-CARRIL).
    audioClipPendingDelete?.let { pendingClipId ->
        AudioClipDeleteDialog(
            clipId = pendingClipId,
            audioTracks = state.audioTracks,
            onConfirm = {
                // Si el clip borrado era el seleccionado, se limpia la selección.
                if (selectedAudioClipId == pendingClipId) selectedAudioClipId = null
                viewModel.removeAudioClip(pendingClipId)
                audioClipPendingDelete = null
            },
            onDismiss = { audioClipPendingDelete = null }
        )
    }

    // Diálogo de confirmación para CANCELAR el modo edición (ver la ×
    // dentro del modo edición aislado, más arriba). Avisa antes de volver
    // al canvas principal que la edición de esta sesión no se va a
    // aplicar. Tocar afuera o "No" no toca nada del estado — la capa
    // sigue en modo edición tal cual estaba.
    if (showEditBackgroundColorPicker) {
        ProfessionalColorPickerDialog(
            initialArgb = editBackgroundState.settings.customArgb,
            onDismiss = { showEditBackgroundColorPicker = false },
            onConfirm = { argb ->
                editBackgroundState.setCustom(argb)
                showEditBackgroundColorPicker = false
            }
        )
    }

    if (showCancelEditModeConfirm) {
        AlertDialog(
            shape = RectangleShape,
            onDismissRequest = { showCancelEditModeConfirm = false },
            title = { Text("¿Salir sin aplicar la edición?") },
            text = {
                Text("Los cambios que hiciste en esta edición no se van a aplicar y vas a volver al canvas principal.")
            },
            confirmButton = {
                TextButton(onClick = {
                    // ARREGLADO: antes llamaba a exitEditMode(), que NO
                    // revierte nada — dejaba aplicado el recoloreo/3D/
                    // efecto que commitLayerRecolor ya había escrito a
                    // disco durante la sesión, contradiciendo el texto de
                    // este mismo diálogo. Ahora sí descarta de verdad
                    // (ver cancelEditMode más arriba).
                    cancelEditMode()
                    showCancelEditModeConfirm = false
                }) {
                    Text("Sí, salir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelEditModeConfirm = false }) {
                    Text("No")
                }
            }
        )
    }
    // Diálogo de confirmación para el botón "←" de la barra superior
    // MIENTRAS hay una capa en modo edición aislado con cambios reales
    // hechos en esta sesión (ver el bug corregido junto a
    // `showBackDuringEditModeConfirm`, más arriba). A diferencia del
    // diálogo de la × de acá arriba (que SIEMPRE descarta lo hecho en la
    // sesión), los cambios de Recolor/3D/Efectos ya están escritos a
    // disco por `commitLayerRecolor` (autoguardado con debounce de
    // 500ms) — así que "Guardar y salir" simplemente cierra el panel
    // dejando lo ya aplicado (mismo efecto que la manija ✓ de Editar),
    // sin necesidad de "guardar" nada de forma explícita. La otra opción
    // es quedarse editando; NO hay opción de "descartar" acá — para eso
    // ya existe la × dentro del panel, con su propio diálogo específico
    // de arriba.
    if (showBackDuringEditModeConfirm) {
        AlertDialog(
            shape = RectangleShape,
            onDismissRequest = { showBackDuringEditModeConfirm = false },
            title = { Text("¿Guardar cambios?") },
            text = {
                Text("Hiciste ajustes en esta edición. Se guardan solos, así que podés volver a la pantalla del proyecto cuando quieras.")
            },
            confirmButton = {
                TextButton(onClick = {
                    exitEditMode()
                    showBackDuringEditModeConfirm = false
                }) {
                    Text("Guardar y salir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackDuringEditModeConfirm = false }) {
                    Text("Seguir editando")
                }
            }
        )
    }
    // Diálogo de confirmación para CANCELAR el modo reordenar (ver la ×
    // dentro del modo reordenar, más arriba). Tocar afuera o "No" no
    // toca nada del estado — el reordenamiento sigue activo tal cual
    // estaba, borrador incluido.
    if (showCancelReorderConfirm) {
        AlertDialog(
            shape = RectangleShape,
            onDismissRequest = { showCancelReorderConfirm = false },
            title = { Text("¿Cancelar el reordenamiento?") },
            text = {
                Text("Se va a descartar el orden que estabas armando y no se va a guardar ningún cambio.")
            },
            confirmButton = {
                TextButton(onClick = {
                    reorderMode = false
                    reorderDraftOrder = null
                    reorderScope = null
                    reorderDragFromPosition = null
                    showCancelReorderConfirm = false
                }) {
                    Text("Sí, cancelar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelReorderConfirm = false }) {
                    Text("No")
                }
            }
        )
    }

    // A PEDIDO DEL USUARIO — diálogo "¿Guardar los cambios?" al tocar
    // "←"/atrás desde la pantalla BASE del proyecto (no el modo edición
    // aislado, que tiene el suyo propio arriba) habiendo cambios reales
    // en la sesión. Tres acciones bien diferenciadas, ninguna ambigua:
    //  - "Guardar y salir": el guardado de siempre (`saveNow`), después
    //    navega a Mis proyectos.
    //  - "Salir sin guardar": descarta lo hecho en ESTA sesión y vuelve el
    //    proyecto a como estaba al abrirlo (`discardChangesAndExit`),
    //    después navega — en rojo porque, a diferencia de "Cancelar", esta
    //    sí pierde trabajo.
    //  - "Cancelar": cierra el diálogo sin tocar nada, se sigue editando
    //    tal cual estaba.
    if (showExitSaveConfirm) {
        AlertDialog(
            shape = RectangleShape,
            onDismissRequest = { showExitSaveConfirm = false },
            title = { Text("¿Guardar los cambios?") },
            text = {
                Text("Hay cambios en este proyecto desde que lo abriste. Podés guardarlos y salir, salir sin guardarlos (se pierden los de esta sesión), o seguir editando.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showExitSaveConfirm = false
                    viewModel.saveNow { onBackToProjects() }
                }) {
                    Text("Guardar y salir")
                }
            },
            dismissButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        showExitSaveConfirm = false
                        viewModel.discardChangesAndExit { onBackToProjects() }
                    }) {
                        Text("Salir sin guardar", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { showExitSaveConfirm = false }) {
                        Text("Cancelar")
                    }
                }
            }
        )
    }

    // Nota: la mini-ventana "Restablecer" (con las 6 opciones puntuales)
    // ahora se dibuja anclada al pie de su propio ícono, junto con el resto
    // de los menús flotantes del marco de edición — buscar
    // `showRestoreOptionsMenu` más arriba en este archivo, cerca de
    // `restoreHandleAnchor`. La descripción de cada opción puntual ya no es
    // un elemento flotante aparte (ver KDoc de `RestoreOptionRow` más
    // abajo, `isInfoExpanded`) — se abre inline, dentro de la propia fila.
}
