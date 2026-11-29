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

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"

    fun normalizeStreamUrl(rawUrl: String): String {
        val value = rawUrl.trim()

        if (value.isEmpty()) return value

        return when {
            value.startsWith("http://", true) -> value
            value.startsWith("https://", true) -> value
            value.startsWith("//") -> "http:$value"

            Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")
                .containsMatchIn(value) -> value

            Regex("^[^/?#]+:\\d+(?:/|$)")
                .containsMatchIn(value) -> "http://$value"

            value.substringBefore("/")
                .contains(".") -> "http://$value"

            else -> value
        }
    }

    fun create(
        context: Context,
        referer: String? = null
    ): ExoPlayer {

        val requestHeaders = mutableMapOf(
            "Accept" to
                "application/vnd.apple.mpegurl, application/x-mpegURL, video/mp2t, video/*, */*",

            "Accept-Encoding" to "identity",

            "Connection" to "keep-alive",

            "Icy-MetaData" to "1"
        )

        if (!referer.isNullOrBlank()) {
            requestHeaders["Referer"] = referer
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setConnectTimeoutMs(30000)
            .setReadTimeoutMs(60000)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(requestHeaders)

        val dataSourceFactory =
            DefaultDataSource.Factory(context, httpFactory)

        val mediaSourceFactory =
            DefaultMediaSourceFactory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(
                    DefaultLoadErrorHandlingPolicy(10)
                )

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                10000,
                60000,
                2500,
                5000
            )
            .build()

        val renderersFactory =
            DefaultRenderersFactory(context)
                .setEnableDecoderFallback(true)

        return ExoPlayer.Builder(context, renderersFactory)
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

        require(
            uri.scheme.equals("http", true) ||
            uri.scheme.equals("https", true) ||
            uri.scheme.equals("rtsp", true)
        ) {
            "Dirección de transmisión inválida: $rawUrl"
        }

        val path = (uri.path ?: "")
            .lowercase(Locale.ROOT)

        val mimeType = when {
            path.endsWith(".m3u8") ->
                MimeTypes.APPLICATION_M3U8

            path.endsWith(".mpd") ->
                MimeTypes.APPLICATION_MPD

            path.endsWith(".mp4") ||
            path.endsWith(".m4v") ->
                MimeTypes.VIDEO_MP4

            path.endsWith(".ts") ->
                MimeTypes.VIDEO_MP2T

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

    fun findHttpError(
        error: Throwable
    ): HttpDataSource.InvalidResponseCodeException? {

        var current: Throwable? = error
        val seen = HashSet<Throwable>()

        while (current != null && seen.add(current)) {

            if (
                current is
                HttpDataSource.InvalidResponseCodeException
            ) {
                return current
            }

            current = current.cause
        }

        return null
    }

    fun describeHttpError(
        error: HttpDataSource.InvalidResponseCodeException
    ): String {

        val code = error.responseCode

        val detail = when (code) {
            400 -> "Solicitud incorrecta."
            401 -> "El servidor requiere autenticación."
            403 -> "El servidor denegó el acceso."
            404 -> "El canal no existe."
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
