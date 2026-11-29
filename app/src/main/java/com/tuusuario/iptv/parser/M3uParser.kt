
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
                        "Mozilla/5.0 (Linux; Android 13) NovaIPTV/1.0"
                    )
                    setRequestProperty(
                        "Accept",
                        "application/x-mpegURL, audio/x-mpegurl, text/plain, */*"
                    )
                    setRequestProperty("Accept-Encoding", "identity")
                }

            try {
                val code = connection.responseCode

                if (code !in 200..299) {
                    throw IllegalStateException("El servidor respondió HTTP $code")
                }

                val rawText = connection.inputStream
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }

                parseContent(rawText, cleanUrl)

            } finally {
                connection.disconnect()
            }
        }

    fun parseContent(
        content: String,
        baseUrl: String? = null
    ): List<ChannelEntity> {

        val channels = mutableListOf<ChannelEntity>()

        var pendingName: String? = null
        var pendingGroup = "General"
        var pendingTvgId: String? = null
        var pendingLogo: String? = null

        val nameRegex = Regex(
            """tvg-name\s*=\s*"([^"]*)"""",
            RegexOption.IGNORE_CASE
        )
        val groupRegex = Regex(
            """group-title\s*=\s*"([^"]*)"""",
            RegexOption.IGNORE_CASE
        )
        val idRegex = Regex(
            """tvg-id\s*=\s*"([^"]*)"""",
            RegexOption.IGNORE_CASE
        )
        val logoRegex = Regex(
            """tvg-logo\s*=\s*"([^"]*)"""",
            RegexOption.IGNORE_CASE
        )

        content.removePrefix("\uFEFF")
            .lineSequence()
            .map { it.trim().removePrefix("\uFEFF").trim() }
            .filter { it.isNotBlank() }
            .forEach { line ->

                when {
                    line.startsWith("#EXTINF:", true) -> {

                        val commaIndex = findExtInfComma(line)
                        val attributes = if (commaIndex >= 0) {
                            line.substring(0, commaIndex)
                        } else {
                            line
                        }

                        val displayName = if (commaIndex >= 0) {
                            line.substring(commaIndex + 1).trim()
                        } else {
                            ""
                        }

                        pendingName = displayName
                            .takeIf { it.isNotBlank() }
                            ?: nameRegex.find(attributes)
                                ?.groupValues?.get(1)
                                ?.takeIf { it.isNotBlank() }
                            ?: "Canal sin nombre"

                        pendingGroup = groupRegex.find(attributes)
                            ?.groupValues?.get(1)
                            ?.takeIf { it.isNotBlank() }
                            ?: "General"

                        pendingTvgId = idRegex.find(attributes)
                            ?.groupValues?.get(1)
                            ?.takeIf { it.isNotBlank() }

                        pendingLogo = logoRegex.find(attributes)
                            ?.groupValues?.get(1)
                            ?.takeIf { it.isNotBlank() }
                    }

                    line.startsWith("#EXTGRP:", true) -> {
                        pendingGroup = line.substringAfter(":")
                            .trim()
                            .ifBlank { "General" }
                    }

                    line.startsWith("#") -> {
                        // Ignorar etiquetas y comentarios M3U.
                    }

                    else -> {
                        val channelUrl = normalizeStreamUrl(line, baseUrl)

                        if (isValidHttpUrl(channelUrl)) {
                            val channelName = pendingName
                                ?: Uri.decode(
                                    channelUrl.substringAfterLast("/")
                                        .substringBefore("?")
                                ).takeIf { it.isNotBlank() }
                                ?: "Canal sin nombre"

                            channels.add(
                                ChannelEntity(
                                    id = stableId(channelUrl, channelName),
                                    name = channelName,
                                    url = channelUrl,
                                    groupName = pendingGroup,
                                    tvgId = pendingTvgId,
                                    logo = pendingLogo
                                )
                            )
                        }

                        pendingName = null
                        pendingGroup = "General"
                        pendingTvgId = null
                        pendingLogo = null
                    }
                }
            }

        return channels.distinctBy { it.id }
    }

    private fun findExtInfComma(line: String): Int {
        var insideQuotes = false

        line.forEachIndexed { index, character ->
            if (character == '"') {
                insideQuotes = !insideQuotes
            } else if (character == ',' && !insideQuotes) {
                return index
            }
        }

        return -1
    }

    private fun normalizeStreamUrl(
        raw: String,
        baseUrl: String?
    ): String {

        val value = raw.trim()
            .removeSurrounding("\"")
            .trim()

        if (value.isBlank()) return ""

        val normalized = when {
            value.startsWith("//") -> "https:$value"

            value.startsWith("http://", true) ||
                value.startsWith("https://", true) -> value

            value.contains("://") -> return ""

            value.startsWith("www.", true) -> "https://$value"

            value.matches(
                Regex("""(?i)^[a-z0-9.-]+(?::\d+)?(?:/.*)?$""")
            ) && value.contains(".") -> "http://$value"

            !baseUrl.isNullOrBlank() -> {
                try {
                    URL(URL(baseUrl), value).toString()
                } catch (_: Exception) {
                    return ""
                }
            }

            else -> return ""
        }

        return normalized
    }

    private fun isValidHttpUrl(value: String): Boolean {
        return try {
            val uri = Uri.parse(value.trim())
            val scheme = uri.scheme?.lowercase()

            (scheme == "http" || scheme == "https") &&
                !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    private fun stableId(url: String, name: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("$url|$name".toByteArray(Charsets.UTF_8))

        return bytes.joinToString("") {
            "%02x".format(it)
        }.take(16)
    }
}
