# PampaTV

Reproductor IPTV Android con Media3/ExoPlayer como motor principal y libVLC como respaldo.

Incluye:
- Carga de listas M3U/M3U8 desde URL.
- Canales y categorías `group-title`.
- Lectura de `#EXTVLCOPT:http-user-agent` y `#EXTVLCOPT:http-referrer`.
- Cambio a VLC si Media3 informa un error de reproducción.
- GitHub Actions para compilar el APK Debug.

## Compilar sin PC desde GitHub
1. Crear un repositorio nuevo en GitHub.
2. Extraer este ZIP y subir todos los archivos y carpetas al repositorio.
3. Abrir **Actions**.
4. Seleccionar **Build PampaTV APK** y tocar **Run workflow**.
5. Cuando termine, abrir la ejecución y descargar el Artifact **PampaTV-debug**.
6. Descomprimirlo e instalar `app-debug.apk` en el teléfono.

Requisitos: Android 7.0 (API 24) o superior. El workflow compila con JDK 17 y Gradle 8.13.

Esta primera versión admite listas M3U por URL. Xtream Codes, EPG/XMLTV, favoritos persistentes y base de datos quedan para una siguiente versión. El soporte de cada canal depende de su servidor, códec y dispositivo. Usar HTTP sin cifrar puede exponer tráfico y credenciales; utilizar únicamente listas y servicios autorizados.
