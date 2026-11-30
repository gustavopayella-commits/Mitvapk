package com.pampatv.app.player

import android.content.Context
import com.pampatv.app.data.model.Channel

/**
 * Mantiene los motores de reproducción sin inicializarlos durante el arranque.
 * ExoPlayer y VLC se crean únicamente cuando el usuario intenta reproducir un canal.
 */
class PlayerManager(
    context: Context,
    private val onUseVlc: (Boolean) -> Unit
) {
    private val appContext = context.applicationContext

    private var fallbackActive = false
    private var current: Channel? = null

    private val vlcDelegate = lazy(LazyThreadSafetyMode.NONE) {
        VLCPlayerEngine(appContext)
    }

    val vlc: VLCPlayerEngine
        get() = vlcDelegate.value

    private val exoDelegate = lazy(LazyThreadSafetyMode.NONE) {
        ExoPlayerEngine(appContext) {
            val channel = current
            if (channel != null && !fallbackActive) {
                fallbackActive = true

                try {
                    exo.player.stop()
                } catch (_: Exception) {
                }

                try {
                    vlc.play(channel.url, channel.userAgent, channel.referer)
                    onUseVlc(true)
                } catch (_: Exception) {
                    onUseVlc(false)
                }
            }
        }
    }

    val exo: ExoPlayerEngine
        get() = exoDelegate.value

    fun play(channel: Channel) {
        current = channel
        fallbackActive = false
        onUseVlc(false)

        if (vlcDelegate.isInitialized()) {
            try {
                vlc.player.stop()
            } catch (_: Exception) {
            }
        }

        exo.play(channel)
    }

    fun release() {
        if (exoDelegate.isInitialized()) {
            try {
                exo.release()
            } catch (_: Exception) {
            }
        }

        if (vlcDelegate.isInitialized()) {
            try {
                vlc.release()
            } catch (_: Exception) {
            }
        }
    }
}
