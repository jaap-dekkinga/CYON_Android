package com.dekidea.cyon.data

import android.util.Xml
import com.dekidea.cyon.domain.Episode
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

/**
 * Minimal RSS 2.0 + iTunes namespace parser: the fields iOS reads through FeedKit
 * (title, description, pubDate, enclosure url, itunes:author, itunes:image href).
 */
object RssFeedParser {

    fun parse(input: InputStream): List<Episode> {
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(input, null)
        }
        val episodes = mutableListOf<Episode>()
        var inItem = false
        var title = ""; var description = ""; var pubDate = ""
        var url: String? = null; var author: String? = null; var image: String? = null

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "item" -> {
                        inItem = true
                        title = ""; description = ""; pubDate = ""; url = null; author = null; image = null
                    }
                    "title" -> if (inItem) title = parser.nextText().trim()
                    "description" -> if (inItem && description.isEmpty()) description = parser.nextText().trim()
                    "pubDate" -> if (inItem) pubDate = parser.nextText().trim()
                    "enclosure" -> if (inItem) url = parser.getAttributeValue(null, "url")
                    "itunes:author" -> if (inItem) author = parser.nextText().trim()
                    "itunes:image" -> if (inItem) image = parser.getAttributeValue(null, "href")
                }
                XmlPullParser.END_TAG -> if (parser.name == "item" && inItem) {
                    inItem = false
                    episodes += Episode(
                        title = title,
                        description = description,
                        date = formatPubDate(pubDate),
                        url = url,
                        author = author,
                        artwork = image.orEmpty(),
                    )
                }
            }
            event = parser.next()
        }
        return episodes
    }

    private val inputFormats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, d MMM yyyy HH:mm:ss Z",
        "dd MMM yyyy HH:mm:ss Z",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
    )

    /** RFC 822 pubDate to the iOS display format "EEEE, MMM d, yyyy". */
    fun formatPubDate(raw: String): String {
        if (raw.isEmpty()) return ""
        for (pattern in inputFormats) {
            val date = runCatching { SimpleDateFormat(pattern, Locale.US).parse(raw) }.getOrNull()
            if (date != null) return SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault()).format(date)
        }
        return raw
    }
}
