package com.dekidea.cyon

import com.dekidea.cyon.domain.TuneUrlMoment
import com.dekidea.cyon.tuneurl.MomentAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MomentActionsTest {

    private fun moment(type: String, info: String) = TuneUrlMoment(1, "n", "d", type, info, 90, 0f)

    @Test fun pages() {
        assertEquals(MomentAction.OpenPage("Tap to Get Coupon", "https://a.b/c"), MomentAction.of(moment("coupon", " https://a.b/c ")))
        assertEquals(MomentAction.OpenPage("Tap to Vote", null), MomentAction.of(moment("poll", "javascript:alert(1)")))
        assertEquals(MomentAction.SaveMoment(null), MomentAction.of(moment("save_page", "")))
    }

    @Test fun contacts() {
        assertEquals(MomentAction.Call("tel:+15551234"), MomentAction.of(moment("phone", "+1 (555) 1234")))
        assertEquals(MomentAction.Message(null), MomentAction.of(moment("sms", "call us")))
    }

    @Test fun cyoaDefault() {
        assertEquals("https://x/a.mp3", MomentAction.defaultCyoaUrl(moment("cyoa", " https://x/a.mp3")))
        assertNull(MomentAction.defaultCyoaUrl(moment("cyoa", "A")))
    }
}
