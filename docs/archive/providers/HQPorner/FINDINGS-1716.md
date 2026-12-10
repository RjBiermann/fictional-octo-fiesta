# FINDINGS-1716 — HQPorner: challenge-vs-drift layer split, fixture inventory, go/no-go

Story: #1718 (S1 of the #1716 chain: S1 evidence → S2 listing parse + challenge wiring → S3
details/load + player hardening).
Run: <https://github.com/RjBiermann/fictional-octo-fiesta/actions/runs/48639478513> (2026-12-10,
engine pi 1.4.0 / `openai/deepseek-v4.1-flash`).
Probe window: **2026-12-10T20:25Z – 20:29Z** (UTC, runner egress `…-SEA`).
Provider state: **v36, unchanged** — this run ships no provider-behaviour change: one fixture
(`HQPorner/src/test/resources/issue1716/challenge-403.html`) and this note.

**Verdict: `Suspected` — Cloudflare managed challenge (`cf-mitigated: challenge`), not drift.**
**Layer split: the failure is at the transport/challenge layer, not markup.** A parser change
cannot fix it; the fix (if any) has to pass the challenge first.
**Go/no-go for S2/S3: conditional GO to path A.** S2 may open when the two listing captures
exist; without them S2 stops at its own pre-condition. Flip to NO-GO triggers in §10.

---

## 1. Probe transcript (runner egress) — every surface is a challenge

Command shape (Firefox 130 desktop UA = the provider's `desktopUa`, v36 `HQPorner.kt:15`):

```bash
curl -sS --max-time 25 -A "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:130.0) Gecko/20100101 Firefox/130.0" \
     -D - "https://hqporner.com/top/1"
```

| UTC | URL | status | `server` | `cf-mitigated` | bytes | `<title>` |
| --- | --- | --- | --- | --- | --- | --- |
| 20:25:41Z | `https://hqporner.com/` | **403** | cloudflare | **challenge** | 5043 | `Just a moment...` |
| 20:25:42Z | `https://hqporner.com/top/1` | **403** | cloudflare | **challenge** | 5069 | `Just a moment...` |
| 20:25:42Z | `https://m.hqporner.com/top/1` | **403** | cloudflare | **challenge** | 5075 | `Just a moment...` |
| 20:25:46Z | `https://hqporner.com/hdporn/124516-special_request.html` (+`Referer`) | **403** | cloudflare | **challenge** | 5244 | `Just a moment...` |
| 20:28:11Z | `https://hqporner.com/top/1` (curl default UA) | **403** | cloudflare | **challenge** | 4869 | `Just a moment...` |
| 20:28:11Z | `https://hqporner.com/top/1` (mobile Chrome 120 UA) | **403** | cloudflare | **challenge** | 5063 | `Just a moment...` |
| 20:28:11Z | `https://m.hqporner.com/top/1` | **403** | cloudflare | **challenge** | 5074 | `Just a moment...` |
| 20:28:11Z | `https://hqporner.com/hdporn/124516-teen_fuck_doll.html` | **403** | cloudflare | **challenge** | 5188 | `Just a moment...` |
| 20:28:11Z | `https://hqporner.com/` | **403** | cloudflare | **challenge** | 5045 | `Just a moment...` |

Byte counts differ per fetch because the challenge body embeds a per-response nonce and
`_cf_chl_opt` token — not a sign of different pages. Every response carried
`cf-ray: a67exxxx…-SEA`, `critical-ch`/`accept-ch` `Sec-CH-UA-*` negotiation and the
`challenge-platform` script; **no** origin markup was served on any surface.

Two different slugs were probed on the same video id (one deliberately wrong); the challenge
fires before routing, so slug validity is untested and irrelevant to this verdict.

## 2. The distinction the spec turns on: `challenge`, not 1020

- `cf-mitigated: challenge` on **HTTP 403**, with a ~5 KB JS interstitial
  (`<title>Just a moment...</title>`, `__cf_chl_opt`, `challenge-platform`,
  `challenges.cloudflare.com` in the CSP). This is Cloudflare **managed challenge** — the class
  a WebView can solve.
- **Not** an error-1020 WAF block page: no `error 1020`, no `Attention Required!`, no
  `cf-error-details`, no "Access denied" in any of the nine bodies.

So the "no cookie will ever help → recommend (B)" branch of the spec does **not** fire.

Body anatomy matters for S2's `isChallenge` test — the fixture is 5069 B, one line, and carries:

| marker | present |
| --- | --- |
| `Just a moment` | yes (×1, also the `<title>`) |
| `__cf_chl_opt` / `__cf_chl_rt_tk` | yes |
| `challenge-platform` script | yes |
| `<section` | **0** — no origin card container |
| `class="image…"` (desktop card token) | **0** |
| `<img` / `<a ` | **0 / 0** — a structural card parse yields zero cards, by construction |

The framework's own trigger condition also matches this response, byte-code re-read from the
pinned `cloudstream3-pre-release` jar (`bootstrapCloudstream` → mavenLocal):
`CloudflareKiller.CLOUDFLARE_SERVERS = ["cloudflare-nginx", "cloudflare"]` compared against the
**`Server`** header **plus** an error code list containing 403/503 — we observed
`server: cloudflare` **and** 403, so both the shared `cfChallenge` body-marker check
(`shared/src/main/kotlin/com/kraptor/HostAdapters.kt`, `Jsoup.parse(body).html().contains("Just a moment")`)
and `CloudflareKiller.intercept` itself trigger on this response shape.

## 3. Differential control — same egress, other Cloudflare sites are served

The runner's IP is **not** blanket-challenged; the block is HQPorner's own zone rule. Same
egress, same UA, 20:27–20:28Z:

| URL | status | `server` | note |
| --- | --- | --- | --- |
| `https://fullporner.com/` | **200** (42471 B) | cloudflare | no `cf-mitigated`; provider already ships `cfChallenge` |
| `https://cat3movie.org/` | **200** (157492 B) | cloudflare | no `cf-mitigated`; provider already ships `cfChallenge` |
| `https://www.flyflv.com/` | **200** (185324 B) | nginx/1.31.9 | player host unobstructed |
| `https://fastporndelivery.hqporner.com/imgs/…/…_main.jpg` | **200** `image/jpeg` (27090 B) | nginx/1.31.10 | hqporner's **image CDN is not challenged** — posters/thumbnails still serve |
| `https://mydaddy.cc/` | 403 (162 B) | nginx/1.24.0 (Ubuntu) | bare directory refusal, **no** CF headers — pre-existing, not this block (the player path needs the embed URL) |

Read-out: Cloudflare answers this runner fine elsewhere (two sibling providers on Cloudflare pass
unobstructed), while every hqporner **HTML origin** — desktop, mobile, listing, detail — answers a
challenge and hqporner's **CDN** does not. That is a site-scoped rule against non-browser clients,
i.e. exactly the class of block the app's OkHttp/NiceHttp leg would hit, and the only class in
the repo that already has a shipping mechanism (`cfChallenge` + `CloudflareKiller`, used by
`Cat3Movie`, `Cat3Film`, `FullPorner`).

## 4. Why this is one site-side cause, not two selector failures

The report on #1716: rows render with **no cards**, and **every** saved item fails **before**
details load, with a **connection timeout**; HQPorner only, same device/network, other providers
fine.

- One HTTP leg (`getMainPage`/`search`/`load` all request the same host with the same pinned UA),
  one card grammar (`div.row section:has(a.image)`, `HQPorner.kt:95` and `:116`).
- A challenge body parses to **zero cards → empty rows**, deterministically (fixture: 0
  `<section`, 0 `img`, 0 anchors). No per-selector failure needed to explain it.
- Markup drift cannot produce a **socket timeout**: a departed selector yields a missing field or
  an empty list; it never hangs the connection. So at least one symptom is transport-layer.
- The **origin was healthy three weeks ago from this same runner**: the registry's last deep pass
  (`last_deep` 2026-11-21, #1439 S1) recorded plain-curl **200** on `/top`, search and 18 video
  pages with live streams. The challenge appeared between then and 2026-12-10.

Open detail, deliberately not papered over: a challenge body is an HTTP **403 with HTML**, which
nicehttp parses; the app's `load()` would then fail on the missing `h1` (→ "failed to load"),
not necessarily on a socket timeout. The user's literal error wording is part of the outstanding
device evidence (§5) and needs the app-side error text to reconcile. **It does not move the layer
verdict** — no selector change can hang a connection — and S3 already ships honest-failure logging
instead of a timeout claim.

## 5. Device-side evidence — still outstanding (maintainer, requested on #1716)

None of the following can be observed from CI (the runner is challenged and a runner-side browser
is not the device's WebView):

- [ ] Browser result for `https://hqporner.com` on the device's network: page loads / age gate /
      `Just a moment...` / hard 403?
- [ ] CloudStream's **exact** error text on the saved-item open (the "connection timeout" wording).
- [ ] A `kraptor_HQPorner` logcat line, if available.
- [ ] Installed app build + provider version (repo ships 36) and when the failure started.
- [ ] VPN / Private DNS / ad-blocker state on that device.

The one answer that changes the plan: **if the device browser also shows `Just a moment...`/403**,
the site is blocking the network rather than the client and no client-side fix exists (§10, flip 1).

## 6. Grammar check against archived evidence (the code comment is contradicted)

Desktop (real, committed markup — `HQPorner/src/test/resources/issue642/128207-special_request.html`,
a live capture from 2026-10-16):

```html
<div class="4u">
  <section class="box feature">
    <a href="/hdporn/128237-luck_be_in_the_air_tonight.html" class="image featured non-overlay atfib" …>
      … <img id="cover_128237" …> …
```

Counted in that fixture: **36** `a.image` cards, 36 `id="cover_<id>"` imgs, 75 `/hdporn/` anchors,
`div.row` present (6 occurrences). The current desktop grammar is real and stable.

Mobile (documentary only — `docs/archive/providers/HQPorner/FINDINGS.md:14`, the #158 probe):

```html
<div class="img-container"><a href="/hdporn/…" class="atfib n8hu6s"><img …></a>
```

**No `section`, no `a.image`** — the anchor carries `atfib` plus a per-response random token.

Consequence: `HQPorner.kt:93`'s comment — "`a.image` is stable in both layouts" — is **contradicted
by the only mobile evidence in the repo**, and it is the comment S2's spec was written to distrust.
A single structural anchor must therefore be `a[href*=/hdporn/]:has(img)` (or `img` inside an
`/hdporn/` anchor), with the desktop `section` and mobile `div.img-container` shapes only as
fallbacks — not `a.image`.

This could **not** be re-confirmed against a current capture: neither host is reachable from this
runner (§7). That is a dependency, not a fallback — no listing fixture was synthesised.

## 7. Fixture inventory

| fixture | state | source |
| --- | --- | --- |
| `HQPorner/src/test/resources/issue1716/challenge-403.html` | **committed, verbatim** (5069 B, sha256 `29743a03ed14ca3aa348979b324cef29be7b90e67614971f8b2db04098166e09`) | this run's `GET /top/1`, 2026-12-10T20:25:42Z |
| desktop listing capture (`hqporner.com/top/1`) | **MISSING — capture request outstanding** | maintainer "Save page as…" attached to #1716, or a later run whose egress the site serves |
| mobile listing capture (`m.hqporner.com/top/1`) | **MISSING — capture request outstanding** | same |
| mobile video-page capture (S3 needs it for the detail gate) | **MISSING — capture request outstanding** | same |
| desktop video page | present | `src/test/resources/issue642/128207-special_request.html` (2026-10-16) |

The challenge fixture is the only listing-shaped body CI can legitimately obtain; S2 can already
assert `ListingParse.isChallenge(fixture) == true` **and** `cards(fixture).isEmpty()` against it.

## 8. `verify.sh` baseline — CI cannot verify this provider (recorded, not a defect)

`.pi/skills/verify-provider/scripts/verify.sh` (same session, selectors from
`docs/archive/providers/HQPorner/FINDINGS.md` + `FINDINGS-642.md`) → **RESULT: FAIL**, because
every surface is the 403 challenge. This is the "CI cannot verify this provider" baseline, and
must not be reported as a defect of any fix:

```bash
.pi/skills/verify-provider/scripts/verify.sh \
  --search-url 'https://hqporner.com/?q=milf&p=1' --search-url 'https://hqporner.com/?q=milf&p=2' \
  --search-selector 'h3.meta-data-title a' \
  --home-url 'https://hqporner.com/category/amateur/1' --home-url 'https://hqporner.com/category/amateur/2' \
  --home-selector 'h3.meta-data-title a' \
  --video-url 'https://hqporner.com/hdporn/128207-special_request.html' \
  --video-url 'https://hqporner.com/hdporn/127984-fixing_problems_like_a_mommy.html' \
  --stream-selector 'iframe[src*=mydaddy]' --related-selector 'div.4u section' \
  --video-title-selector 'h1' --video-tags-selector 'section h3 + p a' \
  --video-actors-selector 'li.icon.fa-star-o a' --video-duration-selector 'li.icon.fa-clock-o' \
  --provider-src 'HQPorner' --load-response 'recommendations,tags,plot,duration,actors,posters'
```

```
GET https://hqporner.com/?q=milf&p=1 → 403; 'h3.meta-data-title a' matches: 0        FAIL search
GET https://hqporner.com/?q=milf&p=2 → 403; 'h3.meta-data-title a' matches: 0        FAIL search
GET https://hqporner.com/category/amateur/1 → 403; matches: 0                        FAIL home
GET https://hqporner.com/category/amateur/2 → 403; matches: 0                        FAIL home
GET …/128207-special_request.html → 403; 'iframe[src*=mydaddy]' matches: 0           FAIL video / title / stream / related
GET …/127984-fixing_problems_like_a_mommy.html → 403                                 FAIL (same four)
NOTE: --video-{tags,actors,duration}-selector matches nothing on any sampled page — §1 explains why
── check 6: LoadResponse completeness (code half, still green): recommendations 2 · tags 2 · plot 2
   · duration 2 · actors 3 · posters 3
RESULT: FAIL
```

Check 6 is the code half of Data-complete and it is intact — the live half is what the edge
refused. Under path A this gate stays red by design (no WebView in CI); PR evidence is the
fixtures plus the maintainer's device check at merge (AGENTS.md).

## 9. Escalation ladder — what was and was not run

| rung (GLOSSARY, ADR-0011) | run? | result |
| --- | --- | --- |
| plain curl | yes | 403 `cf-mitigated: challenge` on all four URL families, UA-independent |
| TLS-impersonated curl | **no — out of scope** | the spec excludes "any attempt to defeat the block from CI (TLS impersonation / proxy tiers)"; header evidence already settles the challenge-vs-1020 question |
| browser diagnosis (headless) | **no — out of scope / no signal** | a headless browser on the runner's datacenter IP is not the device's WebView; it cannot answer the only open question (§5) |

Because the ladder was deliberately not escalated, the verdict stays **`Suspected`** and *not*
`Blocked` (GLOSSARY: Blocked requires the ladder to fail). The verdict is also **not** `Drift`:
no origin markup was observed on any surface, so nothing here says a selector moved.

## 10. Go / no-go for S2 and S3

**GO — conditional — to path A (harden through the shared challenge path).** Not falsified because:

1. `cf-mitigated: challenge`, **not** 1020 → a WebView solve can work in principle;
2. the mechanism already ships and is in production for three Cloudflare-walled providers
   (`shared/src/main/kotlin/com/kraptor/HostAdapters.kt` → `cfChallenge`; `CloudflareKiller` is
   the framework's managed-challenge solver);
3. the challenge is HQPorner's **own** zone rule (§3), so the app's non-JS client is the thing
   being refused — the same layer the user's symptoms point at (§4);
4. the desktop card grammar is verifiable from a committed capture (§6), and hqporner's image
   CDN is unchallenged (§3), so posters/thumbnails are not part of the problem.

**Conditions that must be met before S2 opens** (S2's own "Depends on" line is the gate):

- the **desktop** listing capture and the **mobile** listing capture exist (real HTML, attached to
  #1716 or captured by an egress the site serves) — S2's fixture assertions and its mobile branch
  have no other legal source;
- the device-side browser result (§5) is recorded. If it is unavailable, S2 notes that in its PR
  body and in-app remains the maintainer's merge-time check.

If S2 fires while the captures are still missing: **comment on #1719 and stop.** Do not wire the
interceptor "just in case", and do not synthesise a listing fixture.

**Flip to NO-GO (comment on S2/S3 and stop; recommend (B) `ai-remove` — maintainer decision) if:**

1. the device browser also shows `Just a moment…`/403 on that network → the site blocks the
   network, not the client, and no client-side change helps;
2. the mobile capture carries no usable card — no `img` reachable from an anchor whose `href`
   contains `/hdporn/` → the replay's WebView UA lands on `m.hqporner.com` and there is nothing to
   parse there (the #158 layout claim would be the last word, and it is a dead end);
3. Cloudflare escalates to an error-1020 / hard block page for the same surfaces.

**Notes S2/S3 inherit from this run:**

- `challenge-403.html` is a **`/top/1`** response: it is the listing-shaped challenge body, and it
  is also the right body for S3's "still challenged after replay" test.
- `a.image` is desktop-only (§6). Do not carry the `HQPorner.kt:93` comment forward.
- `mydaddy.cc/` root answering a bare nginx 403 is pre-existing and unrelated (§3) — do not read it
  as a new block, and keep the embed-URL path (`/video/<hash>/`) as S3's target.
- The challenge appears **after** the 2026-11-21 healthy deep pass, so any pre-2026-12 snapshot of
  the listing (Wayback, this repo's old fixtures) is the *pre-block* layout: usable as history,
  never as a current-layout fixture.

## 11. Registry

No registry change (`audits/findings.json` untouched, ADR-0013 — the conveyor unions registry
payloads from comments): this run changed no provider behaviour and confirmed **no new condition**.
The standing entry stays `verdict: ok-drift`, `drift_confirmed: 2`, `tier: plain-curl`,
`last_deep: 2026-11-21`. A challenge is a runner observation, not a drift count.

## 12. Reproduction (copy-paste)

```bash
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:130.0) Gecko/20100101 Firefox/130.0"
for u in https://hqporner.com/ https://hqporner.com/top/1 https://m.hqporner.com/top/1 \
         https://hqporner.com/hdporn/124516-teen_fuck_doll.html; do
  echo "== $u $(date -u +%Y-%m-%dT%H:%M:%SZ)"
  curl -sS --max-time 25 -A "$UA" -D - -o /tmp/hqp.body "$u" \
    | grep -iE '^(HTTP/|server:|cf-mitigated:|cf-ray:|content-length:)'
  echo "bytes=$(wc -c </tmp/hqp.body) title=$(grep -o '<title>[^<]*</title>' /tmp/hqp.body | head -1)"
done
# differential control (same egress): served 200, no cf-mitigated
curl -sS -o /dev/null -w '%{http_code} %{size_download}\n' -A "$UA" https://fullporner.com/
curl -sS -o /dev/null -w '%{http_code} %{size_download}\n' -A "$UA" https://cat3movie.org/
# CDN control: hqporner's image host is NOT challenged
curl -sS -o /dev/null -w '%{http_code} %{content_type}\n' -A "$UA" \
  https://fastporndelivery.hqporner.com/imgs/55/95/ccb67f4db66b1ed_main.jpg
```

## 13. Delivery gate (this run)

- `./gradlew bootstrapCloudstream` → BUILD SUCCESSFUL (52 s).
- `./gradlew HQPorner:test` → **BUILD SUCCESSFUL** (204 tests × debug/release = 408, 0 failures,
  0 errors) — the added fixture is inert for the current suites, which is expected: S2 wires it.
- diff is two files, both documentation/fixture: this note + `issue1716/challenge-403.html`.
  No `version =` edit (ADR-0022), no `audits/findings.json` edit, no `.github/**`, no provider code.
