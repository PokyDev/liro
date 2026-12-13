# Reglas de R8 para el release. Hilt, Room, WorkManager, Media3, OkHttp y Coil traen las suyas.

# Trazas de error legibles (con mapping.txt).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# NewPipeExtractor: carga clases por reflexión (patrones de "hace X tiempo", servicios) y ejecuta el JavaScript de
# YouTube con Rhino, que genera y carga clases en tiempo de ejecución. Si R8 los recorta, la búsqueda o el audio fallan.
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.** # optimizador de Rhino para la JVM de escritorio; en Android no se usa
