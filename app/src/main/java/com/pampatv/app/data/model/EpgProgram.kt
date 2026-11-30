package com.pampatv.app.data.model

data class EpgProgram(
    val channelId: String,
    val title: String,
    val start: String,
    val stop: String,
    val description: String = ""
)