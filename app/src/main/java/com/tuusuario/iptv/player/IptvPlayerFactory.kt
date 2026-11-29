package com.tuusuario.iptv.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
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

@UnstableApi
object IptvPlayerFactory {

    private const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"

    private val SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")
    private val HOST_PORT_REGEX = Regex("^[^/?#]+:\\d+(?:/|$)")

    fun normalizeStreamUrl(rawUrl: String): String {
        val value = rawUrl.trim()
        if (value.isEmpty()) return value

        return when {
            value.startsWith("http://", ignoreCase = true) ||
                value.startsWith("https://", ignoreCase = true) -> value

            value.startsWith("//") -> "http:$value"

            SCHEME_REGEX.containsMatchIn(value) -> value

            HOST_PORT_REGEX.containsMatchIn(value) -> "http://$value"

            value.substringBefore("/").contains(".") -> "http://$value"

            else -> value
        }
    }

    fun create(
        context: Context,
        referer: String? = null,
        userAgent: String = DEFAULT_USER_AGENT,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 20_000,
        minLoadRetryCount: Int = 5
    ): ExoPlayer {
        val appContext = context.applicationContext

        val requestHeaders = mutableMapOf(
            "Accept" to "application/vnd.apple.mpegurl, application/x-mpegURL, video/mp2t, video/*, */*",
            "Accept-Encoding" to "identity",
            "Connection" to "keep-alive"
        ).apply {
            if (!referer.isNullOrBlank()) {
                put("Referer", referer.trim())
            }
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setConnectTimeoutMs(connectTimeoutMs)
            .setReadTimeoutMs(readTimeoutMs)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(requestHeaders)

        val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(minLoadRetryCount))

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                10_000, // minBufferMs
                60_000, // maxBufferMs
                2_500,  // bufferForPlaybackMs
                5_000   // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = DefaultRenderersFactory(appContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)

        return ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setWakeMode(C.WAKE_MODE_NETWORK)
            }
    }

    fun createMediaItem(rawUrl: String): MediaItem {
        val normalizedUrl = normalizeStreamUrl(rawUrl)
        val uri = Uri.parse(normalizedUrl)
        val scheme = uri.scheme?.lowercase(Locale.ROOT)

        require(scheme == "http" || scheme == "https") {
            "Dirección de transmisión inválida o no soportada por HTTP/HTTPS: $rawUrl"
        }

        val path = (uri.path ?: "").lowercase(Locale.ROOT)

        // Solo fijamos mimeType cuando la extensión es explícita y estándar;
        // en URLs sin extensión (como Xtream/M3U con token) dejamos que Media3 infiera el tipo.
        val mimeType = when {
            path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            path.endsWith(".mp4") || path.endsWith(".m4v") -> MimeTypes.VIDEO_MP4
            else -> null
        }

        return MediaItem.Builder()
            .setUri(uri)
            .apply {
                if (mimeType != null) {
                    setMimeType(mimeType)
                }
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
            400 -> "Solicitud incorrecta."
            401 -> "El servidor requiere autenticación."
            403 -> "El servidor denegó el acceso."
            404 -> "El canal no existe o cambió de ruta."
            408 -> "Tiempo de espera agotado."
            410 -> "La transmisión fue retirada."
            416 -> "Rango de transmisión rechazado."
            429 -> "Demasiadas solicitudes al servidor."
            in 500..599 -> "Error temporal del servidor."
            else -> "Respuesta HTTP $code."
        }
        return "Error HTTP $code: $detail"
    }
}
