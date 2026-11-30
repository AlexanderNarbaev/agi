# CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the retained evidence

This directory holds everything the wave claims, and nothing it does not.

**No sealed gold is here, and none was read or transmitted.** The evaluation instrument is
**DEV evidence**: the truth tables live in the **test tree**
(`matrix-core/src/test/java/io/matrix/crj/dwa/DwaOracle.java`), never in production code.

**No human authorship is claimed.** Every frozen artefact declares
`author_kind: "ai-agent"`, and every artefact declares the sources it read and the sources it
was forbidden to read.

## what is here

| the artefact | what it is |
|---|---|
| `CRJ-01-DWA-REPRODUCTION-green.xml` | the **GREEN** run of the named gate `io.matrix.cognitive.DynamicWorldAdaptationServedTest` — **25 tests, 0 failures** |
| `CRJ-01-DWA-REPRODUCTION-red.xml` | the **RED** reproduction — the same run with `CRJ01_DWA_RED=true` — **25 tests, 13 failures** |
| `CRJ-01-DWA-ROWS.json` | the **measured rows**: one row per world per arm, **16 rows** (two worlds x eight arms), with the detection delay and the establishment delay measured **from the change point** (W1: the 3rd observation; W2: the 2nd), the **actual world probes** (12 in every arm — an investigation probe REPLACES a learning probe), the **ledger** counts of the discrepancy alerts and of the investigation discriminations, the **false ALERTS** (7) and the **false ESTABLISHED changes** (0) kept apart, the six states counted separately, the reserved before/after counts and the historical provenance |
| `CRJ-01-DWA-IDENTIFIABILITY.txt` | the output of `scripts/dwa-identifiability.py` — what the **permitted observations** can decide, computed from the frozen artefacts alone, reading **three JSON files and no production code, no test code and no measured value**. It carries the wave's **two structural blockers** |
| `MANIFEST.sha256` | every artefact of the wave, with the SHA-256 that pins it |
| `REVIEW-1.md` | the first independent adversarial review, its findings and their resolutions |
| `REVIEW-2.md` | the acceptance review, its blockers and their resolutions |

## how to verify it

```bash
cd /home/alexandr-narbaev/Projects/matrix-worktrees/dsh-writer

# the manifest, and every published figure re-derived from the retained artefacts
sha256sum -c docs-v2/engineering/evidence/crj01-dwa/MANIFEST.sha256
python3 scripts/dwa-retain.py --check

# the predecessor wave's evidence must STILL verify
python3 scripts/wmr-retain.py --check
```

`scripts/dwa-retain.py --check` re-derives the GREEN and the RED counts from the retained
JUnit XMLs, the per-world measurements from the retained rows and the structural blockers from
the retained identifiability output, and compares them with the numbers the report,
`PROJECT-STATE.md`, `ROADMAP.md` and `TEST-CATALOGUE.yml` carry. **A stale figure is a
FAILURE, not a quiet change.** The script also re-verifies the predecessor wave's evidence,
because a wave that changes a shared production file must not be able to weaken a historical
pin check.

## what the evidence does NOT show

- **It does not show that a wrong prior is separated from a right one.** No family of either
  world is refuted by the permitted observations, so the wrong-prior cell is empty; the
  family-misspecification state was never reached and its behaviour is **unverified**.
- **It does not score the reserved evaluation for `dwa-w1`**, whose reserved instances are
  the same under both regimes.
- **It establishes no superiority and no generalisation.** Two synthetic worlds, eight arms,
  **two matched comparisons per world** (the silent comparator and the announcing comparator).
- **The same-observation-sequence attribution is NOT EXECUTED.** The request stream, the access
  and the caps are matched, but the **actual observation streams diverge** — the enabled arms
  substitute investigation probes for learning probes at specific assignments. The comparison
  is therefore a **matched-request-stream comparison with divergent autonomous paths**, and
  no necessity result is claimed in the stronger same-observation-sequence sense.
- **It does not close the learning-episode bypass**, which is explicit and out of scope.
