package com.pampatv.app.parser

import com.pampatv.app.data.model.Channel
import java.io.BufferedReader
import java.io.StringReader
import java.security.MessageDigest

object M3UParser {
    fun parse(text: String): List<Channel> {
        val result = mutableListOf<Channel>()
        BufferedReader(StringReader(text)).use { reader ->
            var name = "Canal"
            var logo = ""
            var group = "General"
            var userAgent = ""
            var referer = ""
            var pending = false
            reader.forEachLine { raw ->
                val line = raw.trim()
                when {
                    line.startsWith("#EXTINF", true) -> {
                        name = line.substringAfterLast(',').trim().ifBlank { "Canal" }
                        logo = Regex("tvg-logo=\"([^\"]*)\"").find(line)?.groupValues?.get(1).orEmpty()
                        group = Regex("group-title=\"([^\"]*)\"").find(line)?.groupValues?.get(1).orEmpty().ifBlank { "General" }
                        pending = true
                    }
                    line.startsWith("#EXTVLCOPT:", true) -> {
                        val option = line.substringAfter(':')
                        when {
                            option.startsWith("http-user-agent=") -> userAgent = option.substringAfter('=')
                            option.startsWith("http-referrer=") -> referer = option.substringAfter('=')
                        }
                    }
                    line.startsWith("http://", true) || line.startsWith("https://", true) -> {
                        if (pending || result.isEmpty()) {
                            val id = sha1(line)
                            result += Channel(id, name, line, logo, group, userAgent, referer)
                        }
                        name = "Canal"; logo = ""; group = "General"; userAgent = ""; referer = ""; pending = false
                    }
                }
            }
        }
        return result.distinctBy { it.url }
    }

    private fun sha1(value: String): String = MessageDigest.getInstance("SHA-1").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
}