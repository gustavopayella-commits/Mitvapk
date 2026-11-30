package com.pampatv.player
data class Channel(
    val name: String, val url: String, val group: String = "General",
    val logo: String? = null, val userAgent: String? = null, val referer: String? = null
)