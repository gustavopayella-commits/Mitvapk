package com.pampatv.app.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "channels")
data class ChannelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val logo: String,
    val groupName: String,
    val userAgent: String,
    val referer: String,
    val favorite: Boolean
)