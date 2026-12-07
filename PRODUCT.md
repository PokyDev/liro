# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Personas que escuchan música en YouTube y no pagan streaming, con datos móviles o conexión limitados. Descargan canciones cuando tienen Wi-Fi y las escuchan sin datos en el transporte, en el trabajo o mientras estudian, con la pantalla apagada o usando otras apps. No son usuarios técnicos: quieren buscar, escuchar y guardar sin aprender nada nuevo.

## Product Purpose

Liro permite buscar música de YouTube, escucharla en streaming y en segundo plano, guardarla en favoritos y descargarla para escucharla sin internet. Es un "Spotify local" a baja escala. Existe porque los convertidores YouTube→MP3 de la Play Store empiezan gratis y luego cobran, son difíciles de encontrar y tienen diseños pobres. Funciona bien si una persona sin conocimientos técnicos encuentra una canción, la descarga y la escucha sin conexión sin ayuda.

## Positioning

Gratis de verdad y de código abierto (GPL-3.0): sin pagos, sin cuentas, sin backend y sin anuncios que la sostengan. No busca innovar, sino ser gratis, segura, útil y fácil de usar. Se distribuye como APK firmado en GitHub Releases, fuera de Google Play.

## Operating Context

- Uso en el teléfono, a menudo con la pantalla apagada o en segundo plano: notificación, pantalla de bloqueo, auriculares.
- Descargas en Wi-Fi y reproducción sin conexión desde el almacenamiento privado de la app.
- Cuando YouTube cambia algo, el extractor se rompe varias veces al año. El usuario se entera por un aviso en la app y actualiza el APK desde GitHub.

## Capabilities and Constraints

- MVP: Inicio, Buscar, reproducción en streaming, favoritos, descarga, Biblioteca offline, mini-player y reproductor completo, segundo plano, tema claro/oscuro y aviso de actualización.
- Fuera del MVP: playlists, letras, ecualizador, cuentas, sincronización e iOS.
- Sin YouTube Data API: la extracción usa NewPipeExtractor. Se guarda el audio original (m4a/opus), sin convertir a MP3.
- Las URLs de stream caducan: se resuelven justo antes de usarse y nunca se guardan.
- Interfaz solo en español, sin plan de traducción. Los textos van en `strings.xml`.
- Términos de YouTube: aviso de "uso personal" en el README y en la app.

## Brand Commitments

- Nombre: **Liro**. Imagotipo vectorial (flor y wordmark) en `assets/imagotipo/liro_imagotipo.svg`; icono de la app en `assets/icon/liro_app_icon.svg`.
- Paleta de marca (Charcoal `#1D1E22`, Slate `#94A3BB`, Mint `#5EF0BB`) y su asignación a roles de Material 3 por tema, definidas en CLAUDE.md. Sin Dynamic Color: la app se ve igual en todos los dispositivos.
- Voz: cercana, tuteo y breve. Directa, amable, sin tecnicismos ni exclamaciones.

## Evidence on Hand

Aún no hay usuarios, testimonios, métricas ni capturas de lanzamiento. No se deben inventar.

## Product Principles

1. **Gratis y sin trampas:** nada de pagos, muros, cuentas ni recolección de datos.
2. **Lo común, sin esfuerzo:** buscar, escuchar, guardar y descargar en pocos toques, con patrones que el usuario ya conoce.
3. **Pensada para escuchar sin datos:** lo descargado funciona sin conexión, y la app deja claro qué está disponible offline.
4. **Honesta cuando algo falla:** si el extractor se rompe, se dice y se indica cómo actualizar.

## Accessibility & Inclusion

- Contraste mínimo de 4.5:1 para texto y 3:1 para iconos y texto grande, en los dos temas. Las reglas de la paleta en CLAUDE.md existen por esto.
- Áreas táctiles de al menos 48dp. Los controles que solo muestran icono llevan descripción para TalkBack.
