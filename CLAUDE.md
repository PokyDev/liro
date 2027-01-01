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
| Base de datos | Room (canciones, favoritos, listas de reproducción, estado de descargas)                                                                        |
| Ajustes       | DataStore Preferences (tema, calidad de audio…)                                                                                                 |
| Imágenes      | Coil                                                                                                                                            |
| DI            | Hilt (con KSP)                                                                                                                                  |
| Async         | Coroutines + Flow / StateFlow                                                                                                                   |
| Build         | Gradle Kotlin DSL + version catalog `gradle/libs.versions.toml`. Toda dependencia nueva entra por el catálogo con versión fijada.               |


Estado actual del proyecto: versión 2.0-alpha (versionCode 12), con las letras, el orden en Biblioteca y Favoritos y las mejoras del reproductor (ítems 16–22); MVP terminado (fases 1–5) (AGP 9.5.3, Gradle 9.9.3, Kotlin integrado en AGP, paquete `com.liro`). Dependencias del stack añadidas: Compose BOM 2026.09.00 (Compose 1.12), NewPipeExtractor (JitPack), OkHttp, Media3 ExoPlayer y Session, `desugar_jdk_libs_nio`, Hilt 2.61 + KSP 2.3.15, `androidx.hilt:hilt-lifecycle-viewmodel-compose` 1.4.0, `lifecycle-runtime-compose`, Coil 3.4.0 (`coil-compose` + `coil-network-okhttp`), Room 2.8.5 (`room-runtime` + `room-compiler` por KSP), WorkManager 2.12.0 (`work-runtime-ktx`), DataStore Preferences 1.3.0 y `kotlinx-coroutines-test` (solo tests).

Notas de build:

- NewPipeExtractor usa records de Java 17: necesita `isCoreLibraryDesugaringEnabled` y AGP ≥ 9.5 (con 9.0.1 D8 falla con "global synthetic for 'Record desugaring'").
- Coil queda fijado en 3.4.0: desde 3.5 está compilado con Kotlin 2.4 y el compilador integrado en AGP 9.5 (Kotlin 2.2) no puede leerlo. Antes de subir cualquier librería, comprobar con qué Kotlin está compilada.
- compileSdk (APIs disponibles al compilar) y targetSdk (comportamiento en el dispositivo) van por separado: subir targetSdk activa los cambios de comportamiento de la nueva versión de Android y se revisa aparte.
- Compose BOM queda en 2026.09.00: desde 2026.11 (Compose 1.13) exige compileSdk 37.1, que no está instalado.
- **Release:** `gradlew assembleRelease` con R8 (`isMinifyEnabled` + `isShrinkResources`; reglas de NewPipeExtractor/Rhino en `app/proguard-rules.pro`). Se distribuye siempre el release, nunca el debug: Compose en debug no es representativo del rendimiento.
- **Firma:** clave propia desde la 1.1-alpha (la 1.0 iba firmada con la debug.keystore). Keystore en `C:\Users\Andre\.liro\liro-release.jks`; sus datos (`LIRO_STORE_FILE`, `LIRO_STORE_PASSWORD`, `LIRO_KEY_ALIAS`, `LIRO_KEY_PASSWORD`) en `~/.gradle/gradle.properties`, fuera del repo. Sin ellos el release sale sin firmar. Perder la clave impide publicar actualizaciones: guardar copia.
- **Antes de publicar una release (se hace a mano, desde este PC):** el APK que se sube es siempre `app/build/outputs/apk/release/app-release.apk`, recién generado con `gradlew assembleRelease` (R8 activo) y firmado con la clave propia; nunca un debug ni un `app-release-unsigned.apk`. Comprobarlo con `apksigner verify --print-certs` (en `build-tools` del SDK): el SHA-256 del certificado debe ser `8f133f441c631758f7130ae0f8aaf6e4ccf24e8d7b8aa7f25e8cf6551ef02913`. Si no coincide, no publicar: Android rechaza la actualización sobre la app instalada.
- **Rendimiento:** lo que cambia decenas de veces por segundo (espectro, posición, progreso de descarga) se pasa como lambda o `derivedStateOf` y se lee donde se pinta (`Waveform`, `Progress`, `DownloadControls`), nunca en la raíz de una pantalla.
- **Logs en el teléfono de pruebas (Honor LGN-NX3):** solo se ven los `Log.e` de la app; oculta `d`, `i` y `w`.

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
│   │   ├── lrclib/             # LrcLibDataSource: letras con tiempos (lrclib.net)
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

**Incluye:** pestaña Inicio, búsqueda, reproducción en streaming, favoritos (pestaña propia con listas de reproducción), descarga, biblioteca offline, mini-player + reproductor completo, segundo plano, tema claro/oscuro, aviso de actualización.

**Fuera del MVP:** ecualizador, cuentas, sincronización, iOS.

## Riesgos


| Riesgo                                                                                                                                                                                                                                  | Mitigación                                                                                                                                                                                                                                                                                                                                                        |
| --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| YouTube cambia algo y el extractor deja de funcionar (varias veces al año)                                                                                                                                                              | Subir la versión de NewPipeExtractor, release rápido y aviso en la app. Mantener todo el uso del extractor dentro de `data/remote/youtube/` para que el arreglo toque un solo sitio.                                                                                                                                                                              |
| Términos de servicio de YouTube / temas legales                                                                                                                                                                                         | Fuera de Play Store; aviso de "uso personal" en README y en la app.                                                                                                                                                                                                                                                                                               |
| Throttling o bloqueos por IP                                                                                                                                                                                                            | Llegó a ser real (2027-01-01): `LOGIN_REQUIRED: "Sign in to confirm that you're not a bot"`. Se para y se pausa lo secundario (ítem 22). Se quita solo al rato o con otra red; las descargas siguen sonando.                                                                                                                                                       |
| Las URLs de stream caducan                                                                                                                                                                                                              | Resolver justo antes de usar; no persistirlas.                                                                                                                                                                                                                                                                                                                    |
| YouTube responde 403 al pedir el audio                                                                                                                                                                                                  | Las peticiones a googlevideo imitan al cliente que generó la URL (User-Agent de visionOS, POST, `rn`): ver `data/remote/youtube/YoutubeMediaDataSource.kt`, copia de lo que hace NewPipe. Las descargas (ítem 8) deben pedir el audio igual. Si aun así llega un 403, el reproductor vuelve a resolver la URL y continúa en el mismo punto (una vez por canción). |
| YouTube niega una subida concreta (`UNPLAYABLE: "This video is not available"`, p. ej. pistas de Disney como Hakuna Matata de Augusto Giardino): pasa con el único cliente que le queda a NewPipe (visionOS) y no lo arregla la v0.27.2 | El reproductor enseña el motivo, reintenta y suena otra subida del mismo tema; si no hay, pasa a la siguiente (ver ítem 7, "No suena").                                                                                                                                                                                                                           |
| YouTube Music cambia la respuesta de `browse` o LRCLIB deja de responder | Las letras fallan solas, con aviso y Reintentar; la reproducción no depende de ellas. Las guardadas siguen. Se arregla en `YoutubeDataSource.getLyrics` o `LrcLibDataSource`. |


## Skills


| Skill                                        | Cuándo                                                                                                          |
| -------------------------------------------- | --------------------------------------------------------------------------------------------------------------- |
| `impeccable:impeccable`                      | **Obligatoria** en todo ítem que toque UI o diseño (ítems 1–9 y favoritos).                                     |
| `ponytail:ponytail`                          | Al escribir código: el cambio más pequeño que resuelve la feature completa.                                     |
| `andrej-karpathy-skills:karpathy-guidelines` | Al escribir, revisar o refactorizar código: cambios quirúrgicos, supuestos explícitos y criterios verificables. |
| `caveman:caveman`                            | Solo cuando el usuario pide respuestas cortas o simples ("caveman").                                            |


## Flujo de trabajo

- **Documentar siempre:** con el MVP terminado, lo que viene son mejoras. Todo cambio importante se documenta aquí, en "Después del MVP", al terminarlo, y se corrigen las líneas de otros ítems que deje de cumplir.
- **Dependencias: se añaden a medida que se necesitan, nunca por adelantado.** Antes de añadir una, avisar al usuario, explicar para qué sirve y buscar juntos la versión estable más reciente (sin alpha/beta/rc). Luego entra por el catálogo `gradle/libs.versions.toml` con la versión fijada.
- **Debug y release conviven en el teléfono:** el debug es `com.liro.debug` ("Liro Debug", icono sobre Mint oscurecido; recursos en `app/src/debug/res`), el release `com.liro` ("Liro"). Cada una tiene sus propios datos (Room, DataStore, descargas).
- **Compilar y ejecutar** (script personal `liro`, por ADB inalámbrico):
  - `liro build` → `gradlew installDebug`.
  - `liro release` → `gradlew installRelease` con la firma propia; si faltan las propiedades `LIRO_*` avisa y no instala.
  - `liro run` / `liro run debug` → abre `com.liro.debug`; `liro run release` → abre `com.liro`.
  - Claude puede usarlos para verificar que compila, pero es el usuario quien los ejecuta para probar y revisar los cambios en el dispositivo.

## Hoja de ruta

Cada ítem es una feature, sin especificación: al completarla, el usuario añade aquí lo que se decidió. Orden = prioridad.

Hecho: spike de búsqueda con NewPipeExtractor y reproducción con ExoPlayer (validado en dispositivo el 2026-12-06).

### Fase 1: base y navegación

- [x] 1. Eliminar la interfaz de prueba del spike y dejar un único EmptyState "App en desarrollo".
- [x] 2. Definir contenido y diseño del layout de la app.
- [x] 3. Definir diseño y funcionamiento de la barra de navegación.
- [x] 4. EmptyStates de las 3 pestañas (Inicio, Buscar, Biblioteca) para probar la navegación.

### Fase 2: contenido

- [x] 5. Pestaña Inicio completamente funcional.
  - **Datos (`HomeRepository`):** tres secciones que cargan cada una por su cuenta (esqueleto mientras llega, aviso con Reintentar si falla; si fallan todas, EmptyState "Sin conexión"). Sin caché en disco: se arma al abrir la app y al deslizar hacia abajo. Cada carga elige otras semillas al azar.
    - **Región:** el país sale de la SIM, si no de la red móvil y si no del idioma del sistema (sin permisos; `NetworkModule.userCountry`). NewPipe se inicia con ese país e idioma, así que búsqueda, mixes y playlists también son regionales.
    - **Canciones del momento para ti:** el «Top 100 Songs &lt;país&gt;» de YouTube Music Charts (`getRegionalTop`; IDs fijos en `data/remote/youtube/TopCharts.kt`, sacados del canal «YouTube Music Global Charts», porque ni la búsqueda ni el kiosco de charts de NewPipe los dan). Si el país no tiene ranking, el Top 100 Global sin las canciones de otro alfabeto (`sameScript`). 50 primeros en otro orden con los de tus artistas adelantados (`rankRemote`), intercalados 1:1 con el mix de 2 favoritas tuyas sin lo escuchado hace poco. Sin historial, solo hits. 20 canciones.
    - **Playlists de la comunidad:** búsqueda `MUSIC_PLAYLISTS` con tus artistas favoritos (sin historial, búsquedas generales); 5 playlists con ≥ 3 canciones. NewPipe no da vistas: se muestra "Autor · N canciones" (`getCommunityPlaylist`; la búsqueda no da el recuento).
    - **Mixes de canciones:** tus 5 últimas escuchas intercaladas con el mix de 3 de ellas (caen en las primeras páginas); luego recomendadas. Sin historial la sección no aparece.
  - **Orden:** cada canción puesta desde una sección suma en DataStore (`SettingsRepository.homeSectionPlays`); al cargar o recargar las secciones van de la más usada a la menos (empate: orden por defecto). Nunca se reordena mientras se escucha.
  - **Cola:** tocar una canción (o ▶) suena desde ahí con la sección o la playlist en su orden (`PlayerViewModel.load(…, keepOrder = true)`), y detrás sigue su mix de YouTube.
  - **UI (`ui/feature/home/`):** "Para ti" es un `HorizontalPager` de 5 páginas × 4 filas a sangre, con ‹ puntos › debajo; su header es "Canciones del momento" con "Para ti" pequeño debajo y un ▶ circular Mint (`PlayButton`, sin texto) a la derecha. "Mixes" es la misma pieza dentro de una tarjeta `surfaceContainer`, con header de una fila (icono de historial, título, ▶) y píldoras que se alargan. El indicador sigue al dedo (se dibuja en Canvas) y las páginas miden siempre 4 filas. "Comunidad" son tarjetas alineadas a la izquierda con el título y la siguiente asomando por la derecha (la vecina escala a 0,92 y se atenúa), sin indicador: mosaico 2×2 de portadas HD a sangre que se funde con la tarjeta, título (2 líneas fijas), autor · canciones, ▶ circular Mint y sus 3 primeras canciones. Al recargar, los carruseles vuelven a la primera página.
  - Las filas de Inicio llevan el corazón de favoritas (se funde al seleccionar). Seleccionar y descargar funciona como en Buscar (`HomeViewModel.selected`, ⋮ del header → Descargar). Deslizar hacia abajo usa el indicador de la flor (`components/RefreshIndicator.kt`, compartido con la Biblioteca). Deslizar en horizontal sobre un carrusel lo mueve a él, no cambia de pestaña.
- [x] 6. Pestaña Buscar completamente funcional.
  - **Barra (`SearchBar`):** siempre visible bajo el header, fija sobre los resultados (no tapa el header: el ⋮ de la selección se ve). Sin lupa en el header ni X: la goma borra lo escrito y el teclado sale al tocarla. Vacía, la pista es la última búsqueda en `onSurfaceVariant` (TalkBack: "Última búsqueda: X"). Cambiar de pestaña quita el foco y conserva lo buscado; Back suelta la selección y luego vuelve a Inicio.
  - **Autocompletado en línea:** detrás del cursor se lee en gris lo que completa lo escrito: la reciente más nueva que empieza igual (`SearchUiState.completion`). Tocar lo gris o Buscar en el teclado lo acepta (cursor al final); seguir escribiendo lo ignora. Sin desplegable: no se va al llegar los resultados. El campo se recorta al ancho de lo escrito (`BasicTextField` tiene un mínimo de 10 «H») para que lo gris vaya pegado desde la primera letra. El texto del campo vive en la barra (`TextFieldValue`), que es la única que cambia la query.
  - **Estado de la búsqueda:** vive en `SearchViewModel` (ámbito de la Activity, en `LiroNavHost`).
  - **Búsqueda en vivo:** espera 400 ms antes de buscar (debounce), no busca con menos de 2 caracteres y cancela la búsqueda anterior. Hay estados Idle, Loading (filas esqueleto), Success, Empty y Error (con Reintentar).
  - **Filtro (`SearchFilterButton`):** botón en el header a la izquierda de Ajustes, solo en Buscar (`tabAction` de `LiroHeader`, el mismo hueco animado de crear carpeta/lista; seleccionando cede su sitio al ⋮). Abre una hoja con dos toggles, Música y Video (`SearchFilter`), que se aplican al momento y se guardan en DataStore (`SettingsRepository.searchFilters`; por defecto solo Música). El último encendido no se apaga. Video = videos musicales de YouTube Music (`MUSIC_VIDEOS`), no todo YouTube. Con los dos, una sola lista intercalada sin repetidas (`mergePages`). El icono va en `tertiary` si no es solo Música. Tocar un video suena como una canción.
  - **Marca de video (`SongItem`, en todas las listas):** los videos musicales llevan el icono `ic_video` en `tertiary`, sin texto, delante de sus datos (ver ítem 14). El dato vive en una sola tabla, `song_kinds` (Room v9, `SongKindRepository`), no en cada canción: la búsqueda lo apunta y, del resto, cada fila que se ve avisa (`LocalSongKinds`, `SongKindsViewModel`) y se pregunta en grupo una sola vez a `music/get_queue` de YouTube Music (`YoutubeDataSource.getVideoKinds`; `ATV` = pista de audio, lo demás video), porque en mixes y playlists NewPipe no los distingue. Sin red no aparece hasta volver a verla conectado.
  - **Lista (`SongItem`):** miniatura, título, artista y una línea con icono de video (si lo es), vistas, likes y duración (ver ítem 14). El detalle saca las suyas de la misma llamada a `StreamInfo` que da el audio (`SongRepository.getDetails`).
  - **Seleccionar y descargar:** las filas de Buscar (resultados y secciones) no llevan botón de descarga. Mantener pulsada una fila la marca (vibra) como en la Biblioteca (`components/SelectableRow.kt`, compartido; sin arrastre); con algo marcado, un toque marca o desmarca, y Back, tocar fuera o cambiar de pestaña sueltan la selección. Lo marcado vive en `SearchViewModel` (`selected`, por URL) y sobrevive a cambiar la búsqueda. El ⋮ del header abre la misma `SelectionSheet` con "Descargar" (`ConfirmButton` tono `Brand`, relleno siempre visible; primer toque "¿Seguro?" con el velo de 3 s). El segundo descarga lo que falta (las descargadas o en curso se omiten; `LibraryViewModel.onDownloadSelectedClick`) y avisa con `SuccessSheet` (`SuccessKind.Download`, "Descargando N canciones"). El progreso se ve en la notificación, el detalle y la Biblioteca.
  - **Miniaturas:** cada sitio recibe la calidad que necesita, en un solo punto por el que pasan todas las imágenes (`components/HdArtwork.kt`, interceptor de Coil): las filas, la pequeña; de 226 px en adelante, la HD (`hdArtwork`: cuadradas de 544 a 2400 px con `=wN-hN`, videos en `maxresdefault`), y si no existe, la de siempre. Las descargas guardan la HD.
  - **Detalle (`PlayerRoute`):**
    - se superpone como Ajustes
    - siempre oscuro aunque la app esté en claro (`ImmersiveTheme`)
    - en horizontal, a petición (**pantalla completa**, ver ítem 15)
    - **modo inmersivo** (`PlayerUiState.immersive`), uno solo para portada y videoclip: activado (por defecto), la imagen va a pantalla llena detrás de todo, como un Short, con título y controles encima sobre un velo; desactivado, se ve entera entre el header y el título (la portada, cuadrada con esquinas de 24 dp; el video, a todo el ancho) y sin velo. Se alterna con un doble toque sobre la imagen o con `ImmersiveButton`, a la derecha de la flecha de ocultar (activado, círculo `inverseSurface`; Mint queda para el toggle audio/video). Se guarda en DataStore (`SettingsRepository.playerImmersive`)
    - slider que salta al soltar
    - botón play/pausa
  - **Reproductor:** el `AudioPlayer` temporal se sustituyó en el ítem 7 por `PlaybackService` + `PlayerConnection`.
  - **Mini-player (`components/MiniPlayer.kt`):**
    - Back en el detalle lo minimiza: la música sigue y aparece una barra sobre la de navegación (visible en todas las pestañas) con portada, ondas, barra de progreso (tiempos a los lados) y los mismos controles del detalle. Repetir y Avance automático se excluyen entre sí.
    - Tocarlo vuelve al detalle. Su X para la música (`PlayerViewModel.onClose`).
    - Anterior, Siguiente y Avance automático se deshabilitan si la canción ya no está en los resultados de búsqueda, tanto en el mini-player como en el detalle.
    - La cola y el avance automático viven en el `PlaybackService` (ver ítem 7).
    - Los controles compartidos están en `components/PlayerControls.kt`.
    - **Minimizar:** junto a la X, un botón lo reduce a una sola fila: portada, ondas (más altas, ocupan el sitio del título), play/pausa, maximizar y X. No hay título, progreso ni el resto de controles; TalkBack sigue leyendo el título. Los iconos son dos flechas diagonales, hacia fuera (`ic_maximize`) o hacia dentro (`ic_minimize`). El contenido se desvanece (100 ms) y la barra cambia de alto con una sola animación (`animateContentSize` en la columna interior, 250 ms) mientras el contenido nuevo aparece (200 ms). Optimizado para el móvil: nada se anima por separado (sin `AnimatedVisibility` ni `Crossfade` por pieza) y el contenido solo cambia de opacidad (`graphicsLayer`). Su margen interior izquierdo es el de las filas (16 dp).
    - **Barra fija (LiroNavHost):** siempre sobre la barra de navegación, a todo el ancho, sin radio ni márgenes (`surfaceContainerHigh`, un tono sobre la barra). Se superpone al contenido sin quitarle sitio: lo de debajo sigue ahí y, al cerrarse, el mini-player solo se desvanece (`AnimatedVisibility` con `fadeIn`/`fadeOut`). Para que la última fila se pueda subir por encima, las listas (Buscar, secciones, Biblioteca) suman `LocalMiniPlayerInset` (su alto mientras hay canción) a su relleno inferior; los avisos (`SuccessSheet`) suben por encima de él.
    - **Deslizar hacia arriba:** desde cualquier punto (un toque corto sigue siendo de botones y portada) hace crecer el detalle desde el mini-player siguiendo al dedo (el mismo `sheetDrag` que lo encoge); pasado un 25 % o con un gesto rápido se abre, si no vuelve.
    - El modo minimizado se guarda en DataStore (`SettingsRepository.miniPlayerLayout`, vía `PlayerViewModel`).
  - **Ondas:** espectro de 32 bandas, de 50 Hz a 16 kHz.
    - Se calcula con una FFT propia sobre el PCM de un `TeeAudioProcessor`. Sin `Visualizer`, que pide permiso de micrófono, y sin dependencia.
    - Ganancia automática que sigue al volumen de cada canción.
    - En la UI se suaviza a 60 fps: sube rápido y cae suave.
  - **Teclado:** la barra de navegación excluye el inset del IME (el teclado la tapa) y el pager consume el padding del Scaffold, para no sumar dos veces el alto del teclado.

### Fase 3: reproducción

- [x] 7. PlaybackService con diseño propio, funcional e interactivo desde la barra de navegación.
  - **Servicio:** `player/PlaybackService.kt` (Media3 `MediaSessionService`) es dueño del ExoPlayer: la música sigue con la app cerrada y se controla desde la notificación, la pantalla de bloqueo y los auriculares. La UI habla con él vía `PlayerConnection` (`MediaController`), que `PlayerViewModel` crea y libera.
  - **Notificación:** la dibuja el sistema desde la MediaSession (Android 13+): portada, título, artista, barra arrastrable, ⏮ ⏯ ⏭ y 2 botones propios, **Modo** (Sin modo → Repetir → Avance automático; sin lista se salta Avance) y **Cerrar**. Sin ondas ni layout propio: se perderían los controles de la pantalla de bloqueo. Icono pequeño: la flor en silueta (`ic_notification`). Tocarla abre el detalle.
  - **Cola:** es la playlist de ExoPlayer y la alimenta la UI (`syncQueue`): si la canción está en la lista de la pantalla, la cola es esa lista; si no (búsqueda limpiada o cambiada, app cerrada), queda sola. Anterior/Siguiente se deshabilitan entonces dejando su hueco reservado. Desde la Biblioteca es la carpeta en su orden (ítem 19) y desde Favoritos, las favoritas o la lista abierta (ítem 21). Sonando la última de la búsqueda, se cargan más resultados.
  - **Audio:** el `MediaItem` lleva la URL de la página; `StreamResolver` la cambia por la de audio al abrirla (en memoria, nunca en disco) y expone likes/vistas a la UI. Un 403 se resuelve otra vez, una vez por canción.
  - **La que suena en las listas:** toda `SongItem` (Buscar, Biblioteca, mix) que es la que suena tiene el fondo en `surfaceContainerHighest` y un velo sobre la portada con tres barras blancas que suben y bajan (`PlayingBars`, `Canvas`; quietas en pausa o sin animaciones del sistema). Al cambiar de canción, la fila que termina se apaga mientras la siguiente se enciende (fundido de 400 ms). Lo provee `LiroNavHost` (`LocalNowPlaying`, por URL); el mix lo marca por posición (`current`).
  - **No suena:** el usuario siempre ve el motivo y la música no se para.
    - `YoutubeDataSource.getDetails` traduce las excepciones de NewPipe a `SongUnavailableException(PlaybackIssue)`: no disponible, país, Premium, edad, privada, conexión limitada, sin conexión o desconocido. `PlaybackService` lo saca de la cadena de causas (`playbackIssueOf`).
    - Flujo (`PlaybackService.recover`): aviso con el motivo y una línea que se vacía en 3 s ("Esperando N s para reintentar") → un reintento → otra subida del mismo tema (`StreamResolver.useAlternative`: busca título y artista en canciones y videos musicales; `pickAlternatives` prefiere duración ±20 s y prueba hasta 3) → la siguiente de la cola. Sin siguiente queda el motivo con Reintentar. Sin conexión no salta: reintenta cada 3 s.
    - Lo mismo para todos los motivos, permanentes incluidos, salvo la conexión bloqueada por YouTube, que para a la primera (ítem 22). Todo vive en el servicio (sigue con la app cerrada) y llega a la UI en las extras de la sesión (`KEY_ISSUE`, `KEY_RECOVERY`, `KEY_RETRY_AT`).
    - La otra subida solo cambia el audio: cola, favoritos y escuchas siguen siendo de la original. En el detalle aparece la píldora "Suena otra versión" sobre vistas y likes (que son de la subida que suena).
    - UI: `components/RecoveryNotice.kt` (`PlaybackIssueNotice` en el sitio de ondas y barra del detalle, `RecoveryLine` en el mini-player; minimizado, la línea sin texto). La cuenta atrás avanza con el reloj aunque el sistema no tenga animaciones.
  - **Cerrar:** la X de la notificación, deslizarla (Android solo deja en pausa) o la X del mini-player paran la música y vacían la cola. Cerrar la app con música sonando no la para.

### Fase 4: offline

- [x] 8. Opción de descargar en cualquier canción (carpeta privada de la app en el almacenamiento interno).
  - **Botón (`components/DownloadButton.kt`):** en el detalle, en la fila de vistas y likes, junto al corazón (en Buscar se descarga desde la selección, ver ítem 6). Confirmación por doble toque: el primero lo arma (¿↓? y un anillo que se vacía en 3 s), el segundo descarga. Solo un botón armado a la vez (`LibraryViewModel`, ámbito de la Activity). Luego anillo de progreso y ✓ al terminar; en color `tertiary` (Mint / Mint oscurecido).
  - **Cancelar:** mientras está en cola o en curso aparece con fundido una X a la izquierda (`DownloadControls`) que cancela al momento, sin confirmación.
  - **Descarga (`DownloadWorker`):** WorkManager urgente y único por canción. Guarda el audio original y la portada en `filesDir/songs` y la registra en Room al terminar. Pide el audio como el reproductor (`youtubeMediaDataSourceFactory`) y **por tramos de 1 MB** (`range=` + `clen`): pedido entero, googlevideo lo entrega al ritmo de reproducción.
- [x] 9. Pestaña Biblioteca completamente funcional: lista las canciones descargadas y las reproduce sin internet.
  - **Lista:** la misma `SongItem` que la búsqueda, desde Room. En el orden de descarga, lo primero arriba, o en el que le dé el usuario (ítem 19). Lo descargado suena desde el archivo local (`DownloadRepository.localDetails`).
  - **Modo selección:** mantener pulsada una fila la marca y vibra (`components/SelectableRow.kt`); ya marcada no se desmarca. Las filas no tienen gestos horizontales, para no competir con deslizar entre pestañas. Con algo marcado, un toque en cualquier fila marca o desmarca; sin ninguna marcada se sale. Solo las marcadas muestran la marca (Mint con ✓ Charcoal) sobre la portada: ninguna fila cambia de tamaño. TalkBack tiene la acción "Seleccionar"/"Quitar selección". Back o cambiar de pestaña limpian la selección. **Tocar fuera** (`components/DismissOnTap.kt`): con algo marcado, un toque en cualquier sitio salvo el ⋮, su menú o las filas solo suelta la selección y no hace nada más; las marcas se van con un fundido EaseInOut. Estado en `LibraryViewModel` (`selectedUrls`).
  - **Borrar:** es la única forma de eliminar (una o varias). Con algo marcado aparece en el header, a la izquierda de Ajustes, un ⋮ que late (`components/SelectionMenu.kt`, `PulsingIcon`). Abre una hoja inferior (`SelectionSheet`, mismo estilo que la de crear carpeta; también lleva "Mover a", ver 9b) con "Eliminar" a todo el ancho y relleno `errorContainer` siempre visible: el primer toque lo cambia a "¿Seguro?" con un velo más oscuro que se retira en 3 s, y el segundo borra lo marcado (audio, portada y fila de Room). Si estaba sonando, sigue y pasa a streaming al volver a reproducirla. Al terminar sube desde abajo `components/SuccessSheet.kt` ("Se eliminaron N canciones"), que se va sola a los 2,5 s o al deslizarla.
  - **Carpetas:** registros en Room (tabla `folders`, DB v5, `FolderRepository`), **no** directorios: los archivos siguen todos en `filesDir/songs` y el nombre nunca toca el disco. Nombre único entre hermanas sin distinguir mayúsculas (índice único `(parentId, name)` con `COLLATE NOCASE`), máx. 40, sin caracteres de control ni saltos, espacios colapsados y recortado (`FolderRepository.cleanFolderName`, al escribir y otra vez al crear).
    - **Crear:** en Biblioteca, a la izquierda de Ajustes, un botón de nueva carpeta (`components/CreateFolderMenu.kt`, `ic_create_folder`); seleccionando cede su sitio al ⋮. Abre un `ModalBottomSheet` (ventana propia: con su velo tapa todo, barra de navegación incluida) con título, el nombre (píldora como la de Buscar, contador n/40, "Ya tienes una carpeta con ese nombre" si se repite), Cancelar (tonal `surfaceContainerHighest`) y "Crear" de dos toques en Mint (`ConfirmButton` con `ConfirmTone.Brand` y `filled = true`: relleno siempre visible, gris con el texto legible en `onSurfaceVariant` si no se puede crear, y el cambio de color se funde en 250 ms; "Eliminar" es el mismo botón en tono `Danger` sin relleno en reposo): primer toque "¿Crear?" con el velo de 3 s, segundo crea y baja la hoja. El campo no toma el foco al abrir: el teclado sale al tocarlo. Se cierra con Cancelar, tocando el velo, deslizando el asa hacia abajo o con Back, y cerrar descarta lo escrito.
    - **Aviso:** `SuccessSheet(kind)` (texto `AnnotatedString`): `Folder` (crear y mover) lleva un círculo Mint con la carpeta, `Deleted` uno tenue con la papelera ("Carpeta X creada" sin comillas, con el nombre en `tertiary` semibold; "Se eliminaron N carpetas"). Estado `LibraryUiState.notice` (`LibraryNotice`).
    - **Lista:** primera sección bajo `StorageCard`, solo si hay alguna: título "Carpetas", filas `components/FolderItem.kt` (misma medida que `SongItem`: cuadro con la carpeta en `tertiary`, nombre, su contenido —"12 canciones · 2 carpetas" o "Vacía"— y un chevron) y un divisor antes de las canciones. El EmptyState sale solo sin canciones ni carpetas.
    - **Seleccionar y eliminar:** la misma pulsación larga y el mismo ⋮ que las canciones. Canciones y carpetas no se marcan a la vez (se borran distinto): marcar una de un tipo desmarca las del otro. La marca de carpeta va en color inverso (`inverseSurface` con ✓ `inverseOnSurface`) para distinguirlas del Mint de las canciones. Eliminar una carpeta no borra ningún archivo: sus canciones y subcarpetas suben a la que la contenía (`FolderDao.deleteKeepingContents`; una subcarpeta con nombre repetido arriba sube como "Nombre (2)").
  - **Transparencia (`StorageCard`):** contenedor fijo bajo el header con la ruta real de la carpeta (privada de Liro, copiable) y una barra del almacenamiento del dispositivo en tres tramos: canciones, resto ocupado y libre. Se pliega con un chevron a una sola fila (canciones · libres de total). Lo que aparece o desaparece se funde (EaseInOut) y el cambio de alto se despliega desplazando la lista. Se recuerda en DataStore (`SettingsRepository.storageExpanded`).
  - El EmptyState entra y sale con fundido; las filas borradas se desvanecen (`animateItem`).

- [x] 9b. Carpetas con contenido: mover, abrir y anidar.
  - **Datos (DB v5):** una canción está en **una sola** carpeta (`songs.folderId`, 0 = raíz) y una carpeta dentro de otra (`folders.parentId`, 0 = raíz; 0 y no null para que el índice único funcione). Todo lo que se mueve pasa por `FolderRepository` (`moveSongs`, `move`, `delete`); `DownloadRepository.locations` da carpeta y bytes por canción. Lo descargado cae en la raíz.
  - **Abrir:** tocar una carpeta entra (`LibraryViewModel.currentFolderId`, ámbito de la Activity: se conserva al cambiar de pestaña). La lista cambia con eje compartido X (adelante al entrar, atrás al salir); el header cambia el imagotipo por ← y el nombre; Back o ← suben un nivel (antes se suelta la selección o el 🗑). Dentro funciona todo igual: reproducir (la cola es la carpeta donde se tocó, aunque luego se navegue a otra; ver ítem 19), marcar, 🗑, crear carpeta (se crea dentro). Carpeta vacía: EmptyState propio.
  - **Almacenamiento:** dentro de una carpeta la tarjeta conserva la ruta real (las carpetas no existen en disco) y añade la ubicación en Liro (`Biblioteca › Gym › Rock`); la cifra pasa a ser lo que ocupa la carpeta con sus subcarpetas (`LibraryUiState.shownStorage`).
  - **Mover desde el ⋮:** la hoja de selección lleva "Mover a" sobre "Eliminar": la raíz y las carpetas como árbol sangrado (`moveTargets`), sin la abierta ni (si se mueven carpetas) ellas mismas y sus descendientes. Un solo toque mueve y baja la hoja: se deshace moviendo otra vez. Aviso `SuccessSheet` ("Se movieron 3 canciones a **Gym**"; `SuccessKind.Folder`, el mismo de crear).
  - **Arrastrar:** mantener pulsada una fila (canción o carpeta) la marca si no lo estaba y arrastra todo lo marcado: una ficha con la portada genérica apilada y el número en un círculo Mint sigue al dedo (por encima, para que no lo tape) y las filas arrastradas se atenúan. La carpeta bajo el dedo se resalta (relleno y borde `tertiary`) y vibra al entrar; soltar ahí mueve. Cerca de los bordes la lista se desplaza sola. La fila solo detecta la pulsación larga; el dedo lo sigue la pantalla (`pointerInput` en pase Initial), porque el auto-scroll puede desechar la fila. Una carpeta no se puede soltar en sí misma ni en una descendiente (también lo comprueba el repositorio). TalkBack mueve con "Seleccionar" + ⋮ › Mover a. Una canción sola, además, cambia de puesto al arrastrarla (ítem 19); con varias marcadas solo se mueven a carpetas.
  - **Sacar arrastrando:** dentro de una carpeta, mantener lo arrastrado sobre la ← del header 600 ms (un círculo y un arco `tertiary` se completan) sube un nivel sin soltar lo marcado; si sigue ahí, sube otro. En una carpeta distinta de la de origen aparece bajo la tarjeta una franja "Soltar en **Biblioteca**" (borde `tertiary`, relleno al pasar por encima) que lo mueve ahí; las carpetas de esa vista siguen siendo destinos. Soltar en otro sitio no mueve nada. El estado del arrastre (`LibraryDragState`) lo crea `LiroNavHost`, porque la ← vive en el header.
  - **Actualizar:** deslizar la lista hacia abajo (`PullToRefreshBox`, también con la vista vacía) vuelve a leer Room desde cero (`LibraryViewModel.onRefresh`, mínimo 700 ms). Indicador propio: la flor de Liro en `tertiary` dentro de un círculo, que gira con lo que se tira y un arco que se completa en el umbral; mientras actualiza gira sola. Tras mover o borrar carpetas también se vuelve a leer, sin depender de que Room avise. Una carpeta abierta que ya no existe se muestra como la raíz (`LibraryUiState.currentFolderId`).
  - Pendiente: renombrar una carpeta.

### Fase 5: cierre del MVP

- [x] 10. Favoritos.
  - **Hecho (1.4-alpha):** el botón de reproducir en el mini-player de las filas (Buscar: resultados, Recientes y Top; Biblioteca) se cambió por un corazón (`components/FavoriteButton.kt`): contorno en `onSurfaceVariant` sin marcar, relleno en `tertiary` marcado; los dos iconos apilados, solo cambia la opacidad (200 ms). Marcar es un toque. Desmarcar abre la hoja de selección reutilizada (`SelectionSheet` acepta ahora `title`, y si `open` pasa a false desde fuera baja animada) con el nombre de la canción y "¿Eliminar de favoritos?" ya armado; si en 3 s (`DOWNLOAD_CONFIRM_MS`) no se toca, se cancela y la hoja baja sola. Datos: tabla `favorites` (Room v7, `FavoritesRepository`) con copia de los datos de la canción, para listarla sin red. Estado en `FavoritesViewModel` (ámbito de la Activity).
  - **En todas partes (1.5-alpha):** el mismo corazón (la lambda `favorite` de `LiroNavHost`) está también en las filas de Inicio (Para ti, Mixes y Comunidad), en la lista del mix del detalle y en el detalle, a 24 dp, en la fila de vistas y likes (`PlayerRoute.songActions`, ver ítem 14). Quitar una desde el detalle abre la misma hoja, por encima.
  - **Pestaña Favoritos:** cuarta pestaña, tras Biblioteca (`ic_nav_favorites`). Biblioteca es lo que *tienes* (archivos, carpetas: una canción en una sola); Favoritos es lo que *te gusta*, esté descargado o no, con **listas con orden** (una canción puede estar en varias).
    - **El corazón enseña gustos:** `Taste(frequent, hearted)` y `favoriteArtists(…, hearted)`: una favorita sube lo máximo en el mix (`HEART_SONG_BONUS` = `MAX_NUDGE`), entra entre las favoritas que se intercalan y como semilla de "Para ti", y su artista suma escuchas (`HEART_ARTIST_PLAYS`) para Comunidad. `HomeRepository` y `MixRepository` leen `FavoritesRepository.recent` (por fecha): ordenarlas a mano no cambia lo recomendado.
    - **Cabecera (`FavoritesHero`):** en el sitio de la `StorageCard`. Mosaico de las primeras portadas a sangre a la derecha fundido con la tarjeta, "Tus favoritas", "N canciones · duración", ▶ (`PlayButton`, ahora en `components/CoverMosaic.kt` con `CoverMosaic`), Aleatorio y Mix (el mix de una favorita al azar) en píldoras tonales. Debajo, "X de N sin conexión" con barra Mint y "Descargar N" (dos toques, `LibraryViewModel.onDownloadSelectedClick`). Dentro de una lista, lo mismo de esa lista. Las filas descargadas llevan una ↓ en un círculo Mint sobre la portada.
    - **Minimizar la cabecera:** las flechas del mini-player (`ic_minimize`/`ic_maximize`) arriba a la derecha, o un toque en cualquier parte de la tarjeta que no sea un botón. Minimizada queda una fila: ▶, Aleatorio y Mix solo con su icono (la etiqueta se pliega hacia él) y el `DownloadButton` redondo de las filas para lo que falta (dos toques, anillo con el progreso medio, ✓). Título, mosaico y franja se funden y se pliegan como la `StorageCard`. Se recuerda en DataStore (`SettingsRepository.favoritesHeroExpanded`).
    - **Descargando:** la franja dice "Descargando N · X %" (la cifra rueda al cambiar), la barra pasa de 4 a 6 dp y muestra lo bajado en Mint sólido y lo que falta del lote en Mint tenue con un brillo que lo recorre (solo mientras baja algo; sin animaciones del sistema, quieto). Las filas en cola llevan un anillo que late y, bajando, uno que se llena (`Ring`); al terminar entra la ↓. Sin duración conocida, la meta es solo "N canciones".
    - **Listas (DB v8):** tablas `playlists` (nombre único `NOCASE`) y `playlist_songs` (`playlistId`, `url`, `position`), `PlaylistRepository`/`PlaylistDao`. Solo contienen favoritas: quitar el corazón la saca de todas (`FavoriteDao.delete`, en transacción). Fila `components/PlaylistItem.kt`: mosaico de portadas con insignia Mint (♫) que se adapta a cuántas distintas tiene (`CoverMosaic`: 1 llena el cuadro, 2 mitad y mitad, 3 franjas en diagonal, 4 cuadrícula 2×2; el cambio se funde y también afecta a Comunidad y a la cabecera), o cuadro Mint con el icono si está vacía; como destino de arrastre, el mosaico crece y lo rodea un anillo `tertiary` (la fila no se rellena, a diferencia de la carpeta). Se crean con "Nueva lista" del header (`ic_create_playlist`, solo fuera de una lista) en la hoja de crear, ahora `components/CreateNameSheet.kt` (`CreateNameButton`, compartida con las carpetas).
    - **Seleccionar:** como en la Biblioteca. Canciones y listas no se marcan a la vez. ⋮: canciones → "Añadir a" (listas, un toque) y "Quitar de favoritas"; dentro de una lista → "Añadir a" otras y "Quitar de la lista"; listas → "Eliminar" (las canciones siguen siendo favoritas). Todo lo que quita pide dos toques. `SelectionSheet` acepta `moveTitle` y `targetIcon`.
    - **Arrastrar:** el arrastre de la Biblioteca pasó a `components/DragDrop.kt` (`DragDropState`, `DragDropBox`, `DragBadge`); `LibraryDragState` lo extiende con la ←. En la raíz, soltar lo marcado sobre una lista lo **añade**. Arrastrar una sola fila, en la raíz o dentro de una lista, la **reordena** (las demás se apartan; se guarda al soltar y se suelta la marca; ver ítem 21). TalkBack: "Subir"/"Bajar" (`SelectableRow.actions`).
    - Pendiente: renombrar listas.
- [x] 11. Aviso de actualización (releases de GitHub).
  - **Comprobar:** al arrancar, `UpdateViewModel` (ámbito de la Activity) pide `releases/latest` (sin prereleases) y compara el tag sin la `v` con el `versionName` instalado; si no coinciden y la release trae un `.apk`, aparece el aviso. `MainActivity` retiene el splash del sistema (`OnPreDrawListener`, sin `core-splashscreen`) hasta decidir, como mucho 2 s; una respuesta más tardía se descarta. La debug también lo comprueba.
  - **Pantalla (`ui/feature/update/`):** capa a pantalla completa sobre `LiroNavHost` con el lenguaje de `EmptyState` (ilustración de 120 dp en `primary`, título en mayúsculas atenuado, mensaje; `EmptyState` acepta ahora `art` para ilustraciones animadas). Fases con fundido (`AnimatedContent` por fase): Aviso (Actualizar en Mint + Ignorar + tamaño), Actualizando (descarga con MB reales, comprobando, abriendo el instalador; la flecha baja hacia la bandeja), No se pudo (Reintentar) y Listo (Entendido). Ignorar, Ahora no y Entendido desvanecen la capa; solo se ignora en ese arranque. Back cierra salvo mientras descarga o instala. Ilustraciones `ic_update_*`.
  - **Instalar:** el APK se descarga con OkHttp a `cacheDir/update` (pasando por `.part`), se comprueba con `getPackageArchiveInfo` (paquete `com.liro` y versión del tag; la firma la comprueba Android) y se abre el instalador del sistema (`FileProvider` `${applicationId}.update`, permiso `REQUEST_INSTALL_PACKAGES`). La primera vez se pide permitir "instalar apps" en Ajustes. Si se vuelve del instalador sin instalar: Instalar / Ahora no sin descargar otra vez.
  - **Éxito:** Android cierra Liro al instalarse encima, así que antes se guarda la versión en DataStore (`SettingsRepository.pendingUpdateVersion`); en el siguiente arranque, si es la instalada, se muestra Listo. Las notas de la release no se muestran (son markdown largo con instrucciones de instalación).

### Después del MVP

- [x] 13. Videoclip alternable: un toggle audio/video (`components/ClipToggle.kt`), centrado en el header del detalle, cambia entre la portada y el videoclip sin tocar la música. Pasos y decisiones en `.claude/specs/videoclip.md` (cerrada en la 1.8-alpha; lo que venga será otra feature).
  - Solo canciones de tipo Video; las de tipo Música no lo tienen ni se les busca (decisión final, 2026-12-24): quien quiera el videoclip busca la versión de video con el filtro de Buscar.
  - El clip se descarga entero a `cacheDir/clips` cuando el audio ya suena (`ClipRepository`, lo lanza `PlaybackService`) y lo pinta otro reproductor, mudo (`ClipPlayer`), que sigue la posición de la música (cómo, en el ítem 17). Nunca se une al reproductor del audio: un fallo del video pararía la canción.
  - **Dónde se ve:** en el detalle, a pantalla llena (se recortan los lados y las franjas de cine) o entero, según el modo inmersivo (ítem 6); con la hoja del mix a medias, llena el cuadro de la portada; en los mini-players, sin recortar en el sitio de la miniatura. Un solo reproductor que pinta en un sitio a la vez (`clipHostOf`).
  - Una descargada solo lo baja al pedirlo; en streaming baja solo con Wi-Fi, y con una red de uso medido (datos móviles) también espera a que se pida (`Clip.onDemand`: empieza en audio). Sin red, el botón se bloquea. Si falla, `ClipErrorNotice` enseña el motivo 5 s y vuelve la portada.
- [x] 14. Mejoras generales del reproductor y de las filas de canción.
  - **Datos solo con icono y número (`Stat`, en `components/SongItem.kt`):** ni "vistas", ni "me gusta", ni "Video" escritos; TalkBack sí los lee. Vistas es un ojo (`ic_views`; antes un play en un círculo, que se confundía con `ic_video`).
  - **Filas (`SongMeta`):** todas muestran lo mismo y en este orden: icono de video (solo si lo es), vistas, likes y duración. Lo que no se sabe no deja hueco. Siempre cabe: `shrinkToFit` encoge la línea entera si no hay sitio, en vez de cortarla. Las escuchas del usuario salieron de las filas (Mixes y Lo más escuchado); siguen en las tarjetas de artista.
  - **De dónde salen:** ni la búsqueda de canciones da vistas ni NewPipe da likes en las listas. `YoutubeDataSource.getStats` los pide a `youtubei/v1/next` con `X-Goog-FieldMask` (~300 bytes por canción en vez de ~400 KB), también para pistas de audio. Se guardan en `song_stats` (Room v10, `SongStatsRepository`) y valen 30 días; aparte de `song_kinds`, que es un dato fijo. Cada fila que lleva 1 s a la vista avisa (`onSettled` de `SongKindsViewModel`) y se piden de 2 en 2 con 1 s de pausa (ítem 22). Sin red se ven las guardadas. Si YouTube cambia `next`, las filas pierden esos datos, pero la reproducción no depende de ello.
  - **Detalle:** título y artista a todo el ancho y, debajo, una sola fila: vistas y likes a la izquierda; descargar y favorito a la derecha (`songActions`), los cuatro iconos a 24 dp, alineado el corazón con Avance automático. La X de cancelar entra a la izquierda de descargar sin mover los otros dos. El header queda con ocultar, modo inmersivo, audio/video (siempre centrado), pantalla completa (ítem 15) y letra (ítem 16). Sin botón de tema: el reproductor siempre se ve oscuro; el tema se cambia en las pestañas y en Ajustes. Con la hoja del mix a medias la fila viaja entera con el título.
  - En `SongSwap`, la copia de datos de la canción anterior deja de colocarse al terminar el cambio: invisible, seguía recibiendo toques (podía cancelar su descarga).
  - **Ocultar sin colocar (`FadePlaced`, en `PlayerScreen.kt`):** lo invisible no se coloca, para que no reciba toques. Lo decide un contenedor, nunca un modificador del propio elemento: al cerrar el detalle la hoja vuelve al inicio ya fuera de pantalla, y Compose no repasa al reabrir los nodos sin colocar (el botón de modo inmersivo seguía oculto).
- [x] 15. Pantalla completa: el reproductor grande en horizontal, para ver bien el videoclip; vale igual para canciones sin él.
  - **Entrar y salir:** con `FullscreenButton` (header del detalle; en vertical, a la izquierda de la letra, y en horizontal a su derecha; mismo lenguaje que el inmersivo: esquinas hacia fuera sin fondo, o hacia dentro sobre un círculo `inverseSurface` cuando está activa). Inclinar el teléfono no entra; dentro, valen los dos lados horizontales y ponerlo en vertical sale (`ExitOnUpright`, con el sensor: 400 ms en vertical después de haberlo tumbado; no con el giro automático bloqueado ni en tablets o multiventana). Con la hoja subida el botón no está: solo se entra desde el reproductor. No se guarda: la app siempre empieza en vertical.
  - **Cerrar el reproductor también sale** (flecha o X del mini-player): el detalle baja sobre un fondo liso y después la pantalla gira. Deslizar hacia abajo no lo cierra: ahí ese gesto es el de bajar las notificaciones (solo mueve la hoja del mix). Back va paso a paso: lista → letra (si está abierta) → reproductor → vertical → minimiza.
  - **Layout (`FullscreenControls`):** la imagen al centro, el borde de la hoja del mix (asa y "Mix de …") y, debajo de él, una banda con el progreso y una fila (título y artista · controles · vistas, likes, descargar y favorito), la misma con portada y con videoclip (con la letra abierta cambia: ítem 18). Compacto (ítem 17): ~98 dp en total, con header de 48 dp. Sin ondas: no hay alto. El velo es de los controles y se va con ellos. Sin modo inmersivo, el video se ve entero en toda la pantalla (`clipFit`, sin contar sus franjas) y la portada entre el header y la banda.
  - **A todo el ancho:** nada, salvo el texto de la letra (ítem 18), se aparta de la cámara ni de la barra de estado (sin `safeDrawing`): reservar esa franja dejaba un lado vacío. La cámara puede tapar un trozo de la portada de una fila de la lista.
  - **Ocultar los controles:** solo viendo el videoclip (`canHideControls`). Un toque los oculta o los muestra (~300 ms de espera, para descartar el doble toque del modo inmersivo); sonando, se ocultan solos a los 3 s sin tocar la pantalla. En pausa se quedan. Con TalkBack nunca se ocultan.
  - **Hoja del mix:** dos anclas en vez de tres (`MixSheetState.singleStep`): del reproductor a la lista, con el mini-player en una sola fila con todos los controles (`MiniPlayer(wide = true)`). El recorrido es corto (del borde, sobre la banda, al mini-player): `stepPx` es el real y hace falta un 30 % para cambiar. En reposo la lista no se coloca, porque cubriría los controles y se quedaría con sus toques; el borde solo se toca en el asa y el texto.
  - **Giro:** `MainActivity` no se recrea (`configChanges`) y la imagen y la hoja son los mismos composables, así que el video no se corta. `LiroNavHost` distingue `fullscreen` (lo pedido) de `landscape` (la pantalla ya giró, lo que decide el layout). En tablets y multiventana, donde Android ignora la orientación pedida, manda `fullscreen`. Al no recrearse, `enableEdgeToEdge` vuelve a poner en cada giro los iconos de las barras según el tema del sistema: `LiroNavHost` los corrige después. Las pestañas, en horizontal, ni se vuelven a medir ni se colocan.
- [x] 16. Letras sincronizadas en el reproductor grande, en vertical (en pantalla completa: ítem 18).
  - **De dónde salen (`LyricsRepository`, se para en la primera que sirve):** la guardada → YouTube Music por id (`YoutubeDataSource.getLyrics`: `next` y `browse` con el cliente `ANDROID_MUSIC`, con `X-Goog-FieldMask`) → la canción de referencia del videoclip, si dura lo mismo → LRCLIB → texto sin tiempos (y entonces se intenta alinear, ver abajo) → nada. Si buscando por título y artista no aparece la canción (subidas de terceros: el «artista» es el canal), se busca solo por el título. En streaming, solo con la vista de letra abierta; la de las descargadas se guarda sola (ítem 20). Siempre de una en una: pedirlas en ráfaga hace que Google bloquee la conexión un rato.
  - **Que sea la de esa canción (`LyricsMatch`, funciones puras con tests):** título y artista normalizados, la misma versión (en vivo, remix, slowed, cover…) y ±2 s de duración para usar unos tiempos. YouTube casi nunca da tiempos para videoclips, y en LRCLIB muchas entradas «del video» son copias con los de la canción: se compara cada una con la canción de referencia, se descartan las de desfase ≈ 0 y vale el desfase constante más repetido (Tití +31,8 s). Nunca la mayoría simple: en Imitadora y La Bachata elegiría mal.
  - **Alinear por el audio (`LyricsAligner` y `LyricsAlign`):** cuando solo hay texto pero la canción de referencia sí tiene tiempos, se bajan los dos audios en su versión más ligera (M4A de 48 kbps, ~1 MB cada uno; Android la decodifica tres veces más rápido que Opus), se comparan (notas y cambios de energía, 10 por segundo) y los tiempos se trasladan frase a frase. Entiende la intro y las pausas que añade el video. Mientras, la letra se lee con "Sincronizando la letra…"; en el teléfono de pruebas tarda ~20 s (debug) y queda guardada.
    - Vale si aparecen 9 de cada 10 frases; si no, "Letra sin sincronizar" y no se compara otra vez hasta que caduque (7 días). Un fallo de red no cuenta: se intenta la próxima vez.
    - No se intenta con una red de uso medido, con "slowed"/"sped up" (habría que buscar la velocidad: 15 veces más cálculo) ni con más de 10 min. Un video que recorta más de unos segundos de la canción se queda sin sincronizar.
    - Cerrar la letra no lo corta; cambiar de canción, sí.
    - Probado: mismo desfase que la onda en bruto (±0,1 s) en Blinding Lights, Provenza (con una pausa a mitad) y Perfect karaoke; 12 parejas de canciones distintas, todas rechazadas.
  - **Sin tiempos fiables** (también si suena otra subida) la letra sale sin resaltar, con "Letra sin sincronizar". Medido en el teléfono con temas famosos, antes de alinear por el audio: 18 de 18 canciones con tiempos; de 18 videos, 8 con tiempos (8 de los 11 oficiales de estudio), 9 solo texto (en vivo, karaokes, subidas de terceros) y 1 sin nada.
  - **Guardado:** tabla `lyrics` (Room v12), en LRC, con la canción de la que se pueden sacar los tiempos (`reference`; null si ya se comparó). Las sincronizadas valen siempre, también sin red; sin tiempos o sin letra se vuelve a preguntar a los 7 días. Si falla alguna fuente se guarda lo que haya, pero caduca ya: sirve sin red y se busca otra vez en cuanto haya.
  - **Sincronía:** sin reloj propio: la frase sale siempre de `positionMs` (`indexAt`), así entra en su punto al abrir, volver, saltar o cambiar de canción. `lyricsShown` vive en `PlayerViewModel`: se conserva al minimizar, cambiar de canción o girar; al arrancar la app, apagada.
  - **Vista (`LyricsPanel`):** `LyricsButton` en la esquina del header (activo, círculo `inverseSurface`). Desde algo por encima del título hasta el borde inferior, sobre un velo más denso: las frases y, debajo, todos los controles en pequeño (`Progress(compact)` y `PlayerButtons(compact)`, los de pantalla completa). Título, vistas, likes, descargar, favorito, ondas y hoja del mix se ocultan. Sin modo inmersivo, la portada o el video se encogen y suben para quedar enteros sobre la letra, sin velo. La que suena se queda a un tercio del alto; arrastrar la suelta y vuelve a los 4 s (en pausa, no) o al tocar una frase, que salta a ella. Back la cierra antes de minimizar, y deslizar hacia arriba no abre la hoja del mix.
  - **Movimiento:** una animación 0→1 leída al dibujar: los controles grandes se funden bajando y los pequeños entran con la letra. El desplazamiento va fuera de `FadePlaced`, cuya capa recorta lo que se sale. Tapadas, las ondas se paran.
- [x] 17. Mejoras del reproductor grande (pantalla completa, videoclip, letra y slide).
  - **Videoclip sin tirones (`ClipPlayer.follow`):** abrir o saltar tarda 0,3–1,5 s; saltando a donde iba la música, el video llegaba tarde y volvía a saltar. Ahora salta por delante (`lead`, de 1,2 a 3 s, se aprende con `nextLead`; al abrir, al menos 1,7 s) y espera en pausa a que la música llegue. Hasta ir a la par se ve la portada.
    - **Reloj (`PlaybackClock`):** la posición del `MediaController` es una estimación que se corrige a golpes de hasta 0,5 s, y la de ExoPlayer solo se refresca cada ~300 ms. El servicio deja ahí su reproductor y se suma el tiempo desde la última lectura del `AudioSink`. Solo para lo que va a la par (el video); la barra sigue con `positionMs`.
    - Un salto solo cuenta como terminado cuando hay un fotograma nuevo: al volver a la app, ExoPlayer dice "listo" sin tener dónde pintar.
    - Medido en el Honor (debug): al volver a la app (minimizada o cerrada), de ~4,0 a ~1,8 s hasta ir a la par y de 17 saltos en 9 intentos a 1 en 9; al mover la barra, de más de 6 s en 3 de 5 a 1,4–2,2 s, con un solo salto.
  - **Pantalla completa compacta:** la banda de abajo pasa de ~165 a ~98 dp con los mismos elementos (`ButtonsSize.SMALL`, con 16 dp a cada lado del play, `Progress(thin)`, `MixPeekHeightWide` según la letra del sistema, header de 48 dp). Los botones conservan 48 dp de toque, que se salen de su dibujo; la barra y el borde del mix no: son más bajos, a todo lo ancho.
  - **Slide audio/video (`ClipSlide`):** arrastrar en horizontal cualquier punto libre del reproductor, en vertical y en horizontal, también con la letra abierta. Portada y video son dos páginas que siguen al dedo, y la píldora del toggle con ellas; cambia pasado un tercio o con un gesto rápido (`slideChanges`). Sin clip o con él bloqueado no hay gesto; sin bajar, la imagen cede un poco y soltar lo pide. En audio, el video se queda detrás de la portada: fuera de pantalla, la `TextureView` se pararía.
- [x] 18. Letra en pantalla completa: la misma del ítem 16, en la mitad izquierda.
  - **Abrir y cerrar:** `LyricsButton`, a la izquierda de `FullscreenButton`. Comparte `lyricsShown` con el vertical: al girar sigue como estaba. Back la cierra antes de volver a vertical (con la hoja del mix subida, primero baja la hoja).
  - **Reparto (`FullscreenBand`, geometría en `bandSlots` con tests):** la barra se encoge a la mitad derecha con los botones debajo; título, artista, descargar y favorito pasan a una fila encima de ella. Solo se ocultan vistas y likes. El borde de la hoja del mix también se centra a la derecha.
  - **Imagen:** en modo inmersivo sigue a pantalla llena, con un velo bajo la letra; entera, portada y video se recogen en la mitad derecha. Solo el texto de la letra se aparta de la cámara, que taparía el principio de las frases.
  - **Viendo el videoclip** los controles se ocultan solos y la letra se queda (`LyricsSide` no depende de ellos); un toque fuera de las frases los muestra.
  - **Movimiento:** una animación 0→1 (`lyricsAnim`, la del vertical) leída al medir, colocar o dibujar, nunca al componer. Barra, botones, imagen y borde del mix viajan; título y acciones, que cruzarían la barra, se funden en un sitio y vuelven en el otro. El alto de la banda y el hueco de la imagen cambian en cada fotograma: no leerlos en la composición de `PlayerScreen` ni de `Backdrop`.
- [x] 19. Biblioteca en orden: suena la carpeta tal cual y el usuario decide el orden.
  - **Orden (Room v13, `songs.position`):** uno solo. Nace como la fecha de descarga: la primera arriba, lo nuevo al final. Es único en toda la Biblioteca y cada carpeta enseña las suyas; reordenar reparte entre ellas los sitios que ya ocupaban (`reorderedPositions`), así las demás carpetas no cambian. Las carpetas siguen como estaban.
  - **Cola:** tocar una canción pone la carpeta entera (`PlayerViewModel.loadList` → `PlayerConnection.playList`) y enciende Avance automático: las anteriores quedan arriba y no se vuelve al principio. `QueueInfo` (`player/FolderQueue.kt`) viaja en los metadatos de la playlist: de qué lista viene (`QueueSource`), cuántas del principio son suyas (`localCount`) y semilla del mix. Va repetido en `description` porque Media3 no mira dentro de las extras al comparar.
  - **El mix de la última:** lo pide `PlaybackService.extendList` en cuanto empieza la última descargada, no al terminar: no hay corte y funciona con la app cerrada. Si falla, se reintenta al cambiar de canción. Las páginas siguientes las pide el ViewModel, como siempre.
  - **La cola sigue a la carpeta** (`syncList`, reglas en `folderSync`): ordenar, descargar, borrar o mover la actualiza sin cortar la que suena. El mix se quita si su semilla deja de ser la última. Si la carpeta se queda vacía, la cola no cambia.
  - **Reordenar:** mantener pulsada y arrastrar, en la Biblioteca (raíz o carpeta) y en la lista del reproductor. `ReorderState` (`components/DragDrop.kt`), compartido con Favoritos: cambia al pasar la mitad de la otra fila y por debajo de la última es el último puesto. Llevarla a una carpeta o a la ← descarta el orden nuevo. TalkBack: "Subir"/"Bajar".
  - **Lista del reproductor (`MixList`):** descargadas, divisor "Mix de **X**" y el mix, que no se marca ni se mueve (tocarlo lo reproduce). El borde de la hoja dice "Canciones descargadas" o el nombre de la carpeta (o "Tus favoritas" o el de la lista) hasta que suena el mix.
- [x] 20. Letra guardada con cada descarga, para verla sin internet.
  - **Cuándo:** al terminar cada descarga (`DownloadWorker` encola `LyricsWorker`), también con la app cerrada. Al abrir la app se completan las que falten de lo ya descargado, las últimas primero (`LyricsDao.missingDownloads`: sin letra, sin tiempos y caducada, o con tiempos por alinear).
  - **Aparte de la descarga:** el ✓ no espera a la letra y un fallo suyo no la afecta. Un solo trabajo único a la vez, una canción cada 5 s, para que Google no bloquee la conexión. Con 3 fallos seguidos para; reintenta hasta 3 veces y luego lo retoma el siguiente arranque.
  - **Red:** el texto baja con cualquiera; alinear un video por el audio, solo sin uso medido. Con datos móviles queda sin sincronizar hasta un arranque con Wi-Fi.
  - `LyricsRepository.sync` lleva un `Mutex`: el worker y el reproductor pueden querer alinear a la vez, y `LyricsAligner` solo puede con una.
  - Borrar la descarga conserva su letra. Sin interfaz: no se indica qué canciones la tienen.
- [x] 21. Favoritos en orden: suena y se ordena igual que la Biblioteca (ítem 19), con las mismas piezas.
  - **Orden (Room v14, `favorites.position`):** lo decide el usuario; una favorita nueva va al final. Las que ya había conservan el que se veía (la más reciente arriba). Las listas siguen con el suyo (`playlist_songs.position`).
  - **Cola:** tocar una canción o ▶ pone todas las favoritas, o la lista abierta, en su orden desde ahí, con Avance automático y el mix de la última al final. Sigue los cambios de la lista sin cortar la que suena, y desde la lista del reproductor también se ordena. `QueueSource` dice de dónde viene: `LIBRARY`, `FAVORITES`, `PLAYLIST` o `SHUFFLE`.
  - **Aleatorio:** la lista entera barajada (`SHUFFLE`). Es solo de la cola: ni cambia el orden guardado al mover canciones en ella ni sigue los cambios de la pestaña. Pulsarlo otra vez baraja de nuevo.
  - **Arrastrar:** una sola canción cambia de puesto o, soltada sobre una lista, se añade a ella sin moverse. Con varias marcadas, en la raíz, solo se añaden.
- [x] 22. No provocar ni alargar el bloqueo de YouTube a la conexión (`SignInConfirmNotBotException` o 429).
  - **Saberlo (`YoutubeBlock`, en `YoutubeDataSource`):** `blocked` dura 30 min desde el último aviso y se levanta en cuanto YouTube entrega una canción (p. ej. al pasar a datos móviles). Solo en memoria.
  - **Reproductor:** bloqueado, una canción hace una sola petición y queda el aviso con Reintentar: sin cuenta atrás, otra versión ni salto. `StreamLoadErrorPolicy` evita que ExoPlayer repita la carga (3 veces por defecto, y cada una vuelve a preguntar a YouTube). Un 403 del audio no es este bloqueo: sigue la recuperación del ítem 7. Pasar a otra canción desde el aviso vuelve a preparar el reproductor.
  - **En pausa mientras dura:** vistas y likes, marca de video, letras (salvo las guardadas) y videoclips por bajar. Búsqueda, Inicio, mixes y descargas no: los pide el usuario.
  - **Menos peticiones siempre:** las vistas y likes eran la mayoría (336 en 10 h de uso); ver ítem 14.
