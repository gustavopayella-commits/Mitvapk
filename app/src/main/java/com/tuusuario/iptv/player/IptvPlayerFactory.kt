package com.tuusuario.iptv.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import java.util.Locale

/**
 * Configuración del reproductor IPTV.
 * Fuerza la identificación HLS cuando la URL termina en .m3u8 y configura
 * HTTP para transmisiones que funcionan en clientes como VLC.
 */
@UnstableApi
object IptvPlayerFactory {

    private const val USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"

    fun create(context: Context): ExoPlayer {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(
                mapOf(
                    "Accept" to "*/*",
                    "Accept-Encoding" to "identity",
                    "Connection" to "keep-alive"
                )
            )

        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(
                DefaultLoadErrorHandlingPolicy(6)
            )

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                5_000,   // mínimo de búfer
                30_000,  // máximo de búfer
                1_500,   // iniciar antes
                3_000    // reanudar después de un corte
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

        val mimeType = when {
            path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            path.endsWith(".mp4") -> MimeTypes.VIDEO_MP4
            path.endsWith(".ts") -> MimeTypes.VIDEO_MP2T
            else -> null
        }

        return MediaItem.Builder()
            .setUri(uri)
            .apply {
                if (mimeType != null) setMimeType(mimeType)
            }
            .build()
    }

    fun findHttpError(error: Throwable): HttpDataSource.InvalidResponseCodeException? {
        var current: Throwable? = error
        val seen = HashSet<Throwable>()

        while (current != null && seen.add(current)) {
            if (current is HttpDataSource.InvalidResponseCodeException) {
                return current
            }
            current = current.cause
        }
        return null
    }

    fun describeHttpError(error: HttpDataSource.InvalidResponseCodeException): String {
        val code = error.responseCode
        val detail = when (code) {
            400 -> "Solicitud incorrecta: revisá la dirección del canal."
            401 -> "El servidor requiere autenticación o la sesión venció."
            403 -> "El servidor denegó el acceso a la transmisión."
            404 -> "El canal o la dirección ya no existe."
            408 -> "El servidor tardó demasiado en responder."
            410 -> "La transmisión fue retirada por el servidor."
            416 -> "El servidor rechazó el rango solicitado."
            429 -> "El servidor limitó las solicitudes. Esperá y reintentá."
            in 500..599 -> "El servidor tiene un problema temporal."
            else -> "El servidor respondió HTTP $code."
        }
        return "Error HTTP $code: $detail"
    }
}
