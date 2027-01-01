package com.cyberbits.defcon.pipeline

import com.cyberbits.defcon.model.FeedSource
import com.cyberbits.defcon.model.RawArticle
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.SAXParserFactory

object FeedParser {

    private val json = Json { ignoreUnknownKeys = true }

    private val rssFormat: SimpleDateFormat by lazy {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = true
        }
    }

    fun parseXml(source: FeedSource, body: String): List<RawArticle> {
        val handler = FeedHandler(source)
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            enableIfSupported(DISALLOW_DOCTYPE_DECL)
            enableIfSupported(FEATURE_SECURE_PROCESSING)
        }
        val parser = factory.newSAXParser()
        parser.parse(InputSource(StringReader(body)), handler)
        return handler.articles
    }

    fun parseWordPressJson(source: FeedSource, body: String): List<RawArticle> {
        val posts = json.decodeFromString<List<WpPost>>(body)
        return posts.mapNotNull { post ->
            val date = parseIso8601(post.dateGmt + "Z") ?: return@mapNotNull null
            RawArticle(
                guid = post.id.toString(),
                title = post.title.rendered.htmlStripped(),
                summary = post.excerpt.rendered.htmlStripped(),
                url = post.link,
                source = source,
                publishedAt = date,
                categories = post.categories.map { it.toString() },
            )
        }
    }

    internal fun parseRfc822(s: String): Long? = try {
        if (s.isEmpty()) null else rssFormat.parse(s)?.time
    } catch (_: Throwable) {
        null
    }

    internal fun parseIso8601(s: String): Long? {
        if (s.isEmpty()) return null
        return try {
            OffsetDateTime.parse(s, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    @Serializable
    private data class WpPost(
        val id: Int,
        val link: String,
        @SerialName("date_gmt") val dateGmt: String,
        val title: WpRendered,
        val excerpt: WpRendered,
        val categories: List<Int> = emptyList(),
    )

    @Serializable
    private data class WpRendered(val rendered: String)

    private class FeedHandler(private val source: FeedSource) : DefaultHandler() {
        val articles = mutableListOf<RawArticle>()

        // Feeds must never reference external entities: resolving to an empty source
        // keeps a crafted feed from reading local files or probing the network (XXE).
        override fun resolveEntity(publicId: String?, systemId: String?): InputSource =
            InputSource(StringReader(""))

        private var isAtom = false
        private var inItem = false

        // SAX reports one text node in several characters() calls (at entities and buffer
        // boundaries), so text is accumulated raw per element and trimmed only once it ends.
        private val text = StringBuilder()

        private var title = ""
        private var link = ""
        private var guid = ""
        private var summary = ""
        private var publishedDate = ""
        private val categories = mutableListOf<String>()
        private var pendingAtomLink = ""

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
            val name = qName.lowercase(Locale.ENGLISH)
            text.setLength(0)
            when {
                name == "feed" -> isAtom = true
                name == "item" || name == "entry" -> {
                    inItem = true
                    title = ""; link = ""; guid = ""; summary = ""; publishedDate = ""
                    categories.clear()
                    pendingAtomLink = ""
                }
                inItem && isAtom && name == "link" -> {
                    val href = attributes.getValue("href")
                    if (!href.isNullOrEmpty()) pendingAtomLink = href
                }
                inItem && name == "category" -> {
                    val term = attributes.getValue("term")
                    if (!term.isNullOrEmpty()) categories.add(term)
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inItem) text.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            val name = qName.lowercase(Locale.ENGLISH)
            if (inItem) {
                when (name) {
                    "item", "entry" -> finishItem()
                    "title" -> title = text.trim()
                    "link" -> if (!isAtom) link = text.trim()
                    "guid", "id" -> guid = text.trim()
                    "description", "summary", "content:encoded", "content" -> summary = text.trim()
                    "pubdate", "published", "updated" -> if (publishedDate.isEmpty()) publishedDate = text.trim()
                    "category" -> {
                        val term = text.trim()
                        if (term.isNotEmpty()) categories.add(term)
                    }
                }
            }
            text.setLength(0)
        }

        private fun finishItem() {
            val url = if (isAtom && link.isEmpty()) pendingAtomLink else link
            val id = guid.ifEmpty { url }
            val publishedAt = if (isAtom) parseIso8601(publishedDate) else parseRfc822(publishedDate)
            if (title.isNotEmpty() && url.isNotEmpty() && id.isNotEmpty() && publishedAt != null) {
                articles.add(
                    RawArticle(
                        guid = id,
                        title = title.htmlStripped(),
                        summary = summary.htmlStripped(),
                        url = url,
                        source = source,
                        publishedAt = publishedAt,
                        categories = categories.toList(),
                    )
                )
            }
            inItem = false
        }

        private fun StringBuilder.trim() = toString().trim()
    }
}

private const val DISALLOW_DOCTYPE_DECL = "http://apache.org/xml/features/disallow-doctype-decl"
private const val FEATURE_SECURE_PROCESSING = "http://javax.xml.XMLConstants/feature/secure-processing"

/**
 * Feeds never carry a DTD, so refusing DOCTYPE blocks external entities and entity-expansion
 * bombs outright. Best effort: Android's Expat parser does not know these Xerces features,
 * which is why [FeedHandler.resolveEntity] stays as the second line of defence.
 */
private fun SAXParserFactory.enableIfSupported(feature: String) {
    try {
        setFeature(feature, true)
    } catch (_: Exception) {
        // Not supported by this platform's parser.
    }
}

private val HTML_TAG = Regex("<[^>]+>")

private fun String.htmlStripped(): String =
    replace(HTML_TAG, "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .trim()
