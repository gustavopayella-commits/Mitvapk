
package com.tuusuario.iptv.parser

import android.net.Uri
import com.tuusuario.iptv.data.ChannelEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object M3uParser {

    suspend fun fromUrl(m3uUrl: String): List<ChannelEntity> =
        withContext(Dispatchers.IO) {

            val cleanUrl = m3uUrl.trim()

            require(isValidHttpUrl(cleanUrl)) {
                "La dirección de la lista debe comenzar con http:// o https://"
            }

            val connection =
                (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 20000
                    readTimeout = 30000
                    instanceFollowRedirects = true

                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 13) MI-TV/2.0"
                    )

                    setRequestProperty(
                        "Accept",
                        "application/x-mpegURL, audio/x-mpegurl, text/plain, */*"
                    )
                }

            try {
                val code = connection.responseCode

                if (code !in 200..299) {
                    throw IllegalStateException(
                        "El servidor respondió HTTP $code"
                    )
                }

                val rawText = connection.inputStream
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }

                parseContent(rawText)

            } finally {
                connection.disconnect()
            }
        }

    fun parseContent(content: String): List<ChannelEntity> {

        val channels = mutableListOf<ChannelEntity>()

        var pendingName: String? = null
        var pendingGroup = "General"
        var pendingTvgId: String? = null
        var pendingLogo: String? = null

        val nameRegex = Regex("""tvg-name="([^"]*)"""")
        val groupRegex = Regex("""group-title="([^"]*)"""")
        val idRegex = Regex("""tvg-id="([^"]*)"""")
        val logoRegex = Regex("""tvg-logo="([^"]*)"""")

        content
            .removePrefix("\uFEFF")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { line ->

                when {

                    line.startsWith("#EXTINF:", ignoreCase = true) -> {

                        val attributes = line.substringBeforeLast(",")

                        val displayName = line.substringAfterLast(
                            ",",
                            ""
                        ).trim()

                        pendingName = displayName
                            .takeIf { it.isNotBlank() }
                            ?: nameRegex.find(line)
                                ?.groupValues
                                ?.get(1)
                                ?.takeIf { it.isNotBlank() }
                            ?: "Canal sin nombre"

                        pendingGroup =
                            groupRegex.find(attributes)
                                ?.groupValues
                                ?.get(1)
                                ?.takeIf { it.isNotBlank() }
                                ?: "General"

                        pendingTvgId =
                            idRegex.find(attributes)
                                ?.groupValues
                                ?.get(1)
                                ?.takeIf { it.isNotBlank() }

                        pendingLogo =
                            logoRegex.find(attributes)
                                ?.groupValues
                                ?.get(1)
                                ?.takeIf { it.isNotBlank() }
                    }

                    line.startsWith("#") -> {
                        // Ignorar comentarios y etiquetas M3U.
                    }

                    else -> {

                        val channelUrl = line
                            .trim()
                            .removeSurrounding("\"")
                            .trim()

                        if (isValidHttpUrl(channelUrl)) {

                            val channelName = pendingName
                                ?: Uri.decode(
                                    channelUrl.substringAfterLast("/")
                                        .substringBefore("?")
                                ).takeIf { it.isNotBlank() }
                                ?: "Canal sin nombre"

                            channels.add(
                                ChannelEntity(
                                    id = stableId(
                                        channelUrl,
                                        channelName
                                    ),
                                    name = channelName,
                                    url = channelUrl,
                                    groupName = pendingGroup,
                                    tvgId = pendingTvgId,
                                    logo = pendingLogo
                                )
                            )
                        }

                        // Limpiar datos del canal anterior.
                        pendingName = null
                        pendingGroup = "General"
                        pendingTvgId = null
                        pendingLogo = null
                    }
                }
            }

        return channels.distinctBy { it.id }
    }

    private fun isValidHttpUrl(value: String): Boolean {
        return try {
            val uri = Uri.parse(value)

            val scheme = uri.scheme?.lowercase()

            (scheme == "http" || scheme == "https") &&
                !uri.host.isNullOrBlank()

        } catch (e: Exception) {
            false
        }
    }

    private fun stableId(
        url: String,
        name: String
    ): String {

        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("$url|$name".toByteArray(Charsets.UTF_8))

        return bytes.joinToString("") {
            "%02x".format(it)
        }.take(16)
    }
}
