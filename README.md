<p align="center">
  <img src="assets/imagotipo/liro_imagotipo.svg" alt="Liro" width="420">
</p>

<p align="center">
  Busca música de YouTube, escúchala en segundo plano y descárgala para oírla sin internet.<br>
  Gratis, sin anuncios, sin cuentas y de código abierto.
</p>

---

## Qué es

Liro es una app para Android que funciona como un "Spotify local" a pequeña escala. Los convertidores de YouTube a MP3 de la Play Store empiezan gratis y luego cobran, son difíciles de encontrar y suelen estar mal diseñados. Liro no pretende innovar: quiere ser gratis, segura y fácil de usar.

## Instalar

1. Descarga el `.apk` de la [última versión](../../releases/latest).
2. Ábrelo en tu teléfono y acepta instalar apps de origen desconocido si Android te lo pide.

Requiere Android 8.0 o superior. Liro no está en Google Play porque Google retira este tipo de apps.

> **Versión alpha.** Faltan funciones y puede haber fallos. Si YouTube cambia algo, la búsqueda o la reproducción pueden dejar de funcionar hasta la siguiente versión.

## Lo que ya tiene

- **Inicio** con las canciones del momento, playlists de la comunidad y mixes según lo que escuchas.
- **Buscar** canciones y videos musicales de YouTube, con resultados en vivo mientras escribes.
- **Reproducción en streaming** con reproductor grande y mini-player.
- **Pantalla completa en horizontal** para ver bien el videoclip, con todos los controles a mano.
- **Vistas, likes y duración** de cada canción en todas las listas.
- **Letras sincronizadas** que siguen la canción, también en pantalla completa. Se guardan con cada descarga para verlas sin internet.
- **Videoclip:** en las canciones que son video, cambia entre la portada y el videoclip sin que la música se corte. Para encontrarlas, activa **Video** en el filtro de Buscar. Con datos móviles solo se descarga si lo pides.
- **Segundo plano:** la música sigue con la pantalla apagada y se controla desde la notificación, la pantalla de bloqueo y los auriculares.
- **Cola:** anterior, siguiente, repetir y avance automático.
- **Descargas** en el almacenamiento privado de la app, en el formato original (m4a/opus) y sin pérdida de calidad.
- **Biblioteca** offline con las canciones descargadas, en carpetas y en el orden que tú decidas.
- **Favoritos** con listas de reproducción, también en tu orden.
- **Aviso de versión nueva** y actualización desde la propia app.
- **Tema claro y oscuro.**

## Fuera de los planes por ahora

Ecualizador, cuentas, sincronización e iOS.

## Cómo está hecha

Kotlin, Jetpack Compose (Material 3), Media3 ExoPlayer, WorkManager, Room y Hilt. La extracción usa [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), sin la API de YouTube y sin servidor propio.

## Aviso

Liro es para uso personal. No está afiliada a YouTube ni a Google. Respeta los derechos de autor de lo que escuchas y descargas.

## Licencia

[GPL-3.0](LICENSE)
