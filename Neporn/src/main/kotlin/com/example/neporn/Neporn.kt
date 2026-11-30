package com.example.neporn

import com.kraptor.JsonLdParse
import com.kraptor.KvsFlashvars
import com.kraptor.registerHostExtractors
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

class Neporn : MainAPI() {
    override var mainUrl = "https://neporn.com"
    override var name = "Neporn"
    override val hasMainPage = true
    override var lang = "en"
    override val supportedTypes = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        "$mainUrl/latest-updates/" to "Latest Updates",
        "$mainUrl/most-popular/" to "Most Popular",
        "$mainUrl/top-rated/" to "Top Rated",
        "$mainUrl/categories/amateur/" to "Amateur",
        "$mainUrl/categories/anal/" to "Anal",
        "$mainUrl/categories/asian/" to "Asian",
        "$mainUrl/categories/big-ass/" to "Big Ass",
        "$mainUrl/categories/big-boobs/" to "Big Boobs",
        "$mainUrl/categories/blonde/" to "Blonde",
        "$mainUrl/categories/creampie/" to "Creampie",
        "$mainUrl/categories/interracial/" to "Interracial",
        "$mainUrl/categories/latina/" to "Latina",
        "$mainUrl/categories/milf/" to "MILF",
        "$mainUrl/categories/teen/" to "Teen (18+)",
    )

    private fun Element.toResult(): SearchResponse? {
        val href = this.selectFirst("a")?.attr("href") ?: return null
        val title = this.selectFirst("strong.title")?.text()?.trim()
            ?: this.selectFirst("a")?.attr("title")?.trim() ?: return null
        val poster = fixUrlNull(
            this.selectFirst("img.thumb")?.attr("src")
                ?: this.selectFirst("img.thumb")?.attr("data-webp")
        )
        return newMovieSearchResponse(title, href, TvType.NSFW) { this.posterUrl = poster }
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page <= 1) request.data else "${request.data}$page/"
        val doc = app.get(url).document
        // first list-videos block on home is "watching right now", second is most recent — just take all items
        val items = doc.select("div.list-videos div.item").mapNotNull { it.toResult() }.distinctBy { it.url }
        return newHomePageResponse(request.name, items)
    }

    override suspend fun search(query: String, page: Int): SearchResponseList {
        // KVS async block pagination; /search/{q}/2/ returns 404, raw spaces break the request
        val q = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        val url = if (page <= 1) "$mainUrl/search/$q/"
        else "$mainUrl/search/?q=$q&mode=async&function=get_block&block_id=list_videos_videos_list_search_result&from_videos=$page"
        val doc = app.get(url).document
        val items = doc.select("div.list-videos div.item").mapNotNull { it.toResult() }.distinctBy { it.url }
        // KVS renders a "last" page link unless the current page is the final one
        val hasNext = doc.selectFirst("li.page.last:not(.page-current)") != null
        return newSearchResponseList(items, hasNext && items.isNotEmpty())
    }

    override suspend fun load(url: String): LoadResponse {
        val doc = app.get(url).document

        val title = doc.selectFirst("h1")?.text()
            ?.removePrefix("Video: ")?.trim()
            ?: throw ErrorLoadingException("No title at $url")
        val poster = doc.selectFirst("meta[property=og:image]")?.attr("content")
        val tags = doc.select("div.info-content a[href*=/tags/]").map { it.text().trim() }
        val categories = doc.select("div.info-content a[href*=/categories/]").map { it.text().trim() }
        val plot = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
        val actors = Parse.actors(doc)
        // schema.org ld+json uploadDate, e.g. "2026-03-18T17:35:00Z"
        val year = JsonLdParse.year(doc.select("script[type=application/ld+json]").html())
        val recommendations = doc.select("div.related-videos div.item, div.list-videos div.item")
            .mapNotNull { it.toResult() }.distinctBy { it.url }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.tags = (categories + tags).filter { it.isNotBlank() }.distinct()
            this.plot = plot
            this.actors = actors.map { ActorData(Actor(it)) }
            this.year = year
            this.duration = Parse.durationMinutes(doc)
            this.recommendations = recommendations
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val html = app.get(data).text
        // KVS flashvars: single source, e.g. video_url: 'https://neporn.com/get_file/.../41865_720p.mp4/?v-acctoken=...'
        // Shared grammar (audit finding 1): same default keys, first-match, distinct.
        val sources = KvsFlashvars.videoSources(html)
        // Issue #1693/#1694: `get_file` is the fragile hop — Cloudflare-fronted 302 to a signed,
        // IP-bound `data00X.neporn.com` URL. Resolve it here with the app's own session and emit
        // the CDN URL first, `get_file` second (a player that can follow the 302 still works).
        //
        // Casting is the deliberate divergence from FreePornVideos (#1464), which never resolves:
        // the acctoken encodes the *requesting IP*, so a URL minted from the phone is useless to a
        // TV receiver fetching from its own address — it must follow the 302 itself. One extra
        // resolution per play is bounded by Neporn shipping a single 720p rendition (no per-tier
        // anti-leech budget like FPV's ~25), so resolving is a one-request cost, not a loop. The
        // resolution is scoped to that first (live: only) source for the same reason — a future
        // multi-rendition page needs a bounded per-tier decision here, not a blind loop.
        val cdnUrl = if (isCasting) null else sources.firstOrNull()?.let { resolveCdn(it, data) }
        val links = Parse.streamLinks(html, data, cdnUrl)
        for (link in links) {
            callback(
                newExtractorLink(
                    source = name,
                    name = link.name,
                    url = link.url,
                    type = ExtractorLinkType.VIDEO
                ) {
                    // Older clients read `referer`; current ones merge `headers`.
                    this.referer = data
                    this.headers = link.headers
                    this.quality = link.quality
                }
            )
        }
        return links.isNotEmpty()
    }

    /**
     * The flashvars `get_file` hop answers `302` to the signed `data00X.neporn.com` mp4 URL the
     * player needs (issue #1693): resolving it app-side keeps the fragile, WAF/bot-managed hop
     * out of the player's own fetch path, which is the class that fails as
     * `2004 ERROR_CODE_IO_BAD_HTTP_STATUS`. The redirect is deliberately not followed — the
     * Location is all we need, and following it would stream the whole mp4 body through the app.
     * Null on any failure (no 3xx, unreadable Location, exception): the caller then emits the
     * `get_file` link on its own rather than dropping the source.
     */
    private suspend fun resolveCdn(getFileUrl: String, pageUrl: String): String? = runCatching {
        val headers = Parse.streamHeaders(pageUrl)
        val res = app.get(getFileUrl, headers = headers, referer = pageUrl, allowRedirects = false)
        if (res.code !in 300..399) return@runCatching null
        // okhttp3.Headers is case-insensitive, so the redirect target reads as "location".
        res.headers["location"]?.trim()?.takeIf { it.isNotEmpty() }?.let { fixUrlNull(it) }
    }.getOrNull()
}

/**
 * One stream candidate handed to the player: [quality] is the CloudStream enum value and
 * [headers] are the ones the signed hop is checked against. Pure data — the HTTP session
 * lives in the provider (`Neporn.resolveCdn`), never here, so the list stays unit-testable.
 */
data class StreamLink(
    val url: String,
    val name: String,
    val quality: Int,
    val headers: Map<String, String>
)

/** Pure parsing, testable against live-page fixtures. */
object Parse {
    /**
     * Desktop Chrome. The `get_file`/`data00X` hops are Cloudflare/nginx-fronted and a
     * datacenter UA is exactly the difference the probe saw, so the player inherits a
     * browser identity instead of OkHttp's default (#1694).
     */
    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    /** Label carried on every emitted link (the Parse seam holds no MainAPI instance). */
    private const val LINK_NAME = "Neporn"

    /**
     * Issue #1693/#1694: build the player-facing link list from the page's flashvars.
     *
     * [cdnUrl] is the `get_file` 302 already resolved by the provider's own session (or null
     * when it was not resolved / not wanted). With it, the pair is `[cdn, get_file]` so a player
     * that cannot follow the redirect starts at the working URL and one that can still falls
     * back; without it, the `get_file` hop is emitted alone. Blank/absent flashvars always
     * yield an empty list — a resolved URL never invents a source the page did not advertise.
     */
    fun streamLinks(html: String, pageUrl: String, cdnUrl: String?): List<StreamLink> {
        val headers = streamHeaders(pageUrl)
        val resolved = cdnUrl?.trim()?.takeIf { it.isNotEmpty() }
        return KvsFlashvars.videoSources(html).flatMapIndexed { index, src ->
            // Quality still comes from the `_720p` filename token (the site ships no
            // `video_url_text` label); unchanged from the pre-#1694 mapping.
            val quality = if (src.contains("_720p")) Qualities.P720.value else Qualities.Unknown.value
            // The resolved token belongs to the first (on Neporn: only) rendition; never
            // duplicate it onto the alternates.
            buildList {
                if (index == 0 && resolved != null) add(StreamLink(resolved, LINK_NAME, quality, headers))
                add(StreamLink(src, LINK_NAME, quality, headers))
            }
        }
    }

    /**
     * Headers for both hops: the signed URL is referer-checked against the *video page* (not the
     * bare `mainUrl`), `Origin` is the site origin, and the UA is a browser one. [pageUrl] is the
     * `data` string the provider was loaded with.
     */
    fun streamHeaders(pageUrl: String): Map<String, String> = mapOf(
        "Referer" to pageUrl,
        "Origin" to originOf(pageUrl),
        "User-Agent" to USER_AGENT
    )

    /** `https://neporn.com/video/1/x/` -> `https://neporn.com`; falls back to the known origin. */
    private fun originOf(pageUrl: String): String =
        Regex("""^https?://[^/]+""").find(pageUrl)?.value ?: "https://neporn.com"

    // Regression #301: the model anchor's .text() also concatenates the .button-info
    // span (member's video count, e.g. "Marica Hase 32") — read only the .name span.
    fun actors(doc: Document): List<String> =
        doc.select("div.info-content a[href*=/models/] .name")
            .map { it.text().trim() }.filter { it.isNotBlank() }

    // Issue #826: LoadResponse.addDuration routes through getDurationFromString, which only
    // understands word forms ("20 min") — the site's visible "Duration: <em>20:48</em>" and
    // every colon-form string degrade to null, so addDuration silently shipped no duration.
    // The page's JSON-LD carries the canonical ISO-8601 token ("PT0H20M48S") -> minutes.
    fun durationMinutes(doc: Document): Int? =
        JsonLdParse.minutes(doc.select("script[type=application/ld+json]").html())
}

@com.lagradost.cloudstream3.plugins.CloudstreamPlugin
class NepornPlugin : com.lagradost.cloudstream3.plugins.BasePlugin() {
    override fun load() {
        registerMainAPI(Neporn())
        registerHostExtractors()
    }
}
