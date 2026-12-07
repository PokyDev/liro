# Liro

App Android gratuita y de código abierto (GPL-3.0): buscar música de YouTube, escucharla en streaming, guardarla en favoritos y descargarla para escucharla sin internet, en segundo plano, con un reproductor agradable. Un "Spotify local" a baja escala.

**Problema que resuelve:** los convertidores YouTube→MP3 de la Play Store empiezan gratis y luego cobran, son difíciles de encontrar y tienen diseños pobres. Liro no busca innovar: busca ser gratis, seguro, útil y fácil de usar para el usuario común.

**Prioridades:** desarrollo rápido y simple, diseño intuitivo con tema claro/oscuro, aprovechar el almacenamiento del dispositivo. Sin backend.

Idioma del proyecto: la conversación, la documentación y los textos de la UI están en español; el código (nombres de clases, funciones, variables) en inglés.

## Decisiones tomadas (no reabrir sin motivo nuevo)


| Tema            | Decisión                                                          | Motivo                                                                                                              |
| --------------- | ----------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| Plataforma      | Solo Android (minSdk 26, targetSdk 36, compileSdk 37)             | La App Store no admite apps que descarguen de YouTube; sin iOS, lo nativo es lo más robusto.                        |
| Framework       | Kotlin + Jetpack Compose (Material 3)                             | Mejor extractor del ecosistema (NewPipeExtractor) y segundo plano incluido en Media3. Flutter solo ganaría con iOS. |
| Backend         | Ninguno                                                           | Solo se reconsidera si llegan cuentas o sincronización entre dispositivos.                                          |
| Distribución    | APK firmado en GitHub Releases                                    | Google Play retira estas apps (términos de YouTube). GitHub permite publicar una corrección en horas.               |
| Actualizaciones | Aviso en la app que consulta la API pública de releases de GitHub | Cuando YouTube cambia algo el extractor se rompe y el usuario debe enterarse de la nueva versión.                   |
| Licencia        | GPL-3.0                                                           | Obligatoria por NewPipeExtractor.                                                                                   |
| Extracción      | NewPipeExtractor (sin API key, sin cuota)                         | **No se usa la YouTube Data API.**                                                                                  |
| Formato         | Se guarda el audio original (m4a/opus)                            | **No se convierte a MP3**: sin ffmpeg (\~30 MB menos de APK) y sin pérdida de calidad.                              |
| Almacenamiento  | Privado de la app (`filesDir`)                                    | No requiere permisos de almacenamiento.                                                                             |


## Stack


| Capa          | Librería                                                                                                                                        |
| ------------- | ----------------------------------------------------------------------------------------------------------------------------------------------- |
| UI            | Jetpack Compose, Material 3 con la paleta de marca (ver "Paleta de colores"; sin Dynamic Color), Navigation Compose                             |
| Extracción    | NewPipeExtractor (necesita un `Downloader` propio: se implementa con OkHttp)                                                                    |
| HTTP          | OkHttp: el mismo cliente sirve al extractor, a las descargas y a la consulta de releases de GitHub. No se añade Retrofit para una sola llamada. |
| Reproducción  | Media3 ExoPlayer + `MediaSessionService` (segundo plano, notificación, pantalla de bloqueo, auriculares)                                        |
| Descargas     | WorkManager con worker en primer plano (cola, reintentos, progreso, sobrevive al cierre de la app)                                              |
| Base de datos | Room (canciones, favoritos, estado de descargas; playlists más adelante)                                                                        |
| Ajustes       | DataStore Preferences (tema, calidad de audio…)                                                                                                 |
| Imágenes      | Coil                                                                                                                                            |
| DI            | Hilt (con KSP)                                                                                                                                  |
| Async         | Coroutines + Flow / StateFlow                                                                                                                   |
| Build         | Gradle Kotlin DSL + version catalog `gradle/libs.versions.toml`. Toda dependencia nueva entra por el catálogo con versión fijada.               |


Estado actual del proyecto: fase 1 terminada, pestaña Buscar funcional y reproducción en segundo plano con `PlaybackService` (AGP 9.5.3, Gradle 9.9.3, Kotlin integrado en AGP, paquete `com.liro`). Dependencias del stack añadidas: NewPipeExtractor (JitPack), OkHttp, Media3 ExoPlayer y Session, `desugar_jdk_libs_nio`, Hilt 2.61 + KSP 2.3.15, `androidx.hilt:hilt-lifecycle-viewmodel-compose` 1.4.0, `lifecycle-runtime-compose`, Coil 3.4.0 (`coil-compose` + `coil-network-okhttp`), Room 2.8.5 (`room-runtime` + `room-compiler` por KSP), WorkManager 2.12.0 (`work-runtime-ktx`) y `kotlinx-coroutines-test` (solo tests).

Notas de build:

- NewPipeExtractor usa records de Java 17: necesita `isCoreLibraryDesugaringEnabled` y AGP ≥ 9.5 (con 9.0.1 D8 falla con "global synthetic for 'Record desugaring'").
- Coil queda fijado en 3.4.0: desde 3.5 está compilado con Kotlin 2.4 y el compilador integrado en AGP 9.5 (Kotlin 2.2) no puede leerlo. Antes de subir cualquier librería, comprobar con qué Kotlin está compilada.
- compileSdk (APIs disponibles al compilar) y targetSdk (comportamiento en el dispositivo) van por separado: subir targetSdk activa los cambios de comportamiento de la nueva versión de Android y se revisa aparte.

## Paleta de colores

Paleta principal de la marca. Se define una sola vez en `ui/theme/Color.kt` y se mapea a los roles de `ColorScheme` de Material 3 en `Theme.kt`. Los composables usan `MaterialTheme.colorScheme.*`, **nunca hex en duro**. No se usa Dynamic Color: la app debe verse igual en todos los dispositivos.


| Nombre   | Hex       | Carácter                 |
| -------- | --------- | ------------------------ |
| Charcoal | `#1D1E22` | Base oscura neutra       |
| Slate    | `#94A3BB` | Gris azulado, secundario |
| Mint     | `#5EF0BB` | Acento de marca          |


### Tema oscuro (el de referencia de la marca)


| Color                | Uso                                                                                                                      | Rol Material 3                                                                                                                                             |
| -------------------- | ------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Charcoal             | Fondo de pantallas y superficies                                                                                         | `background`, `surface` (superficies elevadas, como el mini-player o las hojas: un tono algo más claro derivado, p. ej. `#2A2C32`, en `surfaceContainer*`) |
| Mint                 | Acento: botón de play, controles activos, barra de progreso, ítem seleccionado de la navegación, favorito marcado, links | `primary` (contenido encima de Mint: Charcoal → `onPrimary`), `tertiary` (luz del foco de la barra de navegación)                                          |
| Slate                | Texto secundario (artista, duración), iconos inactivos, bordes y divisores                                               | `onSurfaceVariant`, `outline`, `secondary`                                                                                                                 |
| Blanco / casi blanco | Texto principal (títulos de canción)                                                                                     | `onBackground`, `onSurface`                                                                                                                                |


Contraste: Mint sobre Charcoal 11.6:1, Slate sobre Charcoal 6.5:1. Ambos sirven para texto.

### Tema claro


| Color                      | Uso                                                                                                                                                                                 | Rol Material 3                                                                 |
| -------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------ |
| Blanco / `#F5F7FA`         | Fondo de pantallas y superficies                                                                                                                                                    | `background`, `surface`                                                        |
| Charcoal                   | Texto principal, iconos activos, botones de alto énfasis                                                                                                                            | `onBackground`, `onSurface`, `primary` (con `onPrimary` blanco)                |
| Mint                       | **Solo como relleno**: fondo del botón de play, píldora del ítem seleccionado de la navegación, chips y badges activos, barra de progreso. El contenido encima siempre en Charcoal. | `primaryContainer` (con `onPrimaryContainer` = Charcoal), `secondaryContainer` |
| Slate                      | Solo bordes, divisores, pistas inactivas del slider y estados deshabilitados. **No para texto ni iconos con significado.**                                                          | `outline`, `outlineVariant`                                                    |
| Slate oscurecido `#5B6B84` | Texto secundario (artista, duración) e iconos inactivos                                                                                                                             | `onSurfaceVariant`                                                             |
| Mint oscurecido `#006C4C`  | Acento de marca donde Mint no se vería: luz e icono encendido del foco de la barra de navegación (≈ 6:1 sobre el fondo claro)                                                       | `tertiary` (con `onTertiary` blanco)                                           |


Contraste: Mint sobre blanco es 1.4:1 y Slate sobre blanco 2.6:1, ambos por debajo del mínimo (4.5:1 para texto, 3:1 para iconos). Por eso en claro Mint nunca va como texto ni como icono sobre fondo claro, y el texto secundario usa `#5B6B84` (5.4:1 sobre blanco). Charcoal sobre Mint da 11.6:1.

## Arquitectura: MVVM con flujo de datos unidireccional (UDF)

Es la arquitectura que recomienda Google para Compose. No se usa MVC (no encaja con UI declarativa) ni MVP (el Presenter es redundante con ViewModel + StateFlow). Tampoco MVI completo con reducers/librerías: UDF ya da sus ventajas sin el código extra.

```
UI (Composable)  --acción-->  ViewModel  --llama-->  Repository  -->  Fuentes (extractor, Room, DataStore, red, archivos)
UI (Composable)  <--UiState--  ViewModel  <--Flow---  Repository
```

Reglas:

1. **El estado baja, las acciones suben.** Cada ViewModel expone un único `StateFlow<XUiState>` (data class inmutable) y funciones públicas por acción (`onQueryChange(q)`, `onSongClick(id)`). Eventos de una sola vez (snackbar, navegar) como parte del estado o con `Channel`, nunca con `LiveData`.
2. **Pantalla en dos piezas:** `XRoute` (obtiene el ViewModel con `hiltViewModel()` y recolecta el estado con `collectAsStateWithLifecycle()`) y `XScreen(state, onAction…)` sin estado, que es la que tiene `@Preview`.
3. **La UI nunca toca una fuente de datos.** Ni Room, ni el extractor, ni OkHttp, ni `File`. Solo ViewModels → repositorios.
4. **Los repositorios son la única puerta a los datos** y la única fuente de verdad: Room es la verdad para lo local (favoritos, descargas); la UI observa Flows de Room y se actualiza sola.
5. **Modelos separados por frontera:** las entidades de Room (`*Entity`) y los objetos de NewPipe no salen de `data/`; el repositorio los mapea a modelos de `model/` (`Song`, …), que son lo único que ve la UI.
6. **Sin capa de use cases** ni multi-módulo ni interfaces con una sola implementación. Se añaden solo cuando un repositorio crezca de verdad o se repita lógica entre ViewModels.
7. **El reproductor vive fuera de la UI:** `PlaybackService` (Media3) es dueño de ExoPlayer; la UI habla con él vía `MediaController`, envuelto en `PlayerConnection` (inyectado), que expone el estado de reproducción como `StateFlow`.
8. Reproducir: si la canción está descargada se usa el archivo local; si no, se resuelve la URL de streaming **justo antes** de reproducir/descargar. Las URLs de stream caducan en horas: **nunca se guardan**.

## Estructura de carpetas (respetar en todo el proyecto)

Un solo módulo `app`. Datos organizados por capa/fuente; UI organizada por feature (cada pantalla junta sus archivos).

```
app/src/main/java/com/liro/
├── LiroApp.kt                 # Application con @HiltAndroidApp
├── MainActivity.kt             # única Activity: tema + LiroNavHost
├── di/                         # módulos Hilt (@Module): DatabaseModule, NetworkModule…
├── model/                      # modelos de la app que consume la UI: Song, DownloadState…
├── data/
│   ├── remote/
│   │   ├── youtube/            # NewPipeExtractor: init, OkHttpDownloader, YoutubeDataSource (search, getAudioStream), mapeo a model
│   │   └── github/             # UpdateDataSource: consulta releases de GitHub
│   ├── local/
│   │   ├── db/                 # LiroDatabase, entity/ (*Entity), dao/ (*Dao)
│   │   └── prefs/              # SettingsDataStore
│   ├── download/               # DownloadWorker + gestión de archivos en filesDir
│   └── repository/             # SongRepository, FavoritesRepository, DownloadRepository, SettingsRepository, UpdateRepository
├── player/                     # PlaybackService (MediaSessionService), PlayerConnection (MediaController → StateFlow)
└── ui/
    ├── theme/                  # Color, Type, Theme (claro/oscuro con la paleta de marca)
    ├── navigation/             # LiroNavHost y rutas (type-safe con @Serializable)
    ├── components/             # composables reutilizables: SongItem, MiniPlayer, Artwork, EmptyState…
    └── feature/
        ├── home/               # pestaña Inicio
        ├── search/             # SearchRoute.kt / SearchScreen.kt, SearchViewModel.kt, SearchUiState.kt
        ├── library/            # canciones descargadas (offline)
        ├── favorites/
        ├── player/             # reproductor a pantalla completa
        └── settings/           # tema, calidad, versión/aviso de actualización
```

- Tests unitarios en `app/src/test/java/com/liro/` replicando el paquete del código probado (prioridad: ViewModels y repositorios, con fuentes falsas).
- Recursos: textos en `res/values/strings.xml` (español), nunca strings en duro en composables. Iconos con Material Icons o vectores en `res/drawable`.
- Un archivo nuevo va en la carpeta que corresponde a su responsabilidad; si no encaja en ninguna, se discute antes de crear una carpeta nueva.

## Convenciones de nombres


| Qué                | Sufijo / forma                               | Ejemplo                       |
| ------------------ | -------------------------------------------- | ----------------------------- |
| Pantalla           | `XRoute` + `XScreen`                         | `SearchRoute`, `SearchScreen` |
| ViewModel          | `XViewModel`                                 | `SearchViewModel`             |
| Estado de pantalla | `XUiState`                                   | `SearchUiState`               |
| Repositorio        | `XRepository` (clase concreta, sin interfaz) | `SongRepository`              |
| Fuente de datos    | `XDataSource`                                | `YoutubeDataSource`           |
| Room               | `XEntity`, `XDao`                            | `SongEntity`, `SongDao`       |
| Worker             | `XWorker`                                    | `DownloadWorker`              |
| Módulo Hilt        | `XModule`                                    | `DatabaseModule`              |


## Alcance del MVP

**Incluye:** pestaña Inicio, búsqueda, reproducción en streaming, favoritos, descarga, biblioteca offline, mini-player + reproductor completo, segundo plano, tema claro/oscuro, aviso de actualización.

**Fuera del MVP:** playlists, letras, ecualizador, cuentas, sincronización, iOS.

## Riesgos


| Riesgo                                                                     | Mitigación                                                                                                                                                                                                                                                                                                                                                        |
| -------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| YouTube cambia algo y el extractor deja de funcionar (varias veces al año) | Subir la versión de NewPipeExtractor, release rápido y aviso en la app. Mantener todo el uso del extractor dentro de `data/remote/youtube/` para que el arreglo toque un solo sitio.                                                                                                                                                                              |
| Términos de servicio de YouTube / temas legales                            | Fuera de Play Store; aviso de "uso personal" en README y en la app.                                                                                                                                                                                                                                                                                               |
| Throttling o bloqueos por IP                                               | Lo gestiona en parte el extractor; revisar si llega a ser real.                                                                                                                                                                                                                                                                                                   |
| Las URLs de stream caducan                                                 | Resolver justo antes de usar; no persistirlas.                                                                                                                                                                                                                                                                                                                    |
| YouTube responde 403 al pedir el audio                                     | Las peticiones a googlevideo imitan al cliente que generó la URL (User-Agent de visionOS, POST, `rn`): ver `data/remote/youtube/YoutubeMediaDataSource.kt`, copia de lo que hace NewPipe. Las descargas (ítem 8) deben pedir el audio igual. Si aun así llega un 403, el reproductor vuelve a resolver la URL y continúa en el mismo punto (una vez por canción). |


## Skills


| Skill                                        | Cuándo                                                                                                          |
| -------------------------------------------- | --------------------------------------------------------------------------------------------------------------- |
| `impeccable:impeccable`                      | **Obligatoria** en todo ítem que toque UI o diseño (ítems 1–9 y favoritos).                                     |
| `ponytail:ponytail`                          | Al escribir código: el cambio más pequeño que resuelve la feature completa.                                     |
| `andrej-karpathy-skills:karpathy-guidelines` | Al escribir, revisar o refactorizar código: cambios quirúrgicos, supuestos explícitos y criterios verificables. |
| `caveman:caveman`                            | Solo cuando el usuario pide respuestas cortas o simples ("caveman").                                            |


## Flujo de trabajo

- **Dependencias: se añaden a medida que se necesitan, nunca por adelantado.** Antes de añadir una, avisar al usuario, explicar para qué sirve y buscar juntos la versión estable más reciente (sin alpha/beta/rc). Luego entra por el catálogo `gradle/libs.versions.toml` con la versión fijada.
- **Compilar y ejecutar:** existen los comandos `liro build` (compila e instala en el dispositivo por ADB inalámbrico) y `liro run` (abre la app). Claude puede usarlos para verificar que compila, pero es el usuario quien los ejecuta para probar y revisar los cambios en el dispositivo.

## Hoja de ruta

Cada ítem es una feature, sin especificación: al completarla, el usuario añade aquí lo que se decidió. Orden = prioridad.

Hecho: spike de búsqueda con NewPipeExtractor y reproducción con ExoPlayer (validado en dispositivo el 2026-12-06).

### Fase 1: base y navegación

- [x] 1. Eliminar la interfaz de prueba del spike y dejar un único EmptyState "App en desarrollo".
- [x] 2. Definir contenido y diseño del layout de la app.
- [x] 3. Definir diseño y funcionamiento de la barra de navegación.
- [x] 4. EmptyStates de las 3 pestañas (Inicio, Buscar, Biblioteca) para probar la navegación.

### Fase 2: contenido

- [ ] 5. Pestaña Inicio completamente funcional.
- [x] 6. Pestaña Buscar completamente funcional.
  - **Header:** en la pestaña Buscar aparece una lupa que desplaza Ajustes y Tema hacia la izquierda y late entre `onSurfaceVariant` y `tertiary`. Si el sistema tiene las animaciones desactivadas, no late. Al tocarla, el imagotipo y los botones se desvanecen y el campo de búsqueda se abre desde la lupa, con una X para cerrar.
  - **Estado de la búsqueda:** vive en `SearchViewModel` (ámbito de la Activity, en `LiroNavHost`), porque el campo ocupa el header común.
  - **Cerrar el campo:** la X o Back dejan todo como al entrar. Cambiar de pestaña solo cierra el campo y conserva lo buscado.
  - **Búsqueda en vivo:** espera 400 ms antes de buscar (debounce), no busca con menos de 2 caracteres y cancela la búsqueda anterior. Hay estados Idle, Loading (filas esqueleto), Success, Empty y Error (con Reintentar).
  - **Lista (`SongItem`):** miniatura, título, artista, vistas y duración. YouTube Music no da vistas en la búsqueda de canciones, así que en la práctica la lista muestra solo la duración. Las vistas y los likes están en el detalle, que hace una sola llamada a `StreamInfo` (`SongRepository.getDetails`).
  - **Miniaturas:** se piden a 544 px reescribiendo `=wN-hN` en la URL.
  - **Detalle (`PlayerRoute`):**
    - se superpone como Ajustes
    - portada grande que se encoge un poco en pausa
    - slider que salta al soltar
    - botón play/pausa
  - **Reproductor:** el `AudioPlayer` temporal se sustituyó en el ítem 7 por `PlaybackService` + `PlayerConnection`.
  - **Mini-player (`components/MiniPlayer.kt`):**
    - Back en el detalle lo minimiza: la música sigue y aparece un contenedor flotante sobre la barra (en el `bottomBar`, visible en todas las pestañas) con portada, ondas, barra de progreso (tiempos a los lados) y los mismos controles del detalle. Repetir y Avance automático se excluyen entre sí.
    - Tocarlo vuelve al detalle. Su X para la música (`PlayerViewModel.onClose`).
    - Anterior, Siguiente y Avance automático se deshabilitan si la canción ya no está en los resultados de búsqueda, tanto en el mini-player como en el detalle.
    - La cola y el avance automático viven en el `PlaybackService` (ver ítem 7).
    - Los controles compartidos están en `components/PlayerControls.kt`.
  - **Ondas:** espectro de 32 bandas, de 50 Hz a 16 kHz.
    - Se calcula con una FFT propia sobre el PCM de un `TeeAudioProcessor`. Sin `Visualizer`, que pide permiso de micrófono, y sin dependencia.
    - Ganancia automática que sigue al volumen de cada canción.
    - En la UI se suaviza a 60 fps: sube rápido y cae suave.
  - **Teclado:** la barra de navegación excluye el inset del IME (el teclado la tapa) y el pager consume el padding del Scaffold, para no sumar dos veces el alto del teclado.

### Fase 3: reproducción

- [x] 7. PlaybackService con diseño propio, funcional e interactivo desde la barra de navegación.
  - **Servicio:** `player/PlaybackService.kt` (Media3 `MediaSessionService`) es dueño del ExoPlayer: la música sigue con la app cerrada y se controla desde la notificación, la pantalla de bloqueo y los auriculares. La UI habla con él vía `PlayerConnection` (`MediaController`), que `PlayerViewModel` crea y libera.
  - **Notificación:** la dibuja el sistema desde la MediaSession (Android 13+): portada, título, artista, barra arrastrable, ⏮ ⏯ ⏭ y 2 botones propios, **Modo** (Sin modo → Repetir → Avance automático; sin lista se salta Avance) y **Cerrar**. Sin ondas ni layout propio: se perderían los controles de la pantalla de bloqueo. Icono pequeño: la flor en silueta (`ic_notification`). Tocarla abre el detalle.
  - **Cola:** es la playlist de ExoPlayer y la alimenta la UI (`syncQueue`): si la canción está en la lista de la pantalla, la cola es esa lista; si no (búsqueda limpiada o cambiada, app cerrada), queda sola. Anterior/Siguiente se deshabilitan entonces dejando su hueco reservado. Biblioteca y playlists solo tendrán que entregar su propia lista. Sonando la última de la búsqueda, se cargan más resultados.
  - **Audio:** el `MediaItem` lleva la URL de la página; `StreamResolver` la cambia por la de audio al abrirla (en memoria, nunca en disco) y expone likes/vistas a la UI. Un 403 se resuelve otra vez, una vez por canción.
  - **Cerrar:** la X de la notificación, deslizarla (Android solo deja en pausa) o la X del mini-player paran la música y vacían la cola. Cerrar la app con música sonando no la para.

### Fase 4: offline

- [x] 8. Opción de descargar en cualquier canción (carpeta privada de la app en el almacenamiento interno).
  - **Botón (`components/DownloadButton.kt`):** en cada fila de la búsqueda y en el header del detalle. Confirmación por doble toque: el primero lo arma (¿↓? y un anillo que se vacía en 3 s), el segundo descarga. Solo un botón armado a la vez (`LibraryViewModel`, ámbito de la Activity). Luego anillo de progreso y ✓ al terminar; en color `tertiary` (Mint / Mint oscurecido).
  - **Cancelar:** mientras está en cola o en curso aparece con fundido una X a la izquierda (`DownloadControls`) que cancela al momento, sin confirmación.
  - **Descarga (`DownloadWorker`):** WorkManager urgente y único por canción. Guarda el audio original y la portada en `filesDir/songs` y la registra en Room al terminar. Pide el audio como el reproductor (`youtubeMediaDataSourceFactory`) y **por tramos de 1 MB** (`range=` + `clen`): pedido entero, googlevideo lo entrega al ritmo de reproducción.
- [x] 9. Pestaña Biblioteca completamente funcional: lista las canciones descargadas y las reproduce sin internet.
  - **Lista:** la misma `SongItem` que la búsqueda, desde Room. Reproductor, mini-player, cola y detalle funcionan igual; lo descargado suena desde el archivo local (`DownloadRepository.localDetails`).
  - **Borrar:** bote de basura en `error` en cada fila (`components/DeleteButton.kt`), con el mismo doble toque (¿🗑? + anillo). Borra audio, portada y fila de Room; si estaba sonando sigue y, al buscar o volver a reproducirla, pasa a streaming.
  - **Transparencia (`StorageCard`):** contenedor fijo bajo el header con la ruta real de la carpeta (privada de Liro, copiable) y una barra del almacenamiento del dispositivo en tres tramos: canciones, resto ocupado y libre.
  - El EmptyState entra y sale con fundido; las filas borradas se desvanecen (`animateItem`).

### Fase 5: cierre del MVP

- [ ] 10. Favoritos.
- [ ] 11. Aviso de actualización (releases de GitHub).
- [ ] 12. Workflow de GitHub Actions que construye y firma el APK en cada release.