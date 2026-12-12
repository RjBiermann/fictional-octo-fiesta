// ! Bu araç @Kraptor123 tarafından | @Cs-GizliKeyif için yazılmıştır.

package com.kraptor

import com.lagradost.api.Log
import org.jsoup.nodes.Element
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.network.CloudflareKiller
import com.kraptor.cfChallenge
import org.jsoup.nodes.Document

class HQPorner : MainAPI() {
    override var mainUrl              = "https://hqporner.com"
    // ponytail: hqporner 302s mobile UAs to m.hqporner.com, whose cards don't match our selectors — pin the desktop UA on the detail/player requests (S3 owns those)
    private val desktopUa             = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:130.0) Gecko/20100101 Firefox/130.0"
    // issue #1716: HQPorner's HTML origins answer a Cloudflare managed challenge to
    // non-browser clients (FINDINGS-1716). Share the repo's challenge path; the killer
    // constructor clears WebView cookies, so it stays one lazily-created instance.
    private val cloudflareKiller by lazy { CloudflareKiller() }
    private val cfInterceptor    by lazy { cfChallenge(cloudflareKiller) }
    override var name                 = "HQPorner"
    override val hasMainPage          = true
    override var lang                 = "en"
    override val supportedTypes       = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        "${mainUrl}/top"                           to "All time best porn",
        "${mainUrl}/top/month"                     to "Month top porn",
        "${mainUrl}/top/week"                      to "Week top porn",
        "${mainUrl}/category/1080p-porn"           to "1080p porn",
        "${mainUrl}/category/4k-porn"              to "4k porn",
        "${mainUrl}/category/60fps-porn"           to "60fps",
        "${mainUrl}/category/amateur"              to "Amateur",
        "${mainUrl}/category/anal-sex-hd"          to "Anal",
        "${mainUrl}/category/asian"                to "Asian",
        "${mainUrl}/category/babe"                 to "Babe",
        "${mainUrl}/category/bdsm"                 to "Bdsm",
//        "${mainUrl}/category/beach-porn"           to "beach",
        "${mainUrl}/category/big-ass"              to "Big Ass",
//        "${mainUrl}/category/big-dick"             to "big dick",
        "${mainUrl}/category/big-tits"             to "Big Tits",
//        "${mainUrl}/category/bisexual"             to "bisexual",
        "${mainUrl}/category/blonde"               to "Blonde",
        "${mainUrl}/category/blowjob"              to "Blowjob",
        "${mainUrl}/category/bondage"              to "Bondage",
        "${mainUrl}/category/brunette"             to "Brunette",
//        "${mainUrl}/category/casting"              to "casting",
        "${mainUrl}/category/creampie"             to "Creampie",
//        "${mainUrl}/category/cumshot"              to "cumshot",
//        "${mainUrl}/category/deepthroat"           to "deepthroat",
        "${mainUrl}/category/ebony"                to "Ebony",
//        "${mainUrl}/category/fetish"               to "fetish",
//        "${mainUrl}/category/fingering"            to "fingering",
//        "${mainUrl}/category/fisting"              to "fisting",
        "${mainUrl}/category/gangbang"             to "GangBang",
//        "${mainUrl}/category/group-sex"            to "group sex",
//        "${mainUrl}/category/hairy-pussy"          to "hairy pussy",
        "${mainUrl}/category/handjob"              to "HandJob",
//        "${mainUrl}/category/hentai"               to "hentai",
//        "${mainUrl}/category/interracial"          to "interracial",
        "${mainUrl}/category/japanese-girls-porn"  to "Japanese",
//        "${mainUrl}/category/latina"               to "latina",
        "${mainUrl}/category/lesbian"              to "Lesbian",
//        "${mainUrl}/category/long-hair"            to "long hair",
//        "${mainUrl}/category/masturbation"         to "masturbation",
        "${mainUrl}/category/mature"               to "Mature",
        "${mainUrl}/category/milf"                 to "Milf",
//        "${mainUrl}/category/moaning"              to "moaning",
        "${mainUrl}/category/old-and-young"        to "Old and Young",
//        "${mainUrl}/category/orgasm"               to "orgasm",
//        "${mainUrl}/category/orgy"                 to "orgy",
        "${mainUrl}/category/outdoor"              to "Outdoor",
//        "${mainUrl}/category/pickup"               to "pickup",
        "${mainUrl}/category/pov"                  to "Pov",
        "${mainUrl}/category/public"               to "Public",
//        "${mainUrl}/category/pussy-licking"        to "pussy licking",
        "${mainUrl}/category/redhead"              to "Redhead",
        "${mainUrl}/category/russian"              to "Russian",
//        "${mainUrl}/category/porn-massage"         to "sex massage",
//        "${mainUrl}/category/sex-parties"          to "sex party",
        "${mainUrl}/category/shaved-pussy"         to "Shaved Pussy",
//        "${mainUrl}/category/shemale"              to "shemale",
        "${mainUrl}/category/small-tits"           to "Small Tits",
//        "${mainUrl}/category/squeezing-tits"       to "squeezing tits",
//        "${mainUrl}/category/squirt"               to "squirt",
        "${mainUrl}/category/stockings"            to "Stockings",
        "${mainUrl}/category/tattooed"             to "Tattooed",
        "${mainUrl}/category/teen-porn"            to "Teen porn",
        "${mainUrl}/category/vintage"              to "Vintage",
//        "${mainUrl}/category/threesome"            to "threesome",
//        "${mainUrl}/category/undressing"           to "undressing",
        "${mainUrl}/category/uniforms"             to "Uniforms",
//        "${mainUrl}/category/vibrator"             to "vibrator",
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        // issue #1716: no desktop UA pin here — on a challenged response the replay sets
        // the WebView's own UA and cf_clearance is bound to it, so a Firefox pin only buys
        // a guaranteed 403 plus a solve round-trip. The Referer stays.
        val document = app.get("${request.data}/$page", referer = "$mainUrl/", interceptor = cfInterceptor).document
        val home     = listingCards(document).map { it.toSearchResponse() }

        return newHomePageResponse(HomePageList(request.name, home, true))
    }

    // issue #1716: the listing parse lives in the pure ListingParse seam; an empty body
    // that is a challenge is a named state (one warning), not a silent empty feed.
    private fun listingCards(document: Document): List<ListingParse.Card> {
        val cards = ListingParse.cards(document)
        if (cards.isEmpty() && ListingParse.isChallenge(document)) {
            Log.e("kraptor_$name", "listing is a Cloudflare challenge — 0 cards (issue #1716)")
        }
        return cards
    }

    // keep the absolute "url + kraptor + poster" form so already-saved library entries
    // still resolve (load() splits on "kraptor" and re-fetches the leading URL).
    private fun ListingParse.Card.toSearchResponse(): SearchResponse {
        val url = fixUrl(href)
        return newMovieSearchResponse(title.replaceFirstChar { it.uppercase() }, "${url}kraptor$poster", TvType.NSFW) {
            this.posterUrl = poster
            this.posterHeaders = mapOf("Referer" to "$mainUrl/")
        }
    }

    private fun Element.toMainPageResult(): SearchResponse? {
        val ftitle  = this.selectFirst("img")?.attr("alt") ?: return null
        val title     = ftitle.replaceFirstChar { it.uppercase() }
        val href      = fixUrlNull(this.selectFirst("a")?.attr("href")) ?: return null
        val src       = this.selectFirst("img")?.attr("src") ?: return null
        val posterUrl = if (src.startsWith("//")) "https:$src" else src

        return newMovieSearchResponse(title, "${href}kraptor$posterUrl", TvType.NSFW) {
            this.posterUrl = posterUrl
            this.posterHeaders = mapOf("Referer" to "$mainUrl/")
        }
    }

    override suspend fun search(query: String, page: Int): SearchResponseList {
        // issue #1716: same challenge path as getMainPage, and no desktop UA pin for the
        // same cf_clearance reason (see getMainPage).
        val document = app.get("${mainUrl}/?q=${query}&p=$page", referer = "${mainUrl}/", interceptor = cfInterceptor).document

        val aramaCevap = listingCards(document).map { it.toSearchResponse() }
        return newSearchResponseList(aramaCevap, hasNext = true)
    }


    override suspend fun load(url: String): LoadResponse? {
        // Library-saved urls carry only currentUrl (search urls append "kraptor" + posterUrl);
        // the video page's static HTML embeds no image of the current video (iframe player, no
        // og:image), so a library reload gets a null poster rather than a related card's cover.
        val parts = url.split("kraptor")
        val currentUrl = parts[0].trim()
        val feedPoster = parts.getOrNull(1)?.trim()
        val document = app.get(currentUrl, referer = "$mainUrl/", headers = mapOf("User-Agent" to desktopUa)).document

        val meta = VideoPageParse.from(document)
        val title = meta.title ?: return null

        // duration clock grammar ("1h 22m" badges) lives in the shared DurationParse Parse function
        val duration        = DurationParse.minutes(meta.durationText)

        val recommendations = document.select("div.\\34 u section").mapNotNull { it.toMainPageResult() }

        return newMovieLoadResponse(title, currentUrl, TvType.NSFW, currentUrl) {
            this.posterUrl       = feedPoster ?: playerPoster(document, currentUrl)
            this.posterHeaders   = mapOf(
                "Referer" to "$mainUrl/",
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
            )
            this.plot            = meta.plot
            this.tags            = meta.tags
            this.duration        = duration
            this.recommendations = recommendations
            addActors(meta.actors.map { Actor(it) })
        }
    }

    // ponytail: black details-page poster on plain/library loads (issue #518) — the video page
    // embeds no image of the current video (no og:image, only other cards' covers). The player
    // embed carries the video's own cover: hqwo iframe src has img=<b64 cover> (no extra fetch),
    // mydaddy embed body has poster="//s62.bigcdn.cc/pubs/<key>/main.jpg", flyflv body has
    // poster="https://static.flyflv.com/movies/…/<id>/thumbs/12.jpg" (#1439: the flyflv
    // generation is selected now, so the existing PlayerPosterParse covers it too). Null on
    // any failure — feed loads keep the kraptor-embedded poster and pay no extra request.
    private suspend fun playerPoster(document: Document, pageUrl: String): String? {
        val iframe = fixUrlNull(document.selectFirst(PLAYER_IFRAME)?.attr("src")) ?: return null
        val cover = PlayerPosterParse.fromSrc(iframe)
        if (cover != null) return cover
        val body = app.get(iframe, referer = pageUrl + "/", headers = mapOf("User-Agent" to FIREFOX_UA)).text
        return PlayerPosterParse.fromBody(body)
    }

    override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        Log.d("kraptor_$name", "data = ${data}")
        val document = app.get(data, referer = "${data}/", headers = mapOf(
            "User-Agent" to FIREFOX_UA,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "en-US,en;q=0.5",
            "Referer" to "${mainUrl}/",
        )).document

        // ponytail: three player domains in the wild (#1439 census: 54-page sample →
        // mydaddy 36 / hqwo 13 / flyflv 5) — recent videos embed mydaddy.cc, older uploads
        // (e.g. 39719-Maria_Ozawa_2 from issue #431) embed hqwo.cc (same a href='/pubs/…mp4'
        // markup the shared MyDaddyExtractor parses), and Twistys-era uploads embed
        // www.flyflv.com (source-tag grammar, shared FlyFlv adapter).
        val iframe = fixUrlNull(document.selectFirst(PLAYER_IFRAME)?.attr("src")) ?: return false

//        Log.d("kraptor_$name", "iframe = ${iframe}")

        // count real emissions: a matched-but-empty extractor is not a successful load
        var sources = 0
        val matched = loadExtractor(iframe, "${mainUrl}/", subtitleCallback) { link ->
            sources++
            callback.invoke(link)
        }

        return matched && sources > 0
    }

    private companion object {
        // one selector for every player generation the site serves (see loadLinks)
        const val PLAYER_IFRAME = "iframe[src*=mydaddy], iframe[src*=hqwo], iframe[src*=flyflv]"
    }
}
// Pure Parse (issue #1716 S2): home/search listing cards.
// The stable shape under both layouts is an <img> inside an anchor whose href points at
// a video page (/hdporn/...): desktop wraps it in `section.<random> > a.image...`, mobile
// in `div.img-container > a.atfib.<random>` (#158 grammar, no section and no a.image).
// The current desktop and mobile container selectors stay as fallbacks for a body where
// the structural anchor is missing. Rows without a usable img, hrefs outside /hdporn/,
// and duplicate hrefs are dropped. Fixtures: issue1716/{desktop,mobile}-listing.html.
object ListingParse {
    data class Card(val title: String, val href: String, val poster: String)

    // the site serves protocol-relative poster URLs in both layouts
    private fun posterUrl(src: String): String =
        if (src.startsWith("//")) "https:$src" else src

    fun cards(document: Document): List<Card> {
        val seen = HashSet<String>()
        val cards = ArrayList<Card>()

        fun add(anchor: Element?) {
            val href = anchor?.attr("href")?.trim().orEmpty()
            if (!href.contains("/hdporn/") || href in seen) return
            val img = anchor?.selectFirst("img") ?: return
            val title = img.attr("alt").trim().takeIf { it.isNotEmpty() } ?: return
            val src = img.attr("src").trim().takeIf { it.isNotEmpty() } ?: return
            seen.add(href)
            cards.add(Card(title, href, posterUrl(src)))
        }

        // primary: img inside an anchor that points at a video page (both layouts)
        document.select("a[href*=/hdporn/]:has(img)").forEach { add(it) }
        // fallback: the desktop container grammar
        if (cards.isEmpty()) {
            document.select("div.row section:has(a.image)").forEach { add(it.selectFirst("a:has(img)")) }
        }
        // fallback: the mobile container grammar
        if (cards.isEmpty()) {
            document.select("div.img-container a:has(img)").forEach { add(it) }
        }
        return cards
    }

    // a challenge body parses to zero cards by construction; name that state instead of
    // letting it read as an empty feed (S1 fixture: issue1716/challenge-403.html).
    fun isChallenge(document: Document): Boolean {
        val html = document.html()
        return html.contains("Just a moment", ignoreCase = true) ||
            html.contains("cf-mitigated", ignoreCase = true)
    }
}

// Pure Parse (issue #642): video-page detail fields under the 2026-10 grammar.
// The former year block (div.extra span.C a) and rating span (span.dt_rating_vgs)
// dropped out of the served body entirely (verified live across all probed pages,
// 2026-10-16) — the dead selectors are gone and year/score stay null: the site
// exposes no substitute. Fixture: issue642/128207-special_request.html.
object VideoPageParse {
    data class Meta(
        val title: String?,
        val plot: String?,
        val tags: List<String>,
        val actors: List<String>,
        val durationText: String?,
    )

    fun from(document: Document): Meta = Meta(
        title = document.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotEmpty() },
        plot = document.selectFirst("meta[name=description]")?.attr("content")?.trim(),
        tags = document.select("section h3 + p a").map { it.text() },
        actors = document.select("li.icon.fa-star-o a").map { it.text() },
        durationText = document.selectFirst("li.icon.fa-clock-o")?.text(),
    )
}

// Pure Parse (issue #518): resolve the current video's own cover from its player embed.
// hqwo iframe src: ?img=<URL-encoded base64 of the cover url>; mydaddy embed body:
// poster="//s62.bigcdn.cc/pubs/<key>/main.jpg" (the same CDN path shape the videos use).
object PlayerPosterParse {
    fun fromSrc(iframeSrc: String?): String? {
        val b64 = Regex("[?&]img=([A-Za-z0-9+/=%]+)").find(iframeSrc.orEmpty())?.groupValues?.get(1)
            ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
            ?: return null
        val cover = decodeBase64(b64) ?: return null
        return if (cover.startsWith("//")) "https:$cover" else cover
    }

    fun fromBody(playerBody: String): String? {
        val poster = Regex("poster=\\\\?\"([^\"\\\\]+)").find(playerBody)?.groupValues?.get(1)
            ?: return null
        return if (poster.startsWith("//")) "https:$poster" else poster
    }
}

@com.lagradost.cloudstream3.plugins.CloudstreamPlugin
class HQPornerPlugin: com.lagradost.cloudstream3.plugins.BasePlugin() {
    override fun load() {
        registerMainAPI(HQPorner())
        registerHostExtractors()
    }
}
