# Mapa de estado de `EditorScreen` (medido 2026-11-29)

Datos obtenidos **del código real** tras los cortes 1–6 de la Fase 3 (ver [ADR-022](adr/ADR-022-particion-de-editorscreen.md)). Sirven de base del plan de extracción ([ADR-023](adr/ADR-023-extraccion-de-subcomposables-de-editorscreen.md)). `EditorScreen.kt` contiene ya **solo** los imports (107) y la función `EditorScreen` (6 094 líneas).

## 1. Forma de la función
| Zona | Líneas | Contenido |
|---|---:|---|
| Firma | 31 | 11 parámetros: `viewModel`, 7 callbacks de importación/navegación y 3 APIs de EliNer (`layerApi`, `cameraApi`, `audioApi`, opcionales) |
| Estado, funciones locales y efectos | ~1 160 | declaraciones `remember`, 8 funciones locales, 12 `LaunchedEffect`, 3 `BackHandler` |
| `Scaffold` | 4 552 | **toda la interfaz** (ver §3) |
| Diálogos tras el `Scaffold` | ~380 | 9 bloques condicionales (7 `AlertDialog`) |

Las 22 sentencias de primer nivel más grandes suman el **87 %** del cuerpo (5 288 de 6 061 líneas); el `Scaffold` por sí solo es una única sentencia de 4 553 líneas.

## 2. Inventario de estado
| Elemento | Cantidad |
|---|---:|
| `var … by remember { mutableStateOf }` | 89 |
| `val … = remember { … }` | 25 |
| `mutableStateOf` (total) | 92 |
| `collectAsState*` (flujos del ViewModel) | 2 |
| `LaunchedEffect` | 12 |
| `BackHandler` | 3 |
| `rememberCoroutineScope` | 2 |
| `rememberSaveable` | **0** |
| `derivedStateOf` | **0** |
| Identificadores locales + parámetros que una región puede compartir | 124 + 11 |

**Observaciones (a evaluar aparte, no forman parte de la extracción):**
- **Cero `rememberSaveable`:** todo el estado de interfaz de esta pantalla (ventanas abiertas, pestañas, diálogos…) se pierde si el proceso se recrea; solo sobrevive lo que guarda el `EditorViewModel`.
- **Cero `derivedStateOf`:** las lecturas derivadas se recalculan en cada recomposición del ámbito grande; al partir la pantalla cada hijo tendrá un ámbito propio y esto mejorará solo, pero conviene medirlo (Macrobenchmark, Fase 4).

Funciones locales: `effectiveHandleOrder`, `syncSlidersFromModel`, `closeFloatingLayerMenus`, `exitEditMode`, `cancelEditMode`, `enterEditModeForSelectedLayer`, `selectLayerAndSync`, `commitLiveFrame`.

## 3. Acoplamiento de cada región (cuántos de esos identificadores usa)
| Región | Líneas | Usa | Dificultad |
|---|---:|---:|---|
| Diálogos: renombrar, exportar, cambio de color, borrar capa, borrar pista, 4 confirmaciones | 23–68 c/u (~380) | **2–5** c/u | Baja |
| Panel del modo edición (`if (editModeLayerId != null …)`) | 64 | 10 | Baja |
| Host de la ventana ZoomX | 39 | 10 | Baja |
| Host de la ventana de Reverb (`ReverbWindowHost`) | 37 | 7 | Baja (ya es un host) |
| Caja secundaria del contenido | 296 | 23 | Media |
| `topBar` (un único `Surface`) | 752 | 48 | Alta |
| Caja principal del contenido (vista previa, línea de tiempo, gizmo, superposiciones) | 2 759 | 57 | Alta |

La complejidad real está en las dos últimas filas (3 511 líneas, el 58 % de la función). Las demás regiones son baratas de extraer.
