package com.pampatv.app.player

import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

class VLCPlayerEngine(context: Context) {
    private val libVlc = LibVLC(context, arrayListOf("--network-caching=1000", "--avcodec-hw=any", "--no-drop-late-frames"))
    val player = MediaPlayer(libVlc)

    fun play(url: String, userAgent: String = "", referer: String = "") {
        val media = Media(libVlc, Uri.parse(url))
        media.setHWDecoderEnabled(true, false)
        media.addOption(":network-caching=1000")
        media.addOption(":http-user-agent=${userAgent.ifBlank { "PampaTV/1.0" }}")
        if (referer.isNotBlank()) media.addOption(":http-referrer=$referer")
        player.media = media
        media.release()
        player.play()
    }

    fun attach(layout: VLCVideoLayout) { player.attachViews(layout, null, false, false) }
    fun detach() { player.detachViews() }
    fun release() { player.stop(); player.release(); libVlc.release() }
}