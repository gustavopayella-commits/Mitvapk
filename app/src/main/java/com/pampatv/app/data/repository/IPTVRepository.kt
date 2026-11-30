package com.pampatv.app.data.repository

import com.pampatv.app.data.database.ChannelDao
import com.pampatv.app.data.database.ChannelEntity
import com.pampatv.app.data.model.Channel
import com.pampatv.app.network.IPTVClient
import com.pampatv.app.parser.M3UParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class IPTVRepository(private val dao: ChannelDao) {
    suspend fun importM3U(url: String): List<Channel> = withContext(Dispatchers.IO) {
        val parsed = M3UParser.parse(IPTVClient.getText(url))
        dao.clear()
        dao.insertAll(parsed.map { it.toEntity() })
        parsed
    }

    suspend fun importXtream(server: String, username: String, password: String): List<Channel> = withContext(Dispatchers.IO) {
        val base = server.trim().trimEnd('/')
        require(base.startsWith("http://") || base.startsWith("https://")) { "El servidor debe comenzar con http:// o https://" }
        val url = "$base/get.php?username=${username.encodeURL()}&password=${password.encodeURL()}&type=m3u_plus&output=ts"
        val parsed = M3UParser.parse(IPTVClient.getText(url))
        dao.clear()
        dao.insertAll(parsed.map { it.toEntity() })
        parsed
    }

    private fun Channel.toEntity() = ChannelEntity(id, name, url, logo, group, userAgent, referer, isFavorite)
    private fun String.encodeURL() = java.net.URLEncoder.encode(this, "UTF-8")
}