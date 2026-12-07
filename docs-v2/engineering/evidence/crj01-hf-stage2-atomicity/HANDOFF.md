# TERMINAL — CRJ-01 / HYPOTHESIS-FORMATION Stage 2: served integration acceptance, first bounded pass

**Record of this mandate** (`/commission/control/HF-STAGE2-SERVED-REVIEW.md`, `TASK.md`).
Baseline `89a9c607`, worktree clean at the start of the pass.

- Worktree `/commission/hf-stage2` · branch `codex/crj01-hf-stage2` · base `89a9c607`
- 2026-12-06 · MiniMax-M4 · offline · one Gradle worker under `flock /commission/gradle.lock`
- **No commit, no push, no merge, no deployment, no full suite, no GPU, no live data.**
- `HypothesisFormationChainATest` was **not edited** and no positive activation / replay / pre-commit /
  cold-start expectation was converted into a refusal; the frozen `HypothesisFormationStage2Test`
  and `HypothesisFormationStage2ControlsTest` were re-executed unchanged.

## 1. The review findings, independently revalidated BEFORE any edit

| finding | revalidation | evidence |
|---|---|---|
| a promotion can leave durable partial state when a later event insertion fails | **CONFIRMED** — `activateEpoch` caught only `SQLException`; a conflict raised inside the event loop propagated with the transaction still open, and the `finally` restored auto-commit, which **committed** what had been written. A measured run left the successor version behind: `Expected size: 3 but was: 4` | `red/RED-console.txt`, `red/TEST-…AtomicWriterTest.xml` |
| the predecessor and the consumption are checked before the transaction opens, not inside it | **CONFIRMED** by reading `HypothesisSuccessorActivation.activate` — every guard ran before `store.activateEpoch` | — |
| the adaptation marker is allocated **after** execution and cannot alone establish when the measurement occurred | **CONFIRMED** — the kernel allocates the observation sequence after the world has answered; the pre-execution marker is the probe proposal, recorded before authorization and before the world is touched, in the same durable counter (`ActiveDiscovery.SEQUENCE` == `PROBE_SEQUENCE`) | — |
| validation provenance is not bound to the exact occurrence and case | **CONFIRMED** — the chain wrote `Provenance(KIND_VALIDATION, key, "", "", …)` with empty occurrence and case | — |

## 2. What the first bounded pass implemented

| file | change |
|---|---|
| `CognitiveStore` *(edited)* | `activateEpoch(revision, events, Precondition)`: a precondition evaluated **inside** the transaction (compare-and-set), and a rollback on **any** failure — SQL, immutable-record conflict or precondition — so a failed later event leaves no version and no earlier row. The 2-argument overload delegates with `Precondition.ALWAYS`, so every existing transaction caller is unchanged. |
| `HypothesisSuccessorActivation` *(edited)* | passes a transactional guard: the version in force must still be the predecessor, and the commitment must not already be consumed; and it verifies that every validation provenance row it is about to write names the **exact occurrence and case** the reader bound — a row naming another occurrence, or none, is refused. |
| `HypothesisValidationRequirement` *(edited)* | freshness is now established from the **pre-execution marker** (the episode's probe proposal, bound by its identifier) rather than from the post-execution adaptation row; duplicate rows claiming one occurrence or one episode are refused (`SEPARATE_VALIDATION_DUPLICATE_ROW`); a row that names a different case or assignment is refused (`SEPARATE_VALIDATION_MISMATCHED_ROW`); the reading now returns the bound provenance (assignment, occurrence, case, marker position). |
| `HypothesisFormationChain` *(edited)* | `Validation` carries the exact occurrence id and case id per validation assignment, and `promote` writes them into the validation provenance rows. |
| `HypothesisFormationAtomicWriterTest` *(new)* | the five properties below. |

No change to a frozen or protected trust path, no new witness authority, no publishing, no fixture
mapping.

## 3. Measured results

Final focused run — **66 tests, 0 failures, 0 errors, 0 skipped**, Gradle exit 0:

| scope | tests | fail | err | skip |
|---|---|---|---|---|
| `BoundedHypothesisConstructorTest` | 13 | 0 | 0 | 0 |
| `HypothesisSuccessorActivationTest` | 7 | 0 | 0 | 0 |
| `HypothesisFormationStage2Test` (frozen) | 7 | 0 | 0 | 0 |
| `HypothesisFormationStage2ControlsTest` (frozen) | 10 | 0 | 0 | 0 |
| `HypothesisFormationChainATest` (**unchanged**) | 9 | 0 | 0 | 0 |
| `HypothesisFormationAutonomousAcquisitionTest` | 1 | 0 | 0 | 0 |
| `HypothesisFormationStage2ControlsFollowupTest` | 2 | 0 | 0 | 0 |
| `HypothesisFormationValidationScopeTest` | 2 | 0 | 0 | 0 |
| `HypothesisFormationActivationValidationTest` | 6 | 0 | 0 | 0 |
| `HypothesisFormationDurableReviewTest` | 4 | 0 | 0 | 0 |
| `HypothesisFormationAtomicWriterTest` (new) | 5 | 0 | 0 | 0 |

The five properties the first pass was to verify, each measured:

1. **rollback** — a later event whose identifier is already taken with different content fails the
   activation; **no** successor version and **none** of the earlier rows survive, and the version in
   force is unchanged (RED before, green after).
2. **transactional compare-and-set** — a precondition that does not hold refuses inside the
   transaction and writes nothing; a precondition that holds lets the same transaction through.
3. **provenance bound to the exact occurrence and case** — the chain's own provenance activates; a
   promotion writing a validation row naming another occurrence is refused
   (`SEPARATE_VALIDATION_MISMATCHED_ROW`).
4. **duplicate rows** — a second adaptation row claiming the same occurrence is refused
   (`SEPARATE_VALIDATION_DUPLICATE_ROW`).
5. **scoped reservation release and strict grammar, in the same evidence model** — a held assignment
   spends no probe before the durable commitment releases it, and a candidate whose identifier does
   not denote its truth table is refused (`INVALID_DURABLE_CANDIDATE`).

## 4. Raw evidence and the exact command

```
cd /commission/hf-stage2
EV=/commission/evidence/stage2-served-review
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
  --tests "io.matrix.cognitive.HypothesisFormationAtomicWriterTest" \
  --console=plain --rerun-tasks
```

| what | where |
|---|---|
| this record | `/commission/evidence/TERMINAL.md` |
| raw RED (rollback defect, before the edit) | `stage2-served-review/red/` |
| raw GREEN, JUnit XML, manifest | `stage2-served-review/{green,junit-xml,MANIFEST.sha256}` |
| reruns of the retained suites | `stage2-served-review/reruns/` |
| the previous review's evidence (unchanged) | `stage2-p3-durable-review/` |
| the aeb59c4c evidence | `crj01-hf-stage2-chain-a/`, `crj01-hf-stage2-final/`, `crj01-hf-stage2-controls/` — not written by this pass |

## 5. Outstanding requirements — every served integration item is OPEN

The gates of the first bounded pass passed, and the next item was examined rather than assumed:

1. **A main-source caller for scoped prepare / validate / promote inside the research-enabled
   lifecycle — OPEN.** Measured: `grep` over `matrix-core/src/main/java` finds **no** construction
   of a `HypothesisFormationChain.Request` and **no** caller of `HypothesisFormationChain.prepare`
   outside the chain itself; the only main-source holders of a `DeclaredGrammar` are the grammar
   class, the constructor, the chain and the cold start. The chain is still driven by tests.
   **Blocker:** the chain needs a declared grammar, and nothing in the application persists or
   recovers one — which is item 2. Item 1 is therefore blocked on item 2, and both are open.
2. **Recovering the active generated grammar through ordinary research-enabled application boot —
   OPEN.** No main-source path builds a `DeclaredGrammar` from the durable record; the prior test
   shows component recovery with test policy assembly only, and its evidence is unchanged.
3. **Verdict applicability against its own exact admitted occurrence support (revision, environment,
   epoch) — OPEN.** `FamilyVerdictReader` applies revision lineage, environment and epoch, but no
   focused demonstration of applicable and inapplicable cases has been produced in this pass.
4. **Remaining permitted budget used for meaningful confirmation where a unique bounded survivor
   would otherwise be promoted despite an available contradicting observation — OPEN.** The chain's
   coverage rule refuses while a permitted unobserved assignment could still narrow and the budget is
   unspent; the confirmation-spending behaviour itself is not implemented.

Other outstanding items, stated plainly:

5. **`CognitiveStore.probeProposals` maps `workspace_id` into the record's `episodeId` position and
   `episode_id` into `workspaceId`** — found while binding the pre-execution marker, and NOT fixed in
   this pass because it is a reader used by other callers. The reader therefore binds the marker by
   the proposal's **identifier** (`"prp-" + episodeId`), which the writer derives, and does not depend
   on the mis-mapped field. Fixing the mapping is a separate bounded change with its own regression
   risk.
6. **The validation-scope declaration remains opt-in** — nothing declares it automatically; making it
   a default is a trust-boundary decision that was not taken.
7. **No commit, no push, no PR, no verified `develop` SHA**, no full `matrix-core` suite (OD-041 not
   assumed), no other module, no packaged application run.
