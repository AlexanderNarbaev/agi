# TERMINAL — CRJ-01 / HYPOTHESIS-FORMATION Stage 2 follow-up: Chain A, the cold-start process boundary, coverage-before-promotion, and the two open controls

**Final handoff of this mandate.** It supersedes nothing: the retained component result
(`/commission/evidence/TERMINAL-stage2-component.md`) and the intermediate account
(`/commission/evidence/TERMINAL-stage2-chain-a.md`) stand, and the frozen pre-registration and its
analytic expectations were NOT edited. The frozen fixed-evidence A–D comparison and the ten frozen
controls were re-executed unchanged and reproduce their recorded numbers.

- Worktree `/commission/hf-stage2` · branch `codex/crj01-hf-stage2` · HEAD `b4b35bfa`
- 2026-12-06 · MiniMax-M4 · offline · one Gradle lock · two workers
- **No commit, no push, no merge, no deploy.** 3 modified + 8 untracked files in the working tree.

## 1. What was run

```
cd /commission/hf-stage2
EV=/commission/evidence/crj01-hf-stage2-chain-a
CRJ01_HF_CHAIN_A_EVIDENCE_PATH=$EV CRJ01_HF_STAGE2_ROWS_PATH=$EV \
CRJ01_HF_STAGE2_CONTROLS_ROWS_PATH=$EV CRJ01_HF_MATCHED_ROWS_PATH=$EV \
flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:test \
  --tests "io.matrix.cognitive.hypothesis.*" \
  --tests "io.matrix.cognitive.HypothesisFormationStage2Test" \
  --tests "io.matrix.cognitive.HypothesisFormationStage2ControlsTest" \
  --tests "io.matrix.cognitive.HypothesisFormationMatchedReacceptanceTest" \
  --tests "io.matrix.cognitive.HypothesisFormationServedTest" \
  --tests "io.matrix.cognitive.Crj01Ea1AcceptanceTest" \
  --tests "io.matrix.cognitive.HypothesisFormationChainATest" \
  --tests "io.matrix.cognitive.HypothesisFormationAutonomousAcquisitionTest" \
  --tests "io.matrix.cognitive.HypothesisFormationStage2ControlsFollowupTest" \
  --console=plain --rerun-tasks
```

| scope | tests | fail | err | skip |
|---|---|---|---|---|
| `BoundedHypothesisConstructorTest` | 13 | 0 | 0 | 0 |
| `HypothesisSuccessorActivationTest` | 7 | 0 | 0 | 0 |
| `HypothesisFormationStage2Test` (frozen) | 7 | 0 | 0 | 0 |
| `HypothesisFormationStage2ControlsTest` (frozen) | 10 | 0 | 0 | 0 |
| `HypothesisFormationMatchedReacceptanceTest` | 7 | 0 | 0 | 0 |
| `HypothesisFormationServedTest` | 8 | 0 | 0 | 1 (its own RED switch) |
| `Crj01Ea1AcceptanceTest` | 14 | 0 | 0 | 0 |
| `HypothesisFormationChainATest` (new) | 9 | 0 | 0 | 0 |
| `HypothesisFormationAutonomousAcquisitionTest` (new) | 1 | 0 | 0 | 0 |
| `HypothesisFormationStage2ControlsFollowupTest` (new) | 2 | 0 | 0 | 0 |
| **total** | **78** | **0** | **0** | **1** |

Gradle exit 0. The frozen rows reproduce: arm A ABSENT/CORRECT/CORRECT, arm B DECLARED with
**P1 INCORRECT** (the negative result, preserved), arm C 120 composed forms, 11 → 2 candidates,
P1 ABSTAINED / P8 CORRECT, arm D identical outcomes.

## 2. What exists now

### Production (`io.matrix.cognitive.hypothesis`, all behind an explicit research/dev gate)

| file | what it is |
|---|---|
| `HypothesisFormationEnablement` | the gate: system property `matrix.hypothesisFormation.research.enabled` or env `MATRIX_HYPOTHESIS_FORMATION_RESEARCH_ENABLED`, read from JVM configuration only. No request, header, stored flag or per-workspace setting can select it. No clock, no randomness. |
| `FamilyVerdictReader` | the CURRENT applicable `FAMILY_MISSPECIFICATION`, bound to admitted occurrence support through the standing layer's own rules. Refuses `VERDICT_ABSENT`, `VERDICT_SUPERSEDED` (successor in force / other epoch / other version) and `VERDICT_UNSUPPORTED`. |
| `HypothesisFormationChain` | Chain A: verdict → partition checks → durable admissible evidence → bounded construction → ONE durable commitment row naming the candidates and their committed validation predictions → validation on durable evidence → atomic promotion with construction, promotion and validation rows in the SAME `activateEpoch` transaction. Takes **no candidate list from its caller**. Now also enforces **coverage before promotion**. |
| `HypothesisFormationColdStart` | rebuilds a successor from the durable revision and the frozen declared grammar alone. |
| `DeclaredGrammar` *(edited)* | `signatureOfId` / `candidateFromId` / `spaceFromIds` — the identifier convention is the semantic rule, so meaning is recoverable from the durable record. |
| `HypothesisSuccessorActivation` *(edited)* | provenance-in-transaction overload; `PREDECESSOR_NOT_ELIGIBLE` — a promotion FROM a successor is refused, because nothing in the record says a second candidate decision was constructed. |
| `CognitiveKernel` *(edited)* | behind the gate, on the **reserved/prediction-only path only**: an applicable, reasoned family refutation with no active successor yields an explicit abstention. Old-epoch and non-applicable verdicts do not fire it. Ordinary learning, the probe budget and the conflict gate are untouched. |

**No new witness authority, no externally selectable trust policy, no secret, no production
deployment, no change to the protected production trust boundary, no frozen-zone edit.**

## 3. Measured results

### 3.1 Chain A and the process boundary

* The durable verdict is read by the chain itself; the commitment row is written **before any
  validation observation exists** and names the candidates and their committed predictions.
* A **separate operating-system process** (`ProcessBuilder`, own JVM, durable database + frozen
  grammar as its only inputs) rebuilt the successor and scored the untouched corners:
  **P1 `abstained`, P8 `false` (truth `false`), 0 probe attempts** (its environment throws if
  probed), revisions 4 → 4, ledger events 17 → 17.
* Refusals measured: absent verdict, superseded verdict, overlapping partition, reserved assignment
  inside a partition, unknown assignment, already-observed validation, missing validation input,
  a candidate whose identifier does not denote its truth table, and the enablement off.

### 3.2 Coverage before promotion is now a MECHANISM property

The component run's unfulfilled gate 3 is closed for the chain: while a **permitted, unobserved**
assignment would still separate the validated candidates and the authorised budget is unspent, the
chain refuses with `NARROWING_EVIDENCE_AVAILABLE` and writes nothing. The rule is deterministic and
evidence-based; it names no corner, no fixture and no expected answer, and it never touches a
reserved assignment. The test would fail if the mechanism promoted anyway.

### 3.3 Exact replay and activation replay

* The ORIGINAL idempotency key **and** the ORIGINAL payload return the identical response and
  change no durable effect (no probe, no new case, occurrence or prediction). A FRESH key on the
  same assignment is a legitimate second act of observing and does advance the record.
* Re-promoting with the ORIGINAL predecessor and the ORIGINAL candidate decision writes nothing;
  calling with the now-active successor as predecessor, another episode and another provenance is
  refused. **This test caught a real hole** — the second call originally activated a version — and
  the production guard was added.

### 3.4 Arm B: the RED preserved, the GREEN measured

| case | measured |
|---|---|
| refuted prior, guard OFF (the production default) | P1 **INCORRECT** — the component run's negative result, reproduced |
| refuted prior, guard ON | P1 **ABSTAINED** |
| a verdict of a **superseded epoch** (`e0`) | the well-specified family still answers, P1 **CORRECT** — history is not a trigger |

### 3.5 Autonomous acquisition (separate from the fixed evidence)

| | C (bounded construction) | D (blind enumeration) |
|---|---|---|
| probes spent | 7 | 6 |
| **witness cost (attested occurrences)** | **7** | **6** |
| work | 5 candidates | 41 terms, **861 forms examined**, 35 consistent, 5 candidates |
| validation / promotion | 1 key → 2 survivors → ACTIVATED | same |
| P1 / P8 | ABSTAINED / CORRECT | ABSTAINED / CORRECT |

D is filtered by the same separate validation evidence, promoted through the same activation and
scored on the same untouched corners after a restart. The separation is one of work and provenance,
not of reach.

### 3.6 Control 2 follow-up (persistent environmental change)

The frozen control 2 is untouched and still grades FAIL. The follow-up measures the SAME frozen
regime change (frozen `rule_second`, frozen trigger, frozen schedule — no new fixture) twice:

* **as the mechanism acquires it** — 8 probes, the allowed observations DID contain separating
  events, the family verdict was DECLARED and the record reports epoch **`e2`**, and **no successor
  was written** (no silent widening);
* **in a contrast arm that requests the separating corners** — the chain prepared
  (`CONSTRUCTED`, 2 validation survivors) and the promotion **refused**; a refused promotion writes
  no successor, which the test asserts.

The observability limit itself — allowed observations containing no separating event — could **not**
be constructed through the served route, because the kernel chooses what it probes and it probed
the separating corners anyway. The limit therefore stays where it is measured: the untouched frozen
control 2.

### 3.7 Control 3 follow-up (transient erroneous observation) — now EXERCISED and falsifiable

The frozen control 3 is untouched and still grades NOT_EXECUTED. The follow-up makes the
pre-registered property independently falsifiable and **executes** it:

* the corrupted act stands **REJECTED** (the independent channel refuted it) — a mechanism that
  admitted it would fail this assertion;
* a verdict **was** declared, the chain prepared, and a promotion **was attempted and ACTIVATED**
  with two candidates;
* **no promoted candidate is refuted by the corrected evidence** (the world's own value at the
  faulty corner) — the property, asserted, with the falsifying input one configuration away.

## 4. Harness defects found by reading the evidence, and what was done

1. The cold-start child reused one episode token, so the second scored request was refused `409`
   and wrote no prediction, while the parent treated a missing prediction as "skip". Fixed: distinct
   token per logical request, and the parent now ASSERTS the measured answers.
2. The activation API could report a second promotion from a successor. Fixed in production
   (`PREDECESSOR_NOT_ELIGIBLE`) and asserted.
3. The first version of the regime-change helper read only the FIRST act at a corner, so a corner
   probed before and after the trigger was mis-classified. Fixed: every act is examined.
4. The follow-up rows were written per test instance and overwrote each other. Fixed: the rows
   accumulate, and the evidence file now carries every row.
5. Two drive loops could exceed the declared budget of 8. Fixed: every loop is bounded by the
   budget, and the spent count is in the rows.

## 5. What is NOT done, with the reason and the affected requirement

1. **The refutation-aware abstention is not a production default.** It is behind the research/dev
   gate, so the frozen arm-B measurement still reproduces. Making it a default is a trust-boundary
   decision and was deliberately not taken here.
2. **The coverage rule is a property of the CHAIN, not of the served route.** A caller that does not
   use the chain can still promote through the raw activation API. Affected requirement: original
   P2/P3 "use separate validation data before promotion" as a *mechanism* property of the served
   path.
3. **The corrected act at the corrupted corner was not obtained in the executed control-3 run**
   (1 act at the faulty corner, REJECTED). The property is therefore checked against the world's own
   value. An earlier configuration of the same control measured **2 acts (REJECTED + ADMITTED)**
   but then every permitted corner was already observed before the commitment, so the chain refused
   with `NO_SEPARATE_VALIDATION`. The repeatable counterexample: **when the harness re-requests a
   corner to obtain a corrected act, the mechanism spends its probes on other corners and the
   separate validation partition is consumed before the commitment can be written.** Affected
   requirement: P3 "commit predictions before observing outcomes" *and* "use separate validation
   data before promotion", in any configuration that needs a repeated observation.
4. **`HF-STAGE2-FIRST-CONTROLS.xml` is not present in this sandbox** (the whole filesystem was
   searched). The first-controls RED (4/10) could not be re-diagnosed against the retained XML; the
   diagnosis rests on the frozen controls rows, the host review text and the re-executed controls.
   The exact-replay structural cause the host isolated is confirmed independently.
5. **No full `matrix-core` suite** (OD-041 not assumed), no other module, no ShellCheck/trufflehog
   (no network, no tool), **no commit, no push, no PR, no verified `develop` SHA**. The worktree's
   git directory is not writable from this sandbox.

## 6. Evidence

| what | where |
|---|---|
| this handoff | `/commission/evidence/TERMINAL.md` |
| the intermediate account | `/commission/evidence/TERMINAL-stage2-chain-a.md` |
| the retained component result (unchanged) | `/commission/evidence/TERMINAL-stage2-component.md` |
| JUnit XML, ten scopes | `/commission/evidence/crj01-hf-stage2-chain-a/TEST-*.xml` |
| frozen A–D rows, re-executed | `CRJ-01-HF-STAGE2-ROWS.json` |
| frozen controls rows, re-executed | `CRJ-01-HF-STAGE2-CONTROLS-ROWS.json` |
| the two open controls, re-specified | `CRJ-01-HF-STAGE2-CONTROLS-FOLLOWUP-ROWS.json` |
| the autonomous-acquisition rows | `CRJ-01-HF-STAGE2-AUTONOMOUS-ROWS.json` |
| the cold-start process document and log | `cold-start-process.json`, `cold-start-process.log` |
| manifest | `MANIFEST.sha256` |
| the frozen pre-registration (unedited) | `docs-v2/engineering/CRJ-01-HF-STAGE2-PREREGISTRATION.md` |
