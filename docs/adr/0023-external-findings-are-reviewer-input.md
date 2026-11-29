# External findings are Reviewer input, never a Verdict and never a trigger (ADR-0023)

Issue #1685; found while triaging the review lanes (#1684).

## Decided

- **One decision point.** 06-review reads what the analyzers reported on the
  current head — reviews and inline comments from *any* author, plus
  non-green checks' annotations — re-derives each finding against the diff,
  assigns **blocking** (high/critical severity, or a red quality gate on the
  PR's new code) or **non-blocking**, and adopts the blocking ones as its own
  Review findings. The verdict stays the only machine-readable decision.
- **A finding counts only on the head sha.** An inline comment whose
  `commit_id` is not the head is stale by construction.
- **The repair lane reads the verdict, nothing else.** 07-fix-loop fixes what
  06 carried and never a linter nit 06 dropped.
- **A third-party review never triggers a round**, and never issues a verdict.
  A red external check still withholds readiness (it is a Readiness gate): 06
  does not add `status/ready-to-merge` while any check on the head is red, and
  the conveyor's `_effective_ready()` withholds its readiness stamp, names the
  holding check and pings the owner **once per head**, only when every blocker
  is third-party. The naming/ping runs on the blocked/unstable path; a
  `clean` head has no non-green check, so there is nothing to name. That is
  the deadlock this ADR closes: readiness held by Codacy, no lane acting,
  nobody told.

## Why

PR #1631: a `codacy-production[bot]` review opened a full 1200-credit repair
session, so the trigger was narrowed to first-party reviewers — correct for
cost, but it left external findings with **no consumer at all**. #1684 is the
counter-example that makes the gap visible: Codacy found three real bugs in a
gate written minutes earlier (fail-open on an uncomputable diff, a false
positive on new providers, a retry that could omit concurrently merged
providers), and no lane was in a position to act on any of them; a human
happened to read the review.

## Consequences

- Cost stays bounded: an analyzer can never spend credits by itself, and its
  findings enter exactly one bounded Reviewer round.
- 06 must be honest about what it drops — a dropped finding named in the
  verdict is auditable; silently dropping it makes the red check look
  arbitrary.
- Vendor coverage is shippable in slices: Codacy (review + inline comments)
  works today; SonarCloud/CodeFactor expose conclusions and annotations only,
  so a red check with no readable finding is reported by name rather than
  guessed at.
- `GLOSSARY.md` gains **Review finding**, **External finding**, **Verdict**,
  **Readiness gate**, and **Gate** loses its misleading
  `_Avoid_: CI gate, quality gate` for the check-conclusion sense.
