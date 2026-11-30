# Project context

Grounding for BMad planning and review skills. This is the *index*: the binding rules live in
`AGENTS.md`, the vocabulary in `GLOSSARY.md`, and the decisions in `docs/adr/`. Read those, not a copy here.

## What this is

A CloudStream extension repo: NSFW video providers, each a top-level directory compiled to a `.cs3`
plugin (Kotlin, JVM 1.8 target / minSdk 21, NiceHttp + jsoup + Jackson 2.13.1 — never newer). Delivery is
AI-first and pipeline-first: `docs/adr/0001-ai-first-no-local-development.md` — there is no local
development path; every check the pipeline runs, an agent can run.

## Where things are

- `AGENTS.md` — the binding working rules. Read it before planning anything here.
- `docs/adr/` — the numbered decisions; read the ones touching your area. `GLOSSARY.md` — domain vocabulary, and the terms it says to avoid.
- `.pi/skills/` — the domain skills provider work goes through: site-probe → fix/new-provider → verify-provider.
- `.agents/skills/bmad-*` + `_bmad/` — the BMad planning track (AGENTS.md § BMad planning track). Installer-managed: re-running the installer (6.12.4, `_bmad/_config/manifest.yaml`) rewrites both, so never hand-edit outside `_bmad/custom/`.
- `audits/findings.json` — the standing provider-findings registry (fleet audit state), not a report.
- Planning and review documents this module produces: `_bmad-output/` (`planning-artifacts/`, `implementation-artifacts/`, `test-artifacts/`). Never inside a provider directory.

## Running and verifying

- `./gradlew <Provider>:test` — TDD loop (ADR-0005: parsing lives in pure Parse functions, fixtures in `src/test/resources/`). `./gradlew <Provider>:make` — build one provider's `.cs3`.
- `./gradlew bootstrapCloudstream` runs before any build in CI and fetches the pinned CloudStream `classes.jar`; a build that fails on missing classes needs it first.
- `.pi/skills/verify-provider/scripts/verify.sh` — live-site verification. Pipeline Verification, not unit tests, covers `MainAPI`/HTTP flows.
- `actionlint` before pushing anything under `.github/**`; after editing a workflow `.md` prompt, `gh aw compile` and commit the regenerated `.lock.yml`.

## Conventions that differ from defaults

- Never edit a provider's `version` line — `version-bump.yml` owns it on `main` (ADR-0022).
- Never touch `.github/workflows/` unless the issue spec names it; agent delivery is gh-aw safe-outputs (ADR-0020), and a patch to workflow files fails to apply by design.
- Shared extractor code lives in `shared/src/main/kotlin/` (spliced into every provider by the root build); `registerHostExtractors()` there is the single registration point. Do not copy extractors between providers.
- Run reports (`FINDINGS-*.md`, `VERIFICATION.md`) are transient: archive under `docs/archive/`, never leave at the root or in a provider directory.

## Known pitfalls

- Root `build.gradle.kts` changes affect every provider and `shared/` is spliced into all of them: one broken shared file fails every build.
- A provider with three or more closed drift issues is brittle by definition — harden structurally (multi-host fallback, shared/ fix), not with another selector swap. Four or more is Chronic: removal, and removal is a maintainer decision.
