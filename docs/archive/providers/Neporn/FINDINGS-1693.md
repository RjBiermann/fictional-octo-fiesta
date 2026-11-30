# FINDINGS-1693 — Neporn: live verification of the dual-emit fix, and the one log line that closes 2004 (S2 of #1693)

Run: 2026-11-30, `05-implement`, story #1695 (S2, fire order 2 of 2, parent #1693).
**No provider code changed in this story** — S1 (#1694, merged as `cb2fd27` / PR #1697) is the
fix; this story records the evidence for it. Neporn `version` stays 26 (untouched, ADR-0022).

Report trigger: #1693 — *"source present - one source - neporn 720p / video fails to play /
i get error code io bad http status 2004"*.

Site: `https://neporn.com` (KVS tube, Cloudflare-fronted). Instrument: plain HTTP from the CI
runner (response evidence recorded below), `.pi/skills/verify-provider/scripts/verify.sh`, plus
the repo's own `./gradlew Neporn:test` after `bootstrapCloudstream`.

---

## 1. What S1 changed (the thing being verified)

`Neporn.loadLinks` now resolves the `get_file` hop with the app's own session and emits **two**
links per rendition, in this order:

1. **resolved CDN** — `https://data00X.neporn.com/remote_control.php?file=…&acctoken=…`, obtained
   by the provider's own `app.get(getFileUrl, …, allowRedirects = false)` and read off the
   `Location` header of the `302` (`Neporn.resolveCdn`). Nothing is downloaded: only the redirect
   target is used.
2. **`get_file`** — the flashvars `video_url` exactly as the page advertises
   (`https://neporn.com/get_file/<n>/<hash>/<bucket>/<id>/<id>_720p.mp4/?v-acctoken=<redacted>`),
   kept as the fallback so a player that *can* follow the 302 still works.

Both links carry the same header set from `Parse.streamHeaders(pageUrl)` — `Referer` = the video
page, `Origin` = site origin, desktop-Chrome `User-Agent` — and the same quality
(`_720p` filename token → `Qualities.P720`; the site ships a single 720p rendition and no
`video_url_text` label, so the mapping is exact).

**`isCasting` carve-out:** with `isCasting = true` the provider emits **only** the `get_file` link
and never resolves it (`cdnUrl = null`). Reason, confirmed by the token decode in §3: the
`acctoken` is minted **for the requesting IP**, so a URL resolved from the phone cannot serve a
TV receiver fetching from its own address — the cast receiver must follow the 302 itself. The
same reasoning is why the resolution is scoped to `sources.firstOrNull()`: Neporn ships exactly
one rendition, so this is one bounded request per play, not a per-tier loop.

Blank/absent flashvars still yield an empty list — a resolved URL never invents a source the page
did not advertise (`Parse.streamLinks`).

---

## 2. Two-hop evidence — both emitted links, real status lines

Hop 1 = `get_file` (`?v-acctoken=<redacted>`), **redirects not followed**; hop 2 = the `Location`
target (`remote_control.php`), with `Range: bytes=0-64`. Five videos sampled across
`/latest-updates/` p1, p2 and `/search/anal/` p1. Same results on every sampled video — the table
is per video id, not per attempt.

| video id | hop | UA / referer | status | note |
|---|---|---|---|---|
| 45374 | get_file | Chrome UA + page referer | `302` | `Location` → `data004.neporn.com` |
| 45374 | get_file | Chrome UA, **no** referer | `302` | referer is not enforced on this hop |
| 45374 | get_file | `okhttp/4.12.0` + page referer | `302` | UA is not what gates it |
| 45374 | get_file | Firefox UA + page referer | `302` | — |
| 45374 | resolved CDN | Chrome UA + page referer | `206 video/mp4` | `Content-Range: bytes 0-64/1109354604` |
| 45374 | resolved CDN | Chrome UA, no referer | `206 video/mp4` | — |
| 45374 | resolved CDN | `okhttp/4.12.0` | `206 video/mp4` | — |
| 45373 | get_file | Chrome UA + page referer | `302` | `Location` → `data004.neporn.com` |
| 45373 | get_file | Chrome UA, no referer | `302` | — |
| 45373 | get_file | `okhttp/4.12.0` + page referer | `302` | — |
| 45373 | get_file | Firefox UA + page referer | `302` | — |
| 45373 | resolved CDN | Chrome UA + page referer | `206 video/mp4` | `bytes 0-64/529662435` |
| 45373 | resolved CDN | Chrome UA, no referer | `206 video/mp4` | — |
| 45373 | resolved CDN | `okhttp/4.12.0` | `206 video/mp4` | — |
| 45372 | get_file | Chrome UA + page referer | `302` | `Location` → `data004.neporn.com` |
| 45372 | get_file | Chrome UA, no referer | `302` | — |
| 45372 | get_file | `okhttp/4.12.0` + page referer | `302` | — |
| 45372 | get_file | Firefox UA + page referer | `302` | — |
| 45372 | resolved CDN | Chrome UA + page referer | `206 video/mp4` | `bytes 0-64/507522596` |
| 45372 | resolved CDN | Chrome UA, no referer | `206 video/mp4` | — |
| 45372 | resolved CDN | `okhttp/4.12.0` | `206 video/mp4` | — |
| 36045 | get_file | Chrome UA + page referer | `302` | `Location` → `data003.neporn.com` |
| 36045 | get_file | Chrome UA, no referer | `302` | — |
| 36045 | get_file | `okhttp/4.12.0` + page referer | `302` | — |
| 36045 | get_file | Firefox UA + page referer | `302` | — |
| 36045 | resolved CDN | Chrome UA + page referer | `206 video/mp4` | `bytes 0-64/903202792` |
| 36045 | resolved CDN | Chrome UA, no referer | `206 video/mp4` | — |
| 36045 | resolved CDN | `okhttp/4.12.0` | `206 video/mp4` | — |
| 45321 | get_file | Chrome UA + page referer | `302` | `Location` → `data004.neporn.com` |
| 45321 | get_file | Chrome UA, no referer | `302` | — |
| 45321 | get_file | `okhttp/4.12.0` + page referer | `302` | — |
| 45321 | get_file | Firefox UA + page referer | `302` | — |
| 45321 | resolved CDN | Chrome UA + page referer | `206 video/mp4` | `bytes 0-64/292438160` |
| 45321 | resolved CDN | Chrome UA, no referer | `206 video/mp4` | — |
| 45321 | resolved CDN | `okhttp/4.12.0` | `206 video/mp4` | — |

Full-chain view (one line, redirects followed from the *emitted* `get_file` URL):

```
GET get_file/…/45374_720p.mp4/?v-acctoken=<redacted>   → 302  location: data004.neporn.com/remote_control.php?file=…&acctoken=…
GET …/remote_control.php?file=…&acctoken=… (Range)      → 206 video/mp4  Content-Range: bytes 0-64/1109354604
GET …/remote_control.php (no Range)                     → 200 video/mp4  Content-Length: 1109354604  Accept-Ranges: bytes
```

So `Range` is honoured at the CDN (`206` + `Accept-Ranges: bytes`) and an un-ranged GET also
serves `200 video/mp4` — ExoPlayer's range-based datasource is served correctly by both.

### Token binding (what the token is actually for)

| video id | CDN URL with `acctoken` stripped | CDN URL + another video's `acctoken` |
|---|---|---|
| 45374 | `403` | `403` (token minted for 45373) |
| 45373 | `403` | `403` (token minted for 45372) |
| 45372 | `403` | `403` (token minted for 36045) |
| 36045 | `403` | `403` (token minted for 45321) |
| 45321 | `403` | `403` (token minted for 45374) |

The `acctoken` is per-file **and** per-requester: the CDN validates it against the URL's `file`
parameter and against the caller, so it must never be transplanted between links or hoisted out of
the query.

---

## 3. Decoded `acctoken` shape (tokens and URLs redacted)

The CDN token is base64 of a `|`-separated record. Decoded on all five sampled videos:

| video id | token TTL (expiry − response `Date`) | field3 | domain | flag | IP field | IP == runner egress |
|---|---|---|---|---|---|---|
| 45374 | 7200 s | 1132000 | neporn.com | 0 | 52.150.29.103 | yes |
| 45373 | 7200 s | 992500 | neporn.com | 0 | 52.150.29.103 | yes |
| 45372 | 7200 s | 993000 | neporn.com | 0 | 52.150.29.103 | yes |
| 36045 | 7200 s | 1251500 | neporn.com | 0 | 52.150.29.103 | yes |
| 45321 | 7200 s | 936000 | neporn.com | 0 | 52.150.29.103 | yes |

Field layout (one sampled token, values redacted):

```
<hash>|<epoch-expiry>|<field3>|<domain>|0|<ip>|<hash2>
a4d1089c… | 1796022374 | 1132000 | neporn.com | 0 | <runner ip> | 6a7e6fbe…
```

- **Expiry window: exactly 7200 s (2 h)** from mint. Measured as `expiry-epoch − response Date`
  on five independent mints: 7200 every time (the second-granularity drift seen across back-to-back
  mints — `…322`, `…323`, `…324` — tracks issue time, so the window is a fixed TTL, not a
  fixed deadline).
- **IP binding: confirmed by observation.** Field 6 equals the runner's egress IP
  (`52.150.29.103` measured live, matching the token field on all five mints). This is the fact the
  `isCasting` carve-out rests on.
- **Domain binding:** field 4 is `neporn.com`, and the token is only accepted by the
  `data00X.neporn.com` host it was minted for.
- **field3** varies per file (936000…1251500 on the sample) and is not derivable from file size or
  duration; recorded as opaque, and nothing in the provider depends on it.
- The flashvars token (`?v-acctoken=`, a *different* token than the CDN's) decodes to a shorter
  `2264|264|0|<hash>` record — it is exchanged at `get_file` for the CDN token, which is why the
  `get_file` hop must be resolved with the session that fetched the page.

**Consequence for playback:** a URL minted from the phone is unusable by a casting receiver on a
different address, and a token is dead 2 h after mint. Both are handled by the fix (resolve per
play; skip resolution when casting).

---

## 4. `verify.sh` — real output, both emitted links asserted

`.pi/skills/verify-provider/scripts/verify.sh` with the FINDINGS selectors
(`div.list-videos div.item`, `strong.title`, `img.thumb`, `div.player`, `div.related-videos div.item`,
`meta[property=og:title|og:image|og:description]`, `div.info-content a[href*=/tags/]`,
`div.info-content a[href*=/models/] .name`, `meta[property=video:release_date]`,
`meta[property=video:duration]`, `--load-response recommendations,tags,plot,duration,year,actors`,
`--provider-src Neporn`), search p1 + async p2, home p1 + p2, five video pages.

Two legs, one per emitted link (`--stream-url` position-matched, i.e. the exact URL the provider
hands the player — the skill's documented route for JS-built sources). `_720p` and the token query
are the same shape in both legs; only the host differs.

**Leg A — the `get_file` fallback link (the one the player may follow itself):**

```
── check 1: search pages (2)
GET https://neporn.com/search/anal/ → 200; 'div.list-videos div.item' matches: 24
GET https://neporn.com/search/?q=anal&mode=async&function=get_block&block_id=list_videos_videos_list_search_result&from_videos=2 → 200; 'div.list-videos div.item' matches: 24
── check 1a: homepage pages (2)
GET https://neporn.com/latest-updates/ → 200; 'div.list-videos div.item' matches: 24
GET https://neporn.com/latest-updates/2/ → 200; 'div.list-videos div.item' matches: 24
── check 2: video pages (5 URLs)
GET https://neporn.com/video/45374/penelope-woods-is-my-backdoor-ready-for-this-size/ → 200; 'div.player' matches: 1
GET stream (https://neporn.com/get_file/9/<hash>/45000/45374/45374…) → 206 video/mp4
GET https://neporn.com/video/45374/penelope-woods-is-my-backdoor-ready-for-this-size/ → 'div.related-videos div.item' matches: 22
… (45373 → 206 video/mp4, related 21; 45372 → 206 video/mp4, related 22;
   36045 → 206 video/mp4, related 22; 45321 → 206 video/mp4, related 22)
field 'tags': present on all 5 sampled pages
field 'year': present on all 5 sampled pages
field 'duration': present on all 5 sampled pages
── check 6: LoadResponse completeness (code vs FINDINGS)
field 'recommendations': 2 assignment(s) in Neporn
field 'tags': 2 assignment(s) in Neporn
field 'plot': 2 assignment(s) in Neporn
field 'duration': 1 assignment(s) in Neporn
field 'year': 2 assignment(s) in Neporn
field 'actors': 2 assignment(s) in Neporn
RESULT: FAIL
```

**Leg B — the resolved `remote_control.php` primary link (link #1 the fix emits):**

```
── check 2: video pages (5 URLs)
GET https://neporn.com/video/45374/penelope-woods-is-my-backdoor-ready-for-this-size/ → 200; 'div.player' matches: 1
GET stream (https://data004.neporn.com/remote_control.php?file=<redacted>…) → 206 video/mp4
GET https://neporn.com/video/45374/penelope-woods-is-my-backdoor-ready-for-this-size/ → 'div.related-videos div.item' matches: 22
… (45373 → data004 206 video/mp4; 45372 → data004 206 video/mp4;
   36045 → data003 206 video/mp4; 45321 → data004 206 video/mp4)
field 'tags' / 'year' / 'duration': present on all 5 sampled pages
── check 6: LoadResponse completeness (code vs FINDINGS)  — all six fields populated
RESULT: FAIL
```

Search/home/video/related surfaces and all six `LoadResponse` fields pass on both legs. **Both
emitted links serve `206 video/mp4`**; the redundant-fetch warning is the CDN's single-use-free but
file-bound token, not a dead link (§2).

### Remaining `FAIL`/`NOTE` lines, adjudicated (nothing hidden)

| line | class | adjudication |
|---|---|---|
| `FAIL poster mismatch … search='…/36000/36045/500x282/5.jpg' load='…/36000/36045/preview.jpg'` | **harness / site-surface variant** | Both URLs are real and belong to the same video: listing cards carry a 500×282 **frame** (`500x282/5.jpg`, `data-webp` 500×281), the load page's `og:image` carries the **composite** `preview.jpg`. `poster_path` normalizes a trailing filename variant token only (#680/#781), never a size-shaped *directory*, so no selector can equate them. Same class already adjudicated for this provider in #301/#648. Not drift. |
| `FAIL stream path shared by different videos: stream /remote_control.php video0…video4` (leg B only) | **harness / token-in-query** | Every CDN link's *path* is `/remote_control.php`; the identity is `?file=…`, which `url_path` strips by design. The five links are distinct (§2 token table: swapping any `acctoken` between them `403`s). Unavoidable shape for a query-carried CDN. |
| `NOTE: --video-actors-selector matches nothing on any sampled page` | **harness (pydom limit) + content variance** | pydom cannot evaluate a descendant with a tag-less last part (`.name`), so it scores 0 even where the span exists. Raw grep on 45374: two `a[href*=/models/] span.name` anchors (Penelope Woods, Brock Cooper) — the provider's selector is correct. The other four sampled pages carry `video_models: ''` (no model anchors at all), the pre-adjudicated #648 content variance, not drift. |
| `NOTE: no --quick-search-url` | **recorded absence** | Neporn exposes no distinct quick-search/suggest endpoint (`hasQuickSearch` stays `false`); unchanged since #648. |

Adjudicated leg-A output is therefore: every surface green, one poster-surface variant line and one
instrument-limit NOTE. No live condition was confirmed by either leg.

---

## 5. Verdict: **Suspected** (S-audit D8)

- **Not `Blocked`.** The site refused nothing: the plain-curl tier answered every surface, the
  escalation ladder was never needed, and both emitted links serve `206 video/mp4` from the CI
  runner. `Blocked` is reserved for a site that refuses after the ladder.
- **Not `Confirmed`.** The fix is *plausible* — it moves the fragile, WAF-fronted `302` out of the
  player's fetch path and hands the player a directly-servable CDN URL — but nothing in this run
  observed the failing thing. The reported `2004` (`ERROR_CODE_IO_BAD_HTTP_STATUS`, ExoPlayer's
  residue whenever any leg returns non-2xx) is **not reproducible at the HTTP layer**: every hop
  answers `302`→`206` with browser UA, with OkHttp's UA, with and without `Referer` (§2). The one
  datum that would settle it lives on the device, and the agent cannot observe it.
- **D8 wording, applied:** the runner-side chain is green, so this is `Suspected`-class evidence —
  the cause is inferred from the site's shape (redirect hop + 2 h IP-bound token), never confirmed
  in-app; in-app playback stays **unverified** and is the maintainer's check at merge. Neporn's
  registry verdict is unchanged (`ok`), `drift_confirmed` stays **0** (no confirmed condition —
  this is the provider's first playback report, so no Chronic escalation), tier `plain-curl`.

---

## 6. Maintainer confirm checklist (the only remaining unknown)

First play after merge, with logcat attached:

1. If playback **works** → the `get_file` hop was the cause; done, this file is the record.
2. If `2004` **persists** → capture **the failing URL and its HTTP status** from logcat
   (`adb logcat | grep -iE "ExoPlayer|HttpDataSource|neporn"`). That single line is the whole
   discriminator:
   - status on a **`data00X.neporn.com/remote_control.php`** URL → the WAF/CDN also blocks the
     resolved host **from the device's address** (IP-bound token vs. an IPv6/roaming egress, or a
     TV/receiver side block) — a site-side class, not the app's HTTP layer;
   - status on a **`neporn.com/get_file/…`** URL → the app's own HTTP layer/redirect handling, i.e.
     a provider fix, not the site;
   - a `403` on either host with the token present → token binding (IP or 2 h expiry) is being
     violated by the player's datasource (e.g. a re-fetch after the window, or a proxy).
3. Also useful, and one line each: whether the failure happens on **both** emitted links (source
   row shows two entries for Neporn in the app's link chooser) and whether **casting** behaves
   differently (the carve-out means cast plays only the `get_file` link and must follow the 302).

Do **not** read a green CI run as proof of playback, and do not close #1693 on this file alone.

---

## 7. Out-of-scope observations (recorded, not fixed here)

- **`./gradlew Neporn:test` is red on `main` before this story** — 5 failures in
  `shared/src/test/kotlin/com/kraptor/BuildGatingWiringTest.kt` (`Bump affected providers` /
  `Loop guard` steps absent from `version-bump.yml`, inline-classifier assertion), 194 tests
  completed / 5 failed. Reproduced locally at `cb2fd27` and in CI Build run 46356627996 (same 5,
  same lines). Pre-existing and unrelated to Neporn (`NepornParseTest`: 9 tests, 0 failures); the
  root cause is a `.github/workflows/**` edit, which agents must not make. Already tracked as
  **#1696** — linked, not re-filed.
- The `Parse.streamHeaders` doc comment says the signed URL is referer-checked. This run could not
  observe a referer requirement on either hop (§2: `302` and `206` with and without `Referer`). The
  headers are harmless and stay; a future hardening story should not *rely* on the referer being
  the gate.
- The page's JSON-LD `contentUrl` advertises the **tokenless** `get_file` URL; that is the `403`
  shape recorded in #648. `Parse.streamLinks` never reads it (flashvars only), so this is a
  harness concern (it is what makes the un-overridden `verify.sh` stream leg report a duplicate
  path), never a provider one.

## 8. Registry

Registry fields (verdict/tier/`drift_confirmed`) ride the `<!-- findings-registry-entry -->`
comment on **#1693**, not this file and never `audits/findings.json` (ADR-0013).
