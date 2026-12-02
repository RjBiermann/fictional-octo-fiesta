package com.kraptor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Wiring assertions for the build-gating epic (issue #918, epic #910).
 *
 * #920's classifier only pays off while both consumers keep consuming it:
 * `.github/workflows/build.yml` must end the run on `none` and build only the affected
 * providers on a subset (#919), and `.github/workflows/version-bump.yml` must bump exactly
 * those providers with its loop guards intact (#921). Both are plain Actions YAML, so no
 * other check in CI notices when a step loses its `if:` guard or a case arm is reworded —
 * the next push simply rebuilds (or republishes) the whole fleet and stays green.
 *
 * These are structural assertions over the committed workflow text, not a GitHub Actions
 * emulator. Two deliberate boundaries:
 *
 * - The `paths:` pre-filter behaviour itself cannot be unit-tested locally (agreed on
 *   #918); it is dry evidence on the PR. Here we only pin that a classifier change still
 *   produces a run, which is what keeps the gate self-healing.
 * - The decision table lives in [AffectedSetTest] — its fixtures double as the epic's
 *   classification evidence — and the rewrite in [VersionBumpTest]. This class pins the
 *   seam between the scripts and the workflows that call them.
 */
class BuildGatingWiringTest {

    private val repoRoot = findRepoRoot()
    private val buildFile = File(repoRoot, ".github/workflows/build.yml")
    private val bumpFile = File(repoRoot, ".github/workflows/version-bump.yml")
    private val buildText = buildFile.readText()
    private val bumpText = bumpFile.readText()
    private val buildSteps = stepsOf(buildFile)
    private val bumpSteps = stepsOf(bumpFile)

    private class Step(val name: String, val body: String) {
        fun has(text: String) = body.contains(text)
        fun matches(regex: Regex) = regex.containsMatchIn(body)
    }

    @Test
    fun `build workflow consumes the classifier contract`() {
        val classify = buildSteps.named("Classify affected set")
        assertTrue(
            "build.yml must classify through the shared script, not an inline diff",
            classify.has("bash scripts/affected-set.sh --diff"),
        )
        // The contract is none | <Provider> lines | ALL; each verdict has exactly one mode.
        assertTrue("ALL (full) must map to mode=full", classify.matches(Regex("""ALL\)\s+mode=full""")))
        assertTrue("none must map to mode=none", classify.matches(Regex("""none\)\s+mode=none""")))
        assertTrue("every other verdict is a subset", classify.matches(Regex("""\*\)\s+mode=subset""")))
        // Fail closed: a classifier error is a full build, never a silent skip.
        assertTrue(
            "an unclassifiable diff must fail closed to a full build",
            classify.has("|| classified=ALL"),
        )
        // No pushed range (dispatch, new branch, zero SHA) is a forced full build too.
        // `mode=full` alone is already satisfied by the ALL arm above, so pin the branch
        // itself: its event/SHA test and the log line only that branch prints.
        assertTrue(
            "a dispatch/zero-SHA push must force a full build",
            classify.has("\"\$EVENT_NAME\" != \"push\"") &&
                classify.has("-z \"\$BEFORE\"") &&
                classify.has("\"\$BEFORE\" =~ ^0+\$") &&
                classify.has("no pushed range to classify"),
        )
    }

    @Test
    fun `a none verdict stops the run before any build or publish step`() {
        val afterClassifier = buildSteps.dropWhile { it.name != "Classify affected set" }.drop(1)
        assertTrue("build.yml lost every step after the classifier", afterClassifier.size > 5)
        for (step in afterClassifier) {
            assertTrue(
                "build.yml step '${step.name}' must skip on a none verdict " +
                    "(if: steps.affected.outputs.mode != 'none') — otherwise a docs-only " +
                    "push still runs cleanup, publish and the Codeberg mirror",
                step.matches(Regex("""if:.*steps\.affected\.outputs\.mode != 'none'""")),
            )
        }
        // Named explicitly: these three are the steps whose accidental un-gating publishes.
        buildSteps.named("Clean old builds")
        buildSteps.named("Build Plugins")
        buildSteps.named("Push builds")
    }

    @Test
    fun `subset verdict builds and republishes only the affected providers`() {
        val build = buildSteps.named("Build Plugins")
        assertTrue("the affected set must drive the task list", build.has("PROVIDERS"))
        assertTrue("full mode keeps the whole-fleet build", build.has("./gradlew test make makePluginsJson"))
        assertTrue("subset mode builds per affected provider", build.has(":test") && build.has(":make"))
        assertTrue(
            "the registry must be regenerated on every non-none run — including the subset arm",
            build.has("./gradlew \"\${tasks[@]}\" makePluginsJson"),
        )
        assertTrue(
            "only the rebuilt providers may be republished",
            build.has("cp \"\$provider/build/\$provider.cs3\""),
        )
    }

    @Test
    fun `subset cleanup drops only providers that no longer exist`() {
        val clean = buildSteps.named("Clean old builds")
        assertTrue("full mode still wipes the builds branch", clean.has("rm -f ./*.cs3"))
        assertTrue(
            "subset mode must decide per artifact, by whether the provider still has a build file",
            clean.has("[[ -f \"\$GITHUB_WORKSPACE/src/\$name/build.gradle.kts\" ]] || rm -f \"\$cs3\""),
        )
    }

    @Test
    fun `a gated input change still produces a build run`() {
        assertTrue(
            "build.yml's push allow-list must include scripts/affected-set.sh — otherwise a " +
                "classifier edit ships ungated and the next push gates on unexercised code",
            buildText.contains("- 'scripts/affected-set.sh'"),
        )
        // #1703: the wiring suite below asserts over these two workflows, so an edit to
        // either must start a run — otherwise the only test that pins it never executes.
        for (workflow in listOf("build.yml", "version-bump.yml")) {
            assertTrue(
                "build.yml's push allow-list must include .github/workflows/$workflow, or a " +
                    "rewrite of it merges blind (#1703)",
                buildText.contains("- '.github/workflows/$workflow'"),
            )
        }
    }

    @Test
    fun `both consumers read the changed-file list from the same classifier`() {
        assertTrue("build.yml must call the shared classifier", buildText.contains("scripts/affected-set.sh"))
        assertTrue("version-bump.yml must call the shared classifier", bumpText.contains("scripts/affected-set.sh"))
        // One contract, one implementation: a second inline classifier would drift.
        assertFalse("build.yml must not classify paths inline", buildText.contains("git diff --name-only"))
        // Main-side bumping reads no pushed range from an event, so the lane names one
        // itself — that diff is the classifier's input, never a verdict of its own.
        assertTrue(
            "version-bump.yml may only hand a revision range to the shared classifier",
            bumpText.contains("git diff --name-only \"\$base\"..HEAD") &&
                bumpText.contains("| bash scripts/affected-set.sh"),
        )
    }

    @Test
    fun `version bump classifies the last bump commit's range against main`() {
        assertTrue("cron drives the lane", bumpText.contains("cron: \"*/15 * * * *\""))
        assertTrue("dispatch is the manual lever when a publish cannot wait", bumpText.contains("workflow_dispatch:"))
        val bump = bumpSteps.named("Bump and push to main")
        assertTrue("the bump reuses the shared classifier", bump.has("bash scripts/affected-set.sh"))
        assertTrue(
            "two-dot range: <last bump>..HEAD is exactly what has to be bumped",
            bump.has("\"\$base\"..HEAD") && !bumpText.contains("..."),
        )
        assertTrue(
            "a test-only shared change must not bump all 26 providers",
            bump.has("--ignore-shared-tests"),
        )
        assertTrue("an unclassifiable range writes nothing", bump.has("if ! affected="))
    }

    @Test
    fun `version bump measures from the marker commit, bound to the Actions bot`() {
        // The measurement IS the state: the baseline is the last commit this lane wrote,
        // found by its subject marker and bound to the bot author.
        val base = bumpSteps.named("Find the bump baseline")
        assertTrue("the baseline is the last commit this lane wrote", base.has("--grep='[skip version-bump]'"))
        assertTrue(
            "the marker alone is prose anyone can write — bind it to the Actions bot author",
            base.has("41898282+github-actions[bot]@users.noreply.github.com"),
        )
        assertTrue(
            "subject only: a squashed PR body quotes its own bump commit",
            base.has("\$3 ~ /\\[skip version-bump\\]/ {print"),
        )
        assertTrue(
            "before the first bump the baseline is the root commit",
            base.has("git rev-list --max-parents=0 HEAD"),
        )
        val bump = bumpSteps.named("Bump and push to main")
        assertTrue("the bump commit carries the marker", bump.has("[skip version-bump]"))
        assertTrue(
            "a bump commit must carry provider build files only",
            bump.has("^[^/]+/build\\.gradle\\.kts$"),
        )
    }

    @Test
    fun `version bump pipes the affected set into the bumper and stays a writer only`() {
        // The bump step is where #1334's two regressions lived (26 spurious bumps and a
        // version collision): pin that the affected set actually reaches the bumper,
        // not just that some token exists somewhere in the file.
        val bump = bumpSteps.named("Bump and push to main")
        assertTrue(
            "the affected set must be piped into the bumper with its note",
            bump.has("printf '%s\\n' \"\$affected\"") &&
                bump.has("| bash scripts/bump-provider-versions.sh --note \"\$NOTE\""),
        )
        assertTrue(
            "the note must name the baseline it was computed from, or a provider freezes",
            bump.has("NOTE=\"#921: version bump (main \$(git rev-parse --short \"\$BASE_SHA\"))\""),
        )
        for (forbidden in listOf("gh pr merge", "gh pr review", "gh pr edit", "gh issue", "gh api", "--add-label")) {
            assertFalse(
                "version-bump.yml must never call '$forbidden' — it only writes bump commits",
                bumpText.contains(forbidden),
            )
        }
        // Scope the token: contents: write is the push; anything wider is a boundary break.
        assertTrue("the bump needs contents: write", bumpText.contains("contents: write"))
        assertFalse("version-bump.yml must not request pull-requests: write", bumpText.contains("pull-requests: write"))
        assertFalse("version-bump.yml must not request issues: write", bumpText.contains("issues: write"))
        assertFalse("version-bump.yml must not request actions: write", bumpText.contains("actions: write"))
    }

    @Test
    fun `the bump lane is cron and dispatch only, pushing as the machinery App`() {
        // Any PR trigger would put the increment back into a PR branch — the race ADR-0022
        // retired. Fork and dependabot scoping went with it: the lane never sees a PR.
        assertFalse("no PR trigger", bumpText.contains("pull_request:"))
        assertFalse("there is no PR branch to scope any more", bumpText.contains("pull_request.head.repo.full_name"))
        assertFalse("the lane takes no trigger label — it is timer-driven", bumpText.contains("ai-fix"))
        val mint = bumpSteps.named("Mint machinery App token")
        assertTrue(
            "the App token mint must stay guarded on the registration, like every other lane",
            mint.has("vars.MACHINERY_APP_CLIENT_ID") &&
                mint.has("secrets.MACHINERY_APP_KEY") &&
                mint.has("permission-contents: write"),
        )
        val bump = bumpSteps.named("Bump and push to main")
        assertTrue("the bump pushes to main", bump.has("HEAD:refs/heads/main"))
        // A GITHUB_TOKEN push starts no workflow run; only the App push re-triggers Build,
        // which is the only thing that publishes plugins.json.
        assertTrue(
            "the push rides the minted App token",
            bump.has("PUSH_TOKEN: \${{ steps.app.outputs.token || github.token }}"),
        )
        assertTrue(
            "a branch-gate rejection is not a race — fail after one, do not burn the loop",
            bump.has("GH006|GH013"),
        )
    }

    // ── helpers ──────────────────────────────────────────────────────────────────

    private fun stepsOf(workflow: File): List<Step> {
        // `- name:` sits at six spaces inside `jobs.<job>.steps`.
        val stepName = Regex("""^ {6}- name: (.+)$""")
        val lines = workflow.readLines()
        val steps = mutableListOf<Step>()
        var i = 0
        while (i < lines.size) {
            val match = stepName.find(lines[i])
            if (match == null) {
                i++
                continue
            }
            val body = StringBuilder()
            i++
            while (i < lines.size && stepName.find(lines[i]) == null) {
                body.append(lines[i]).append('\n')
                i++
            }
            steps.add(Step(match.groupValues[1].trim(), body.toString()))
        }
        return steps
    }

    private fun List<Step>.named(name: String): Step =
        firstOrNull { it.name == name }
            ?: error("step '$name' is missing from this workflow — re-check the build-gating wiring (#918)")

    /** Gradle runs the test task with the provider project as working dir; walk up to the root. */
    private fun findRepoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it).absoluteFile }
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, ".github/workflows").isDirectory) {
                return dir
            }
            dir = dir.parentFile
        }
        error("cannot locate repo root from ${System.getProperty("user.dir")}")
    }
}
