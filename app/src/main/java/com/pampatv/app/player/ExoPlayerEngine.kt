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
                500,
                15_000,
                500,
                1_000
            )
            .build()

        player = ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                onFailure(error)
            }
        })
    }

    fun play(channel: Channel) {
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
            .setDefaultRequestProperties(headers)

        val sourceFactory = DefaultMediaSourceFactory(httpFactory)

        val mime = when {
            channel.url.contains(".m3u8", ignoreCase = true) ->
                MimeTypes.APPLICATION_M3U8

            channel.url.contains(".mpd", ignoreCase = true) ->
                MimeTypes.APPLICATION_MPD

            channel.url.contains(".ts", ignoreCase = true) ->
                MimeTypes.VIDEO_MP2T

            else ->
                MimeTypes.VIDEO_MP2T
        }

        val mediaItem = MediaItem.Builder()
            .setUri(channel.url)
            .setMimeType(mime)
            .build()

        player.setMediaSource(
            sourceFactory.createMediaSource(mediaItem)
        )

        player.prepare()
        player.playWhenReady = true
    }

    fun release() {
        player.release()
    }
}
