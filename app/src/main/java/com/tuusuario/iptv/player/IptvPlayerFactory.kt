package com.tuusuario.iptv.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.IOException
import java.util.Locale

/**
 * Configuración central del reproductor IPTV.
 *
 * Los reintentos ayudan con cortes transitorios y respuestas 5xx/408.
 * Ningún cliente puede corregir un 401/403/404 provocado por el servidor,
 * una URL vencida, restricciones geográficas o una fuente caída.
 */
@UnstableApi
object IptvPlayerFactory {
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 MI-TV/2.0"

    fun create(context: Context): ExoPlayer {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)
            .setKeepPostFor302Redirects(false)
            .setDefaultRequestProperties(
                mapOf(
                    "Accept" to "*/*",
                    "Accept-Encoding" to "identity",
                    "Connection" to "keep-alive"
                )
            )

        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6))

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // buffer mínimo
                60_000, // buffer máximo
                2_500,  // iniciar reproducción
                5_000   // reanudar después de un corte
            )
            .build()

        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)

        return ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
    }

    fun createMediaItem(rawUrl: String): MediaItem {
        val uri = Uri.parse(rawUrl.trim())
        val path = (uri.lastPathSegment ?: uri.path ?: "").lowercase(Locale.ROOT)
        val mime = when {
            path.endsWith(".m3u8") -> "application/x-mpegURL"
            path.endsWith(".mpd") -> "application/dash+xml"
            path.endsWith(".ts") -> "video/mp2t"
            else -> null // Deja que Media3 detecte el formato por contenido.
        }
        return MediaItem.Builder()
            .setUri(uri)
            .apply { if (mime != null) setMimeType(mime) }
            .build()
    }

    fun findHttpError(error: Throwable): HttpDataSource.InvalidResponseCodeException? {
        var current: Throwable? = error
        val seen = HashSet<Throwable>()
        while (current != null && seen.add(current)) {
            if (current is HttpDataSource.InvalidResponseCodeException) return current
            current = current.cause
        }
        return null
    }

    fun describeHttpError(error: HttpDataSource.InvalidResponseCodeException): String {
        val code = error.responseCode
        val detail = when (code) {
            400 -> "Solicitud incorrecta: revisá la dirección del canal."
            401 -> "El servidor requiere autenticación o la sesión venció."
            403 -> "Acceso denegado por el servidor. Puede requerir autorización, token o referer válido."
            404 -> "El canal o la dirección ya no existe."
            408 -> "El servidor tardó demasiado en responder. Se volverá a intentar."
            410 -> "La transmisión fue retirada por el servidor."
            416 -> "El servidor rechazó el rango solicitado."
            429 -> "El servidor limitó las solicitudes. Esperá un momento y reintentá."
            in 500..599 -> "El servidor tiene un problema temporal. Media3 reintentará la carga."
            else -> "El servidor respondió HTTP $code."
        }
        return "Error HTTP $code: $detail"
    }
}
