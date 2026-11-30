
package com.pampatv.app.player

import android.content.Context
import com.pampatv.app.data.model.Channel

class PlayerManager(
    context: Context,
    private val onUseVlc: (Boolean) -> Unit
) {
    private val appContext = context.applicationContext

    private var fallbackActive = false
    private var current: Channel? = null

    // VLC se inicializa solamente cuando realmente se necesita.
    private val vlcDelegate = lazy(LazyThreadSafetyMode.NONE) {
        VLCPlayerEngine(appContext)
    }

    val vlc: VLCPlayerEngine
        get() = vlcDelegate.value

    val exo: ExoPlayerEngine = ExoPlayerEngine(appContext) { error ->
        val channel = current

        if (channel != null && !fallbackActive) {
            fallbackActive = true

            try {
                exo.player.stop()
            } catch (_: Exception) {
            }

            try {
                vlc.play(
                    channel.url,
                    channel.userAgent,
                    channel.referer
                )
                onUseVlc(true)
            } catch (e: Exception) {
                onUseVlc(false)
            }
        }
    }

    fun play(channel: Channel) {
        current = channel
        fallbackActive = false

        onUseVlc(false)

        // No inicializar VLC para detenerlo si todavía no se utilizó.
        if (vlcDelegate.isInitialized()) {
            try {
                vlc.player.stop()
            } catch (_: Exception) {
            }
        }

        exo.play(channel)
    }

    fun release() {
        try {
            exo.release()
        } catch (_: Exception) {
        }

        if (vlcDelegate.isInitialized()) {
            try {
                vlc.release()
            } catch (_: Exception) {
            }
        }
    }
}
