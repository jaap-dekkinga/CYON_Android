package com.dekidea.cyon.tuneurl

import com.dekidea.cyon.domain.TuneUrlMoment

/** What a TuneURL moment sheet shows and does (iOS `InterestViewController`). */
sealed interface MomentAction {
    val label: String

    /** coupon / open_page / poll: hosted web pages, previewed in the sheet and opened on tap. */
    data class OpenPage(override val label: String, val url: String?) : MomentAction
    data class Call(val uri: String?) : MomentAction { override val label = "Tap to Call Now" }
    data class Message(val uri: String?) : MomentAction { override val label = "Tap to Message Now" }

    /** save_page: bookmark this moment of the episode (preview the page if there is one). */
    data class SaveMoment(val previewUrl: String?) : MomentAction { override val label = "Tap to Bookmark This Moment" }
    data object None : MomentAction { override val label = "" }

    companion object {
        fun of(moment: TuneUrlMoment): MomentAction = when (moment.type) {
            "coupon" -> OpenPage("Tap to Get Coupon", webUrl(moment.info))
            "poll" -> OpenPage("Tap to Vote", webUrl(moment.info))
            "open_page" -> OpenPage("Tap to Open", webUrl(moment.info))
            "phone" -> Call(contactUri("tel", moment.info))
            "sms" -> Message(contactUri("smsto", moment.info))
            "save_page" -> SaveMoment(webUrl(moment.info))
            else -> None
        }

        /** The info as an http(s) URL, or null when it is not one. */
        fun webUrl(info: String): String? {
            val s = info.trim()
            val scheme = s.substringBefore(':', "").lowercase()
            return if ((scheme == "http" || scheme == "https") && s.length > scheme.length + 3) s else null
        }

        /** tel: / smsto: URI for the phone number in the info, or null when there are no digits. */
        fun contactUri(scheme: String, info: String): String? {
            val number = info.filter { it.isDigit() || it == '+' }
            return if (number.any { it.isDigit() }) "$scheme:$number" else null
        }

        /** The CYOA trigger's own default branch (its info, when it is an https URL). */
        fun defaultCyoaUrl(moment: TuneUrlMoment): String? =
            moment.info.trim().takeIf { it.lowercase().startsWith("https://") }
    }
}
