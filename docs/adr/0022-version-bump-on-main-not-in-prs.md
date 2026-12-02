# Version bumps happen on `main`, never in a PR (ADR-0022)

Supersedes the PR-time mechanism #921 introduced. Issue #1683; observed end
to end on #1673.

## Decided

- **A PR lands code only.** No PR run increments a `version = N` line, and
  `version-bump.yml` no longer triggers on `pull_request`.
- **One lane owns the number**: `version-bump.yml` on `schedule` (15 min,
  GitHub-throttled in practice) plus `workflow_dispatch` as the manual lever.
  It measures `main` against the **last bump commit it wrote**, classifies
  that range with the shared contract (`scripts/affected-set.sh`), and
  increments every affected provider in **one** commit pushed straight to
  `main` (subject to the branch gate below). That commit is what re-triggers
  Build, and Build is what publishes `plugins.json`.
- **The measurement is the state.** There is no per-merge bookkeeping: the
  baseline is the marker `[skip version-bump]` on the previous bump commit's
  *subject* (never the body — a squashed PR body quotes its own bump commit,
  which matched a body-wide grep). A missed or transiently failed run is
  repaired by the next tick, and N merges between ticks cost one commit and
  one build — **except a protection rejection**, which is a permanent gate
  rather than a race: the lane fails on the first `GH006`/`GH013` instead of
  retrying it (see Consequences).
- **Bootstrap**: no marker yet → baseline is the root commit, which
  classifies `ALL` and bumps the fleet exactly once.

## Why

Bumping inside the PR branch made the version a race between the PR and
`main` rather than a fact about `main`:

- Two PRs both start at `N`; `--base-revision` papered over that with
  `N+1`/`N+2`, but a branch that fell behind `main` still produced the
  collision (`PornSlash` reached `8` where the review had asked for `7` on
  #1673, after a repair round hand-bumped and `main` had moved).
- Every machinery push parks the PR's runs `action_required`; the bumper was
  not on the conveyor's approve list, so its runs never executed on agent
  PRs, and the "fix" became a repair round hand-bumping — drift by
  construction.
- A version line in every provider diff is pure merge-conflict surface, and
  it is what made `123av`/`PornSlash`/`WatchPorn` disagree with the fleet at
  review time.

## Consequences

- Clients see a new version only after the next tick, not at merge. That
  latency is the price of the model; `workflow_dispatch` is the lever.
- The bump commit is the only machinery commit that lands on `main` without
  a PR. Linear history is a branch rule, so it is a single-parent commit —
  but **`main`'s required status checks reject a direct push** (`GH006: 7 of
  7 required status checks are expected`, run 46231393858): required checks
  gate pushes, not only merges. Classic protection has no App bypass (only
  `enforce_admins`), so the seven contexts live in the `main-protection`
  repository ruleset with `non_fast_forward` and `required_linear_history`,
  and its `bypass_actors` list the machinery App (`actor_type: Integration`,
  `bypass_mode: always`) and the owner. Classic protection keeps its other
  rules but no longer requires checks. A rejection still stops the lane on
  the first attempt rather than retrying a permanent one.
- `APPROVE_ALLOWLIST` needs no `Version bump` entry (there are no PR runs to
  approve) — the narrower fix in #1682 becomes moot.
- **Enforcement, not just convention**: the `plugin-shape` gate (a required
  check) fails a PR whose diff adds or removes a provider `version =` line, so
  the rule holds even when the prompt discipline does not. `AGENTS.md` and the
  `fix-provider` skill lose their "bump the version" instructions.
- `14-rebase`'s version-file conflict class stays as a fallback; with PRs no
  longer touching `version` lines it should rarely fire.
