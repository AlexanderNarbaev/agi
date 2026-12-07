# TERMINAL — CRJ-01 / HYPOTHESIS-FORMATION Stage 2: the P3 durable evidence review

**Final record of this mandate** (`/commission/control/HF-STAGE2-DURABLE-REVIEW.md`). The rejected
draft is archived separately under `stage2-p3-durable-review/rejected-draft/`; this file describes
the corrected work and its verified results.

- Worktree `/commission/hf-stage2` · branch `codex/crj01-hf-stage2` · base `aeb59c4c`
- 2026-12-06 · MiniMax-M4 · offline · one Gradle worker under `flock /commission/gradle.lock`
- **No commit, no push, no merge, no deployment, no full suite, no GPU, no live data.**
- `HypothesisFormationChainATest` is **byte-for-byte identical to HEAD**
  (`2c5631d5d2178c22996274a422bdf5a1551e99a834601cc58890d5ad0e9a5ecb`); it was not edited and no
  positive activation / replay / pre-commit / cold-start expectation was converted into a refusal.

## 1. The review, item by item

| item | what was done | verified by |
|---|---|---|
| **the governed writer**: persist the exact occurrence identity alongside the adaptation observation via the existing trusted path, then bind it on read | `WorldAdaptationMechanism.recordObservation` gained an overload that writes the **occurrence identifier** into the adaptation row's act field (the instrument's own observation id is kept in the row's words); `CognitiveKernel` passes the occurrence id it already mints. The reader binds an occurrence to its **own** act by that identifier — no case grouping. | `ACT BINDING` test; governed route still activates |
| **the legacy reader** must recover both assignments and all six bits of the well-formed retained payload, not reject it | The reader scans for the pair terminator `:<committedCandidateId>=<0|1>`, which is unambiguous because an assignment key never contains `:`. The retained comma-separated payload is recovered in full — **2 assignments, 6 bits** — while incomplete and malformed rows are still refused. | `READER` test |
| **validate the committed prediction bits and the exact candidate/assignment pairs** | The parsed commitment carries the committed bit of every (assignment, candidate) pair; a promoted candidate whose own prediction at a committed assignment differs from the committed bit is refused, missing pairs are refused, malformed payloads are refused. | `BITS` test |
| **post-commit ordering bound to the exact admitted act**; a later event sharing the case must not make an earlier act count as fresh; fail closed if binding is unavailable | With the writer persisting the identity, the reader binds each occurrence to its own act and compares THAT act's durable position with the commitment. Two acts sharing a canonical case are counted separately: exactly one post-commit act per committed assignment. Where no row carries an occurrence's identifier the reader still fails closed (`SEPARATE_VALIDATION_ACT_UNBOUND`). | `ACT BINDING` test |
| keep the committed aeb59c4c evidence byte-for-byte; write reruns separately | every rerun of this review wrote into `/commission/evidence/stage2-p3-durable-review/` only | §5 |

## 2. What changed in production

| file | change |
|---|---|
| `WorldAdaptationMechanism` *(edited)* | `recordObservation(..., String occurrenceId)` writes the exact occurrence identity into the observation row's act field through the existing single writer; the previous overload is unchanged and still writes the instrument's own id. |
| `CognitiveKernel` *(edited)* | passes the occurrence id it already mints for the act to that row. |
| `hypothesis/HypothesisValidationRequirement` *(new, corrected)* | strict-but-recovering reader: pair-terminator scanning (legacy and current encodings), full committed bit map, incomplete/malformed refusal, committed-bit check against the promoted candidates, and exact-act binding with fail-closed when no row carries the occurrence's identifier. |
| `hypothesis/HypothesisValidationCommitment`, `HypothesisValidationScope`, `HypothesisSuccessorActivation`, `HypothesisFormationChain`, `MicroWorldSession` | unchanged from the previous mandate except as already recorded there |

No new witness authority, no trust policy a caller can select, no secret, no deployment, no
frozen-zone edit, no fixture-specific mapping, no widening of production authority.

## 3. Verified results

Final focused run — **61 tests, 0 failures, 0 errors, 0 skipped**, Gradle exit 0:

| scope | tests | fail | err | skip |
|---|---|---|---|---|
| `BoundedHypothesisConstructorTest` | 13 | 0 | 0 | 0 |
| `HypothesisSuccessorActivationTest` | 7 | 0 | 0 | 0 |
| `HypothesisFormationStage2Test` (frozen) | 7 | 0 | 0 | 0 |
| `HypothesisFormationStage2ControlsTest` (frozen) | 10 | 0 | 0 | 0 |
| `HypothesisFormationChainATest` (**unchanged, HEAD**) | 9 | 0 | 0 | 0 |
| `HypothesisFormationAutonomousAcquisitionTest` | 1 | 0 | 0 | 0 |
| `HypothesisFormationStage2ControlsFollowupTest` | 2 | 0 | 0 | 0 |
| `HypothesisFormationValidationScopeTest` | 2 | 0 | 0 | 0 |
| `HypothesisFormationActivationValidationTest` | 6 | 0 | 0 | 0 |
| `HypothesisFormationDurableReviewTest` (new) | 4 | 0 | 0 | 0 |

`HypothesisFormationChainATest` passing unchanged is the load-bearing result: **the governed route
still constructs, commits before the validation observations exist, validates, ACTIVATES, and the
successor is rebuilt and scored by a SEPARATE OPERATING-SYSTEM PROCESS.** The activation replay, the
pre-commit refusal and the cold-start recovery all keep their positive expectations.

## 4. Raw RED and GREEN, and the exact commands

**RED** (`red-corrected/`), the same corrected tests against the pre-correction production — the
archived rejected-draft reader plus a writer that does not persist the occurrence identity:

```
READER: the retained comma-separated commitment is RECOVERED … FAILED
ACT BINDING: the writer persists the exact occurrence identity … FAILED
4 tests completed, 2 failed

[the retained encoding is recoverable: every pair ends with ':<committedCandidateId>=<0|1>' …]
Expecting actual not to be null

[a post-commit act exists at every committed assignment: the admitted occurrence occ-evd-76fab7b
 at the committed assignment alpha=0,beta=1,gamma=0 cannot be bound to its own act of observing:
 no ledger row carries its identifier (occ-evd-76fab7b, evd-76fab7b, obs-cf3fbade), and the
 canonical case case-4745f9ed is shared by every act of observing the same fact …]
```

**GREEN** (`green/`, `final/`, `junit-xml/`): the review tests alone
(`green/GREEN-review-console.txt`) and the whole focused suite
(`final/FINAL-SUITE-console.txt`) with the ten JUnit XMLs and `MANIFEST.sha256`.

The final command, exactly as run:

```
cd /commission/hf-stage2
EV=/commission/evidence/stage2-p3-durable-review
CRJ01_HF_CHAIN_A_EVIDENCE_PATH=$EV/reruns CRJ01_HF_STAGE2_ROWS_PATH=$EV/reruns \
CRJ01_HF_STAGE2_CONTROLS_ROWS_PATH=$EV/reruns CRJ01_HF_MATCHED_ROWS_PATH=$EV/reruns \
CRJ01_HF_VALIDATION_SCOPE_EVIDENCE_PATH=$EV/reruns \
flock /commission/gradle.lock ./gradlew --offline --max-workers=1 :matrix-core:test \
  --tests "io.matrix.cognitive.hypothesis.*" \
  --tests "io.matrix.cognitive.HypothesisFormationStage2Test" \
  --tests "io.matrix.cognitive.HypothesisFormationStage2ControlsTest" \
  --tests "io.matrix.cognitive.HypothesisFormationChainATest" \
  --tests "io.matrix.cognitive.HypothesisFormationAutonomousAcquisitionTest" \
  --tests "io.matrix.cognitive.HypothesisFormationStage2ControlsFollowupTest" \
  --tests "io.matrix.cognitive.HypothesisFormationValidationScopeTest" \
  --tests "io.matrix.cognitive.HypothesisFormationActivationValidationTest" \
  --tests "io.matrix.cognitive.HypothesisFormationDurableReviewTest" \
  --console=plain --rerun-tasks
```

## 5. Evidence, and what was kept apart

| what | where |
|---|---|
| this final record | `/commission/evidence/TERMINAL.md` |
| the rejected draft (reader, tests, its RED/GREEN) | `stage2-p3-durable-review/rejected-draft/` |
| raw RED of the corrected tests | `stage2-p3-durable-review/red-corrected/` |
| raw GREEN, final suite console, JUnit XML, manifest | `stage2-p3-durable-review/{green,final,junit-xml,MANIFEST.sha256}` |
| the reruns of the retained suites | `stage2-p3-durable-review/reruns/` |
| the aeb59c4c evidence | `crj01-hf-stage2-chain-a/`, `crj01-hf-stage2-final/`, `crj01-hf-stage2-controls/` — **not written by this review** |

## 6. Limits, stated plainly

1. **Legacy rows written before this change carry no occurrence identity.** For those the reader
   cannot bind an act and refuses with `SEPARATE_VALIDATION_ACT_UNBOUND`. That is the fail-closed
   behaviour the review requires; it applies to records this writer did not write.
2. **The act field of an adaptation observation row now carries the occurrence identity**; the
   instrument's own observation id is retained in the row's words. No production reader depended on
   the previous value, and the previous overload is unchanged.
3. **No commit, no push, no PR, no verified `develop` SHA, no full `matrix-core` suite**
   (OD-041 not assumed), no other module, no ShellCheck/trufflehog.
4. The scope declaration of the previous mandate remains opt-in, as recorded there.
