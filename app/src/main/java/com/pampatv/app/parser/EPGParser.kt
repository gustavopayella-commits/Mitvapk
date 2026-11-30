package com.pampatv.app.parser

import android.util.Xml
import com.pampatv.app.data.model.EpgProgram
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

object EPGParser {
    fun parse(xml: String): List<EpgProgram> {
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))
        val programs = mutableListOf<EpgProgram>()
        var event = parser.eventType
        var channel = ""; var title = ""; var start = ""; var stop = ""; var desc = ""
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "programme" -> { channel = parser.getAttributeValue(null, "channel") ?: ""; start = parser.getAttributeValue(null, "start") ?: ""; stop = parser.getAttributeValue(null, "stop") ?: ""; title = ""; desc = "" }
                    "title" -> title = parser.nextText()
                    "desc" -> desc = parser.nextText()
                }
                XmlPullParser.END_TAG -> if (parser.name == "programme" && channel.isNotBlank()) programs += EpgProgram(channel, title, start, stop, desc)
            }
            event = parser.next()
        }
        return programs
    }
}