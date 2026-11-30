package com.pampatv.app.network

import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object IPTVClient {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    fun getText(url: String, userAgent: String = "PampaTV/1.0", referer: String = ""): String {
        val request = Request.Builder().url(url)
            .header("User-Agent", userAgent.ifBlank { "PampaTV/1.0" })
            .apply { if (referer.isNotBlank()) header("Referer", referer) }
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return response.body?.string() ?: ""
        }
    }
}