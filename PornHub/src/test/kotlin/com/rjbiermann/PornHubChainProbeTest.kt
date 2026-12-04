package com.rjbiermann

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The S2 chain-level gate (`Parse.chainPlayable`) — pure seam, no HTTP mocking (ADR-0005).
 *
 * The fixtures are the live captures recorded in
 * `docs/archive/providers/PornHub/FINDINGS-1701.md` §Fixtures and already used by
 * [PornHubStreamLinksParseTest]: a style-A master with a relative signed child, and that
 * master's child variant playlist whose first `#EXTINF` segment is `seg-1-v1-a1.ts`.
 *
 * The point of the story is the row the old master-only `isPlayable` could not see: the master
 * answers 2xx while the segment answers `410`, so the leg must be dropped and the provider's
 * untouched `/video/get_media` fallback becomes the path.
 */
class PornHubChainProbeTest {

    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/$name")!!.reader().readText()

    // A synthetic viewkey, not a real video id: only `Referer`/`Origin` derive from this URL,
    // and every assertion compares against `Parse.streamHeaders(pageUrl)`, so the literal value
    // is irrelevant to the probe — but a realistic one trips secret scanners (gitleaks
    // `generic-api-key`) on new code.
    private val pageUrl = "$BASE/view_video.php?viewkey=test-viewkey"

    private val masterUrl =
        "https://ev-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/" +
            "master.m3u8?validfrom=1796175964&validto=1796183164&ipa=1&hdl=-1" +
            "&hash=t6uuY6nh7juTsR8cGNhInSmycQk%3D"

    private val childUrl =
        "https://ev-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/" +
            "index-v1-a1.m3u8?validfrom=1796175964&validto=1796183164&ipa=1&hdl=-1" +
            "&hash=t6uuY6nh7juTsR8cGNhInSmycQk%3D"

    private val headers = Parse.streamHeaders(pageUrl)

    private fun link() = Parse.StreamLink(masterUrl, "PornHub 720p", 720, headers)

    private class Calls {
        val hops = mutableListOf<Pair<String, Map<String, String>>>()
    }

    /** A table-driven `fetch`: each hop's answer is named by the test, calls are recorded. */
    private fun fetch(
        calls: Calls,
        master: Parse.ChainHop = Parse.ChainHop(200, fixture("master-relative-child.m3u8")),
        child: Parse.ChainHop = Parse.ChainHop(200, fixture("child-variant.m3u8")),
        segment: Parse.ChainHop = Parse.ChainHop(206, ""),
    ): suspend (String, Map<String, String>) -> Parse.ChainHop = { url, requestHeaders ->
        calls.hops += url to requestHeaders
        when {
            url == masterUrl -> master
            url == childUrl -> child
            url.contains("/seg-1-v1-a1.ts?") -> segment
            else -> Parse.ChainHop(404, "")
        }
    }

    @Test
    fun `a live master child and segment keep the link`() {
        val calls = Calls()
        val live = runBlocking { Parse.chainPlayable(listOf(link()), fetch(calls)) }

        assertEquals("an answered chain is emitted unchanged", listOf(link()), live)
        assertEquals("master, child and one segment are probed", 3, calls.hops.size)
    }

    @Test
    fun `a dead segment drops the leg so the mp4 fallback runs`() {
        // The old defect: the master is ungated (200) while the media the player fetches is 410.
        val calls = Calls()
        val live = runBlocking {
            Parse.chainPlayable(listOf(link()), fetch(calls, segment = Parse.ChainHop(410, "")))
        }

        assertTrue("a 410 segment must never be emitted", live.isEmpty())
        assertEquals("the probe stops at the dead segment", 3, calls.hops.size)
        assertNotNull(
            "with no HLS leg left, the unchanged /video/get_media fallback is available",
            Parse.getMediaUrl(Parse.flashvars(fixture("video-page-1.html"))!!),
        )
    }

    @Test
    fun `a dead style-B master ends the chain before the child`() {
        val calls = Calls()
        val live = runBlocking {
            // Style B answers 410 with a one-byte body (FINDINGS-1701 §Gate matrix).
            Parse.chainPlayable(listOf(link()), fetch(calls, master = Parse.ChainHop(410, " ")))
        }

        assertTrue("headers cannot revive a dead signing shape", live.isEmpty())
        assertEquals("a dead master is never followed by a child GET",
            listOf(masterUrl), calls.hops.map { it.first })
    }

    @Test
    fun `a master with no child uri drops the leg`() {
        val calls = Calls()
        val live = runBlocking {
            Parse.chainPlayable(
                listOf(link()),
                fetch(calls, master = Parse.ChainHop(200, "#EXTM3U\n#EXT-X-ENDLIST\n")),
            )
        }

        assertTrue("a playlist without a URI has no chain", live.isEmpty())
        assertEquals("no child is probed when the master resolves no URI",
            1, calls.hops.size)
    }

    @Test
    fun `a child that is not a playlist drops the leg`() {
        val calls = Calls()
        val live = runBlocking {
            Parse.chainPlayable(
                listOf(link()),
                fetch(calls, child = Parse.ChainHop(200, "<html>not a playlist</html>")),
            )
        }

        assertTrue("a non-playlist body never turns into a segment URL", live.isEmpty())
        assertEquals("the probe stops at the unresolvable child", 2, calls.hops.size)
    }

    @Test
    fun `every hop reuses the header map and only the segment carries Range`() {
        val calls = Calls()
        runBlocking { Parse.chainPlayable(listOf(link()), fetch(calls)) }

        assertEquals("the master gets the watch-page header set", headers, calls.hops[0].second)
        assertEquals("the child gets the same header set", headers, calls.hops[1].second)
        assertEquals("the segment is bounded to the first 1 KiB",
            "bytes=0-1023", calls.hops[2].second["Range"])
        assertEquals("the segment keeps every other header",
            headers, calls.hops[2].second - "Range")
    }

    @Test
    fun `legs are gated independently`() {
        val liveLink = link()
        val deadLink = liveLink.copy(url = "$masterUrl&dead=1")
        val calls = Calls()
        val live = runBlocking {
            Parse.chainPlayable(listOf(liveLink, deadLink)) { url, requestHeaders ->
                calls.hops += url to requestHeaders
                when {
                    url == masterUrl -> Parse.ChainHop(200, fixture("master-relative-child.m3u8"))
                    url == "$masterUrl&dead=1" -> Parse.ChainHop(410, " ")
                    url == childUrl -> Parse.ChainHop(200, fixture("child-variant.m3u8"))
                    url.contains("/seg-1-v1-a1.ts?") -> Parse.ChainHop(206, "")
                    else -> Parse.ChainHop(404, "")
                }
            }
        }

        assertEquals("only the answered leg survives", listOf(liveLink), live)
    }

    private companion object {
        const val BASE = "https://www.pornhub.com"
    }
}
