Kotlin

package com.tuusuario.iptv.ui

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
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
    val context = androidx.compose.ui.platform.LocalContext.current

    val libVlc = remember {
        LibVLC(
            context,
            arrayListOf(
                "--network-caching=1500",
                "--live-caching=1500",
                "--no-drop-late-frames",
                "--no-skip-frames"
            )
        )
    }

    val mediaPlayer = remember(libVlc) {
        MediaPlayer(libVlc)
    }

    AndroidView(
        factory = { ctx ->
            VLCVideoLayout(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                mediaPlayer.attachViews(this, null, false, false)
            }
        },
        modifier = modifier
    )

    DisposableEffect(mediaPlayer, url) {
        val handler = Handler(Looper.getMainLooper())

        val listener = MediaPlayer.EventListener { event ->
            if (event.type == MediaPlayer.Event.EncounteredError) {
                handler.post {
                    onError("VLC no pudo reproducir esta transmisión.")
                }
            }
        }

        mediaPlayer.setEventListener(listener)

        try {
            val media = Media(libVlc, Uri.parse(url)).apply {
                addOption(":http-user-agent=VLC/3.0.20 LibVLC/3.0.20")
                addOption(":http-reconnect")
                addOption(":network-caching=1500")
                addOption(":live-caching=1500")
            }

            mediaPlayer.media = media
            media.release()

            mediaPlayer.play()
        } catch (e: Exception) {
            onError(
                "Error al iniciar VLC: ${e.message ?: "fallo desconocido"}"
            )
        }

        onDispose {
            mediaPlayer.setEventListener(null)
            runCatching { mediaPlayer.stop() }
            runCatching { mediaPlayer.detachViews() }
            mediaPlayer.release()
            libVlc.release()
        }
    }
}
