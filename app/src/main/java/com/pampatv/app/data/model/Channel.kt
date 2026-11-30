package com.pampatv.app.data.model

data class Channel(
    val id: String,
    val name: String,
    val url: String,
    val logo: String = "",
    val group: String = "General",
    val userAgent: String = "",
    val referer: String = "",
    val isFavorite: Boolean = false
)