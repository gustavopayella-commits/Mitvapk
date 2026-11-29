package com.tuusuario.iptv.ui

import android.graphics.Color
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

enum class VlcPlaybackState {
    IDLE,
    BUFFERING,
    PLAYING,
    ENDED,
    ERROR
}

@Composable
fun VlcPlayerView(
    url: String,
    modifier: Modifier = Modifier,
    networkCachingMs: Int = 3000,
    userAgent: String = "VLC/3.0.20 LibVLC/3.0.20",
    enableHardwareAcceleration: Boolean = true,
    onPlaybackStateChanged: ((VlcPlaybackState) -> Unit)? = null,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val currentOnError by rememberUpdatedState(onError)
    val currentOnStateChanged by rememberUpdatedState(onPlaybackStateChanged)

    val libVlc = remember(context, networkCachingMs, enableHardwareAcceleration) {
        val options = arrayListOf(
            "--network-caching=$networkCachingMs",
            "--live-caching=$networkCachingMs",
            "--no-video-title-show",
            "--http-reconnect",
            if (enableHardwareAcceleration) "--vout=android_display" else "--vout=gles2"
        )
        LibVLC(context.applicationContext, options)
    }

    val mediaPlayer = remember(libVlc) {
        MediaPlayer(libVlc)
    }

    var videoLayout by remember {
        mutableStateOf<VLCVideoLayout?>(null)
    }

    var isViewAttached by remember {
        mutableStateOf(false)
    }

    AndroidView(
        factory = { ctx ->
            VLCVideoLayout(ctx).apply {
                setBackgroundColor(Color.BLACK)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                videoLayout = this
            }
        },
        update = { view ->
            if (videoLayout !== view) {
                videoLayout = view
            }
        },
        onRelease = { view ->
            if (videoLayout === view) {
                videoLayout = null
            }
            isViewAttached = false
            runCatching { mediaPlayer.detachViews() }
        },
        modifier = modifier
    )

    DisposableEffect(mediaPlayer, videoLayout) {
        val layout = videoLayout
        var cancelled = false
        isViewAttached = false

        if (layout != null) {
            layout.post {
                if (cancelled || videoLayout !== layout) return@post
                try {
                    mediaPlayer.attachViews(
                        layout,
                        null,
                        false,
                        true
                    )
                    isViewAttached = true
                } catch (e: Exception) {
                    currentOnError("Error conectando la superficie de video: ${e.message ?: "fallo desconocido"}")
                }
            }
        }

        onDispose {
            cancelled = true
            isViewAttached = false
            runCatching { mediaPlayer.detachViews() }
        }
    }

    DisposableEffect(mediaPlayer) {
        val listener = MediaPlayer.EventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Buffering -> {
                    currentOnStateChanged?.invoke(VlcPlaybackState.BUFFERING)
                }
                MediaPlayer.Event.Playing -> {
                    currentOnStateChanged?.invoke(VlcPlaybackState.PLAYING)
                }
                MediaPlayer.Event.EndReached -> {
                    currentOnStateChanged?.invoke(VlcPlaybackState.ENDED)
                }
                MediaPlayer.Event.EncounteredError -> {
                    currentOnStateChanged?.invoke(VlcPlaybackState.ERROR)
                    currentOnError("VLC encontró un error al reproducir la señal.")
                }
            }
        }

        mediaPlayer.setEventListener(listener)

        onDispose {
            mediaPlayer.setEventListener(null)
            runCatching { mediaPlayer.stop() }
            runCatching { mediaPlayer.detachViews() }
            runCatching { mediaPlayer.release() }
            runCatching { libVlc.release() }
        }
    }

    LaunchedEffect(url, isViewAttached) {
        val cleanUrl = url.trim()
        if (!isViewAttached || cleanUrl.isEmpty()) {
            return@LaunchedEffect
        }

        currentOnStateChanged?.invoke(VlcPlaybackState.BUFFERING)

        try {
            withContext(Dispatchers.Main.immediate) {
                if (mediaPlayer.isPlaying || mediaPlayer.hasMedia()) {
                    mediaPlayer.stop()
                }
            }

            delay(150)

            val uri = Uri.parse(cleanUrl)
            val media = Media(libVlc, uri).apply {
                addOption(":http-user-agent=$userAgent")
                addOption(":http-reconnect")
                addOption(":network-caching=$networkCachingMs")
                addOption(":live-caching=$networkCachingMs")
                setHWDecoderEnabled(enableHardwareAcceleration, false)
            }

            try {
                mediaPlayer.media = media
                mediaPlayer.play()
            } finally {
                media.release()
            }
        } catch (e: Exception) {
            currentOnStateChanged?.invoke(VlcPlaybackState.ERROR)
            currentOnError("Error al iniciar VLC: ${e.message ?: "fallo desconocido"}")
        }
    }
}
