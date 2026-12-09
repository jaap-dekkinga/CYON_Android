package com.dekidea.cyon.domain

/**
 * Domain model. Ported 1:1 from the iOS app's `Data Model/` structs so stored
 * libraries and analytics stay comparable across platforms.
 *
 * Equality rules match iOS on purpose: a [Podcast] is identified by feed URL,
 * author and title; an [Episode] by its enclosure URL.
 */
data class Podcast(
    val author: String = "",
    val description: String = "",
    val feedUrl: String = "",
    val title: String = "",
    val artwork: String = "",
    val largeArtwork: String = "",
    val trackCount: Int = 0,
) {
    val isValid: Boolean get() = feedUrl.isNotEmpty()

    fun sameAs(other: Podcast): Boolean =
        feedUrl == other.feedUrl && author == other.author && title == other.title
}

data class Episode(
    val date: String = "",
    val description: String = "",
    val artwork: String? = null,
    val author: String? = null,
    val title: String = "",
    val url: String? = null,
) {
    val isValid: Boolean get() = !url.isNullOrEmpty()

    fun sameAs(other: Episode): Boolean = url == other.url
}

data class PlayerItem(
    val episode: Episode,
    val podcast: Podcast,
) {
    val displayAuthor: String
        get() = episode.author?.takeIf { it.isNotEmpty() }
            ?: podcast.author.takeIf { it.isNotEmpty() }
            ?: podcast.title

    /** Episode artwork, falling back to the show artwork. */
    val displayArtwork: String?
        get() = listOf(episode.artwork.orEmpty(), podcast.largeArtwork, podcast.artwork)
            .firstOrNull { it.isNotEmpty() }

    val displayTitle: String get() = episode.title

    val isValid: Boolean get() = podcast.isValid && episode.isValid

    fun sameAs(other: PlayerItem?): Boolean =
        other != null && podcast.sameAs(other.podcast) && episode.sameAs(other.episode)
}

data class Favorite(val podcast: Podcast)

data class Bookmark(
    val episode: Episode,
    val podcast: Podcast,
    /** Seconds into the episode. */
    val time: Double,
) {
    val playerItem: PlayerItem get() = PlayerItem(episode, podcast)
}

data class Download(
    val cacheFileName: String,
    val isUserDownload: Boolean,
    val playerItem: PlayerItem,
)

/**
 * A TuneURL moment found in an episode: the trigger sound was heard at
 * [timeSeconds] and the server identified the audio after it.
 * Mirrors iOS `TuneURL.Match`.
 */
data class TuneUrlMoment(
    val id: Int,
    val name: String,
    val description: String,
    val type: String,
    val info: String,
    val matchPercentage: Int,
    val timeSeconds: Float,
) {
    val isCyoa: Boolean get() = Cyoa.isCyoa(type)
}

/** One branch a listener can pick at a CYOA choice moment. */
data class CyoaOption(
    val tuneUrlId: String,
    /** Button label (the backend's `options` field). */
    val label: String,
    val mp3Url: String,
) {
    /** Episode title used for the chosen branch in the player. */
    val displayTitle: String
        get() {
            val name = mp3Url.substringAfterLast('/').substringBeforeLast('.')
                .replace('_', ' ').replace('-', ' ')
            return if (name.isEmpty()) label else name.split(' ')
                .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        }
}

object Cyoa {
    /** TuneURL match `type` values that mean "show a choice". */
    fun isCyoa(type: String): Boolean = type.equals("cyoa", ignoreCase = true)

    /** Seconds the listener gets to choose before the default branch plays. */
    const val CHOICE_COUNTDOWN_SECONDS = 20
}

/** Listener reactions reported to the podcast analytics endpoint. */
enum class ReportAction(val wire: String) {
    STARTED("started"),
    DISLIKED("dislike"),
    LIKED("liked"),
    LOVED("loved"),
    BOOKMARKED("bookmarked"),
    SHARED("shared"),
}
