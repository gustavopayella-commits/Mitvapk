package com.tuusuario.iptv.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "channels",
    indices = [
        Index(value = ["isFavorite"]),
        Index(value = ["groupName"]),
        Index(value = ["serverId"])
    ]
)
data class ChannelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val groupName: String = "General",
    val tvgId: String? = null,
    val logo: String? = null,
    val isFavorite: Boolean = false,
    val serverId: Long? = null
)

@Entity(tableName = "settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val lastPlaylistUrl: String = "",
    val lastEpgUrl: String = ""
)

data class EpgProgram(
    val channelId: String,
    val title: String,
    val startEpochMs: Long,
    val stopEpochMs: Long
) {
    fun isAiringAt(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        return nowEpochMs in startEpochMs until stopEpochMs
    }
}
