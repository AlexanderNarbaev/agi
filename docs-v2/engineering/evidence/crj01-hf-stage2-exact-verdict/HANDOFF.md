# TERMINAL — CRJ-01 / HYPOTHESIS-FORMATION Stage 2: the EXACT VERDICT SUPPORT

Mandate: the **Exact verdict support** section of `/commission/control/HF-STAGE2-SERVED-REVIEW.md`.
Baseline: clean `a2e69f57`; worktree `/commission/hf-stage2`, branch `codex/crj01-hf-stage2`.
2026-12-06 · offline · one Gradle worker under `flock /commission/gradle.lock` · no parallel agents ·
**no commit, no push, no merge, no deploy, no GPU, no live data.**

## 0. Preserved

* The measured counterexample of the previous tree — a verdict naming an unverified act passing
  while an unrelated admitted observation shared the model context — is preserved as the RED:
  `/commission/evidence/stage2-packaged-bridge/TEST-io.matrix.cognitive.HypothesisFormationVerdictApplicabilityTest.xml`
  (the `MEASURED LIMIT …` case, green on the previous tree) and the record
  `/commission/evidence/TERMINAL-stage2-packaged-bridge-final.md` §3.
* The 19-check empty-start evidence `/commission/evidence/stage2-served-integration/` (with its
  `VERIFIED.sha256`) and the packaged-bridge evidence
  `/commission/evidence/stage2-packaged-bridge/` were **not written** by this session.
* The lifecycle and bridge work of the previous mandates is unchanged in behaviour; this session
  changed only the verdict writer, the verdict reader, the prediction path's decision and the
  vocabulary the two readers pass.

## 1. What was implemented

| file | change |
|---|---|
| `WorldAdaptationMechanism` | `recordFamilyMisspecification(…, observationId, caseId, state)` — the verdict row now records the **exact acts** the exclusion rests on. The previous 5-argument method remains and writes a row with no recorded support. |
| `CognitiveKernel` | the verdict is written with `FamilyVerdictReader.supportPayload(support)`; the support is computed by `familyExclusionSupport(admittedActs(...))` — for every candidate of the family, the admitted act that contradicts it, so the record says WHICH act excludes WHICH candidate. `admittedObservations`/`familyIsIncompatibleWithAdmittedEvidence` were replaced by `admittedActs` + `familyExclusionSupport` (no behaviour change in the boolean). |
| `CognitiveKernel` (prediction path) | `applicableFamilyRefutation` now calls **`FamilyVerdictReader.read(...)`** — the preparation path and the prediction path use the SAME decision. |
| `FamilyVerdictReader` | revalidates the RECORDED support: occurrence identity, current standing (`ADMITTED` now), the recorded case, the recorded assignment (parsed in the world's own vocabulary), and environment / epoch / revision lineage through `OccurrenceApplicability`. A row with no recorded support is `VERDICT_SUPPORT_NOT_RECORDED` — history, authorising nothing. A recorded act that does not revalidate is `VERDICT_UNSUPPORTED`; an unrelated admitted act never substitutes. |
| `HypothesisFormationChain`, `HypothesisFormationServedCycle` | pass the declared grammar's variables to the reader (a parsing fact, not a decision). |

New reader code: `VERDICT_SUPPORT_NOT_RECORDED` (legacy), payload
`support=<occurrenceId>:<caseId>:<assignmentKey>|…` — one definition shared by writer and reader.

## 2. Measured results

### 2.1 The focused tests — 6 tests, 0 failures

`HypothesisFormationVerdictApplicabilityTest` (XML in
`/commission/evidence/stage2-exact-verdict-support/junit-xml/`):

| test | measured |
|---|---|
| **positive — exact support** | the mechanism's verdict records `support=…`; the row's own `observationId`/`caseId` are the primary act; the reader returns `VERDICT_APPLICABLE` with support **exactly** the recorded acts, each standing `ADMITTED` |
| **negative — unrelated admitted act** (the preserved counterexample) | (a) a verdict naming an act that is not in the record → `VERDICT_UNSUPPORTED`; (b) a real admitted act with a **wrong case** → `VERDICT_UNSUPPORTED`; (c) a real admitted act and its real case with a **wrong assignment** → `VERDICT_UNSUPPORTED`. Other admitted acts exist in the workspace throughout and never substitute |
| **negative — wrong context** | another epoch → `VERDICT_SUPERSEDED`; another model version → `VERDICT_SUPERSEDED`; another environment → `VERDICT_UNSUPPORTED`; a verdict with no words → `VERDICT_UNSUPPORTED` |
| **negative — replay** | once a validated successor is in force the verdict is `VERDICT_SUPERSEDED`, and a second read answers exactly as the first |
| **negative — legacy** | a row written the old way (no support payload) → `VERDICT_SUPPORT_NOT_RECORDED`, and `HypothesisFormationChain.prepare` refuses with that code and writes **no** commitment |
| absent | no verdict in the ledger → `VERDICT_ABSENT` |

### 2.2 Focused regression — **93 tests, 0 failures, 0 errors, 0 skipped** (Gradle exit 0)

`ChainATest` 9 · frozen `Stage2Test` 7 · frozen `Stage2ControlsTest` 10 ·
`AutonomousAcquisitionTest` 1 · `ControlsFollowupTest` 2 · `ValidationScopeTest` 2 ·
`ActivationValidationTest` 6 · `DurableReviewTest` 4 · `AtomicWriterTest` 5 ·
`BoundedHypothesisConstructorTest` 13 · `HypothesisSuccessorActivationTest` 7 ·
`ServedCycleTest` 5 · `VerdictApplicabilityTest` 6 · `FamilyVerdictEvidenceTest` 2 ·
`Crj01Ea1AcceptanceTest` 14.
No success test was changed to accept a refusal; the frozen suites were re-executed unchanged.

### 2.3 The positive PACKAGED BRIDGE, re-run — **30 checks, 0 failures** (exit 0)

`scripts/crj01-hf-stage2-packaged-bridge.sh`, rebuilt jar, isolated database, real SIGKILLs,
existing `LOCAL_ONLY` authorization. Console, exact commands and measured durable state are in
`/commission/evidence/stage2-exact-verdict-support/bridge/` (`bridge-console.log`, `COMMANDS.txt`,
`phase2.json`, `phase4.json`, `reserved.body`, `app-phase{1,3,5}.log`).
(The retained run recorded 29 checks because it skipped the build; this run rebuilt the jar and
therefore also carries the `the packaged application was built` check. The harness file is unchanged.)

The packaged verdict row now carries its exact support — measured in the isolated database:

```
FAMILY_MISSPECIFICATION | assignment=power=0,switch=1 | observation_id=occ-evd-5f625a76
                        | case_id=case-b4842762 | model_version=v1
                        | state=support=occ-evd-5f625a76:case-b4842762:power=0,switch=1
```

and the ordinary packaged startup still PREPARES, RESUMES and ACTIVATES:

```
phase 3: cycle=SERVED_CYCLE_PREPARED  commitment=wa-hf-model.bridge-hfcm-hfserved-21
phase 5: cycle=SERVED_CYCLE_PROMOTED  successor=v2  family=hf-fam-bridge-v1+generated-1
         disposition=HYPOTHESIS_FORMATION
phase 6: POST /v1/cognitive/observe at the reserved corner → HTTP 200, prediction `abstained`,
         basis_version=v2, no probe spent, prediction audit +1
measured durable state: revisions=2 ledger_rows=15 occurrences=3 admitted=3
         probe_executions=3 predictions=7
```

### 2.4 The empty-start harness, re-run — **19 checks, 0 failures** (exit 0)

`/commission/evidence/stage2-exact-verdict-support/empty-start-rerun.log`: the declarations are
still recovered byte-identically across a real SIGKILL, the held and reserved corners are still
never probed, the disabled deployment still writes nothing, and the packaged cycle still reports
`VERDICT_ABSENT` — the packaged artifact has no independent witness, which is unchanged.

## 3. What remains open

1. **Acceptance item 4** (spending the remaining permitted budget for meaningful confirmation) —
   OPEN; behaviour unchanged (`CODE_NARROWING_EVIDENCE_AVAILABLE`).
2. **Packaged end-to-end acquisition** — the bridge's input is produced by a test-only injector
   while the application is down; coverage of packaged acquisition remains a separate open
   requirement, as the review states.
3. The bridge's independent channel shares the world's implementation, so it can only CONFIRM.
4. `CognitiveStore.probeProposals` field mis-mapping (retained finding) — still unfixed.
5. Legacy verdict rows written before this change are refused for construction by design; a
   deployment that must re-authorise an old verdict needs a new verdict written with support.
6. No commit, no push, no PR; no full `matrix-core` suite (OD-041 not assumed); ShellCheck /
   trufflehog not run (no network, no tool).

## 4. Evidence

`/commission/evidence/stage2-exact-verdict-support/` — `MANIFEST.sha256` (**39 entries; the
manifest files themselves are excluded from the hashing**), `junit-xml/`, `reruns/`,
`served-cold-start-process.json`, `served-cold-start-process.log`, `empty-start-rerun.log`,
`bridge/`.
Preserved and not written by this session: `/commission/evidence/stage2-served-integration/`,
`/commission/evidence/stage2-packaged-bridge/`,
`/commission/evidence/TERMINAL-stage2-served-lifecycle-final.md`,
`/commission/evidence/TERMINAL-stage2-packaged-bridge-final.md`.
