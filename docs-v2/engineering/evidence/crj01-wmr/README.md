# CRJ-01 / WORLD-MODEL-REVISION — the retained evidence

**Status:** **CANONICAL — DEV evidence of an executed wave.** The wave is
`docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION.md`; its contract, written **before** the
mechanism existed, is `docs-v2/engineering/CRJ-01-WORLD-MODEL-REVISION-PREREGISTRATION.md`.
**Baseline:** `77b55b9a7bb063c9300125b436333423bccf07d5` (`develop`, detached). **Date:**
2026-11-30.

> **What this evidence is.** The reserved evaluation in it is **DEV evidence**. It was reserved
> before the experiments and it was untouched, but it is **not** a sealed set and it is **not**
> reported as one. **No superiority is claimed**, no arm comparison was run, and there is **no
> p-value** — the reserved evaluation yielded **zero answered cases**, which is §9.1 of the
> report.

---

## What is here

| the artefact | what it is |
|---|---|
| `CRJ-01-WMR-REPRODUCTION-green.xml` | the **GREEN** run of the gate — `io.matrix.cognitive.WorldModelRevisionServedTest`, **24 tests, 0 failures, 0 errors, 0 skipped** |
| `CRJ-01-WMR-REPRODUCTION-red.xml` | the **RED** reproduction — the same class with the mechanism off, **24 tests, 18 failures** |
| `CRJ-01-WMR-ROWS.json` | the **measured per-case rows** — one row per family: its candidates, its well-specification, its gains, its probes, its chain, its survivors, its state, its answer on the reserved assignment, and what the surviving **majority** held |
| `MANIFEST.sha256` | the SHA-256 of every artefact of the wave, including the two frozen catalogues, the production files, the **instrument that reads the freeze**, the two reviews and this file |
| `REVIEW-1.md` | the **first independent review** — its verdict, its findings and their resolutions |
| `REVIEW-2.md` | the **second, acceptance** review — its four blockers and their resolutions |
| `MANIFEST-BASELINE-77b55b9a.sha256` | the digests of the production files **at the baseline** — the bytes the independent family author had in front of them |

## How to verify it

```bash
# from the repository root
sha256sum -c docs-v2/engineering/evidence/crj01-wmr/MANIFEST.sha256

# verify the manifest AND re-derive every published figure
python3 scripts/wmr-retain.py --check

# re-run the gate — named offline Gradle, under the repository's lock, the pinned JDK
env -u GIT_CONFIG_COUNT JAVA_HOME=$HOME/jdk25 GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.WorldModelRevisionServedTest" --console=plain

# the RED reproduction — the switch lives in the TEST class, not in the production code
CRJ01_WMR_RED=true env -u GIT_CONFIG_COUNT JAVA_HOME=$HOME/jdk25 \
  GRADLE_USER_HOME=$PWD/.gradle/dsh-home flock /tmp/gradle-matrix.lock \
  ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.WorldModelRevisionServedTest" --console=plain
```

## The two runs

| | GREEN | RED |
|---|---|---|
| the mechanism | in force | **off** — the class reproduces the code as it was **before** the wave |
| tests | 24 | 24 |
| failures | **0** | **18** |
| the switch | — | `CRJ01_WMR_RED=true`, an environment variable read **by the test class** |

The **six** methods that are green in **both** runs are the ones that **should** be: the
**three** catalogue tests (they read the frozen files, not the mechanism), the **equal-score
control**, the **revision-disabled control** and the **zero-survivor impossibility proof** (it
is a property of the truth tables, not of the mechanism) — because each of them tests
something the mechanism deliberately does **not** change.

**The served path cannot reach the switch.** The policy is absent by default and the only seam
is the package-private `CognitiveService.worldModelPolicy(...)`, which the container never calls.

## The rows — what the measurement says

The nine families end with the **same** survivors (**2**) and the **same** answer (an
**abstention** with confidence **0.0**), and their final state is **TYPED**:
`INSUFFICIENT_EXHAUSTED` for the six well-specified families and — under the canonical journey
order — `INSUFFICIENT_CONFLICTED` for two of the three misspecified ones. The **third**
(`wmr-fam-h`) ends `INSUFFICIENT_EXHAUSTED`, because its contradiction was opened **after** the
last observation the model applied. So the chain's own state separates the two kinds only
**partially** and **order-dependently**. What separates them **perfectly** — **3 of 3**
misspecified families against **0 of 6** well-specified ones, under **both** orders — is the
journey's **HELD** revision, and that is the **pre-existing W45 disposition rule's** work and
not this wave's. That is the wave's central negative (`H8`) and it is **retained**, not
smoothed.

The surviving candidates' **majority** holds `false` about the reserved assignment and the
**independent oracle** holds `true` — so a system that had answered with the majority's value
would have been **wrong in 9 of 9**. The abstention is the correct epistemic act; the score is
an **empty denominator**, not a bad score.

## What no test here writes

**No test in this wave writes into `docs-v2/`.** The measured rows are written into
`matrix-core/build/world-model-revision/CRJ-01-WMR-ROWS.json` and **copied** here by hand;
the copy is pinned by the manifest, so a silent rewrite is detectable. The historical suites
assert the same property of themselves (`io.matrix.knowledge.InformationGuidedAcquisitionServedTest:760`).

## The frozen catalogues — where they live and what they are

The two catalogues are **test inputs**, not evidence files, and they are pinned by the same
manifest:

- `matrix-core/src/test/resources/crj01-wmr/wmr-families-v1.json` — five structurally different
  priors (monotonicity, symmetry, asymmetry, closure, parsimony), authored by an author who
  read **nothing** (`sources_read: []`);
- `matrix-core/src/test/resources/crj01-wmr/wmr-families-v2.json` — four priors that fix one
  bit, authored by an author who read **one** file (the JSON shape of v1).

Neither author read the world's hidden rule or the oracle. The **split** is identical in both
and was **reserved before the experiments**: reserved `power=1,switch=1`; learning
`power=0,switch=0`, `power=0,switch=1`, `power=1,switch=0`.
