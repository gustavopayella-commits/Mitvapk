package com.pampatv.app.player

import android.content.Context
import com.pampatv.app.data.model.Channel

class PlayerManager(
    context: Context,
    private val onUseVlc: (Boolean) -> Unit
) {
    private val appContext = context.applicationContext

    private val exoDelegate = lazy(LazyThreadSafetyMode.NONE) {
        ExoPlayerEngine(appContext) {
            // No cambiar automáticamente a VLC.
            // Evita posibles cierres por errores de bibliotecas nativas.
            onUseVlc(false)
        }
    }

    val exo: ExoPlayerEngine
        get() = exoDelegate.value

    fun play(channel: Channel) {
        onUseVlc(false)

        try {
            exo.player.stop()
            exo.player.clearMediaItems()
            exo.play(channel)
        } catch (e: Exception) {
            onUseVlc(false)
        }
    }

    fun release() {
        if (exoDelegate.isInitialized()) {
            try {
                exo.release()
            } catch (_: Exception) {
            }
        }
    }
}
