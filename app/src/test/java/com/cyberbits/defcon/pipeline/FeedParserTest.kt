package com.cyberbits.defcon.pipeline

import com.cyberbits.defcon.model.FeedSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xml.sax.SAXParseException

class FeedParserTest {
    private fun load(name: String): String =
        javaClass.classLoader!!.getResource("fixtures/$name")!!.readText()

    @Test fun parsesRss() {
        val items = FeedParser.parseXml(FeedSource.HACKREAD, load("sample-rss.xml"))
        assertEquals(2, items.size)
        assertEquals("Sample RSS Title 1", items[0].title)
        assertEquals("https://example.com/post-1", items[0].url)
        assertEquals("Summary one with & entity.", items[0].summary)
        assertTrue(items[0].categories.contains("security"))
    }

    @Test fun keepsWhitespaceAroundEntityReferences() {
        // SAX reports the text around an entity in separate callbacks; the spaces must survive.
        val body = """
            <?xml version="1.0"?><rss version="2.0"><channel><item>
            <title>AI &amp; security &#8217;D&#8217;</title><link>https://example.com/x</link><guid>https://example.com/x</guid>
            <pubDate>Tue, 10 Sep 2024 12:00:00 +0000</pubDate><category>AI &amp; security</category>
            </item></channel></rss>
        """.trimIndent()
        val item = FeedParser.parseXml(FeedSource.HACKREAD, body).single()
        assertEquals("AI & security ’D’", item.title)
        assertEquals(listOf("AI & security"), item.categories)
    }

    @Test fun parsesAtom() {
        val items = FeedParser.parseXml(FeedSource.THE_REGISTER, load("sample-atom.xml"))
        assertEquals(2, items.size)
        assertEquals("Sample Atom Title 1", items[0].title)
        assertEquals("https://example.com/atom-1", items[0].url)
        assertTrue(items[0].categories.contains("security"))
    }

    @Test fun parsesWordPressJson() {
        val items = FeedParser.parseWordPressJson(FeedSource.SECURITY_AFFAIRS, load("sample-wp.json"))
        assertEquals(2, items.size)
        assertEquals("WP Title 1 & more", items[0].title)
        assertEquals("101", items[0].guid)
        assertTrue(items[0].summary.contains("WP excerpt one"))
    }

    @Test fun refusesDoctypeAndExternalEntities() {
        // No feed carries a DTD; a DOCTYPE is rejected before any entity can be resolved or expanded.
        val body = """
            <?xml version="1.0"?><!DOCTYPE rss [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <rss version="2.0"><channel><item><title>&xxe;</title><link>https://example.com/x</link>
            <guid>https://example.com/x</guid><pubDate>Tue, 10 Sep 2024 12:00:00 +0000</pubDate></item></channel></rss>
        """.trimIndent()
        val error = runCatching { FeedParser.parseXml(FeedSource.HACKREAD, body) }.exceptionOrNull()
        assertTrue("expected SAXParseException, got $error", error is SAXParseException)
    }
}
