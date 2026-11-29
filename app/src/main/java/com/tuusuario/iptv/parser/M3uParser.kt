package com.tuusuario.iptv.parser

import android.net.Uri
import com.tuusuario.iptv.data.ChannelEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

object M3uParser {

    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15) NovaIPTV/1.0"

    private val HOST_WITH_PORT_REGEX = Regex("""(?i)^[a-z0-9.-]+:\d+(?:/.*)?$""")
    private val BARE_DOMAIN_REGEX = Regex("""(?i)^[a-z0-9.-]+\.[a-z]{2,}(?:/.*)?$""")

    private fun attrRegex(attribute: String): Regex = Regex(
        """(?:^|\s)${Regex.escape(attribute)}\s*=\s*(?:"([^"]*)"|'([^']*)'|([^,\s]*))""",
        RegexOption.IGNORE_CASE
    )

    private val nameAttrRegex = attrRegex("tvg-name")
    private val groupAttrRegex = attrRegex("group-title")
    private val idAttrRegex = attrRegex("tvg-id")
    private val logoAttrRegex = attrRegex("tvg-logo")

    suspend fun fromUrl(m3uUrl: String): List<ChannelEntity> =
        withContext(Dispatchers.IO) {
            val cleanUrl = m3uUrl.trim()

            require(isValidHttpUrl(cleanUrl)) {
                "La dirección de la lista debe comenzar con http:// o https://"
            }

            val connection = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", DEFAULT_USER_AGENT)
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

        fun resetPending() {
            pendingName = null
            pendingGroup = "General"
            pendingTvgId = null
            pendingLogo = null
        }

        content.removePrefix("\uFEFF")
            .lineSequence()
            .map { it.trim().removePrefix("\uFEFF").trim() }
            .filter { it.isNotBlank() }
            .forEach { line ->
                when {
                    line.startsWith("#EXTINF:", ignoreCase = true) -> {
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

                        pendingName = displayName.takeIf { it.isNotBlank() }
                            ?: extractAttr(attributes, nameAttrRegex)
                            ?: "Canal sin nombre"

                        pendingGroup = extractAttr(attributes, groupAttrRegex)
                            ?: "General"

                        pendingTvgId = extractAttr(attributes, idAttrRegex)
                        pendingLogo = extractAttr(attributes, logoAttrRegex)
                    }

                    line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                        pendingGroup = line.substringAfter(":")
                            .trim()
                            .ifBlank { "General" }
                    }

                    line.startsWith("#") -> {
                        // Ignorar etiquetas y comentarios M3U sin alterar atributos pendientes
                    }

                    else -> {
                        val channelUrl = normalizeStreamUrl(line, baseUrl)
                        if (isValidHttpUrl(channelUrl)) {
                            val channelName = pendingName
                                ?: Uri.decode(
                                    channelUrl.substringAfterLast("/")
                                        .substringBefore("?")
                                ).substringBeforeLast(".")
                                    .takeIf { it.isNotBlank() }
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
                        resetPending()
                    }
                }
            }

        return channels.distinctBy { it.id }
    }

    private fun extractAttr(source: String, regex: Regex): String? {
        val match = regex.find(source) ?: return null
        return (
            match.groupValues.getOrNull(1).orEmpty()
                .ifBlank { match.groupValues.getOrNull(2).orEmpty() }
                .ifBlank { match.groupValues.getOrNull(3).orEmpty() }
            ).trim().takeIf { it.isNotBlank() }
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
            .removeSurrounding("'")
            .trim()

        if (value.isBlank()) return ""

        return when {
            value.startsWith("http://", ignoreCase = true) ||
                value.startsWith("https://", ignoreCase = true) -> value

            value.startsWith("//") -> {
                val baseScheme = baseUrl
                    ?.let { runCatching { Uri.parse(it).scheme }.getOrNull() }
                    ?.lowercase(Locale.ROOT)
                val scheme = if (baseScheme == "http" || baseScheme == "https") {
                    baseScheme
                } else {
                    "http"
                }
                "$scheme:$value"
            }

            value.contains("://") -> ""

            !baseUrl.isNullOrBlank() && (value.startsWith("/") || value.startsWith(".")) -> {
                try {
                    URL(URL(baseUrl), value).toString()
                } catch (_: Exception) {
                    ""
                }
            }

            value.startsWith("www.", ignoreCase = true) ||
                HOST_WITH_PORT_REGEX.matches(value) ||
                BARE_DOMAIN_REGEX.matches(value) -> "http://$value"

            !baseUrl.isNullOrBlank() -> {
                try {
                    URL(URL(baseUrl), value).toString()
                } catch (_: Exception) {
                    ""
                }
            }

            else -> ""
        }
    }

    private fun isValidHttpUrl(value: String): Boolean {
        return try {
            val uri = Uri.parse(value.trim())
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    private fun stableId(url: String, name: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("$url|$name".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(16)
    }
}