# FINDINGS — PornHub playback (`2004 ERROR_CODE_IO_BAD_HTTP_STATUS`, #1701)

Stories **S1–S3** of the #1701 spec. **S1** (`[spec] S1 — Evidence: segment-level gate matrix +
playlist Parse seam`) replaced the guess about *where* playback dies with a recorded transcript and
named the instrument gap that let the defect survive the last deep pass; **S2** (`[spec] S2 — Fix:
headers on both legs + chain-level probe in loadLinks`) shipped the fix; **S3** (this close-out)
re-ran the chain post-fix and records the live transcript below. **No behaviour changed in S1** —
`loadLinks` emitted exactly what it emitted before; the `Parse` seams added there are what S2
consumed. This file is the archived record; no provider-level `FINDINGS.md`/`VERIFICATION.md` run
report exists.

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

## Root cause (stated once)

Two independent defects met at the same player-facing link:

1. **The probe was at the wrong end of the chain.** `PornHub.isPlayable` fetched the **master**
   playlist only. The master is the hop the media CDN leaves ungated (every row of §Gate matrix:
   `200` with or without headers), so a master-only `2xx` said `true` for a link whose first
   segment answered `410`. The player then fetched the segment and surfaced
   `2004 ERROR_CODE_IO_BAD_HTTP_STATUS`. The provider verified the top of the chain and handed the
   player the bottom of it.
2. **The emitted links carried no media headers.** `loadLinks` set no `Referer` and left the
   client's User-Agent alone. The media CDN (`ev*.phncdn.com`, `ev.phncdn.com`) requires **both**
   a `Referer` (the watch page — browser UA without it answers `404`) and a **non-`okhttp` /
   non-`Lavf`** UA (`410` otherwise; §Header / UA isolation). `Referer` alone is not enough, so a
   header map that fixed only the referer would not have restored playback.

The `/video/get_media` fallback was not the defect: it answers `200 application/json` but needs the
watch page's session cookies, and its resolved **mp4 leg obeys the same gate** as the segment
(§Gate matrix). The dead signing style (style B) is a separate, header-unfixable shape that must
keep falling through to that fallback.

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

## Why structural hardening, not another selector swap

`AGENTS.md`'s recurrence rule: three or more closed drift/broken-provider issues oblige a
structural fix on the next `ai-fix`, never another point-in-time selector swap. PornHub has **four**
closed breakages — **#1468** (blank thumbnails), **#1490** (search pagination), **#1524** (search
pagination re-probe), **#1574** (search normalisation). Two of the four — **#1490** and **#1524** —
resolved to **no provider-side defect**; the other two were each fixed provider-side (**#1468** by
`Parse.posterHeaders` in #1472, **#1574** by `Parse.normaliseQuery` plus the echo retry) and neither
fix regressed. On that evidence the drift count does not meet the **Chronic** threshold;
`audits/findings.json` records `"chronic": false` for PornHub, and removal stays a maintainer
decision (`ai-remove`). (#1701 is the fifth report and is still open, so it does not add to the
closed count yet.)

The *fix shape* is settled regardless: the defect class is "we asserted one hop and emitted
another", so the fix is a **chain-level assertion** plus **headers on both legs**, not one more
probe of the master. That is what S2 shipped.

## What S2 changed (the shipped fix)

All in `PornHub/src/main/kotlin/com/rjbiermann/PornHub.kt`, with the pure seams in `Parse`:

- **One header map on both legs.** `Parse.streamHeaders(data)` returns `Referer` (the watch page),
  `Origin` (that page's origin) and the browser `User-Agent`. `loadLinks` sets it as
  `this.headers` **and** `this.referer = data` on both the `M3U8` and the `VIDEO`/mp4 callbacks, so
  older clients that read only `referer` and current clients that merge `headers` agree.
- **`Parse.streamLinks(flashvarsJson, pageUrl)`** wraps the existing `hlsStreams` ladder and
  attaches that header map to every `StreamLink`; labels/qualities are unchanged.
- **`Parse.chainPlayable`** replaces the master-only gate: master → `Parse.playlistUri` → child
  variant → first segment, every hop with the same header map and `Range: bytes=0-1023` on the
  segment (bounded-bytes precedent: `shared/src/main/kotlin/com/kraptor/HostAdapters.kt:411`). A
  leg failing any hop is not emitted; an all-legs failure falls through to the **unchanged**
  `/video/get_media` path.
- **The signing-style lottery is untouched.** Both styles were observed in one session again on
  2026-12-04 (§S3 transcript); style B stays header-unfixable and keeps using the fallback.
- **Unit coverage** (no HTTP mocking, ADR-0005): `PornHubChainProbeTest` pins the live
  master/child/segment pass, the `410` segment drop, the dead style-B master, and the header/Range
  shape; `PornHubStreamLinksParseTest` pins `streamHeaders`, `playlistUri` and `streamLinks`.

## S3 — live verification (post-fix, 2026-12-04)

**Probe:** 2026-12-04, ~04:43–04:44 UTC (chain matrix), ~04:45–04:46 UTC (`verify.sh`), from the
GitHub Actions runner.
**Egress:** `52.141.65.144` — `ipinfo.io` answered `"country": "US"`, `"region": "Texas"`, city
San Antonio, `org: AS8075 Microsoft Corporation` immediately before the run. **Every claim in this
section is from that one address.** The signed tokens are IP-bound (`ip=`/`ipa=1`, ~2 h
`validfrom`/`validto`), so this transcript is not replayable from another egress; re-probe from
your own before contradicting it.
**Videos:** `6ae88b7023d64` and `6ac284a7966b7` — the same two S1 used.
**Client:** `python-requests` (urllib3) with the provider's own header set:
`Referer` = `https://www.pornhub.com/view_video.php?viewkey=<id>`, `Origin` =
`https://www.pornhub.com`, `User-Agent` = `Parse.USER_AGENT` (the desktop Chrome constant). The
segment rows carry `Range: bytes=0-1023` exactly as `Parse.chainPlayable` sends it; the mp4 rows
carry `Range: bytes=0-1048575` so the read stays bounded. The `/video/get_media` hop uses the same
watch-page session cookies the provider passes (`response.cookies`) plus the `Referer`, not a
hand-built credential.

These rows are the provider's **own** path: the HLS rows are exactly what `chainPlayable` GETs, and
the mp4 rows are exactly what the unchanged fallback emits with `Parse.streamHeaders`.

### Chain matrix — post-fix

| video | style | capture | hop | code | content-type | bytes |
|---|---|---|---|---|---|---|
| `6ae88b7023d64` | A (`ev-h`) | page fetch #2 | master | **200** | `application/vnd.apple.mpegurl` | 235 |
| | | | child variant | **200** | `application/vnd.apple.mpegurl` | 8023 (64 segments) |
| | | | first `.ts` (Range 1 KiB) | **206** | **`video/MP2T`** | 1024 (`bytes 0-1023/2689528`) |
| | | | `/video/get_media` | 200 | `application/json; charset=utf-8` | 1448 |
| | | | 720p mp4 (Range 1 MiB) | **206** | **`video/mp4`** | 1048576 (`bytes 0-1048575/194559033`) |
| `6ae88b7023d64` | B (`hv-h`) | page fetch #1 | master | **410** | `text/plain` | 1 |
| | | | child / segment | — | — | not followed (dead master) |
| | | | `/video/get_media` | 200 | `application/json; charset=utf-8` | 1446 |
| | | | 720p mp4 (Range 1 MiB) | **206** | **`video/mp4`** | 1048576 (`bytes 0-1048575/194559033`) |
| `6ac284a7966b7` | A (`ev-h`) | page fetch #1 | master | **200** | `application/vnd.apple.mpegurl` | 237 |
| | | | child variant | **200** | `application/vnd.apple.mpegurl` | 17533 (140 segments) |
| | | | first `.ts` (Range 1 KiB) | **206** | **`video/MP2T`** | 1024 (`bytes 0-1023/571896`) |
| | | | `/video/get_media` | 200 | `application/json; charset=utf-8` | 1446 |
| | | | 720p mp4 (Range 1 MiB) | **206** | **`video/mp4`** | 1048576 (`bytes 0-1048575/166163915`) |
| `6ac284a7966b7` | B (`hv-h`) | page fetch #1 | master | **410** | `text/plain` | 1 |
| | | | child / segment | — | — | not followed (dead master) |
| | | | `/video/get_media` | 200 | `application/json; charset=utf-8` | 1440 |
| | | | 720p mp4 (Range 1 MiB) | **206** | **`video/mp4`** | 1048576 (`bytes 0-1048575/166163915`) |

The four captured chains (signature queries elided with `…`):

- `6ae88b7023d64`, style A — master `https://ev-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/master.m3u8?validfrom=1796355829…`,
  child `…/index-v1-a1.m3u8?validfrom=1796355829…`, first segment
  `…/seg-1-v1-a1.ts?validfrom=1796355829…`.
- `6ae88b7023d64`, style B — master `https://hv-h.phncdn.com/hls/c6541/videos/202611/02/67693085/720P_4000K_67693085.mp4/master.m3u8?h=YpwERxss6lPac3XempDo6XT0Hlc%3D&e=1796363035&f=1`.
- `6ac284a7966b7`, style A — master `https://ev-h.phncdn.com/hls/c6541/videos/202610/04/64657815/720P_4000K_64657815.mp4/master.m3u8?validfrom=1796355839…`,
  child `…/index-v1-a1.m3u8?validfrom=1796355839…`, first segment
  `…/seg-1-v1-a1.ts?validfrom=1796355839…`.
- `6ac284a7966b7`, style B — master `https://hv-h.phncdn.com/hls/c6541/videos/202610/04/64657815/720P_4000K_64657815.mp4/master.m3u8?h=MMYXgDz0i6o45pjrlaXPGMpsklo%3D&e=1796363045&f=1`.

The style-B hosts carry the short `h=`/`e=`/`f=` signing shape; style A carries
`validfrom`/`validto`/`ipa`/`hash`. The probe used the 720p rung for both videos, the same rung S1
used; the visible provider ladder is 240/480/720/1080 on every capture.

Reading the post-fix matrix against S1:

- **The segment is now `206 video/MP2T`, not `410`.** The only difference from S1's failing rows is
  the provider's header set (the watch-page `Referer` + browser UA) and the probe's bounded
  `Range`; the URL, token and egress are the same class. This is the hop the old master-only gate
  never touched.
- **The mp4 leg is `206 video/mp4` through the same map.** Both legs now carry the headers; the
  fallback was not removed or reordered.
- **Style B still fails over, unchanged.** The master answers `410 text/plain` with a 1-byte body
  to the provider's own header set, so `chainPlayable` returns no HLS leg and `loadLinks` takes the
  untouched `/video/get_media` path. That path answers `200 application/json` and its 720p mp4 leg
  is `206 video/mp4`; headers cannot revive style B, and the fix does not try to.
- **The lottery is still live.** Each style was captured for each video within the same run; style
  A arrived on fetch #1–#2 and style B on #1–#2. A fix that assumed one style would have regressed
  the other.

### `verify.sh` transcript

The repo's live instrument was run against `www.pornhub.com` with the S4 command shape (4 search
pages, 8 home URLs, 6 video URLs, `--provider-src PornHub`,
`--load-response recommendations,tags,plot,duration,year,actors`, the highest **style-A** HLS leg
per video as `--stream-url`):

```
── check 1: search pages (4)          → all 200; global matches 37 / 50 / 38 / 50
FAIL duplicate search cards            ← url_path strips ?viewkey= (documented plateau, FINDINGS §Verification (S4))
── check 1a: homepage pages (8)       → all 200; global matches 45 / 57 on every pair
FAIL duplicate home cards              ← same plateau
── check 1b: quick search (0)         → NOTE: no distinct endpoint (§Quick search), hasQuickSearch=false
── check 2: video pages (6)           → all 200, div#player 3 matches each
   streams 6/6 → 206 application/vnd.apple.mpegurl
   field 'tags': present on all 6 sampled pages
   FAIL: actors present on 4/6         ← site content: two uploaders credit no models
── check 3: cross-video identity      FAIL — all six collapse to /view_video.php (same plateau)
── check 5: search ↔ load agreement   FAIL — whole search page compared to each load page (same plateau)
── check 6: LoadResponse completeness
   recommendations 1, tags 2, plot 3, duration 1, year 2, actors 3 assignment(s) in PornHub
RESULT: FAIL
```

Every `FAIL` is the one documented `url_path`-strips-`?viewkey=` instrument plateau, not selector
drift or a regression from S2; the substituted viewkey-keyed transcripts in FINDINGS §Verification
(S4)/§Verification note (S3 of #1490) are the same mechanics keyed correctly. The `actors 4/6`
note is page content (the S2 run measured 4/5 for the same reason). **The surface this story
touches passes:** all six video pages fetch, all six HLS masters answer `206
application/vnd.apple.mpegurl`, and check 6 finds every requested `LoadResponse` field populated.

`verify.sh` still asserts only the **top** of the chain (check 3 reads the master URL), which is
the instrument gap S1 named: a future 51/51-style pass remains compatible with a dead segment. The
durable instrument for this defect is the provider-side `Parse.chainPlayable` (S2), whose segment
hop is the row S1's matrix proved and this section re-ran post-fix. Adding a segment assertion to
`verify.sh` itself is a separate instrument change, not part of #1701.

### Build gates (this run's tree)

- `./gradlew PornHub:test` — **BUILD SUCCESSFUL**.
- `./gradlew PornHub:make` — **BUILD SUCCESSFUL**, `PornHub.cs3` produced.

### Casting exclusion

Casting is out of scope and unchanged. The signed token carries `ip=<requester>&ipa=1`, so a URL
minted on the phone is bound to the phone's address and cannot serve a TV receiver on another
address. `Referer`/`Origin`/`User-Agent` cannot change an IP binding; `isCasting` behaviour is
untouched and no cast-specific path was added. A future fix would have to re-mint the token for
the receiver (or proxy the media), which is a different story.

### The reporter's environment was never supplied

#1701 is the report `video fails to play / i get error code io bad http status 2004`; its thread
carries no Q1–Q4 answers — **no logcat line, no failure timing, no player, no network/egress
detail**. So this close-out does **not** claim a confirmed reproduction of the reporter's exact
device path. It claims what the evidence supports: the master-only probe + headerless links are a
live, measured defect that produces exactly that error class, the fix closes it at the segment
level, and the post-fix chain answers `206 video/MP2T` / `206 video/mp4` from the provider's own
header set. In-app playback remains a maintainer check at merge time.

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
