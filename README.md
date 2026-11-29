# NOVA IPTV PREMIUM

Proyecto Android nativo Kotlin + Jetpack Compose + Media3.

## Incluido
- Reproductor Media3 con HLS y reproducción progresiva de formatos soportados por Android.
- HTTP/HTTPS, incluyendo URL con IP y puerto (cleartext habilitado en el manifiesto).
- Caché persistente LRU de hasta 512 MiB para datos multimedia compatibles.
- Importación de listas M3U/M3U8 desde almacenamiento.
- Cliente Xtream Codes para obtener canales en vivo.
- Parser XMLTV básico para importar guía EPG.
- Favoritos, búsqueda y filtrado por categoría.
- Workflow GitHub Actions para APK Release.

## Compilar
Abrir el repositorio en GitHub y ejecutar Actions > NOVA IPTV PREMIUM APK.
Artefacto: `NOVA-IPTV-PREMIUM-APK`.

## Nota sobre códecs
Media3 usa los decodificadores disponibles en Android. La compatibilidad real depende del dispositivo y del stream. El módulo FFmpeg de Media3 requiere compilar e integrar su extensión nativa; no se declara una dependencia Maven ficticia. La app no puede reproducir un códec que no esté disponible en el dispositivo o en el motor integrado.

## Nota sobre caché y transmisiones en vivo
La caché LRU almacena datos multimedia que Media3 pueda cachear, pero no reemplaza el buffer de reproducción. En flujos en vivo, el comportamiento y el espacio usado dependen del protocolo, servidor y segmentos disponibles.
