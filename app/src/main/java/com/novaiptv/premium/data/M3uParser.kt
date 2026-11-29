package com.novaiptv.premium.data

object M3uParser {
    fun parse(text: String): List<Channel> {
        val result = mutableListOf<Channel>()
        var name = ""
        var group = "General"
        var logo = ""
        var tvgId = ""
        text.lineSequence().forEach { raw ->
            val line = raw.trim().removePrefix("\uFEFF")
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    name = line.substringAfterLast(',', "").trim().ifBlank { "Canal ${result.size + 1}" }
                    group = attribute(line, "group-title").ifBlank { "General" }
                    logo = attribute(line, "tvg-logo")
                    tvgId = attribute(line, "tvg-id")
                }
                line.isNotBlank() && !line.startsWith("#") &&
                    (line.startsWith("http://", true) || line.startsWith("https://", true)) -> {
                    result += Channel(name.ifBlank { "Canal ${result.size + 1}" }, line, group, logo, tvgId)
                    name = ""; group = "General"; logo = ""; tvgId = ""
                }
            }
        }
        return result
    }

    private fun attribute(line: String, key: String): String {
        val regex = Regex("""${Regex.escape(key)}\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
        return regex.find(line)?.groupValues?.getOrNull(1).orEmpty()
    }
}