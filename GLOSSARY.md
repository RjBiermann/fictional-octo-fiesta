# Context

CloudStream extension repo (18+ providers). This context covers the AI automation pipeline that turns labeled GitHub issues into reviewed pull requests, built by coding agents in CI.

## Language

### Agents

**Builder**:
An Implement agent run that turns a spec issue into a scoped pull request. Never merges.
_Avoid_: worker, fixer, build agent

**Reviewer**:
A review agent run that reviews a pull request and reports findings. Independent of the Builder by design — never edits code, never merges.
_Avoid_: critic, checker, self-review

**Review finding**:
A comment a Reviewer posts on a pull request — inline on a line, or in its verdict body. The repair lane's work list comes from the Reviewer's findings, never from a vendor's thread.
_Avoid_: finding (unqualified — **FINDINGS** is the probe record), comment, note

**External finding**:
What a third-party analyzer (Codacy, SonarCloud, CodeFactor) reports about a pull request — inline review comments, check annotations, or a red quality gate. Input to the Reviewer, which re-derives it, assigns blocking/non-blocking and adopts the blocking ones as Review findings (ADR-0023). An External finding is never a **Verdict** and never fires a repair.
_Avoid_: linter finding, bot review, gate failure (a red check is evidence, not a finding)

**Verdict**:
The Reviewer's machine-readable decision on a pull request — `**Verdict: blocker**` or `**Verdict:** no blockers`. Only a Reviewer issues one: the conveyor reads it to fire a repair, and no external source can produce it.
_Avoid_: review result, pass/fail (those describe a check, not a decision)

**Agent run**:
One headless agent invocation, bounded by hard caps (max turns, wall-clock timeout). The unit of cost and retry.
_Avoid_: session, job (job = the CI wrapper, not the agent invocation)

**Daily cap**:
Per-issue ceiling on Attempts per calendar day (0 = unlimited). The runaway-spend protection behind the per-issue Attempt cap.
_Avoid_: rate limit, quota

**Round**:
One review pass over a pull request. Bounded by the workflow's attempt budget (`shared/budget.md`), not by a round label — no workflow applies an `ai-review-round-*` label (the `ai-review-round-1/2` labels left in the repo are unused), and repair rounds are bounded by the work-attempt cycle instead. A Round is spent only by a completed pass — a Superseded or failed run spends nothing.
_Avoid_: iteration, loop

**Superseded**:
An Agent run cancelled because a newer trigger replaced it (a new push to the PR, a re-fired run). Not a failure: no findings, no Round spent, and the superseding run owns the outcome. Distinct from Blocked (the site refused) and a failure (the models failed).
_Avoid_: cancellation, aborted run

### Triggers & artifacts

**Trigger label**:
A maintainer-applied issue label (`ai-fix`, `ai-build`, `ai-new-site`, `ai-remove`) that starts a build. Issues without one are never processed. The lane matches that explicit tuple (`orchestrator.py`), so a rename must change the code as well as the label — the `ai-` prefix is reserved by convention, not matched as a prefix. Since ADR-0018, *machinery* (95-orchestrator) applies `ai-fix` to `status/queued` issues automatically — agents still never touch them.
_Avoid_: auto label, bot label

**Command**:
A maintainer comment on an issue or PR (`/retry`, `/review`) that the pipeline dispatches. A Command can only re-fire work a Trigger label already created — it never creates work, never spends a Round itself. Issues and PRs alike accept Commands; trigger labels live on issues only.
_Avoid_: slash command, bot command, retrigger

**Rebuild**:
A pipeline-initiated redo of a build whose branch can no longer land cleanly. Conflicts do not close the PR: `conflict_watch` either union-merges the mechanical class (registry, version bumps), or labels the PR `status/conflict` and dispatches the AI `14-rebase` lane — and pings the owner when that stalls. There is no automatic close-and-requeue path. Never triggered by agent output — only the sweep's conflict stage.
_Avoid_: retry (that is the human Command), re-run

**Re-fire**:
Re-running an Agent run for an existing issue or PR, via a Command. The new run Supersedes the previous one. A Builder Re-fire starts the delivery's attempt budget over (a fresh build gets a fresh budget); a Reviewer Re-fire still spends against the same `shared/budget.md` attempts, because no round counter exists to reset.
_Avoid_: retrigger, retry (retry is the command name, not the concept)

**Removal**:
A Builder run executing an `ai-remove` issue: probe the site for evidence only, delete the provider directory, open a removal PR. The label is the decision — the agent never gates on the probe's outcome; deletion is git-reversible.
_Avoid_: deletion task, teardown (the deliverable is a removal PR, not a direct deletion)

**FINDINGS**:
The ground-truth record of a site probe: exact selectors, endpoints, headers, curl transcripts. Every selector in shipped Kotlin code must exist in FINDINGS evidence. Committed as part of the PR.
_Avoid_: research notes, scrape log

**Verification**:
Live-site checks (via the verify script) proving the code's selectors and stream URLs actually work. Plain HTTP only — it mirrors what the app's runtime can do, never a probe instrument (ADR-0008); the player layer it cannot mirror is covered by the **Player probe**. A source the app's HTTP-only datasource can never open (`data:`/`blob:`/`file:`) is a Verification FAIL, not a limitation; a source the app itself hosts on loopback is app-local — not fetchable from the runner, and its evidence is the emulator lane. Distinct from a **build**, which only proves compilation. A PR requires both.
_Avoid_: testing, validation, smoke test

**Load check**:
The emulator lane (`.github/workflows/load-check.yml`, ADR-0012) and, specifically, its
registration tier: bootstrap → compile every provider against the live unpinned pre-release jar
→ KVM emulator → install the prerelease app → load every `.cs3` via upstream's `deployWithAdb`
mechanism. This tier asserts **registration only** (`PluginManager: Loaded plugin X
successfully`), zero AI. A failing plugin set lands in one open issue per sorted failing-plugin
list, appended by daily runs; a load failure is a **Correctness** finding — never Drift, never
Chronic-counted. Never **Geo-gated** evidence: it shares the runner's IP.
Only a verdict line names a provider: a plugin the log never decided on (**stalled**, below) is
never part of a failing set.
_Avoid_: smoke test, emulator test (the lane's site-free tier is the **Player probe**); in-app
playback of a named provider is not a load check

**Stalled** (load check):
A plugin the app neither loaded nor failed: no `Loaded plugin X successfully`, no `Failed to
load …`, no exception — its `load()` never returned. Not a provider verdict and never part of a
failing set (#1545): the same signature hit three different, structurally ordinary `.cs3` files
on three consecutive runs, and the app's own next round skips a file already in its plugin map
(`Plugin with name X already exists`), so a stalled plugin cannot recover inside the run. The
run reports it as unattributable for a human, with a thread dump when one can be taken.
_Avoid_: failing (a stalled plugin has no verdict); hung plugin (the cause, not the observation)

**Player probe**:
The emulator lane's site-free tier: a generated 2 s H.264/TS fixture served on the runner's
loopback (`10.0.2.2` from inside the emulator) is opened through the app's own
`cloudstreamplayer://` deep link, asserting `Rendered first frame` and no datasource error.
Proves the app's player path — datasource, headers, media3 wiring — with no provider, site, geo
or UI selector. This is the layer where a `data:` source dies as
`net::ERR_UNKNOWN_URL_SCHEME` → 2001, invisible to registration and to HTTP-side checks.
_Avoid_: in-app test, stream test, player test

**Probe escalation**:
The ordered fallback of probe instruments: curl → TLS-impersonated curl → browser. Escalate one step only when the cheaper one fails or the HTTP body lacks content the page visibly has; the browser is a last-resort diagnosis tool, never the default.
_Avoid_: playwright (a tool, not the concept), browser testing

**Blocked**:
The live site refused the runner or serves nothing a provider could use **after the site-probe escalation ladder ran** (plain curl → TLS-impersonated curl → browser diagnosis, ADR-0011). A PR may open as Blocked with an explicit note; the human verifies in-app instead. FINDINGS records the exact **Blocked reason** so the dead end is never re-probed. A Blocked round is not a Delivery: the sweep does not re-fire that story — only a human re-arm (`status/planned` applied by the owner) puts it back in the queue.
_Avoid_: failure (a failure stops the run; Blocked completes it with a caveat); using Blocked for a pre-escalation challenge; treating a Blocked round as work to retry

**Blocked reason**:
The recorded cause of a Blocked outcome — `client-rendered (JS-only)` (DOM has content, HTTP body doesn't, no SSR/API fallback) or `challenge, no unlock`. Recorded in FINDINGS Risks/blockers; a future agent reads it, not re-probes it.

**Suspected (challenge from datacenter probe IP)**:
A Cloudflare challenge (403/turnstile) received from the CI runner's datacenter IP, before any escalation ran. Cloudflare challenges datacenter IPs unconditionally on many sites, so this measures the runner's IP reputation, not site health — **never a finding on its own**. Becomes Blocked only after the escalation ladder fails; otherwise escalate (site-probe) or record as Suspected with the response evidence.
_Avoid_: blocked type, block category

**Lead**:
A probe finding from an instrument the provider can't reproduce — rendered DOM, the player's network log, an age-gate click's cookie. Not evidence: it enters FINDINGS only after plain-curl re-proof (ADR-0008).
_Avoid_: browser evidence, rendered selector

**Age gate**:
An 18+/consent wall the runner can pass with a recorded unlock — a cookie or query parameter. FINDINGS records the unlock (Headers/referer section); the provider ships it in its request headers. A wall with no unlock is Blocked, not an Age gate.
_Avoid_: consent wall (that is the UI), 18+ check

**Geo-gate**:
Region-dependent catalog or streams — the runner's IP country sees different (or fewer) items than a user's device. FINDINGS records the probed region; PRs for geo-gated sites carry the in-app-verification note. Distinct from Blocked: the site answers, just differently.
_Avoid_: region lock, geo block (implies refusal; a Geo-gate varies content)

**Delivery**:
The mechanical commit-and-PR step performed by safe-outputs, never by the agent. A run that produces changes but no Delivery is a failed run. A maintainer may also **hand-deliver** — open and merge the PR themselves on a `maint/…` branch; that counts as the same Delivery when the PR body names the story with a closing keyword (`Fixes #N`), because the machinery reads GitHub's own `closingIssuesReferences` rather than guessing at prose. A hand-delivery without that keyword is not recognised, and the story stays open (fail-visible: at worst a duplicate fire, never a wrong close).
_Avoid_: push, publish, ship

**Closeout**:
The mechanical post-merge step that executes the human's merge verdict: find each story issue the merged PR closed out and close it with a receipt comment — never the agent's judgment (12-post-merge; the same carve-out as `/retry`'s close). Story issues whose PR did not merge stay open. A Closeout that fails at the machinery layer is a stall, not a verdict: the Chain driver holds story N+1 behind an open predecessor.
_Avoid_: review verdict (the human's decision that a merge executes), cleanup

**Maintenance round**:
A maintainer-ordered change to the machinery itself (workflow files, orchestrator, ADRs) — the class the trigger-label lane cannot self-deliver when the machinery needs fixing. Delivered either as a lane run when the spec is in the queue, or directly by the maintainer session for emergencies; in both cases the machinery's review lane reviews the diff and the human merge is the gate.
_Avoid_: hotfix (implies production pressure), self-repair (the machinery only auto-repairs its own agent deliveries — `fix-loop` — not maintainer rounds)

**Chain**:
The story-ordered execution of an approved spec: the conveyor stamps `status/planned` on story N only once story N−1 closed — dependencies flow forward through closeout, not simultaneity.
_Avoid_: pipeline (that is the whole loop), sequence of PRs

**Wave**:
A capped parallel batch of an armed epic's independent kids: the conveyor stamps `status/planned` up to `GH_AW_ORCH_WAVE_CAP` while fewer kids are in flight — parallelism with a spend ceiling (ADR-0014).
_Avoid_: batch, blast (the cap is the point)

**Armed epic**:
A spec epic the conveyor may run waves on: kids linked via `epic #N` in their bodies and the epic carrying an approval-of-record (owner one-worder, or the plan loop's round-3 marker — which the workflow posts as `github-actions[bot]` after your in-thread approval). Delivered-but-open kids get re-stamped by an armed epic — close them before re-arming (the **Re-stamp loop** guard set blocks the re-fire, not the stale state).
_Avoid_: enabled epic, active epic (arming is state on the epic, not the machine)

**Machine-authored**:
Content the secret-guard may redact: authored by `github-actions[bot]`, or carrying the `[orchestrator]` marker. Machinery never holds the owner's identity (ADR-0019 retired the owner PAT); the marker filter remains as defense-in-depth. Human-authored content is never touched.
_Avoid_: bot-authored (ambiguous — machinery posts are the normal case now)

**Relay**:
The machinery mechanism that makes one pipeline stage trigger the next: a `workflow_dispatch` carrying an `aw_context` item, fired by the orchestrator under the bot identity. The documented loop-prevention-exempt way for a machine to fire a gh-aw workflow; label and comment *events* by machines fire nothing. `workflow_run` (a review run completing) and gh-aw's `on.bots` allowlist are the other two paths that survive loop prevention.
_Avoid_: surrogate (the retired owner-PAT mechanism), PAT fire

**Secret-guard**:
The mechanical redaction layer (91-secret-guard.yml): credential-shaped strings in machine-authored issue/PR content are replaced with a redaction marker and logged to one rolling notification issue. Post-hoc by design — safe-outputs are the only write path an agent has, and the guard watches it.
_Avoid_: threat detection (the gh-aw feature this lane disables), secret scanning (a GitHub push-time feature)

**Registry**:
The append-only audit verdict record (`audits/findings.json`): provider verdicts, run history, scalar metadata. Conveyor-owned (ADR-0013) — the orchestrator's `registry_sync` applies entries the agent posts on the issue thread; the registry never travels inside an Agent diff. Distinct from **FINDINGS**, which is per-site evidence committed with the PR.
_Avoid_: findings file (FINDINGS is the per-issue evidence), state file

**Stranded delivery**:
An Agent run whose work died on the way to a Delivery — success verdict recorded, state transition applied, but no PR exists. Loudest when the trigger issue cycles `planned → in-review` on re-fires; diagnose by checking whether a PR actually carries the work.
_Avoid_: lost run, silent failure (the strand is visible: fallback issue + run log)

**Fallback review issue**:
The gh-aw carrier created when the run's safe-output PR cannot be produced (e.g. protected-file `request-review` mode or a delivery failure): the bundle artifact and manual-landing instructions park on an issue instead. It is a holding pen, not a Delivery — a human must land it, and the trigger issue's state stays reconciled by the sweeper afterwards.
_Avoid_: review issue, stale issue

**Re-stamp loop**:
The delivered-story re-fire class: machinery re-applies `status/planned` to stories whose delivery PR already merged, and each stamp fires a paid Implement pass that sees the merged state and skips. This is a *recognized* class, not a re-reportable one: the guards are live and replay-pinned (`.github/tests/orchestrator_replay_test.py`, the `orchestrator-replay` job in lint.yml), so a fresh sighting owes a new fingerprint — an actor or channel the owner-gate cannot see — never a replay of the known events. Guard set: `closeout_healer()` (an open issue with a merged delivery PR, or a closed fallback carrier, closes out); the merged-delivered guard in `_fire_implement()` (a delivered story is never re-fired); the owner-gated `_stamped_after_merge()` re-arm check (machinery re-stamps are loop-dead — only the OWNER's post-merge `status/planned` means "run it again"); and `concurrency: orchestrator-main` with queueing, not cancellation (orchestrator label batches are serialized, so add/remove pairs cannot interleave; a running sweep always finishes and one pending run supersedes older pendings, while bot-triggered churn runs land in `orchestrator-noop` and never enter the real slot — 2026-11-21, #1437/#1481).
_Avoid_: duplicate-PR bug, re-arm bug (an owner re-arm is the legitimate override, not the fault), label race

**Gate**:
The mechanical post-run check that issues an Agent run's verdict. Delivery is the verdict: a run whose Delivery succeeded is a success even if the agent narrated nothing. Missing agent narration is a loud warning, never verdict-flipping. Distinct from a **Readiness gate** (below), which is about a PR's checks, not a run's.

**Readiness gate**:
The set of check conclusions on a PR's head that withholds readiness — 06-review does not add `status/ready-to-merge` while any check on the head is red, and the conveyor's `_effective_ready()` withholds its readiness stamp on the blocked/unstable path for any non-green check except its own `orchestrate`. So a red third-party analyzer holds the PR even though it is not a branch-protection requirement. The conveyor names the holder and pings the owner once per head (ADR-0023); a `clean` head has no non-green check, so there is nothing to name. Naming is part of the contract: "not ready" alone cannot distinguish a stalled analyzer from a red gate.
_Avoid_: gate (that is the run verdict), merge gate, approval

**Task run**:
An Agent run executing a fully specified issue (labeled `ready-for-agent`) with a generic prompt — the issue body is the task spec. May apply non-trigger labels only. (The Builder runtime was removed with the `agent-runtime` action, #361 / ADR-0004.)
_Avoid_: audit run (an audit is one kind of task run)

**Audit**:
An Agent run measuring providers against their live sites on three independent axes: Correctness (code vs the CloudStream contract), Drift (code vs the live site), and Data-completeness (code vs what the site exposes). Measure-only: it never fixes in-run — every finding becomes a Fix request, and the fixes ride separate Implement runs. Fired two ways: a maintenance dispatch (`scope` = one provider or empty for the repo) or a fully specified audit issue; either way the run is one provider per agent, never a sweep inside one agent.
_Avoid_: health check, review, site audit (site is the thing audited, provider is the unit)

**Correctness**:
The audit axis measuring provider code against the CloudStream extension contract: wrong field mapping, URLs that don't resolve as the app expects, empty or misordered lists on valid pages, malformed links. A Correctness finding must be provable at code level against a real site response — never "the app shows it weird"; the fix must go red→green on a Fixture.
_Avoid_: bug sweep, code review (that is the Reviewer), behavior

**Fix request**:
An issue the Audit creates for one gap batch: Correctness+Drift share one issue (same fix run, same acceptance bar), Data-completeness gets its own. The body carries the FINDINGS evidence including raw HTML/curl transcripts, so the Implement run never re-probes from scratch. A mechanical workflow step applies `ai-fix` to it (ADR-0006); dead, Blocked, or unreachable sites get reported without a Fix request.
_Avoid_: audit finding, auto-fix, bug report (that is Triage's output)

**Drift probe**:
The per-provider live check that detects provider rot: search + one video page + one stream. It runs inside an **Audit** (its Phase 1 sweep), fired by a maintenance dispatch or an audit issue — never on a schedule, since no workflow probes provider sites on a cron. It is not a separate verdict-only instrument either: the probe writes **FINDINGS** evidence plus evidence-bearing finding issues.
_Avoid_: monitoring, health check (the report is a Health report; the probe is the action)

**Health report**:
The weekly open-issue state table `90-sweeper` posts on Mondays: the first page of open issues from `gh issue list` (30, no `--limit`), with their labels. It is not a per-provider verdict table — that shape belonged to the retired `provider-health` tracker (#157) and no workflow produces it.
_Avoid_: status update, monitor output

**Chronic**:
A provider that keeps failing the Drift probe after fixes merge — measured as four or more closed drift issues on its name. Crossing that threshold makes it a removal candidate; nothing flags it automatically (the per-provider verdict table went with the retired `provider-health` tracker, #157), and the Removal decision stays maintainer-only. Before that threshold, recurring drift obliges a hardening fix (structural matching, multi-host fallback) instead of another point fix — see AGENTS.md, "Drift recurrence".
_Avoid_: repeat offender, unstable (rot is the site's doing, not the code's)

**Triage**:
An agent classification of a new user issue (broken-provider report, new-site request, needs info, duplicate) with a live-site probe behind it. Suggests a trigger label; never applies one.
_Avoid_: labeling, classification

**Expiry**:
A `needs-info` issue closed by the stale bot after the reporter stays silent past the grace window (mark-stale, then close). An Expiry ends a conversation, not a Triage verdict — the classification stands, the reporter just never answered. Any comment reopens it; trigger-labeled and ready-for-agent issues are exempt and never expire.
_Avoid_: stale (the bot's mark, not the outcome), auto-close, abandonment

**Engine lane**:
The single model/provider lane every agent workflow runs through — pi over the OpenCode Go gateway (`openai/deepseek-v4.1-flash`), declared once in `shared/engine-lane.md` with one secret, one network allowlist entry, and `reasoning: false` by deliberate choice (ADR-0016). Reviewer and Builder share it, so review is not cross-family; restoring that means giving `06-review` / `06b` their own model, which amends ADR-0016 first.
_Avoid_: model chain (historical), fallback chain, model pool, provider list

### Provider code

**Host registry**:
The shared module that registers every extractor adapter the repo ships; every provider's plugin calls it, so host coverage never varies by provider.
_Avoid_: shared extractors, extractor list

**Extractor adapter**:
One ExtractorApi per embed host family, dispatched through the framework's loadExtractor; hosts are never handled inline inside a provider's loadLinks.
_Avoid_: extractor class, host handler

**Mirror factory**:
A shared factory function per embed-host family (filemoon, vidHidePro, dood, …) that returns a fresh base adapter with name/mainUrl applied; the Host registry holds one (url, name) row per mirror domain instead of a one-line subclass. Adding a mirror = one row in HostRegistry.kt.
_Avoid_: mirror subclass, one-line adapter class

**JSON-LD meta parse**:
The deep shared module (`shared/.../JsonLdParse.kt`, com.kraptor) that owns the ISO-8601 `P[#D]T#H#M#S` grammar (optional day component — ixiporn's `P0DT0H41M45S`-shaped meta tags are the day-shaped callers) and the JSON-LD `datePublished`/`uploadDate` year — plain, `"`-escaped, or bare-token input. Providers call its two Parse functions (`minutes`, `year`) instead of maintaining their own RegEx copies; CloudStream `duration` is minutes here (repo convention), never seconds.
_Avoid_: duration helper, time parser, per-provider date regex

**Packed-JS unpack**:
The deep shared Parse function (`shared/.../PackedJs.kt`, com.kraptor) that owns the Dean-Edwards `eval(function(p,a,c,k,e,d){...})` unpacket grammar (radix keys, escaped quotes, unmapped-token preservation). Callers pass a whole embed page or bare script and get the unpacked payload, or null when nothing packed is present (caller falls back to raw input). Extractor adapters use it for the JWPlayer/JS packer embeds.
_Avoid_: unpacker helper, packer class, eval regex (per-adapter regex copies)

**Duration parse**:
The deep shared Parse module (`shared/.../DurationParse.kt`, com.kraptor) that owns the video-duration clock grammars — `h:m:s` colon clocks, `h/m/min/sec` tokens (HQPorner's badge shape), and plain seconds (`og:video:duration`, MissAV) — always returning minutes, floored (repo convention), null on junk/absent/sub-minute. Providers call `minutes(text)` / `fromSeconds(seconds)` instead of maintaining their own per-provider copies; ISO-8601 JSON-LD input stays with JSON-LD meta parse.
_Avoid_: seconds parser (duration is minutes here), per-provider clock regex, duration helper

**Card parse**:
The deep shared Parse module (`shared/.../SearchCard.kt`, com.kraptor) for the listing-card → per-video identity shape: `parse(card, selectors)` returns one `CardFields` (title/href/poster), `homeCards(document, selectors)` returns a pageful deduped by href. Owns the null-guards, lazyload poster fallback, `data:`-placeholder skip and the attr-title shape (`titleAttr`); the MainAPI adapter applies fixUrl + emission. Documented exceptions stay local: root-anchor cards (AllClassicPorn, Cat3Film, HQPorner), deep title fallback chains (Eroticmv, Sexfilm), gated-card skips (FreePornVideos).
_Avoid_: toSearchResult copy (per-provider private Element extension), card helper, home parser

**Quick search**:
The live-typing/suggest search surface CloudStream calls while the user types, backed by `quickSearch` + `hasQuickSearch`. Distinct from **search**: a separate endpoint (often AJAX) that many sites don't have — when the site has none, `hasQuickSearch` stays `false` and the absence is recorded explicitly in FINDINGS, never faked.
_Avoid_: instant search, autocomplete (describes UI behavior, not the provider surface)

### Testing

**Parse function**:
A pure function (`parseXxx(html): List<…>`) that turns fetched HTML/JSON into data without touching the network — the only unit-tested layer of a provider.
_Avoid_: helper, parser class

**Fixture**:
A checked-in copy of live-site HTML/JSON under `src/test/resources/`, captured from FINDINGS evidence, that a Parse function is tested against. Pins parser behavior; never proves the site still works.
_Avoid_: sample page, mock

**Seam**:
The Parse-function boundary — the one place unit tests attach. HTTP transport and `MainAPI` flows have no Seam; Verification owns those.
_Avoid_: interface, injection point

### Provider data

**Recommendations**:
Related videos shown on a video page, surfaced on that video's load screen in the app. Distinct from search results: same card shape, different origin — the video page, not a listing or query.
_Avoid_: related items, suggested videos, related (use the full term in docs)

**Data-complete**:
A provider whose `load` populates every `LoadResponse` field the site exposes and whose `loadLinks` emits every source FINDINGS recorded for the site's videos. The floor fields are recommendations, tags, plot, duration, year, and actors — required wherever the site exposes them; score and posters are populated opportunistically. The bar a fix or new-provider PR must clear.
_Avoid_: fully populated, feature-complete

**Distinct**:
The uniqueness bar alongside Data-complete: across the sampled videos, every per-video identity field — title, plot, poster URL, stream URL — has a different value on every video, no search page lists the same video twice, recommendations never contain the video itself, and a video's search entry agrees with its load page on title and poster. Identity fields only: tags, actors, year, duration, and score legitimately repeat and are covered by Data-complete, never by Distinct. Checked live by Verification and at fixture level by Parse tests through the shared DistinctBar helper.
_Avoid_: unique (use the full term), freshness (staleness is Drift's concern)
