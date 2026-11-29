package com.tuusuario.iptv.data

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RemoteDiagnostic(
    val httpCode: Int,
    val contentType: String,
    val bodyPreview: String,
    val channels: List<ChannelEntity>,
    val message: String
)

object RemoteSource {

    fun fetch(
        url: String,
        forcedFormat: String = "AUTO"
    ): RemoteDiagnostic {

        val cleanUrl = url.trim()

        if (!isValidPlaylistUrl(cleanUrl)) {
            return diagnostic(
                message = "La dirección de la lista no es válida"
            )
        }

        var connection: HttpURLConnection? = null

        try {
            connection =
                (URL(cleanUrl).openConnection() as HttpURLConnection).apply {

                    connectTimeout = 20000
                    readTimeout = 30000
                    requestMethod = "GET"
                    instanceFollowRedirects = true

                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 15) NovaIPTV/1.0"
                    )

                    setRequestProperty(
                        "Accept",
                        "application/json, application/x-mpegURL, audio/x-mpegurl, text/plain, */*"
                    )

                    setRequestProperty("Accept-Encoding", "identity")
                }

            val code = connection.responseCode
            val type = connection.contentType ?: "desconocido"

            val stream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val body = stream
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
                .removePrefix("\uFEFF")
                .trim()

            if (code !in 200..299) {
                return RemoteDiagnostic(
                    httpCode = code,
                    contentType = type,
                    bodyPreview = body.take(1200),
                    channels = emptyList(),
                    message = "Error HTTP $code al descargar la lista"
                )
            }

            if (body.isBlank()) {
                return RemoteDiagnostic(
                    httpCode = code,
                    contentType = type,
                    bodyPreview = "",
                    channels = emptyList(),
                    message = "El servidor devolvió una lista vacía"
                )
            }

            val format = forcedFormat.uppercase().trim()

            val isJson = format == "JSON" ||
                (
                    format == "AUTO" &&
                    (
                        type.contains("json", true) ||
                        body.startsWith("[") ||
                        body.startsWith("{")
                    )
                )

            val importedChannels = if (isJson) {
                parseJson(body)
            } else {
                parseM3u(body, cleanUrl)
            }

            val channels = importedChannels.distinctBy { it.id }

            val message = when {
                channels.isNotEmpty() ->
                    "HTTP $code · ${channels.size} canales detectados"

                isJson ->
                    "La respuesta es JSON, pero no contiene canales válidos"

                !body.contains("#EXTINF", true) ->
                    "La respuesta no parece una lista M3U válida"

                else ->
                    "Se encontró la lista, pero no contiene direcciones de canales válidas"
            }

            return RemoteDiagnostic(
                httpCode = code,
                contentType = type,
                bodyPreview = body.take(1200),
                channels = channels,
                message = message
            )

        } catch (e: Exception) {

            return RemoteDiagnostic(
                httpCode = -1,
                contentType = "",
                bodyPreview = "",
                channels = emptyList(),
                message = "Error al procesar la lista: ${
                    e.message ?: "error desconocido"
                }"
            )

        } finally {
            connection?.disconnect()
        }
    }

    // =====================================================
    // IMPORTAR M3U DESDE TEXTO O ARCHIVO
    // =====================================================

    fun parseText(
        raw: String,
        baseUrl: String = ""
    ): RemoteDiagnostic {

        val body = raw
            .removePrefix("\uFEFF")
            .trim()

        if (body.isBlank()) {
            return diagnostic(
                "El contenido de la lista está vacío"
            )
        }

        if (!body.contains("#EXTINF", ignoreCase = true)) {
            return diagnostic(
                "El texto no contiene una lista M3U válida"
            )
        }

        val channels = parseM3u(
            body,
            baseUrl
        ).distinctBy { it.id }

        return RemoteDiagnostic(
            httpCode = 200,
            contentType = "text/plain",
            bodyPreview = body.take(1200),
            channels = channels,
            message = if (channels.isEmpty()) {
                "No se encontraron canales válidos"
            } else {
                "${channels.size} canales detectados"
            }
        )
    }

    // =====================================================
    // PARSER M3U PROPIO
    // =====================================================

    private fun parseM3u(
        raw: String,
        playlistUrl: String
    ): List<ChannelEntity> {

        val result = mutableListOf<ChannelEntity>()

        var channelName = ""
        var channelGroup = "General"
        var channelLogo: String? = null

        val lines = raw
            .removePrefix("\uFEFF")
            .lines()

        for (lineRaw in lines) {

            val line = lineRaw.trim()

            if (line.isBlank()) continue

            if (line.startsWith("#EXTINF", true)) {

                val comma = line.indexOf(',')

                channelName = if (comma >= 0) {
                    line.substring(comma + 1).trim()
                } else {
                    ""
                }

                channelGroup = extractAttribute(
                    line,
                    "group-title"
                ) ?: "General"

                channelLogo = extractAttribute(
                    line,
                    "tvg-logo"
                )

                continue
            }

            if (line.startsWith("#EXTGRP:", true)) {
                channelGroup = line.substringAfter(":").trim()
                continue
            }

            if (line.startsWith("#")) continue

            val stream = normalizeStreamUrl(
                line,
                playlistUrl
            )

            if (!isValidStreamUrl(stream)) {
                continue
            }

            val finalName = channelName.ifBlank {
                Uri.parse(stream).lastPathSegment
                    ?.substringBeforeLast(".")
                    ?.ifBlank { "Canal sin nombre" }
                    ?: "Canal sin nombre"
            }

            result.add(
                ChannelEntity(
                    id = "m3u-${stream.hashCode()}",
                    name = finalName,
                    url = stream,
                    groupName = channelGroup.ifBlank { "General" },
                    logo = channelLogo
                )
            )

            channelName = ""
            channelGroup = "General"
            channelLogo = null
        }

        return result
    }

    // =====================================================
    // EXTRAER ATRIBUTOS M3U
    // =====================================================

    private fun extractAttribute(
        line: String,
        attribute: String
    ): String? {

        val regex = Regex(
            """(?:^|\s)$attribute\s*=\s*(?:"([^"]*)"|'([^']*)'|([^,\s]*))""",
            RegexOption.IGNORE_CASE
        )

        val match = regex.find(line) ?: return null

        return (
            match.groupValues.getOrNull(1).orEmpty()
                .ifBlank { match.groupValues.getOrNull(2).orEmpty() }
                .ifBlank { match.groupValues.getOrNull(3).orEmpty() }
            ).trim().takeIf { it.isNotBlank() }
    }

    // =====================================================
    // JSON
    // =====================================================

    private fun parseJson(raw: String): List<ChannelEntity> {

        val root = raw.trim()

        val array = when {

            root.startsWith("[") ->
                JSONArray(root)

            root.startsWith("{") -> {

                val obj = JSONObject(root)

                when {
                    obj.optJSONArray("channels") != null ->
                        obj.getJSONArray("channels")

                    obj.optJSONArray("data") != null ->
                        obj.getJSONArray("data")

                    obj.optJSONArray("results") != null ->
                        obj.getJSONArray("results")

                    else -> JSONArray()
                }
            }

            else -> JSONArray()
        }

        val result = mutableListOf<ChannelEntity>()

        for (i in 0 until array.length()) {

            val item = array.optJSONObject(i) ?: continue

            val name = item.optString("name")
                .ifBlank { item.optString("title") }
                .ifBlank { item.optString("channel") }
                .trim()

            val rawStream = item.optString("streamUrl")
                .ifBlank { item.optString("stream_url") }
                .ifBlank { item.optString("url") }
                .ifBlank { item.optString("link") }
                .trim()

            val stream = normalizeStreamUrl(rawStream, "")

            if (name.isBlank() || !isValidStreamUrl(stream)) {
                continue
            }

            val group = item.optString("group")
                .ifBlank { item.optString("category") }
                .ifBlank { "General" }

            val logo = item.optString("logo")
                .ifBlank { item.optString("image") }
                .takeIf { it.isNotBlank() }

            val id = item.optString("id")
                .ifBlank { "json-$i-${stream.hashCode()}" }

            result.add(
                ChannelEntity(
                    id = id,
                    name = name,
                    url = stream,
                    groupName = group,
                    logo = logo
                )
            )
        }

        return result
    }

    // =====================================================
    // NORMALIZAR DIRECCIONES
    // =====================================================

    private fun normalizeStreamUrl(
        raw: String,
        baseUrl: String
    ): String {

        val value = raw.trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")

        if (value.isBlank()) return ""

        return try {

            when {

                value.startsWith("http://", true) ||
                value.startsWith("https://", true) -> value

                value.startsWith("//") -> {
                    val scheme = Uri.parse(baseUrl).scheme ?: "http"
                    "$scheme:$value"
                }

                value.startsWith("/") && baseUrl.isNotBlank() -> {
                    val base = Uri.parse(baseUrl)
                    "${base.scheme}://${base.encodedAuthority}$value"
                }

                value.contains("://") -> ""

                baseUrl.isNotBlank() &&
                    (value.contains("/") || value.contains(".")) -> {
                    URL(URL(baseUrl), value).toString()
                }

                else -> ""
            }

        } catch (_: Exception) {
            ""
        }
    }

    // =====================================================
    // VALIDAR LISTAS
    // =====================================================

    private fun isValidPlaylistUrl(value: String): Boolean {
        return isValidHttpUrl(value)
    }

    // =====================================================
    // VALIDAR TRANSMISIONES
    // =====================================================

    private fun isValidStreamUrl(value: String): Boolean {
        return isValidHttpUrl(value)
    }

    private fun isValidHttpUrl(value: String): Boolean {

        return try {

            val uri = Uri.parse(value.trim())

            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()

            if (scheme != "http" && scheme != "https") {
                return false
            }

            if (host.isNullOrBlank()) {
                return false
            }

            val validHost = when {

                host == "localhost" -> true

                host.matches(
                    Regex("""\d{1,3}(\.\d{1,3}){3}""")
                ) -> {
                    host.split(".").all {
                        it.toIntOrNull() in 0..255
                    }
                }

                host.contains(":") -> true

                else -> {
                    host.contains(".") &&
                        !host.startsWith(".") &&
                        !host.endsWith(".") &&
                        host.matches(
                            Regex("""[a-z0-9.-]+""")
                        )
                }
            }

            validHost

        } catch (_: Exception) {
            false
        }
    }

    private fun diagnostic(
        message: String
    ): RemoteDiagnostic {

        return RemoteDiagnostic(
            httpCode = 0,
            contentType = "",
            bodyPreview = "",
            channels = emptyList(),
            message = message
        )
    }
}
