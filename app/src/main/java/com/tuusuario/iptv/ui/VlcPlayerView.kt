
package com.tuusuario.iptv.ui

import android.net.Uri
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

@Composable
fun VlcPlayerView(
    url: String,
    modifier: Modifier = Modifier,
    onError: (String) -> Unit
) {
    val context = LocalContext.current

    val libVlc = remember(context) {
        LibVLC(
            context,
            arrayListOf(
                "--network-caching=3000",
                "--live-caching=3000",
                "--no-drop-late-frames",
                "--no-skip-frames",
                "--no-video-title-show"
            )
        )
    }

    val mediaPlayer = remember(libVlc) {
        MediaPlayer(libVlc)
    }

    var videoLayout by remember {
        mutableStateOf<VLCVideoLayout?>(null)
    }

    var videoReady by remember {
        mutableStateOf(false)
    }

    AndroidView(
        factory = { ctx ->
            VLCVideoLayout(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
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
        modifier = modifier
    )

    DisposableEffect(mediaPlayer, videoLayout) {
        val layout = videoLayout
        var active = true

        videoReady = false

        if (layout != null) {
            layout.post {
                if (!active) return@post

                try {
                    mediaPlayer.attachViews(
                        layout,
                        null,
                        false,
                        true
                    )
                    videoReady = true
                } catch (e: Exception) {
                    onError(
                        "Error conectando la imagen: ${e.message}"
                    )
                }
            }
        }

        onDispose {
            active = false
            videoReady = false
            runCatching {
                mediaPlayer.detachViews()
            }
        }
    }

    DisposableEffect(mediaPlayer) {
        val listener = MediaPlayer.EventListener { event ->
            when (event.type) {
                MediaPlayer.Event.EncounteredError -> {
                    onError("VLC encontró un error al reproducir la señal.")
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

    LaunchedEffect(url, videoReady) {
        if (!videoReady || url.isBlank()) {
            return@LaunchedEffect
        }

        try {
            mediaPlayer.stop()
            delay(300)

            val media = Media(
                libVlc,
                Uri.parse(url.trim())
            ).apply {
                addOption(":http-user-agent=VLC/3.0.20 LibVLC/3.0.20")
                addOption(":http-reconnect")
                addOption(":network-caching=3000")
                addOption(":live-caching=3000")
            }

            mediaPlayer.media = media
            media.release()

            mediaPlayer.play()

        } catch (e: Exception) {
            onError(
                "Error al iniciar VLC: ${e.message ?: "fallo desconocido"}"
            )
        }
    }
}
