package com.ejemplo.iptvplayer

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator

object BufferFactory {
    private const val BUFFER_SEGMENT_SIZE_BYTES = 64 * 1024 // 64 KB por segmento

    @OptIn(UnstableApi::class)
    fun createAdaptiveLoadControl(context: Context): DefaultLoadControl {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalRamMb = memInfo.totalMem / (1024 * 1024)

        val (minBufferMs, maxBufferMs, maxBytes) = when {
            totalRamMb <= 2048 -> Triple(15_000, 35_000, 24 * 1024 * 1024)
            totalRamMb <= 4096 -> Triple(25_000, 60_000, 48 * 1024 * 1024)
            else               -> Triple(30_000, 90_000, 80 * 1024 * 1024)
        }

        val allocator = DefaultAllocator(
            true,
            BUFFER_SEGMENT_SIZE_BYTES
        )

        return DefaultLoadControl.Builder()
            .setAllocator(allocator)
            .setTargetBufferBytes(maxBytes)
            .setBufferDurationsMs(
                minBufferMs,
                maxBufferMs,
                2_000,
                3_500
            )
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
    }
}
