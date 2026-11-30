package com.pampatv.app.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.pampatv.app.data.model.Channel

class ExoPlayerEngine(
    context: Context,
    private val onFailure: (Throwable?) -> Unit
) {
    val player: ExoPlayer

    init {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                1000,
                15000,
                1000,
                2000
            )
            .build()

        player = ExoPlayer.Builder(context.applicationContext)
            .setLoadControl(loadControl)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                onFailure(error)
            }
        })
    }

    fun play(channel: Channel) {
        val streamUrl = channel.url.trim()

        require(
            streamUrl.startsWith("http://", true) ||
            streamUrl.startsWith("https://", true)
        ) {
            "La dirección del canal no es válida."
        }

        val headers = mutableMapOf(
            "User-Agent" to channel.userAgent.ifBlank {
                "PampaTV/1.0"
            }
        )

        if (channel.referer.isNotBlank()) {
            headers["Referer"] = channel.referer
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(30000)
            .setDefaultRequestProperties(headers)

        val sourceFactory = DefaultMediaSourceFactory(httpFactory)

        val cleanUrl = streamUrl
            .substringBefore("?")
            .substringBefore("#")

        val mediaBuilder = MediaItem.Builder()
            .setUri(streamUrl)

        when {
            cleanUrl.endsWith(".m3u8", true) ->
                mediaBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)

            cleanUrl.endsWith(".mpd", true) ->
                mediaBuilder.setMimeType(MimeTypes.APPLICATION_MPD)

            cleanUrl.endsWith(".ts", true) ->
                mediaBuilder.setMimeType(MimeTypes.VIDEO_MP2T)
        }

        player.stop()
        player.clearMediaItems()

        player.setMediaSource(
            sourceFactory.createMediaSource(mediaBuilder.build())
        )

        player.prepare()
        player.playWhenReady = true
    }

    fun release() {
        player.release()
    }
}
