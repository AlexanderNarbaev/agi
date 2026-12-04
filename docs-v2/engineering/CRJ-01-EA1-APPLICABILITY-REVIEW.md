# CRJ-01-EA.1 — THE APPLICABILITY REVIEW (PR #102, head `dfbf3707`)

**Status** · the applicability defect is REPRODUCED, CORRECTED and MEASURED · 2026-12-05
**Tree** · executed from worker HEAD `dc16f209` (branch `codex/crj01-ea1`, local, unpushed)
**Scope** · focused offline tests only · one Gradle build lock · no Stage 2 · no integration ·
no owner data · no production trust expansion · no push

## 1. The defect, as found

`CognitiveKernel.admittedObservations()` read **every** occurrence of the workspace whose
standing is `ADMITTED`, parsed its canonical case under the **current** vocabulary, and never
consulted the durable `occurrence_binding` row. The circumstances of the act — the environment,
the epoch and the model revision — were written with the occurrence and were never read back by
the certification path. Both consumers of that list inherited the defect:

| consumer | line | what it certifies |
|---|---|---|
| the live family verdict | `CognitiveKernel` §OBSERVE, `admittedObservations(...)` → `familyIsIncompatibleWithAdmittedEvidence` | "every candidate of the family is contradicted by an occurrence that independently stands" |
| the repeated-investigation verdict | `CognitiveKernel.adjudicateInvestigation`, same call | the same claim, on the witness-corner branch |

A confirmed act of observing made in **another environment** or in an **epoch the world has
already moved past** could therefore refute the family of the regime in force. The standing was
never wrong — it was a correct statement about an act that is not evidence about this regime.

## 2. The correction

| path | change |
|---|---|
| `io/matrix/knowledge/standing/OccurrenceApplicability.java` | **new** — the rule, in one place: an occurrence may certify a claim made now only when its DURABLE circumstances still apply. Codes: `MISSING_OCCURRENCE_BINDING`, `INCOMPLETE_OCCURRENCE_BINDING`, `FOREIGN_ENVIRONMENT`, `SUPERSEDED_EPOCH`, `MISSING_REVISION_BINDING`, `UNKNOWN_CURRENT_REVISION`, `REVISION_NOT_APPLICABLE`, `APPLICABLE` |
| `io/matrix/cognitive/CognitiveKernel.java` | `applicableAdmittedOccurrences(...)` — the whole selection rule, package-visible and free of parsing; `admittedObservations(currentRevisionKey)` now reads it; both certification branches pass the revision in force (`revisionKey(modelVersion)` on the live path, `revisionKey(parent)` in the investigation). `applicableRevisions` was refactored onto a new `modelRevisionBindings()`; its behaviour is unchanged |
| `io/matrix/cognitive/MicroWorldCodec.java` | `applyOccurrenceStandings` no longer asks only "does any act carry a STANDING?". The new `carriesOccurrenceSpecificInformation` also answers "do the acts disagree with each other?", because a canonical case aggregates the acts of observing it |

**Exact-applicability reuse is preserved.** The revision gate is not "the revision must be
equal": it is `currentRevisionKey ∈ ModelRevisionLineage.applicableTo(occurrence's own
revision)`, so an occurrence observed under `v1` stays applicable under a **model-only**
successor `v2`, and stops being applicable under a revision of another lineage, epoch or
environment.

**Missing legacy binding does not certify.** An occurrence with no `occurrence_binding` row
cannot be compared with any context, and the conservative answer is that it certifies nothing.
Nothing was back-filled and no legacy row was invented.

**The ledger is historical and untouched.** No standing, attestation, occurrence, case or
adjudication row is rewritten by this change; the correction is entirely on the reading side, so
an invalidated or superseded support stays exactly where the history put it and is simply not
consumed as current certification.

## 3. The restore path — the minimal repro, verified

`applyOccurrenceStandings` emitted ONE legacy case-wide observation whenever no occurrence of
the case carried a standing. A canonical case that aggregates **mixed** dispositions — one act
applied by the session, one act held as an unresolved conflict — therefore lost the
occurrence-specific hold on restart, and the next session applied the act the live session had
deliberately kept out of its model. The repro is
`MicroWorldCodecOccurrenceHoldTest.aMixedCaseKeepsTheOccurrenceSpecificHold`.

**Legacy semantics preserved.** A case with no occurrences, and a case whose occurrences all
carry the same disposition and no standing, are restored byte-for-byte as before (two tests).

**Audit of the restore path against environment and epoch.** The restore path consumes
`epochRemembered`, which is the epoch projection of the cases, and it runs after it. The
environment of this world is single (`micro-world.lamp`). The applicability filter was therefore
NOT added there: the defect on that path was the occurrence-specific hold, not the context.

## 4. RED and GREEN

| run | command | result |
|---|---|---|
| **RED** | `flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:test --tests "io.matrix.cognitive.AdmittedEvidenceApplicabilityTest" --tests "io.matrix.cognitive.MicroWorldCodecOccurrenceHoldTest"` with the applicability gate short-circuited and the legacy standing-only question restored (two edits) | **8 tests completed, 4 failed** — 3 applicability (foreign/superseded environment-epoch, unrelated revision, legacy binding) and 1 restore-path. Retained: `evidence/crj01-ea1-applicability/CRJ-01-EA1-RED-APPLICABILITY.log` |
| **GREEN** | the same two classes, plus `Crj01Ea1AcceptanceTest`, `FamilyVerdictEvidenceTest`, `io.matrix.cognitive.microworld.*`, `io.matrix.knowledge.standing.*`, `io.matrix.knowledge.OccurrenceStanding*`, with `--rerun-tasks` | **117 tests, 0 failures, 0 errors, 0 skipped** across 14 classes. Retained: `evidence/crj01-ea1-applicability/CRJ-01-EA1-GREEN-APPLICABILITY.log` and the JUnit XML in `evidence/crj01-ea1-applicability/junit/` |

The RED run is the evidence that the tests bite: the **matched same-environment same-epoch
positive** and the **model-only-revision reuse** tests PASS in the RED run, so the gate refuses
the foreign and the superseded without refusing what must stay valid.

## 5. Named for the host — NOT changed here

1. **The frozen acceptance harness computes its own `admittedObservations()`**
   (`Crj01Ea1AcceptanceTest`, the `Arm` helper) and reads every ADMITTED occurrence of the
   workspace without the applicability filter. It is the frozen, independent recomputation of the
   verdict and it was deliberately not edited by this review; it is green, and it is named here
   because a future control that mixes environments or epochs would see the harness and the
   kernel disagree. Amending it is a host decision, not a worker's.
2. **The legacy case-level adjudication** (`KnowledgeStore.adjudicateObservation`) is still not
   standing-gated — unchanged from the previous checkpoint.
3. **The CONFLICT between two decisive measurements** is still open by design.
4. The formal gate was not executed (no `awk` on this machine), unchanged.

## 6. What was NOT done

No push, no pull request, no merge, no full suite, no Stage 2, no integration run, no owner
data. `TEST-CATALOGUE.yml` and `scripts/crj01-ea1-packaged-standing-journey.sh` carry the host's
own uncommitted/integration-published state and were not touched, staged or committed.
