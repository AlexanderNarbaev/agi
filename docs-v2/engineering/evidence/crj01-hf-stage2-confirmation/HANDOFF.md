# TERMINAL — CRJ-01 / HYPOTHESIS-FORMATION Stage 2: the REMAINING CONFIRMATION BUDGET

Mandate: `/commission/control/HF-STAGE2-CONFIRMATION-NEXT.md`.
Baseline: clean **`85b12df6`** ("serve Stage 2 lifecycle and bind exact verdict support"); worktree
`/commission/hf-stage2`, branch `codex/crj01-hf-stage2`.
2026-12-06 · offline · one Gradle worker under `flock /commission/gradle.lock` · no parallel agents ·
**no commit, no push, no merge, no deploy, no GPU, no live data, no full suite.**

## 1. What was implemented

| file | change |
|---|---|
| `…/hypothesis/HypothesisConfirmation.java` *(new, main)* | the rule and the durable commitment. It derives the confirmation assignment from the **declared scope and the durable evidence alone**: the canonical keys of the declared grammar, minus the reserved evaluation points, minus what the record already observed; the highest information gain first and the canonically smallest key on a tie, and — when nothing separates the survivors — the canonically smallest permitted unobserved assignment, because a settled prediction can still be refuted by an observation nobody has taken. It writes `HYPOTHESIS_CONFIRMATION_COMMITMENT` with the survivors' predictions (`assignment=…;predictions=<id>=<0\|1>\|…`) **before** the world is asked, and it reads the evidence back with the same binding the validation requirement uses: the occurrence must stand `ADMITTED` now, its act row must name this assignment and this case, and the pre-execution marker of its episode must postdate the commitment. |
| `HypothesisFormationServedCycle` | the confirmation is a step of the cycle, **before** the promotion: an outstanding commitment is evaluated (confirmed / contradicted / inconclusive / awaiting), and a required confirmation is committed and reported as `SERVED_CYCLE_CONFIRMATION_REQUIRED` instead of promoting. A budget already spent is `SERVED_CYCLE_CONFIRMATION_BUDGET_EXHAUSTED` and settles nothing. |
| `HypothesisFormationServedLifecycle` | acquires the evidence through the **ordinary served route** (`service.observe(assignment)`) — the existing authorization, the existing probe issuer and the measurement channel the deployment already has — bounded per round and per boot, and reports the assignment, the commitment, the request count and the statuses. |

The chain's own coverage rule and every retained test are **unchanged**: nothing in
`HypothesisFormationChain`, `HypothesisSuccessorActivation` or the frozen suites was modified, and
the original control-6 false promotion stays exactly where it was.

## 2. Measured results

### 2.1 Focused tests — 5 tests, 0 failures (`HypothesisFormationConfirmationTest`)

The test world is a test instrument whose truth table leaves exactly ONE bounded survivor — the
control-6 shape — predicting a value at the one permitted corner nobody has observed.

| demonstration | measured |
|---|---|
| **genuine confirmation → promotion** | the cycle reports `SERVED_CYCLE_CONFIRMATION_REQUIRED`; the durable commitment names `alpha=1,beta=0,gamma=0` and is written while that corner is still unobserved; the world then answers the committed value and the cycle returns `SERVED_CYCLE_PROMOTED` with a successor whose disposition is `HYPOTHESIS_FORMATION` |
| **contradiction → no promotion, abstention** | the world answers the opposite of the committed prediction: `SERVED_CYCLE_CONFIRMATION_CONTRADICTED`, `revision == null`, no `HYPOTHESIS_CONSTRUCTION` and no `CANDIDATE_PROMOTION` row |
| **exhausted budget** | with an authorised budget of 5 and 5 occurrences in the record the cycle returns `SERVED_CYCLE_CONFIRMATION_BUDGET_EXHAUSTED`, writes no confirmation commitment and no successor |
| **inconclusive evidence** | a second adaptation row claiming the same act makes the evidence unbindable: `SERVED_CYCLE_CONFIRMATION_INCONCLUSIVE`, `revision == null` |
| **the lifecycle acquires through the served route** | the boot reports the confirmation assignment, a positive request count and the statuses; the measurement is in the durable record; the cycle answers `PROMOTED` or `CONTRADICTED` |

### 2.2 Focused regression — **98 tests, 0 failures, 0 errors, 0 skipped** (Gradle exit 0)

`Stage2ControlsTest` 10 (control 6 preserved) · frozen `Stage2Test` 7 · `ChainATest` 9 ·
`Crj01Ea1AcceptanceTest` 14 · `FamilyVerdictEvidenceTest` 2 · `ServedCycleTest` 5 ·
`VerdictApplicabilityTest` 6 · `ConfirmationTest` 5 · `AutonomousAcquisitionTest` 1 ·
`ControlsFollowupTest` 2 · `ValidationScopeTest` 2 · `ActivationValidationTest` 6 ·
`DurableReviewTest` 4 · `AtomicWriterTest` 5 · `BoundedHypothesisConstructorTest` 13 ·
`HypothesisSuccessorActivationTest` 7.
No success test was changed to accept a refusal; the frozen suites were re-executed unchanged.

### 2.3 Positive packaged activation, re-run — **30 checks, 0 failures** (exit 0)

`scripts/crj01-hf-stage2-packaged-bridge.sh` against a **rebuilt** jar: declarations by the packaged
app, SIGKILL 137, injector while the app is down, ordinary startup **PREPARES**, injector again,
ordinary startup **PROMOTES** (`v2`, `hf-fam-bridge-v1+generated-1`, `HYPOTHESIS_FORMATION`), and
the reserved corner answered over the existing loopback API (HTTP 200, `abstained`,
`basis_version=v2`, no probe spent). Measured durable state: revisions 2, ledger rows 15,
occurrences 3, admitted 3, probe executions 3, predictions 7.

**Where the measurements were acquired.** In this bridge every measurement was acquired by the
**test-only injector while the packaged application was DOWN** (phases 2 and 4); the packaged
application itself acquired none, because its artifact carries no independent measurement channel.
No confirmation commitment appears in this bridge: after the validation evidence no permitted
assignment was left unobserved, so the rule correctly required none.

### 2.4 The empty-start harness, re-run — **19 checks, 0 failures** (exit 0)

Declarations still recovered byte-identically across a real SIGKILL; held and reserved corners still
never probed; the disabled deployment still writes nothing; the packaged cycle still reports
`VERDICT_ABSENT`.

## 3. What remains open

1. **Packaged confirmation acquisition.** A packaged deployment that needs a confirmation has no
   approved independent witness, so the acquired act never stands `ADMITTED`, the cycle keeps
   reporting `SERVED_CYCLE_CONFIRMATION_REQUIRED` within its bounded rounds and promotes nothing.
   This is a **distinct evidence requirement**, exactly as the mandate states, and it is not closed
   here.
2. The bridge's independent channel shares the world's implementation, so it can only CONFIRM.
3. `CognitiveStore.probeProposals` field mis-mapping (retained finding) — still unfixed.
4. No commit, no push, no PR; no full `matrix-core` suite (OD-041 not assumed); ShellCheck /
   trufflehog not run (no network, no tool).

## 4. Evidence

`/commission/evidence/stage2-confirmation-budget/` — `MANIFEST.sha256` (**39 entries; the manifest
files themselves are excluded from the hashing**, all 39 verify OK), `junit-xml/`, `reruns/`,
`served-cold-start-process.json`, `served-cold-start-process.log`, `empty-start-rerun.log`,
`bridge/` (console, `COMMANDS.txt`, `phase2.json`, `phase4.json`, `reserved.body`,
`app-phase{1,3,5}.log`).
Preserved and not written by this session: `/commission/evidence/stage2-served-integration/`,
`/commission/evidence/stage2-packaged-bridge/`,
`/commission/evidence/stage2-exact-verdict-support/`,
`/commission/evidence/TERMINAL-stage2-*.md`.
