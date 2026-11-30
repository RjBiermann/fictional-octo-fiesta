package com.example.neporn

import com.lagradost.cloudstream3.utils.Qualities
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Test

/** Fixture: raw div.info-content from https://neporn.com/video/35636/... (issue #301). */
class NepornParseTest {

    private fun doc() = Jsoup.parse(
        javaClass.getResourceAsStream("/info-content-35636.html")!!.reader().readText(),
        "https://neporn.com/"
    )

    // Regression for #301: the model anchor also holds a .button-info span with the
    // member's video count ("Marica Hase 32"); only the .name span is the actor name.
    @Test fun `actors come from the name span, without the video-count span`() {
        assertEquals(listOf("Marica Hase"), Parse.actors(doc()))
    }

    @Test fun `missing models row yields empty`() {
        assertEquals(emptyList<String>(), Parse.actors(Jsoup.parse("<div></div>")))
    }

    /** Fixture: the JSON-LD VideoObject block from
     *  https://neporn.com/video/44461/pristine-edge-s-1st-bbc/ (issue #826). */
    private fun durationDoc() = Jsoup.parse(
        javaClass.getResourceAsStream("/ldjson-duration-44461.html")!!.reader().readText(),
        "https://neporn.com/"
    )

    // Issue #826: LoadResponse.addDuration feeds getDurationFromString, which understands
    // only word forms ("20 min") — the site's colon form ("20:48") degrades to null and the
    // duration silently ships empty. JSON-LD carries the canonical ISO-8601 token.
    @Test fun `duration is minutes from the JSON-LD ISO-8601 token`() {
        assertEquals(20, Parse.durationMinutes(durationDoc()))
    }

    @Test fun `missing JSON-LD yields no duration`() {
        assertEquals(null, Parse.durationMinutes(Jsoup.parse("<div></div>")))
    }

    /** Fixture: the raw flashvars block from the live page https://neporn.com/video/45374/ (#1694). */
    private fun flashvars() =
        javaClass.getResourceAsStream("/flashvars-45374.html")!!.reader().readText()

    // A real video page URL, not the bare mainUrl: the signed get_file/CDN hop is
    // referer-checked against the page that advertises it.
    private val pageUrl =
        "https://neporn.com/video/45374/penelope-woods-is-my-backdoor-ready-for-this-size/"
    private val getFileUrl =
        "https://neporn.com/get_file/9/ed107ef5db0144982586ebcf274acbac/45000/45374/45374_720p.mp4/?v-acctoken=redacted"
    private val cdnUrl =
        "https://data004.neporn.com/remote_control.php?file=bp8nKaWa2FKCJimZwSfzfVVkgo0zYOla0JDicOSS17w5Tmoula.mp4&acctoken=redacted"
    private val streamHeaders = mapOf(
        "Referer" to pageUrl,
        "Origin" to "https://neporn.com",
        "User-Agent" to Parse.USER_AGENT,
    )

    // Issue #1694: without a resolved CDN URL the provider still ships the get_file hop the
    // player used to follow itself — one link, never an empty list for a source that parsed.
    @Test fun `unresolved source emits the get_file link with full headers`() {
        assertEquals(
            listOf(StreamLink(getFileUrl, "Neporn", Qualities.P720.value, streamHeaders)),
            Parse.streamLinks(flashvars(), pageUrl, null)
        )
    }

    // The live block also carries `event_reporting2`, a get_file URL for the *stats* file
    // (`…/45374.mp4`, no `_720p` token). Only the `video_url` rendition may reach the player —
    // pinning one link here is what keeps that trap from shipping as a bare-url source.
    @Test fun `the stats get_file url is not a rendition`() {
        val links = Parse.streamLinks(flashvars(), pageUrl, null)
        assertEquals(1, links.size)
        assertEquals(listOf(getFileUrl), links.map { it.url })
    }

    // Issue #1694: the app resolves the fragile Cloudflare-fronted get_file 302 itself and
    // emits the signed CDN URL first, keeping get_file as the fallback (order matters — a
    // player that follows the 302 still works, the one that cannot starts at the CDN).
    @Test fun `resolved source emits the cdn link first and get_file second`() {
        assertEquals(
            listOf(
                StreamLink(cdnUrl, "Neporn", Qualities.P720.value, streamHeaders),
                StreamLink(getFileUrl, "Neporn", Qualities.P720.value, streamHeaders),
            ),
            Parse.streamLinks(flashvars(), pageUrl, cdnUrl)
        )
    }

    // The flashvars are the only source of truth: a page without them (or with a blank
    // video_url) yields no links at all, and a resolved CDN URL cannot invent one.
    @Test fun `blank or absent flashvars yield no links`() {
        assertEquals(emptyList<StreamLink>(), Parse.streamLinks("<html></html>", pageUrl, cdnUrl))
        assertEquals(
            emptyList<StreamLink>(),
            Parse.streamLinks("video_url: ''", pageUrl, cdnUrl)
        )
    }

    // An empty resolution (a 302 with no readable Location surfaces as null upstream, but a
    // blank string must behave the same) never becomes an empty-url link.
    @Test fun `blank cdn url falls back to the get_file link`() {
        assertEquals(
            listOf(StreamLink(getFileUrl, "Neporn", Qualities.P720.value, streamHeaders)),
            Parse.streamLinks(flashvars(), pageUrl, "  ")
        )
    }
}
