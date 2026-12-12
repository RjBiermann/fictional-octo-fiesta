package com.kraptor

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #1716 S2: home/search rows were empty because (a) Cloudflare answers a
 * managed challenge (transport, S1) and (b) the only card grammar was
 * `div.row section:has(a.image)`, which matches nothing on the mobile layout
 * (`div.img-container > a.atfib > img`). Red→green at a pure Parse seam:
 * `ListingParse.cards()` anchors on an `img` inside an `/hdporn/` anchor, with
 * the desktop/mobile containers only as fallbacks.
 *
 * Fixtures: real captures from the 2026-12-12 runner egress (the site served
 * 200 again this run — desktop `hqporner.com/top/1`, mobile `m.hqporner.com/top/1`),
 * plus S1's `challenge-403.html` and a hand-written malformed fragment.
 */
class ListingParseTest {

    private fun doc(name: String): Document = Jsoup.parse(
        javaClass.classLoader!!.getResource("issue1716/$name")!!.readText()
    )

    @Test fun `desktop listing yields real cards`() {
        val cards = ListingParse.cards(doc("desktop-listing.html"))
        assertEquals(50, cards.size)

        val first = cards.first()
        assertEquals("seduced by my stepmom", first.title)
        assertEquals("/hdporn/82041-seduced_by_my_stepmom.html", first.href)
        assertEquals(
            "https://fastporndelivery.hqporner.com/imgs/63/25/eea03f9e1167292_main.jpg",
            first.poster,
        )
        assertTrue(cards.all { it.href.contains("/hdporn/") })
    }

    @Test fun `mobile listing yields real cards under the img-container grammar`() {
        val cards = ListingParse.cards(doc("mobile-listing.html"))
        assertEquals(46, cards.size)

        val first = cards.first()
        assertEquals("Seduced by my stepmom", first.title)
        assertEquals("/hdporn/82041-seduced_by_my_stepmom.html", first.href)
        assertEquals(
            "https://fastporndelivery.hqporner.com/imgs/63/25/eea03f9e1167292_main.jpg",
            first.poster,
        )
    }

    @Test fun `challenge body yields zero cards and is a named challenge state`() {
        val challenge = doc("challenge-403.html")
        assertTrue(ListingParse.cards(challenge).isEmpty())
        assertTrue(ListingParse.isChallenge(challenge))
    }

    @Test fun `real listings are not mistaken for a challenge`() {
        assertFalse(ListingParse.isChallenge(doc("desktop-listing.html")))
        assertFalse(ListingParse.isChallenge(doc("mobile-listing.html")))
        assertFalse(ListingParse.isChallenge(Jsoup.parse("<html><body></body></html>")))
    }

    @Test fun `malformed rows are skipped and duplicate hrefs collapse`() {
        val cards = ListingParse.cards(doc("malformed-cards.html"))
        assertEquals(1, cards.size)
        assertEquals("valid card", cards.single().title)
        assertEquals("/hdporn/100-valid_card.html", cards.single().href)
        assertEquals("https://cdn.example/imgs/100_main.jpg", cards.single().poster)
    }
}
