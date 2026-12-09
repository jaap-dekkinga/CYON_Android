package com.dekidea.cyon.data

import com.dekidea.cyon.domain.Episode
import com.dekidea.cyon.domain.Podcast

/**
 * Shows whose episodes are mirrored in an S3 bucket (iOS `AWSFeed`). The mirror is
 * tried first; on any failure the cache falls back to the feed's own enclosure URL.
 */
data class AwsFeed(val bucket: String, val feedUrl: String) {

    fun urlFor(episode: Episode): String? {
        val path = episode.url?.substringBefore('?')?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }
            ?: return null
        return "https://$bucket.$BASE_HOST/$path"
    }

    companion object {
        private const val BASE_HOST = "s3.us-east-2.amazonaws.com"

        val feeds = listOf(
            AwsFeed(
                bucket = "tuneurl-choose-to-be-curious",
                feedUrl = "https://feeds.soundcloud.com/users/soundcloud:users:193343495/sounds.rss",
            ),
        )

        fun feedFor(podcast: Podcast): AwsFeed? = feeds.firstOrNull { it.feedUrl == podcast.feedUrl }
    }
}
