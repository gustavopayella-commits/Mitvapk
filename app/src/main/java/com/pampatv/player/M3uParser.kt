package com.pampatv.player

import java.io.BufferedReader
import java.io.StringReader

object M3uParser {
    fun parse(text: String): List<Channel> {
        val result = mutableListOf<Channel>()
        var name = ""
        var group = "General"
        var logo: String? = null
        var ua: String? = null
        var referer: String? = null
        BufferedReader(StringReader(text)).use { reader ->
            while (true) {
                val line = reader.readLine()?.trim() ?: break
                when {
                    line.startsWith("#EXTINF", true) -> {
                        name = line.substringAfterLast(",").trim().ifBlank { "Canal" }
                        group = Regex("group-title=[\\\"']([^\\\"']*)[\\\"']", RegexOption.IGNORE_CASE)
                            .find(line)?.groupValues?.get(1) ?: "General"
                        logo = Regex("tvg-logo=[\\\"']([^\\\"']*)[\\\"']", RegexOption.IGNORE_CASE)
                            .find(line)?.groupValues?.get(1)
                    }
                    line.startsWith("#EXTVLCOPT:", true) -> {
                        val option = line.substringAfter(":")
                        if (option.startsWith("http-user-agent=", true)) ua = option.substringAfter("=")
                        if (option.startsWith("http-referrer=", true)) referer = option.substringAfter("=")
                    }
                    line.startsWith("http://", true) || line.startsWith("https://", true) -> {
                        result += Channel(name.ifBlank { "Canal ${result.size + 1}" }, line, group, logo, ua, referer)
                        name = ""; group = "General"; logo = null; ua = null; referer = null
                    }
                }
            }
        }
        return result
    }
}