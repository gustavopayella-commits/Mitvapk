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

    val vlc: VLCPlayerEngine = VLCPlayerEngine(appContext)

    val exo: ExoPlayerEngine = ExoPlayerEngine(appContext) { error ->
        val channel = current

        if (channel != null && !fallbackActive) {
            fallbackActive = true

            exoStopSafely()

            vlc.play(
                channel.url,
                channel.userAgent,
                channel.referer
            )

            onUseVlc(true)
        }
    }

    private fun exoStopSafely() {
        exo.player.stop()
    }

    fun play(channel: Channel) {
        current = channel
        fallbackActive = false

        onUseVlc(false)

        vlc.player.stop()
        exo.play(channel)
    }

    fun release() {
        exo.release()
        vlc.release()
    }
}
