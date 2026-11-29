package com.novaiptv.premium.data

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream

data class EpgProgram(val channelId: String, val title: String, val start: String, val stop: String)

object EpgParser {
    fun parse(input: InputStream, maxItems: Int = 10000): List<EpgProgram> {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(input, "UTF-8")
        val output = mutableListOf<EpgProgram>()
        var channel = ""
        var title = ""
        var start = ""
        var stop = ""
        var inTitle = false
        while (parser.eventType != XmlPullParser.END_DOCUMENT && output.size < maxItems) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "programme" -> {
                        channel = parser.getAttributeValue(null, "channel").orEmpty()
                        start = parser.getAttributeValue(null, "start").orEmpty()
                        stop = parser.getAttributeValue(null, "stop").orEmpty()
                        title = ""
                    }
                    "title" -> inTitle = true
                }
                XmlPullParser.TEXT -> if (inTitle) title += parser.text.orEmpty()
                XmlPullParser.END_TAG -> when (parser.name) {
                    "title" -> inTitle = false
                    "programme" -> if (title.isNotBlank()) output += EpgProgram(channel, title.trim(), start, stop)
                }
            }
            parser.next()
        }
        return output
    }
}