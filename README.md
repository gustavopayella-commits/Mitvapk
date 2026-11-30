# PampaTV

Proyecto Android Kotlin + Jetpack Compose para teléfonos y Android TV / TV Box.

## Funciones incluidas en esta base
- Importación de listas M3U/M3U8 desde almacenamiento.
- Conexión Xtream Codes (get.php M3U).
- Lectura de metadatos M3U: nombre, logo, grupo, User-Agent y Referer.
- Reproducción principal con AndroidX Media3 / ExoPlayer.
- Fallback automático a libVLC ante errores reportados por ExoPlayer.
- Base Room para persistencia de canales y favoritos (DAO preparado).
- Parser XMLTV básico incluido.
- Reconexión manual y pantalla de reproducción integrada.
- HTTP en claro habilitado para servidores IPTV HTTP.

## Compilar
Abrir Actions en GitHub y ejecutar `PampaTV Android APK`, o subir cambios a `main`.
El artefacto se publica como `PampaTV-APK`.

## Importante
La guía EPG XMLTV está preparada a nivel de parser, pero todavía no hay una pantalla de programación vinculada a una fuente EPG en esta primera base. La lista M3U se importa a memoria; el repositorio Xtream guarda los canales en Room. Para producción conviene completar sincronización Room para ambos flujos, filtros de favoritos, EPG por canal y pruebas con las URLs reales del proveedor.

Usá únicamente listas y credenciales de servicios para los que tengas autorización.


## Ajuste de inicio (Android 15)
Los motores ExoPlayer y VLC se inicializan de forma diferida: no se crean al abrir la pantalla principal, sino al solicitar la reproducción de un canal. Esto reduce el trabajo durante el arranque y evita que un fallo al crear el reproductor cierre la app antes de mostrar la interfaz. Este cambio es una corrección preventiva; requiere compilar e instalar el APK para comprobar el comportamiento en el dispositivo.
