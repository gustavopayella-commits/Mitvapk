package com.novaiptv.premium.data

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

object XtreamClient {
    fun loadLive(credentials: XtreamCredentials): List<Channel> {
        val base = credentials.server.trim().trimEnd('/')
        require(base.startsWith("http://") || base.startsWith("https://")) { "El servidor debe comenzar con http:// o https://" }
        val endpoint = "$base/player_api.php?username=${enc(credentials.username)}&password=${enc(credentials.password)}&action=get_live_streams"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "NOVA-IPTV-PREMIUM/1.0")
        }
        try {
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val array = JSONArray(body)
            return buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val streamId = item.optString("stream_id")
                    if (streamId.isBlank()) continue
                    val name = item.optString("name", "Canal $streamId")
                    val category = item.optString("category_name", "General")
                    val logo = item.optString("stream_icon")
                    val url = "$base/live/${enc(credentials.username)}/${enc(credentials.password)}/$streamId.ts"
                    add(Channel(name, url, category, logo, item.optString("epg_channel_id")))
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun enc(value: String) = java.net.URLEncoder.encode(value, "UTF-8")
}