package com.dekidea.cyon

import com.dekidea.cyon.data.AwsFeed
import com.dekidea.cyon.data.CyoaApiClient
import com.dekidea.cyon.data.ITunesPodcastCatalog
import com.dekidea.cyon.domain.Episode
import com.dekidea.cyon.domain.Podcast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsingTest {

    @Test fun itunes_keepsPodcastsOnly() {
        val json = """{"results":[
            {"kind":"podcast","trackName":"A","artistName":"Me","feedUrl":"https://f","artworkUrl100":"s","artworkUrl600":"l","trackCount":3},
            {"kind":"song","trackName":"B"}]}"""
        val result = ITunesPodcastCatalog.parseSearchResponse(json)
        assertEquals(1, result.size)
        assertEquals(Podcast(author = "Me", title = "A", feedUrl = "https://f", artwork = "s", largeArtwork = "l", trackCount = 3), result[0])
        assertTrue(ITunesPodcastCatalog.parseSearchResponse("not json").isEmpty())
    }

    @Test fun cyoa_acceptsArrayOrDataWrapper_andDropsNonHttps() {
        val rows = """[{"tuneurl_id":525,"options":"A","mp3_url":"https://x/a.mp3"},
                       {"tuneurl_id":"525","options":"","mp3_url":" https://x/b_part.mp3 "},
                       {"tuneurl_id":525,"options":"C","mp3_url":"http://x/c.mp3"}]"""
        val a = CyoaApiClient.parseOptions(rows)
        assertEquals(2, a.size)
        assertEquals("525", a[0].tuneUrlId)
        assertEquals("A", a[0].label)
        assertEquals("b_part", a[1].label)
        assertEquals(a, CyoaApiClient.parseOptions("""{"status":"OK","data":$rows}"""))
        assertTrue(CyoaApiClient.parseOptions("""{"message":"Mp3 does not exist"}""").isEmpty())
    }

    @Test fun awsFeed_mirrorsEnclosureFileName() {
        val feed = AwsFeed.feeds.first()
        val podcast = Podcast(feedUrl = feed.feedUrl)
        assertEquals(feed, AwsFeed.feedFor(podcast))
        assertEquals(
            "https://tuneurl-choose-to-be-curious.s3.us-east-2.amazonaws.com/ep1.mp3",
            feed.urlFor(Episode(url = "https://cdn.example.com/path/ep1.mp3?x=1")),
        )
        assertNull(AwsFeed.feedFor(Podcast(feedUrl = "other")))
    }
}
