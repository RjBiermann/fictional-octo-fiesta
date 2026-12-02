package com.rjbiermann

import com.lagradost.cloudstream3.utils.Qualities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The playlist / stream-link Parse seams of the #1701 S1 story — pure functions, no HTTP
 * (ADR-0005). Fixtures are the live captures recorded in
 * `docs/archive/providers/PornHub/FINDINGS-1701.md` §Fixtures:
 *  - `master-relative-child.m3u8` — verbatim master playlist (`ev-h`, style A, 2026-12-02,
 *    `...?viewkey=6ae88b7023d64`): one `#EXT-X-STREAM-INF` and a **relative** child URI that
 *    carries the signature query (`index-v1-a1.m3u8?validfrom=…`).
 *  - `child-variant.m3u8` — that master's verbatim child variant playlist (64 `#EXTINF`
 *    segments, first `seg-1-v1-a1.ts?validfrom=…`).
 *  - `master-absolute-child.m3u8` — the same `#EXT-X-STREAM-INF` line with the child URI
 *    **absolutised**; a shape variant, not a live capture (the live chain only produced relative
 *    children), kept so the resolver's multi-shape contract is pinned.
 */
class PornHubStreamLinksParseTest {

    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/$name")!!.reader().readText()

    private val pageUrl = "$BASE/view_video.php?viewkey=6ae88b7023d64"

    /** The master the relative-child fixture was captured from (`720P_4000K_67693085`). */
    private val masterUrl =
        "https://ev-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/" +
            "master.m3u8?validfrom=1796175964&validto=1796183164&ipa=1&hdl=-1" +
            "&hash=t6uuY6nh7juTsR8cGNhInSmycQk%3D"

    /** The same signature query the master carries, on the child variant. */
    private val childUrl =
        "https://ev-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/" +
            "index-v1-a1.m3u8?validfrom=1796175964&validto=1796183164&ipa=1&hdl=-1" +
            "&hash=t6uuY6nh7juTsR8cGNhInSmycQk%3D"

    // ---------------------------------------------------------------- streamHeaders

    @Test
    fun `stream headers name the watch page as Referer and carry a browser UA`() {
        val headers = Parse.streamHeaders(pageUrl)
        assertEquals("the media CDN checks the watch page, not the bare site root",
            pageUrl, headers["Referer"])
        assertEquals("Origin is the watch page's own origin",
            "https://www.pornhub.com", headers["Origin"])
        assertEquals("one browser UA constant, shared with the probe",
            Parse.USER_AGENT, headers["User-Agent"])
        assertTrue("the UA gate wants a browser identity, not OkHttp's",
            headers["User-Agent"]!!.startsWith("Mozilla/5.0"))
        assertFalse("okhttp/4.x answers 410 on media (FINDINGS-1701 §Header / UA isolation)",
            headers["User-Agent"]!!.startsWith("okhttp"))
        assertFalse("Lavf answers 410 on media (FINDINGS-1701 §Header / UA isolation)",
            headers["User-Agent"]!!.startsWith("Lavf"))
    }

    @Test
    fun `a page url with no host still yields the site origin`() {
        assertEquals(BASE, Parse.streamHeaders("").let { it["Origin"] })
        assertEquals(BASE, Parse.streamHeaders("/view_video.php?viewkey=x")["Origin"])
    }

    // ---------------------------------------------------------------- playlistUri

    @Test
    fun `a relative child uri resolves against the master`() {
        assertEquals(
            "the live child is a relative path plus the signature query",
            childUrl,
            Parse.playlistUri(fixture("master-relative-child.m3u8"), masterUrl),
        )
    }

    @Test
    fun `an absolute child uri is kept verbatim`() {
        assertEquals(
            childUrl,
            Parse.playlistUri(fixture("master-absolute-child.m3u8"), masterUrl),
        )
    }

    @Test
    fun `a query-only child uri keeps the master path`() {
        val body = "#EXTM3U\n#EXT-X-STREAM-INF:PROGRAM-ID=1,BANDWIDTH=1\n?validfrom=1&hash=x\n"
        assertEquals(
            "a query-only variant replaces the query, never the path",
            "https://ev-h.phncdn.com/hls/x/master.m3u8?validfrom=1&hash=x",
            Parse.playlistUri(body, "https://ev-h.phncdn.com/hls/x/master.m3u8?validfrom=0"),
        )
    }

    @Test
    fun `a media playlist yields its first segment uri`() {
        val first = Parse.playlistUri(fixture("child-variant.m3u8"), childUrl)
        assertEquals(
            "the first `#EXTINF` segment, resolved against the child variant",
            "https://ev-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/" +
                "seg-1-v1-a1.ts?validfrom=1796175964&validto=1796183164&ipa=1&hdl=-1" +
                "&hash=t6uuY6nh7juTsR8cGNhInSmycQk%3D",
            first,
        )
    }

    @Test
    fun `a body that is not a playlist yields no child uri`() {
        // The dead signing style answers 410 with a one-byte body — the probe must not resolve it.
        assertNull("the style-B 410 body is not a playlist", Parse.playlistUri(" ", masterUrl))
        assertNull(Parse.playlistUri("", masterUrl))
        assertNull("an HTML error page is not a playlist",
            Parse.playlistUri("<html><body>410 Gone</body></html>", masterUrl))
        assertNull("an m3u8 header with no URI line has no child",
            Parse.playlistUri("#EXTM3U\n#EXT-X-ENDLIST\n", masterUrl))
        assertNull("a malformed base never throws",
            Parse.playlistUri(fixture("master-relative-child.m3u8"), "not a url"))
    }

    // ---------------------------------------------------------------- streamLinks

    @Test
    fun `stream links wrap the hls ladder with labels and the header set`() {
        val flashvars = Parse.flashvars(fixture("video-page-1.html"))!!
        val links = Parse.streamLinks(flashvars, pageUrl)
        assertEquals("one descriptor per HLS rung, low → high",
            listOf(240, 480, 720), links.map { it.quality })
        assertEquals("labels are exactly what linkName already emits",
            listOf("PornHub 240p", "PornHub 480p", "PornHub 720p"), links.map { it.name })
        assertEquals("the urls are the ladder's own, unchanged",
            Parse.hlsStreams(flashvars).map { it.url }, links.map { it.url })
        assertTrue("every descriptor carries the media-CDN header set",
            links.all { it.headers == Parse.streamHeaders(pageUrl) })
        assertTrue("the referer-compat value rides in the header map",
            links.all { it.headers["Referer"] == pageUrl })
    }

    @Test
    fun `stream links keep the quality labels on the swapped-width page`() {
        val links = Parse.streamLinks(fixture("flashvars-width-convention.json"), pageUrl)
        assertEquals(listOf(240, 480, 720, 1080), links.map { it.quality })
        assertEquals(
            listOf("PornHub 240p", "PornHub 480p", "PornHub 720p", "PornHub 1080p"),
            links.map { it.name },
        )
        assertEquals("qualities are ladder heights, not the swapped height field",
            listOf(240, 480, 720, 1080), links.map { Parse.qualityOf(it.quality) })
    }

    @Test
    fun `stream links never invent a source the page did not advertise`() {
        assertEquals(emptyList<Parse.StreamLink>(), Parse.streamLinks("", pageUrl))
        assertEquals(emptyList<Parse.StreamLink>(), Parse.streamLinks("{}", pageUrl))
        assertEquals(
            "a page with only the remote mp4 leg has no HLS descriptor",
            emptyList<Parse.StreamLink>(),
            Parse.streamLinks(
                """{"mediaDefinitions":[{"format":"mp4","height":720,"quality":"720",
                   "videoUrl":"https://www.pornhub.com/video/get_media?s=x"}]}""",
                pageUrl,
            ),
        )
    }

    @Test
    fun `an unknown ladder height keeps the bare source name`() {
        val links = Parse.streamLinks(
            """{"mediaDefinitions":[{"format":"hls","videoUrl":"https://ev.phncdn.com/x/master.m3u8"}]}""",
            pageUrl,
        )
        assertEquals(1, links.size)
        assertEquals("PornHub", links[0].name)
        assertEquals(Qualities.Unknown.value, links[0].quality)
    }

    private companion object {
        const val BASE = "https://www.pornhub.com"
    }
}
