package com.pampatv.app.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.TsExtractor
import com.pampatv.app.data.model.Channel
import okhttp3.OkHttpClient

class ExoPlayerEngine(context: Context, private val onFailure: (Throwable?) -> Unit) {
    val player: ExoPlayer
    init {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(500, 15_000, 500, 1_000)
            .build()
        player = ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context, DefaultExtractorsFactory().setTsExtractorFlags(TsExtractor.FLAG_ALLOW_NON_IDR_KEYFRAMES)))
            .build()
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { onFailure(error) }
        })
    }

    fun play(channel: Channel) {
        val headers = mutableMapOf("User-Agent" to channel.userAgent.ifBlank { "PampaTV/1.0" })
        if (channel.referer.isNotBlank()) headers["Referer"] = channel.referer
        val factory = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setDefaultRequestProperties(headers)
        val sourceFactory = DefaultMediaSourceFactory(factory)
        val mime = when {
            channel.url.contains(".m3u8", true) -> MimeTypes.APPLICATION_M3U8
            channel.url.contains(".mpd", true) -> MimeTypes.APPLICATION_MPD
            channel.url.contains(".ts", true) -> MimeTypes.VIDEO_MP2T
            else -> MimeTypes.VIDEO_MP2T
        }
        player.setMediaSource(sourceFactory.createMediaSource(MediaItem.Builder().setUri(channel.url).setMimeType(mime).build()))
        player.prepare()
        player.playWhenReady = true
    }

    fun release() = player.release()
}