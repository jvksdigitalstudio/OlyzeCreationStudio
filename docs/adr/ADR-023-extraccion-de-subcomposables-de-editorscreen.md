# ADR-023 — Extracción de sub-composables de `EditorScreen` (Fase 3b)

- **Estado:** PROPUESTO. No se ha tocado la función. Datos de partida: [mapa de estado](../EDITORSCREEN_STATE_MAP.md).
- **Contexto:** tras los cortes 1–6 (ADR-022), `EditorScreen.kt` es solo los imports y la función `EditorScreen` (6 094 líneas, 124+11 identificadores compartibles, 114 piezas de estado local). Ya no es mover código: extraer exige decidir **qué estado recibe cada hijo**, y eso cambia la forma del código (y puede cambiar cómo se recompone la pantalla).

## Principios
1. **Sin cambios de comportamiento observable.** Cada extracción debe dejar la pantalla idéntica; se verifica con prueba instrumentada + prueba manual en dispositivo antes de continuar.
2. **Por orden de acoplamiento, de menor a mayor** (mapa §3): diálogos (2–5 ids) → panel del modo edición (10) → hosts de ventanas ZoomX/Reverb (7–10) → caja secundaria (23) → `topBar` (48) → caja principal (57).
3. **Estado por grupos cohesivos, no por parámetros sueltos.** Con 114 piezas de estado, pasar cada una como parámetro daría funciones de 30–60 argumentos. Se agrupa en clases de estado (`@Stable`) por responsabilidad —diálogos, modo edición, ventanas flotantes, rejilla, selección…—, creadas con `remember { … }` en `EditorScreen` y pasadas a los hijos. La conversión de `var x by remember { mutableStateOf<T>(v) }` a propiedad `var x by mutableStateOf<T>(v)` de la clase es mecánica; las declaraciones con `remember(clave)` **no** lo son (el estado se reinicia al cambiar la clave) y se tratan a mano.
4. **Los hijos reciben estado y callbacks, no el `viewModel` entero**, salvo los que ya lo necesitan hoy.
5. **Un paso = un cambio revisable** (una región o un grupo de estado), compilado en CI y probado en el teléfono antes del siguiente.

## Riesgos específicos (y cómo se tratan)
| Riesgo | Mitigación |
|---|---|
| Un cierre (lambda) captura un valor de estado obsoleto al pasar de variable local a propiedad de clase | Leer siempre la propiedad dentro de la lambda; revisión de cada `LaunchedEffect`/`pointerInput` movido |
| Cambia la granularidad de recomposición (mejor o peor) | Medir con Macrobenchmark antes y después (Fase 4); StrictMode ya registra E/S en hilo principal |
| Se altera el orden de los `BackHandler` (el último registrado gana) | `GuardedBackHandler` y los 3 `BackHandler` se extraen **juntos y en el mismo orden**, con prueba que pulse Atrás en cada modo |
| Se reinicia estado al cambiar una clave de `remember` / `LaunchedEffect` | Conservar las claves tal cual; revisar cada una al mover |
| Fallo que solo aparece en ejecución (ningún test de JVM lo ve) | **Pruebas instrumentadas de los flujos críticos antes de empezar** (ver abajo) |

## Requisito previo (Fase 2 pendiente): red de seguridad
Antes del primer paso: pruebas instrumentadas de Compose en emulador (en CI) para, como mínimo: abrir un proyecto → seleccionar una capa → entrar y salir del modo edición → abrir y cerrar una ventana flotante → mostrar y descartar cada diálogo → exportar. Esto exige emulador en el CI (alarga el pipeline ~10–15 min) y se escribe sin poder ejecutarlo en el entorno de trabajo, de modo que **la primera ejecución en CI puede requerir ajustes**.

## Pasos propuestos
| Paso | Región | Líneas | Ids | Resultado |
|---|---|---:|---:|---|
| 0 | Pruebas instrumentadas de los flujos críticos | — | — | Red de seguridad |
| 1 | Diálogos → `EditorDialogs.kt` (9 composables con parámetros explícitos) | ~380 | 2–5 c/u | `EditorScreen` −380 |
| 2 | Panel del modo edición + hosts ZoomX y Reverb | ~140 | 7–10 | −140 |
| 3 | Estado de diálogos y de ventanas a clases de estado | — | — | Menos variables sueltas |
| 4 | Caja secundaria del contenido | 296 | 23 | −296 |
| 5 | `topBar` por filas/grupos de botones | 752 | 48 | −750 |
| 6 | Caja principal por subregiones (vista previa, línea de tiempo, gizmo, superposiciones) | 2 759 | 57 | −2 700 |
| — | `EditorScreen` queda como orquestador: estado, efectos y composición | ~1 200 | — | Objetivo: < 1 500 líneas |

## Alternativas consideradas
- **Reescribir la pantalla desde cero:** descartado; mezcla rediseño y riesgo funcional en un solo paso.
- **Extraer sin pruebas:** descartado para los pasos 4–6 (acoplamiento alto); el paso 1 podría hacerse sin ellas por su bajo acoplamiento, pero conviene tener ya la infraestructura.
- **Pasar cada estado como parámetro:** descartado (funciones de decenas de parámetros, ilegibles).

## Decisión pendiente (del responsable del proyecto)
Empezar por el **paso 0** (pruebas instrumentadas + emulador en CI) o por el **paso 1** (diálogos) con la verificación actual. Recomendación: paso 0 primero, aunque alargue el CI.
