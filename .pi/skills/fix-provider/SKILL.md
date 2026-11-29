---
name: fix-provider
description: Repair a broken CloudStream provider from an issue report — reproduce on current master via live probing, fix, bump version, rebuild, verify. Composes site-probe + new-provider + verify-provider. Use when fixing a broken provider.
---

# Fix Provider

Issue-driven repair. Order matters: **reproduce before fixing** — a fix for a bug you haven't
seen live is a guess.

## Loop

1. **Reproduce** (site-probe skill): scrape the failing flow from the issue (search, listing, or
   video page) against the *current* site. The site may have moved, restructured, or the
   selectors/URLs may simply be stale — FINDINGS-format evidence for what changed goes into the
   fix. If the site blocks the probing machine, that's a Blocked outcome: report it in the PR
   with the in-app-verification note instead of guessing.
2. **Diagnose**: diff what the provider's Kotlin expects (its selectors/URL patterns) against
   what the live site serves. The gap is the bug list.
3. **Fix**: minimal change; default scope is the provider's directory, but the fix follows
   the evidence, not the boundary: if the diff shows the break is in a **shared** HostRegistry
   adapter or shared Parse function (providers route streams through both — ADR-0002), fix it
   there with its Parse test red → green. Every affected provider is republished by the
   bump lane, not by this PR — see the `version` rule below.
   Otherwise update selectors/URLs/parsing per the evidence inside the provider's directory.
   Follow the new-provider skill's implementation rules (real API signatures,
   per-item try/catch, extractor ladder). **API-conformance probe (cheap, during
   diagnosis):** grep the provider for pre-DSL constructors (`ExtractorLink(...)`,
   `DrmExtractorLink(...)`, `Episode(...)`, `HomePageResponse(...)`, ...
   — flat-ERROR-deprecated upstream) and the legacy app-side plugin shape
   (`Plugin.load(context)` instead of `plugins.BasePlugin`'s parameterless `load()`);
   migrate the class to the `new*` DSL when the fix touches the file. And preserve the
   loadLinks contract in any stream-loading fix: guard each fetch, count successful emissions
   (`var sources = 0` + `sources++` per fired callback/`loadExtractor`) and return
   `sources > 0`, never a bare `true`. **Also restore missing data** the fresh FINDINGS
   exposes: if the provider doesn't populate helper-backed fields the site provides
   (`addPoster`, `addQuality`, `addScore`, `addDuration`, `addActors`, `recommendations`
   — see cloudstream-api.md Helpers) or doesn't emit sources FINDINGS shows the site
   serving, fix that too — a fix PR must leave the provider data-complete, not just unbroken. **Never touch `version` in `build.gradle.kts` — no exceptions.** `version-bump.yml`
   owns that line on `main` (cron + dispatch, ADR-0022) and the `plugin-shape` gate fails a
   PR that adds or removes a provider `version =` line. **Do** update the Fixture and take the Parse-function test red → green when the fix changes parsing (TDD-first, ADR-0005).
4. **Rebuild + verify** (new-provider build loop, verify-provider skill): `./gradlew
   <Name>:make` clean and `./gradlew <Name>:test` green, then `verify.sh` PASS with ≥5 varied
   video URLs (and `--related-selector` when the site exposes related videos) against the fixed
   selectors — plus homepage page 1+2 (`--home-url`), the quick-search endpoint when FINDINGS
   records one, and every exposed field selector, all from the fresh FINDINGS.
5. **Deliver**: commit on the fix branch, PR referencing the issue (`Fixes #N`) with the
   before/after evidence — what broke, what changed, verification transcript.

## Rules

- Never fix what you can't reproduce or observe (no speculative rewrites).
- If the whole site is gone or moved domains, say so in the PR — that's a finding, not a failure.
- Keep the change self-contained: one provider directory, one behavioural change — and no
  `version` edit (the bump lane measures `main` itself).
