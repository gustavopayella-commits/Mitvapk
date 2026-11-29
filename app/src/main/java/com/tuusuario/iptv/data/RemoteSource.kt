Kotlin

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
            return RemoteDiagnostic(
                httpCode = 0,
                contentType = "",
                bodyPreview = "",
                channels = emptyList(),
                message = "La dirección de la lista no es válida"
            )
        }

        val connection = try {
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
        } catch (e: Exception) {
            return RemoteDiagnostic(
                httpCode = 0,
                contentType = "",
                bodyPreview = "",
                channels = emptyList(),
                message = "No se pudo conectar: ${e.message ?: "error de conexión"}"
            )
        }

        try {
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
                        type.contains("json", ignoreCase = true) ||
                        body.startsWith("[") ||
                        body.startsWith("{")
                    )
                )

            val importedChannels = if (isJson) {
                parseJson(body)
            } else {
                com.tuusuario.iptv.parser.M3uParser
                    .parseContent(body)
                    .filter { isValidStreamUrl(it.url) }
            }

            val channels = importedChannels.distinctBy { it.id }

            val message = when {
                channels.isNotEmpty() ->
                    "HTTP $code · ${channels.size} canales detectados"

                isJson ->
                    "La respuesta es JSON, pero no contiene canales válidos"

                !body.contains("#EXTINF", ignoreCase = true) ->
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
                message = "Error al procesar la lista: ${e.message ?: "error desconocido"}"
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun parseJson(raw: String): List<ChannelEntity> {
        val root = raw.trim()

        val array = when {
            root.startsWith("[") -> JSONArray(root)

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

            val stream = normalizeStreamUrl(rawStream)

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

    private fun normalizeStreamUrl(raw: String): String {
        val value = raw.trim()

        if (value.isBlank()) return ""

        return when {
            value.startsWith("//") -> "http:$value"

            value.startsWith("http://", true) ||
                value.startsWith("https://", true) -> value

            value.contains("://") -> value

            value.contains("/") && (
                value.substringBefore("/").contains(".") ||
                value.substringBefore("/").matches(Regex("""\d{1,3}(\.\d{1,3}){3}(:\d+)?"""))
            ) -> "http://$value"

            else -> value
        }
    }

    private fun isValidPlaylistUrl(value: String): Boolean {
        return try {
            val uri = Uri.parse(value)
            (uri.scheme == "http" || uri.scheme == "https") &&
                !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    private fun isValidStreamUrl(value: String): Boolean {
        return try {
            val uri = Uri.parse(value.trim())

            (uri.scheme == "http" || uri.scheme == "https") &&
                !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }
}
