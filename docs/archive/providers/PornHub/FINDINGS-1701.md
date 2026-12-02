# FINDINGS — PornHub playback (`2004 ERROR_CODE_IO_BAD_HTTP_STATUS`, #1701)

Story **S1 of 3** of the #1701 spec (`[spec] S1 — Evidence: segment-level gate matrix + playlist
Parse seam`). This file is the evidence record S2's fix and S3's close-out build on: it replaces
the guess about *where* playback dies with a recorded transcript, and it names the instrument gap
that let the defect survive the last deep pass. **No behaviour changed in S1** — `loadLinks`
emits exactly what it emitted before; the `Parse` seams added here are consumed by S2.

**Probe:** 2026-12-02, ~02:40–02:50 UTC, from the GitHub Actions runner.
**Egress:** `3.42.157.107` (AWS, `us-east-1`; `api.ipify.org` answered that address immediately
before the matrix ran, and again after the isolation rows). Every claim below is from that one
address. The `/video` listing is geo/egress-gated (FINDINGS §Risks), and the signed tokens are
IP-bound (`ip=` / `ipa=1`, ~2 h `validfrom`/`validto`), so this transcript cannot be replayed from
another egress — re-probe from your own before contradicting it.
**Videos:** `6ae88b7023d64` and `6ac284a7966b7` — the same two the round-1 probe used.
**Client:** `curl/8.5.0` unless a row names a UA. The mp4 rows use
`Range: bytes=0-1048575` (1 MiB) so the read stays bounded; a healthy answer there is `206`
(partial), a gated one `404` / `410`. Segment rows are unbounded full GETs.

## Gate matrix

Each video was fetched twice — once until the CDN handed out signing style A (`ev-h`), once until
it handed out style B (`hv-h`) — because the style is per page fetch and the lottery is still live:

| video | style A (`ev-h`) capture | style B (`hv-h`) capture |
|---|---|---|
| `6ae88b7023d64` | page fetch #4 | page fetch #2 |
| `6ac284a7966b7` | page fetch #2 | page fetch #1 |

Long signed URLs are elided with `…` for width; the master and child URLs in full are in the
fixtures below and in `PornHubStreamLinksParseTest`.

The 720p rung was used for every chain, the same rung the provider sorts last. `Referer` is the
watch page (`https://www.pornhub.com/view_video.php?viewkey=…`), `Origin` is
`https://www.pornhub.com`, and the browser UA is
`Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36`.

### Video `6ae88b7023d64` — style A (`ev-h.phncdn.com`)


**master playlist** — `https://ev-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/master.m3u8?validfrom=1796175964&val…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 200 | application/vnd.apple.mpegurl | 233 |
| `Referer` only | 200 | application/vnd.apple.mpegurl | 233 |
| `Referer`+`Origin` | 200 | application/vnd.apple.mpegurl | 233 |
| `Referer`+`Origin`+browser UA | 200 | application/vnd.apple.mpegurl | 233 |
| `Referer`+`Origin`+`okhttp/4.12.0` | 200 | application/vnd.apple.mpegurl | 233 |
| `Referer`+`Origin`+`Lavf/60.16.100` | 200 | application/vnd.apple.mpegurl | 233 |

**child variant playlist (resolved from the master's relative URI)** — `https://ev-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/index-v1-a1.m3u8?validfrom=179617596…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 200 | application/vnd.apple.mpegurl | 7895 |
| `Referer` only | 200 | application/vnd.apple.mpegurl | 7895 |
| `Referer`+`Origin` | 200 | application/vnd.apple.mpegurl | 7895 |
| `Referer`+`Origin`+browser UA | 200 | application/vnd.apple.mpegurl | 7895 |

**first `.ts` segment** — `https://ev-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/seg-1-v1-a1.ts?validfrom=1796175964&…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 410 | text/html | 136 |
| `Referer` only | 410 | text/html | 136 |
| `Referer`+`Origin` | 410 | text/html | 136 |
| `Referer`+`Origin`+browser UA | 200 | video/MP2T | 2689528 |
| `Referer`+`Origin`+`okhttp/4.12.0` | 410 | text/html | 136 |
| `Referer`+`Origin`+`Lavf/60.16.100` | 410 | text/html | 136 |

_child body: 7895 bytes, 64 segment lines; first segment URI `seg-1-v1-a1.ts?validfrom=1796175964&validto=1796183164&ipa=1&hdl=-1&hash=t6uuY6nh7juTsR8cGNhInSmycQk`_


**`/video/get_media` JSON (the fallback hop)** — `https://www.pornhub.com/video/get_media?s=eyJrIjoiNWVmMjMwMDExYmNlYzJjZWIxNTRiZWE0MTk4OGY1MzExOTBjNzk4ODI3NjM2M2Q5Y2Y5Yz…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 200 | application/json; charset=utf-8 | 1440 |
| `Referer` only | 200 | application/json; charset=utf-8 | 1440 |
| `Referer`+`Origin` | 200 | application/json; charset=utf-8 | 1440 |
| `Referer`+`Origin`+browser UA | 200 | application/json; charset=utf-8 | 1446 |

**resolved mp4 leg (`ev.phncdn.com` … 720P)** — `https://ev.phncdn.com/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4?validfrom=1796176011&validto=1796183211&ra…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 410 | text/html | 136 |
| `Referer` only | 410 | text/html | 136 |
| `Referer`+`Origin` | 410 | text/html | 136 |
| `Referer`+`Origin`+browser UA | 206 | video/mp4 | 1048576 |
| `Referer`+`Origin`+`okhttp/4.12.0` | 410 | text/html | 136 |
| `Referer`+`Origin`+`Lavf/60.16.100` | 410 | text/html | 136 |

_mp4 rows use `Range: bytes=0-1048575` (1 MiB) so the read stays bounded; a healthy answer is `206` (partial), a gated one `404`/`410`._


### Video `6ae88b7023d64` — style B (`hv-h.phncdn.com`)


**master playlist** — `https://hv-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/master.m3u8?h=VLUIAQ72VOwpYyorjMOtC2…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 410 | text/plain | 1 |
| `Referer` only | 410 | text/plain | 1 |
| `Referer`+`Origin` | 410 | text/plain | 1 |
| `Referer`+`Origin`+browser UA | 410 | text/plain | 1 |
| `Referer`+`Origin`+`okhttp/4.12.0` | 410 | text/plain | 1 |
| `Referer`+`Origin`+`Lavf/60.16.100` | 410 | text/plain | 1 |

_master body is not a playlist (1 bytes: ``) — chain ends here; the provider must take the `/video/get_media` fallback._


**`/video/get_media` JSON (the fallback hop)** — `https://www.pornhub.com/video/get_media?s=eyJrIjoiMWYzYTNmZWI1NzZmYzYxZGRlOGU4YWNjZmUzZWJhNGU2MWY4NzNkY2NmYjRmYzVlNTNlMW…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 200 | application/json; charset=utf-8 | 1446 |
| `Referer` only | 200 | application/json; charset=utf-8 | 1446 |
| `Referer`+`Origin` | 200 | application/json; charset=utf-8 | 1446 |
| `Referer`+`Origin`+browser UA | 200 | application/json; charset=utf-8 | 1446 |

**resolved mp4 leg (`ev.phncdn.com` … 720P)** — `https://ev.phncdn.com/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4?validfrom=1796176012&validto=1796183212&ra…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 410 | text/html | 136 |
| `Referer` only | 410 | text/html | 136 |
| `Referer`+`Origin` | 410 | text/html | 136 |
| `Referer`+`Origin`+browser UA | 206 | video/mp4 | 1048576 |
| `Referer`+`Origin`+`okhttp/4.12.0` | 410 | text/html | 136 |
| `Referer`+`Origin`+`Lavf/60.16.100` | 410 | text/html | 136 |

_mp4 rows use `Range: bytes=0-1048575` (1 MiB) so the read stays bounded; a healthy answer is `206` (partial), a gated one `404`/`410`._


### Video `6ac284a7966b7` — style A (`ev-h.phncdn.com`)


**master playlist** — `https://ev-h.phncdn.com/hls/c6541/videos/202610/04/64657815/720P_4000K_64657815.mp4/master.m3u8?validfrom=1796175971&val…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 200 | application/vnd.apple.mpegurl | 233 |
| `Referer` only | 200 | application/vnd.apple.mpegurl | 233 |
| `Referer`+`Origin` | 200 | application/vnd.apple.mpegurl | 233 |
| `Referer`+`Origin`+browser UA | 200 | application/vnd.apple.mpegurl | 233 |
| `Referer`+`Origin`+`okhttp/4.12.0` | 200 | application/vnd.apple.mpegurl | 233 |
| `Referer`+`Origin`+`Lavf/60.16.100` | 200 | application/vnd.apple.mpegurl | 233 |

**child variant playlist (resolved from the master's relative URI)** — `https://ev-h.phncdn.com/hls/c6541/videos/202610/04/64657815/720P_4000K_64657815.mp4/index-v1-a1.m3u8?validfrom=179617597…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 200 | application/vnd.apple.mpegurl | 16973 |
| `Referer` only | 200 | application/vnd.apple.mpegurl | 16973 |
| `Referer`+`Origin` | 200 | application/vnd.apple.mpegurl | 16973 |
| `Referer`+`Origin`+browser UA | 200 | application/vnd.apple.mpegurl | 16973 |

**first `.ts` segment** — `https://ev-h.phncdn.com/hls/c6541/videos/202610/04/64657815/720P_4000K_64657815.mp4/seg-1-v1-a1.ts?validfrom=1796175971&…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 410 | text/html | 136 |
| `Referer` only | 410 | text/html | 136 |
| `Referer`+`Origin` | 410 | text/html | 136 |
| `Referer`+`Origin`+browser UA | 200 | video/MP2T | 571896 |
| `Referer`+`Origin`+`okhttp/4.12.0` | 410 | text/html | 136 |
| `Referer`+`Origin`+`Lavf/60.16.100` | 410 | text/html | 136 |

_child body: 16973 bytes, 140 segment lines; first segment URI `seg-1-v1-a1.ts?validfrom=1796175971&validto=1796183171&ipa=1&hdl=-1&hash=IivhvL5acFQ7OKA0S6Uw92lAvbw`_


**`/video/get_media` JSON (the fallback hop)** — `https://www.pornhub.com/video/get_media?s=eyJrIjoiYjE1MGQ5ZjNlMzhmZjQ1YThjZWYxYmI2NmViZDdhMmFjY2ZiYWQ0N2UwOWNhZjRiMzA3Y2…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 200 | application/json; charset=utf-8 | 1442 |
| `Referer` only | 200 | application/json; charset=utf-8 | 1442 |
| `Referer`+`Origin` | 200 | application/json; charset=utf-8 | 1446 |
| `Referer`+`Origin`+browser UA | 200 | application/json; charset=utf-8 | 1446 |

**resolved mp4 leg (`ev.phncdn.com` … 720P)** — `https://ev.phncdn.com/c6541/videos/202610/04/64657815/720P_4000K_64657815.mp4?validfrom=1796176018&validto=1796183218&ra…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 410 | text/html | 136 |
| `Referer` only | 410 | text/html | 136 |
| `Referer`+`Origin` | 410 | text/html | 136 |
| `Referer`+`Origin`+browser UA | 206 | video/mp4 | 1048576 |
| `Referer`+`Origin`+`okhttp/4.12.0` | 410 | text/html | 136 |
| `Referer`+`Origin`+`Lavf/60.16.100` | 410 | text/html | 136 |

_mp4 rows use `Range: bytes=0-1048575` (1 MiB) so the read stays bounded; a healthy answer is `206` (partial), a gated one `404`/`410`._


### Video `6ac284a7966b7` — style B (`hv-h.phncdn.com`)


**master playlist** — `https://hv-h.phncdn.com/hls/c6541/videos/202610/04/64657815/720P_4000K_64657815.mp4/master.m3u8?h=pZe5iKhFSk0SD7WJyXd%2B…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 410 | text/plain | 1 |
| `Referer` only | 410 | text/plain | 1 |
| `Referer`+`Origin` | 410 | text/plain | 1 |
| `Referer`+`Origin`+browser UA | 410 | text/plain | 1 |
| `Referer`+`Origin`+`okhttp/4.12.0` | 410 | text/plain | 1 |
| `Referer`+`Origin`+`Lavf/60.16.100` | 410 | text/plain | 1 |

_master body is not a playlist (1 bytes: ``) — chain ends here; the provider must take the `/video/get_media` fallback._


**`/video/get_media` JSON (the fallback hop)** — `https://www.pornhub.com/video/get_media?s=eyJrIjoiOTg3YmI4ZWI0MTFiMjBmZjA4OWRhNTI5ODA0ZmFlYjRjNWNlZjEzODViN2Y5NGQxNTE3OT…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 200 | application/json; charset=utf-8 | 1446 |
| `Referer` only | 200 | application/json; charset=utf-8 | 1446 |
| `Referer`+`Origin` | 200 | application/json; charset=utf-8 | 1446 |
| `Referer`+`Origin`+browser UA | 200 | application/json; charset=utf-8 | 1446 |

**resolved mp4 leg (`ev.phncdn.com` … 720P)** — `https://ev.phncdn.com/c6541/videos/202610/04/64657815/720P_4000K_64657815.mp4?validfrom=1796176019&validto=1796183219&ra…`

| headers | code | content-type | bytes |
|---|---|---|---|
| no headers | 410 | text/html | 136 |
| `Referer` only | 410 | text/html | 136 |
| `Referer`+`Origin` | 410 | text/html | 136 |
| `Referer`+`Origin`+browser UA | 206 | video/mp4 | 1048576 |
| `Referer`+`Origin`+`okhttp/4.12.0` | 410 | text/html | 136 |
| `Referer`+`Origin`+`Lavf/60.16.100` | 410 | text/html | 136 |

_mp4 rows use `Range: bytes=0-1048575` (1 MiB) so the read stays bounded; a healthy answer is `206` (partial), a gated one `404`/`410`._

## What the matrix says

1. **The playlists are ungated.** Master and child variant answer `200
   application/vnd.apple.mpegurl` to every header set, including no headers at all — on both
   signing styles that are alive. `isPlayable` (`PornHub.kt`, master-only probe) therefore returns
   `true` for a link whose *media* cannot be fetched. That is the defect class: **we verify the top
   of the chain and hand the player the bottom of it.**
2. **The media fetch is gated twice, and `Referer` alone is not enough.** Round 1 recorded
   `Referer` only → `206`. Today `Referer` only → **`410 text/html` (136 bytes)**, and a browser UA
   with no `Referer` → **`404 text/html` (213 bytes)**. Only **`Referer` + a non-`okhttp`/non-`Lavf`
   UA** returns the bytes. This is the single most load-bearing correction in this file for S2: a
   header map that carries `Referer` but leaves the player's UA alone would not have fixed
   playback.
3. **`Origin` is not load-bearing.** `Referer` + browser UA answers `200`/`206` with or without it.
   It is still sent (`Parse.streamHeaders`) because the Neporn precedent (#1697) sends it and it
   costs nothing — not because the CDN checks it.
4. **Style B dies at the master, for every header set** (`410 text/plain`, 1-byte body) — headers
   cannot revive it. The existing `/video/get_media` fallback is what makes a style-B page playable,
   and its own mp4 leg is gated exactly like a segment. **S2 must preserve that fallback.**
5. **The `/video/get_media` hop itself is ungated** (`200 application/json`, ~1.4 KB) but needs the
   watch page's session cookies — a cookie-less GET answers `[]`, as the provider's comment already
   records.

## Header / UA isolation (same egress, same token window)

The four-row matrix above cannot say *which* header carries the gate, so the segment and the mp4
leg were re-probed one variable at a time. `6ae88b7023d64`, style A, 720p rung:


**first `.ts` segment** — `https://ev-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/seg-1-v1-a1.ts?v…`

| headers / UA | code | content-type | bytes |
|---|---|---|---|
| curl UA only (no headers) | 410 | text/html | 136 |
| browser UA only | 404 | text/html | 213 |
| browser UA + `Origin` | 404 | text/html | 213 |
| browser UA + `Referer` | 200 | video/MP2T | 2689528 |
| browser UA + `Referer` + `Origin` | 200 | video/MP2T | 2689528 |
| `ExoPlayerLib/2.19.1` + `Referer` + `Origin` | 200 | video/MP2T | 2689528 |
| `stagefright/1.2 (Linux;Android 13)` + `Referer` + `Origin` | 200 | video/MP2T | 2689528 |
| `okhttp/4.12.0` + `Referer` + `Origin` | 410 | text/html | 136 |
| `Lavf/60.16.100` + `Referer` + `Origin` | 410 | text/html | 136 |

**mp4 leg (1 MiB Range)** — `https://ev.phncdn.com/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4?validfrom=1796176011&v…`

| headers / UA | code | content-type | bytes |
|---|---|---|---|
| curl UA only (no headers) | 410 | text/html | 136 |
| browser UA only | 404 | text/html | 213 |
| browser UA + `Origin` | 404 | text/html | 213 |
| browser UA + `Referer` | 206 | video/mp4 | 1048576 |
| browser UA + `Referer` + `Origin` | 206 | video/mp4 | 1048576 |
| `ExoPlayerLib/2.19.1` + `Referer` + `Origin` | 206 | video/mp4 | 1048576 |
| `stagefright/1.2 (Linux;Android 13)` + `Referer` + `Origin` | 206 | video/mp4 | 1048576 |
| `okhttp/4.12.0` + `Referer` + `Origin` | 410 | text/html | 136 |
| `Lavf/60.16.100` + `Referer` + `Origin` | 410 | text/html | 136 |

Reading the isolation table:

- **`Referer` is required.** Browser UA without it → `404` (the nginx "no referer" answer), with it
  → `200 video/MP2T` / `206 video/mp4`.
- **A non-`okhttp`/non-`Lavf` UA is required.** `okhttp/4.12.0` and `Lavf/60.16.100` with a perfectly
  good `Referer` → `410 text/html` (136 bytes, nginx `410 Gone`). That is the UA gate as evidence
  rather than folklore.
- **The player's own UA passes.** `ExoPlayerLib/2.19.1` and `stagefright/1.2 (Linux;Android 13)` both
  get the bytes with a `Referer`. So the UA gate is *not* a statement that ExoPlayer is refused —
  it is a statement that any client whose UA is `okhttp`/`Lavf` (an external player, a cast
  receiver, a build that sets OkHttp's default) is refused, and that a link carrying an explicit
  browser UA is safe on every client.
- **`Origin` changes nothing** (rows 3 vs 5).

## Signing-style lottery (unchanged)

Both styles were observed for both videos within the same session, minutes apart, on the same
egress: style A `ev-h` → `200` on the master, style B `hv-h` → `410` on the master with a 1-byte
`text/plain` body. The provider's existing `playableHls` → `/video/get_media` fallback is what makes
style B playable at all, and the matrix shows the fallback's own mp4 leg obeys the same
`Referer` + UA gate as a segment. **Nothing here justifies replacing that fallback.**

## Fixtures (new, under `PornHub/src/test/resources/`)

| fixture | shape | provenance |
|---|---|---|
| `master-relative-child.m3u8` | one `#EXT-X-STREAM-INF` + a **relative** child URI that carries the signature query (`index-v1-a1.m3u8?validfrom=…&hash=…`) | verbatim live master, `6ae88b7023d64`, style A |
| `child-variant.m3u8` | `#EXT-X-TARGETDURATION`/`#EXT-X-PLAYLIST-TYPE:VOD` media playlist, 64 `#EXTINF` segments, first `seg-1-v1-a1.ts?validfrom=…` | verbatim child variant of that master |
| `master-absolute-child.m3u8` | the same `#EXT-X-STREAM-INF` line with the child URI **absolutised** | shape variant, **not** a live capture — the live chain only produced relative children, and the resolver must not assume it always will |

The live child URI is a path **plus** a query, which is the important resolver case: the query has
to survive while the master's own filename is replaced. A query-only reference (`?validfrom=…`, no
path) is the third shape the resolver accepts; it is covered by an inline unit-test body rather
than a fixture because the live chain never produced one. The first segment's response head (code
+ content-type) is evidence in §Gate matrix, not a fixture — bodies are not needed.

## Instrument gap — why S27 of #1354 missed this

S27 of #1354 (2026-11-26) verified **51/51 HLS masters** plus the `/video/get_media` mp4 leg at the
**top** of the chain, and never a segment. The master is exactly the hop that is *not* gated, so a
51/51 pass is fully compatible with every segment answering `410`. The verification instrument
stopped one hop short of the gate: `verify.sh` and the S27 sweep both treat "the playlist URL
answers 2xx" as "the source plays", which is the same assumption `isPlayable` makes.

This is an **instrument gap, not a drift claim** — the registry verdict stays `ok-drift` and
`audits/findings.json` is untouched (ADR-0013). The durable fix for the instrument is S2's
chain-level probe (master → child variant → first segment); S3 re-runs the same matrix post-fix and
records it here.

## What S1 changed (and what it deliberately did not)

**Added to `Parse`** (pure, no HTTP — ADR-0005, tested red → green in
`PornHubStreamLinksParseTest`):

- `Parse.streamHeaders(pageUrl)` → `Referer` (the watch page), `Origin` (that page's origin),
  `User-Agent` (`Parse.USER_AGENT`, one browser constant). Neporn's shape (`Neporn.kt:207`).
- `Parse.playlistUri(body, baseUrl)` → first child URI, resolving relative, absolute and
  query-only references, and returning `null` for anything that is not an `#EXTM3U` playlist (the
  style-B `410` body is one byte — it must never resolve into a URL). `java.net.URI.resolve` gets
  the query-only case wrong (it drops the last path segment), so that branch is spelled out.
- `Parse.streamLinks(flashvarsJson, pageUrl)` → ordered `StreamLink(url, name, quality, headers)`,
  wrapping the existing `hlsStreams` ladder so `linkName`/`qualityOf` labels are unchanged.

**Untouched:** `hlsStreams`, `getMediaStreams`, `getMediaUrl`, `qualityOf`, `playableHls`,
`loadLinks`, `isPlayable` — S2 keeps using all of them. No `shared/` change (`phncdn` appears in no
other provider), no root `build.gradle.kts` change, no `version =` line (ADR-0022).

## What S2 inherits from this file

- One `Parse.streamHeaders(data)` map, set as `this.headers` **and** `this.referer = data` on both
  the `M3U8` and the `VIDEO` callbacks — the `Referer` alone is provably insufficient (row 2 of
  §What the matrix says).
- A chain probe: master → `Parse.playlistUri` → child variant → first segment, with the same header
  set and `Range: bytes=0-1023` on the segment (bounded-bytes precedent:
  `shared/src/main/kotlin/com/kraptor/HostAdapters.kt:411`). A leg that fails any hop is not
  emitted; an all-legs failure falls through to the unchanged `/video/get_media` path.
- Do not touch the style-A/style-B fallback: the lottery is live (both styles observed in one
  session) and style B is unfixable by headers.

## Risks / watch-items carried forward

- **UA string drift.** `Parse.USER_AGENT` is frozen; the measured behaviour is recorded here
  (`okhttp`/`Lavf` → `410`, browser / `ExoPlayerLib` / `stagefright` → bytes) so a future `410` is
  diagnosable rather than mysterious.
- **Token expiry.** `validfrom`/`validto` are ~2 h and IP-bound; a chain probe adds two small GETs
  inside that window, with no retry loop — a failed probe falls back rather than throwing.
- **Casting is out of scope.** The token carries `ip=<requester>&ipa=1`, so a phone-minted URL
  cannot serve a TV receiver on another address. Headers cannot fix that; `isCasting` behaviour is
  unchanged and S3 records the exclusion.
- **The reporter's environment was never supplied** (logcat line, failure timing, player, network).
  This transcript is the justification for the fix, not a confirmed reproduction of #1701 — S3 says
  so plainly.
