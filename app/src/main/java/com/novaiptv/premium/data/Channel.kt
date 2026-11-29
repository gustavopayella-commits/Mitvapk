package com.novaiptv.premium.data

data class Channel(
    val name: String,
    val url: String,
    val group: String = "General",
    val logo: String = "",
    val tvgId: String = "",
    val favorite: Boolean = false
)

data class XtreamCredentials(
    val server: String,
    val username: String,
    val password: String
)