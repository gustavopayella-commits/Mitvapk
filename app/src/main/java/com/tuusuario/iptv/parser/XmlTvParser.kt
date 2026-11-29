package com.tuusuario.iptv.parser

import android.util.Xml
import com.tuusuario.iptv.data.EpgProgram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

object XmlTvParser {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 15) NovaIPTV/1.0"

    private val DATE_PATTERNS = listOf(
        "yyyyMMddHHmmss Z",
        "yyyyMMddHHmmssZ",
        "yyyyMMddHHmmss"
    )

    suspend fun fetchCurrentPrograms(epgUrl: String): Map<String, EpgProgram> =
        withContext(Dispatchers.IO) {
            val cleanUrl = epgUrl.trim()
            if (cleanUrl.isBlank()) return@withContext emptyMap()

            val now = System.currentTimeMillis()
            val currentByChannel: MutableMap<String, EpgProgram> = mutableMapOf()
            var connection: HttpURLConnection? = null

            try {
                connection = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/xml, text/xml, application/gzip, */*")
                }

                val code = connection.responseCode
                if (code in 200..299) {
                    val rawStream = connection.inputStream
                    if (rawStream != null) {
                        val stream: InputStream = if (
                            cleanUrl.endsWith(".gz", ignoreCase = true) ||
                            connection.contentEncoding.equals("gzip", ignoreCase = true)
                        ) {
                            GZIPInputStream(rawStream)
                        } else {
                            rawStream
                        }

                        stream.use { input ->
                            parseStream(input, now, currentByChannel)
                        }
                    }
                }
            } catch (_: Exception) {
                currentByChannel.clear()
            } finally {
                connection?.disconnect()
            }

            currentByChannel
        }

    private fun parseStream(
        input: InputStream,
        nowMs: Long,
        output: MutableMap<String, EpgProgram>
    ) {
        val parser = Xml.newPullParser().apply {
            setInput(input, null)
        }

        var event = parser.eventType
        var inProgramme = false
        var inTitle = false
        var channelId = ""
        var startMs = 0L
        var stopMs = 0L
        val titleBuilder = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "programme" -> {
                            inProgramme = true
                            inTitle = false
                            channelId = parser.getAttributeValue(null, "channel")?.trim().orEmpty()
                            startMs = parseXmlTvDate(parser.getAttributeValue(null, "start"))
                            stopMs = parseXmlTvDate(parser.getAttributeValue(null, "stop"))
                            titleBuilder.clear()
                        }

                        "title" -> {
                            if (inProgramme) inTitle = true
                        }
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inProgramme && inTitle) {
                        titleBuilder.append(parser.text.orEmpty())
                    }
                }

                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "title" -> inTitle = false

                        "programme" -> {
                            val title = titleBuilder.toString().trim()
                            val hasValidRange = startMs > 0L && stopMs > startMs
                            val isAiringNow = if (hasValidRange) {
                                nowMs in startMs until stopMs
                            } else {
                                startMs > 0L && nowMs >= startMs
                            }

                            if (inProgramme && channelId.isNotEmpty() && title.isNotEmpty() && isAiringNow) {
                                val existing = output[channelId]
                                if (existing == null || startMs >= existing.startEpochMs) {
                                    output[channelId] = EpgProgram(
                                        channelId = channelId,
                                        title = title,
                                        startEpochMs = startMs,
                                        stopEpochMs = stopMs
                                    )
                                }
                            }
                            inProgramme = false
                            inTitle = false
                        }
                    }
                }
            }
            event = parser.next()
        }
    }

    private fun parseXmlTvDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val clean = raw.trim()

        for (pattern in DATE_PATTERNS) {
            try {
                val formatter = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getDefault()
                }
                val parsed = formatter.parse(clean)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Probar siguiente formato
            }
        }
        return 0L
    }
}