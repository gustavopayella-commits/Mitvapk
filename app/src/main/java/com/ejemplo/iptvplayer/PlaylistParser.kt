package com.ejemplo.iptvplayer

import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ChannelItem(
    val name: String,
    val url: String,
    val group: String = "General"
)

object PlaylistParser {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun fetchFromHttp(sourceUrl: String): List<ChannelItem> {
        val trimmed = sourceUrl.trim()
        if (trimmed.isEmpty()) return emptyList()

        val isPlaylist = trimmed.contains(".m3u", ignoreCase = true) ||
            trimmed.contains("type=m3u", ignoreCase = true)

        if (!isPlaylist) {
            return listOf(ChannelItem(name = trimmed, url = trimmed))
        }

        val req = Request.Builder().url(trimmed).build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            val body = res.body?.string().orEmpty()
            return parseM3uContent(body)
        }
    }

    fun parseM3uContent(content: String): List<ChannelItem> {
        val list = mutableListOf<ChannelItem>()
        var currentName = "Canal"
        var currentGroup = "General"

        content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                currentName = line.substringAfterLast(",", "Canal").trim()
                currentGroup = Regex("""group-title="([^"]*)"""").find(line)?.groupValues?.get(1) ?: "General"
            } else if (!line.startsWith("#")) {
                list.add(
                    ChannelItem(
                        name = currentName,
                        url = line,
                        group = currentGroup
                    )
                )
                currentName = "Canal"
                currentGroup = "General"
            }
        }
        return list
    }
}
