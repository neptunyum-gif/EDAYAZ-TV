package com.edayaz.tv

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class XmlTvProgramme(
    val channelId: String,
    val title: String,
    val description: String,
    val startMillis: Long,
    val stopMillis: Long
)

object XmlTvParser {
    fun parse(input: InputStream, maxProgrammes: Int = 100_000): List<XmlTvProgramme> {
        require(maxProgrammes in 1..500_000) { "Geçersiz program sınırı." }
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(input, null)
        val programmes = ArrayList<XmlTvProgramme>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "programme") {
                require(programmes.size < maxProgrammes) { "EPG program sınırı aşıldı." }
                val channelId = parser.getAttributeValue(null, "channel").orEmpty()
                val start = parseXmlTvTime(parser.getAttributeValue(null, "start").orEmpty())
                val stop = parseXmlTvTime(parser.getAttributeValue(null, "stop").orEmpty())
                var title = ""
                var description = ""
                var depth = 1
                while (depth > 0) {
                    when (parser.next()) {
                        XmlPullParser.START_TAG -> {
                            depth++
                            if (depth == 2) {
                                when (parser.name) {
                                    "title" -> title = parser.nextText().trim()
                                    "desc" -> description = parser.nextText().trim()
                                }
                                if (parser.name == "title" || parser.name == "desc") depth--
                            }
                        }
                        XmlPullParser.END_TAG -> depth--
                        XmlPullParser.END_DOCUMENT -> depth = 0
                    }
                }
                if (channelId.isNotBlank() && title.isNotBlank() && start != null && stop != null && stop > start) {
                    programmes += XmlTvProgramme(channelId, title, description, start, stop)
                }
            }
            event = parser.next()
        }
        return programmes
    }

    private fun parseXmlTvTime(value: String): Long? {
        val match = Regex("""^(\d{14})(?:\s*([+-]\d{4}|Z))?$""").matchEntire(value.trim()) ?: return null
        val zone = match.groupValues[2].ifBlank { "+0000" }
        val formatter = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone(when {
                zone == "Z" -> "UTC"
                zone.length == 5 -> "GMT${zone.substring(0, 3)}:${zone.substring(3)}"
                else -> "UTC"
            })
        }
        return runCatching { formatter.parse(match.groupValues[1])?.time }.getOrNull()
    }
}
