# CRJ-01 / HYPOTHESIS-FORMATION — Stage 2 checkpoint

**Date** 2026-12-05 · worktree `/commission/hf-stage2` · branch `codex/crj01-hf-stage2`
**Base** `1585e85d` (merged `develop`) + `2aece1f8` (the matched re-acceptance of Stage 1)

## 1. The gate, and what was NOT re-examined

The launch gate is the host's independent matched re-acceptance
(`/commission/evidence/TERMINAL-matched-reacceptance.md`): over the identical historical five-pair
history the independent witness separates the clean EXCLUDED arm (verdict **DECLARED**) from the
matched control (verdict **ABSENT**), and without the witness both stay unresolved. Per the mandate,
**Stage 1 was not re-examined in this session.** The retained evidence was verified, not re-run:
`docs-v2/engineering/evidence/crj01-hf-matched/MANIFEST.sha256` — 5 of 5 OK — and
`docs-v2/engineering/evidence/crj01-hf/MANIFEST.sha256` — 10 of 10 OK.

The trigger this milestone depends on is therefore the one already proved: the verdict fires on a
supported insufficiency (every candidate contradicted by an occurrence whose standing is ADMITTED) and
does not fire on the matched control, where the truth survives inside the family.

## 2. What was added — production (2 new types + 4 records, nothing else touched)

`matrix-core/src/main/java/io/matrix/cognitive/hypothesis/`

| type | what it is |
|---|---|
| `DeclaredGrammar` | the declared operators and bounds (`maxTerms`, `maxLiterals`, id prefix) and the canonical key order; it names no rule |
| `InsufficiencyVerdict` | the trigger: a reasoned `FAMILY_MISSPECIFICATION` verdict, and nothing else |
| `Derivation` | one recorded step — a conjunction or a composed form — with its outcome and, when refused, its reason |
| `Construction` | the whole result: retained candidates, every derivation, and the work counters |
| `BoundedHypothesisConstructor` | the deterministic, evidence-driven construction |
| `HypothesisSuccessorActivation` | the atomic promotion through the existing single writer |

Reused, unchanged: `RuleHypothesis`, `HypothesisSpace` (`consistentWith`, `informationGain`,
`unanimousValueAt`, `allAssignments`), `Observation`/`ObservationDisposition`,
`MicroWorldCodec.readCases` / `applyOccurrenceStandings`, `CognitiveStore.activateEpoch`,
`WorldModelRevision`, `WorldAdaptationEvent`, `ModelRevisionLineage`.

**Design decisions that a reviewer must check**

* the construction prunes at the **term** level (a conjunction that is TRUE where an admissible
  observation reports FALSE is refused before any rule is composed), so its cost depends on the
  evidence rather than on the size of the declared space — this is what distinguishes it from the
  blind enumerative baseline of arm D;
* deduplication is by **truth table**, which is the declared identifier convention; every derivation
  is retained either way;
* **all** consistent candidates are retained; nothing is collapsed to a winner the evidence does not
  support;
* the successor keeps the **same model id**, the **same epoch** and the **same environment**, and
  writes `parentVersion`: `ModelRevisionLineage` is a chain of replacements *within one model id*, so
  a renamed model would orphan every admitted occurrence the promotion rests on;
* the promotion **replays** the durable admissible record over the successor space and refuses
  (`REPLAY_MISMATCH`) when the replay does not reproduce the promoted set — a promotion may not widen
  a model beyond what the record supports;
* the successor's state is **computed** (ACTIVE / INSUFFICIENT_EXHAUSTED / INSUFFICIENT_CONFLICTED),
  never assumed;
* an unsatisfiable conjunction is recorded and refused, so the constant-FALSE rule is not
  constructible. This is a declared restriction, stated in the pre-registration.

## 3. What was added — tests

`matrix-core/src/test/java/io/matrix/cognitive/hypothesis/`

* `BoundedHypothesisConstructorTest` — 13 tests: the trigger gate, admissible evidence only,
  the eleven retained candidates over the four-corner evidence with their counters (41 terms, 15
  admissible, 120 forms composed), semantic deduplication, novelty by truth table, complexity
  ordering, determinism, the narrowing to two candidates after validation, the inexpressible truth,
  and a source-text check that the construction names no world, no oracle and no fixture.
* `HypothesisSuccessorActivationTest` — 7 tests: abstention with no supported candidate, no
  predecessor, a stale predecessor, a replay mismatch, the atomic happy path with the parent link and
  the computed state, an unnarrowable successor, and the lineage that keeps the earlier measurements
  applicable.

**Measured:** `:matrix-core:test --tests "io.matrix.cognitive.hypothesis.*"` — **20 tests, 0
failures, 0 errors, 0 skipped** (JUnit XML).

## 4. The pre-registration

`docs-v2/engineering/CRJ-01-HF-STAGE2-PREREGISTRATION.md` — frozen **before** any Stage 2 execution:
the arms A–D, the seven-probe evidence sequence (four requested corners, the mechanism's own
investigation probe, two validation corners), the budget of eight, the reserved P1/P8, the promotion
rule, the ten controls, the metrics, the acceptance conditions and the analytic expectations
(11 candidates, 120 composed forms against 861 examined by blind enumeration, 2 candidates after
validation, disagreement at P1 and agreement at P8).

## 5. Executed

`HypothesisFormationStage2Test` (arms A–D, validation with pre-committed predictions, promotion,
restart, prediction-only scoring) and `HypothesisFormationStage2ControlsTest` (the ten controls of
§7) were written and run under one Gradle lock, offline, two workers.

**Result: 66 tests over seven scopes, 0 failures, 0 errors, 1 skipped — exit 0.** The untouched
Stage 1 gates are intact: matched re-acceptance 7 of 7, `Crj01Ea1AcceptanceTest` 14 of 14,
`HypothesisFormationServedTest` 8 of 8 with its own RED switch skipped.

An **independent adversarial review** returned "not acceptable as evidence" with three blockers; all
three were corrected and re-measured (arm D now promotes its own baseline; control 6's "structural"
diagnosis was refuted by the milestone's own rows and the control now passes once the permitted
evidence is actually taken; the control grading was corrected to 8 PASS / 1 FAIL / 1 NOT_EXECUTED).
The surviving negative result is control 2: a persistent environmental change is not detected.

The full account — the measured arms, the eight controls that hold, the two that do not, the two
measured observations about the existing mechanism, the unfulfilled gates and the evidence paths —
is `/commission/evidence/TERMINAL-hf-stage2.md`.

## 6. Limits carried into this milestone

* the sandbox cannot write the worktree's git directory
  (`/commission/repo/.git/worktrees/hf-stage2`), so **nothing is committed**; committing is the
  host's step, and a patch bundle is retained under `/commission/evidence`;
* no push, no merge, no production deploy;
* the successor candidate set is not persisted as a catalogue — it is re-derivable from the retained
  construction record and named by the successor family id and version. This is a limit of this
  milestone, not a solved problem;
* the standalone global ShellCheck diagnostics are inherited and out of scope;
* the full `matrix-core` suite is not run (OD-041 not assumed).

## Control 2 measurement timing follow-up

The frozen control retains its FAIL grade. The matched diagnostic recorded that
the witness initialized from the first regime contradicted the post-trigger
observation, while a time-aligned witness admitted it on the same probe trace.
The latter reads the synthetic world's state, so this result isolates measurement
timing under laboratory assumptions. See the [diagnostic and retained JUnit evidence](evidence/crj01-hf-stage2-control2-timing/README.md).
