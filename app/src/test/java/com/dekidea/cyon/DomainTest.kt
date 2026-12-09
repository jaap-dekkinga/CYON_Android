package com.dekidea.cyon

import com.dekidea.cyon.domain.CyoaOption
import com.dekidea.cyon.domain.Episode
import com.dekidea.cyon.domain.PlayerItem
import com.dekidea.cyon.domain.Podcast
import com.dekidea.cyon.util.formatDuration
import com.dekidea.cyon.util.sanitizeHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {

    @Test fun formatDuration_matchesIos() {
        assertEquals("00:00", 0.0.formatDuration())
        assertEquals("01:05", 65.9.formatDuration())
        assertEquals("01:00:00", 3600.0.formatDuration())
        assertEquals("00:00", Double.NaN.formatDuration())
    }

    @Test fun sanitizeHtml_stripsTags() {
        assertEquals("Hello world", "<p>Hello <b>world</b></p>".sanitizeHtml())
    }

    @Test fun playerItem_artworkAndAuthorFallbacks() {
        val podcast = Podcast(title = "Show", author = "", feedUrl = "f", artwork = "small", largeArtwork = "large")
        val item = PlayerItem(Episode(title = "Ep", url = "u", artwork = ""), podcast)
        assertEquals("large", item.displayArtwork)
        assertEquals("Show", item.displayAuthor)
        assertTrue(item.isValid)
        assertFalse(PlayerItem(Episode(url = ""), podcast).isValid)
    }

    @Test fun equality_followsIosRules() {
        val a = PlayerItem(Episode(title = "A", url = "u"), Podcast(title = "T", author = "X", feedUrl = "f"))
        val b = PlayerItem(Episode(title = "renamed", url = "u"), Podcast(title = "T", author = "X", feedUrl = "f", artwork = "z"))
        assertTrue(a.sameAs(b))
    }

    @Test fun cyoaOption_displayTitle() {
        val option = CyoaOption("525", "A", "https://x/cyoa_v2/02_the-hidden_door.mp3")
        assertEquals("02 The Hidden Door", option.displayTitle)
    }
}
