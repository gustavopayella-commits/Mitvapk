package com.tuusuario.iptv.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "servers",
    indices = [
        Index(value = ["url"], unique = false)
    ]
)
data class ServerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val url: String,
    val format: String = FORMAT_AUTO,
    val enabled: Boolean = true,
    val lastSyncEpochMs: Long? = null
) {
    companion object {
        const val FORMAT_AUTO = "AUTO"
        const val FORMAT_M3U = "M3U"
        const val FORMAT_JSON = "JSON"
    }
}
