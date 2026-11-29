package com.ejemplo.iptvplayer

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object PlayerManager {
    @OptIn(UnstableApi::class)
    fun createFastBufferedPlayer(context: Context): ExoPlayer {
        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) ExoPlayer")

        val loadControl = BufferFactory.createAdaptiveLoadControl(context)

        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)

        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
    }

    fun buildMediaItem(url: String): MediaItem {
        val clean = url.trim()
        val uri = Uri.parse(clean)
        val builder = MediaItem.Builder().setUri(clean)

        val hasExplicitPort = uri.port != -1
        val looksLikeTs = clean.endsWith(".ts", ignoreCase = true) ||
            clean.contains("/ts", ignoreCase = true) ||
            clean.contains("type=ts", ignoreCase = true) ||
            hasExplicitPort

        when {
            clean.contains(".m3u8", ignoreCase = true) ->
                builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            clean.contains(".mpd", ignoreCase = true) ->
                builder.setMimeType(MimeTypes.APPLICATION_MPD)
            clean.endsWith(".mp4", ignoreCase = true) ->
                builder.setMimeType(MimeTypes.APPLICATION_MP4)
            looksLikeTs ->
                builder.setMimeType(MimeTypes.APPLICATION_MP2T)
        }
        return builder.build()
    }
}
