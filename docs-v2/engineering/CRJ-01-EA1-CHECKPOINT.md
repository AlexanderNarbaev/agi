# CRJ-01-EA.1 — INTEGRATION-READY CHECKPOINT

**Status** · ready for review · 2026-12-05 (Europe/Moscow) — the packaged control J is closed, and the second pre-integration correction (the PRECEDENCE of the standing) is applied, measured and retained
**Branch** · `codex/crj01-ea1` · **Base** · `e315e149ecc5d7b7b4a90468dd54944eb4714185` (`develop`)
**Milestone** · CRJ-01-EA.1 — occurrence-level evidence standing and a research-only
independent measurement channel

## 1. The exact commits

| commit | what it carries |
|---|---|
| `f97182d` | `WAL: preserve CRJ-01-EA baseline report and retained evidence set` — the retained CRJ-01-EA report and the evidence directory, in their own documentation commit, after the manifest and the disclosure scope were checked |
| `faf4773` | `WAL: give each act of observing its own epistemic standing and its own verdict` — the production slice |
| `a7c0aa4` | `WAL: add the research-only independent measurement channel and the frozen acceptance policy` — the research harness and the frozen policy |
| `7453d12` | `WAL: record the CRJ-01-EA.1 acceptance evidence, the wave report and the integration checkpoint` — the wave report, this checkpoint, the acceptance evidence, the Redis test double and the WAL entry |
| `1df0767` | `WAL: record the CRJ-01-EA.1 decisions in the canonical register and its scopes in the test catalogue` |
| `dc81971` | `WAL: name the final commits of the CRJ-01-EA.1 wave in the wave report` |
| `0bce24b` | `WAL: close the packaged control J and gate the family verdict on standing evidence` — the PACKAGED control J journey (a real SIGKILL, a NEW process, the standing read back, the restored candidate state MEASURED, the verdict semantics checked, the idempotent replay checked, the artifact inspected), the admitted-evidence gate in the kernel, the refusal of a family verdict without a reason, the occurrence-level restoration, the two new controls and the retained RED evidence |
| the final documentation commit | this checkpoint's refresh: the decisions `CD-EA1-05` and `CD-EA1-06`, the wave report's §D.1a and §D.4a, the exact commit list, and the evidence manifest count. Its SHA is the HEAD of the branch and is recorded in the terminal handoff (`/commission/evidence/TERMINAL.md`) |
| `fbd3bcc` | `WAL: prove the durability of an adjudicated standing across a second kill` — the host review's objection to the first packaged run, answered: the harness gains ONE stage (the recovered process is read out, the expectations are FROZEN with the digest of the file, the process is killed again with a real SIGKILL, and a THIRD process is started against the same database with no injector and no writer between the two). No production code changed, no new trust boundary, no Stage 2. The retained evidence of the stage, the wave report's §D.1b, and the refreshed scope of the test catalogue |
| the final documentation commit of this follow-up | this checkpoint's refresh: the exact commit list and the durability stage. Its SHA is the HEAD of the branch and is recorded in the terminal handoff (`/commission/evidence/TERMINAL.md`) |
| the commit of the pre-integration correction | **`e3b8ea3`** — `WAL: bind an independent measurement to its assignment and to a revision the occurrence can have had` — the correction the host review of 2026-12-05 asked for: the assignment and the revision of a measurement are now BOUND (the attestation carries the assignment the channel measured, the occurrence carries the assignment it observed, and the revision must be the occurrence's own or a model-only successor of it); the circumstances of the occurrence became durable (two new tables, an additive migration, no existing table changes shape); and the WRITER of a standing now decides for itself, so a malformed or unauthorised submission cannot establish standing on the normal path. The RED and the GREEN evidence are retained |
| the final documentation commit of this correction | this checkpoint's refresh: the exact commit list, the correction, its evidence and what remains blocked. Its SHA is the HEAD of the branch and is recorded in the terminal handoff (`/commission/evidence/TERMINAL.md`) |
| the commit of the second pre-integration correction | **`5da2476`** — `WAL: keep the standing of an occurrence from being overwritten by a measurement that settles nothing` — the correction the host review of 2026-12-05 asked for: the projection of the measurement history is not overwritten in place (a measurement that settles nothing never moves a standing that is already settled), two decisive measurements that disagree leave the occurrence UNRESOLVED with an explicit and durable CONFLICT instead of letting the last writer win, and `submitAttestation` returns the EFFECTIVE standing of the occurrence rather than the evaluation of the submission, so a consumer cannot act on a sign contrary to the state the store holds. The RED and the GREEN evidence are retained |
| the final documentation commit of this correction | this checkpoint's refresh: the exact commit list, the correction, its evidence and what remains blocked. Its SHA is the HEAD of the branch and is recorded in the terminal handoff (`/commission/evidence/TERMINAL.md`) |

The branch is **not pushed**: this worker is network-isolated. Nothing was merged into
`develop`, and `main` was not touched.

## 2. The paths

### Production (matrix-core, `src/main/java`)

| path | what it is |
|---|---|
| `io/matrix/knowledge/standing/OccurrenceStanding.java` | the verdict on ONE act of observing: ADMITTED / REJECTED / UNRESOLVED |
| `io/matrix/knowledge/standing/AttestationOutcome.java` | MEASURED / CONFIRMED / CONTRADICTED / FAILED / AMBIGUOUS |
| `io/matrix/knowledge/standing/EvidenceAttestation.java` | one measurement, bound to occurrence, case, source, failure domain, environment, epoch, revision, principal, request |
| `io/matrix/knowledge/standing/SourceFailureDomain.java` | the failure domain a channel declares, and its class |
| `io/matrix/knowledge/standing/OccurrenceContext.java` | the circumstances the occurrence was observed in |
| `io/matrix/knowledge/standing/StandingDecision.java` | the policy's verdict: standing, code, reason, admissibility |
| `io/matrix/knowledge/standing/OccurrenceStandingPolicy.java` | the whole rule, in one place: what standing ONE attestation gives ONE occurrence, and — since the correction of 2026-12-05 — what standing an occurrence has AFTER a second measurement (the PRECEDENCE: the projection is not overwritten in place, and two decisive measurements that disagree leave an explicit CONFLICT) |
| `io/matrix/knowledge/standing/OccurrenceWitness.java`, `WitnessRequest.java`, `WitnessReading.java` | the seam an independent channel is reached through; the reading now says WHICH assignment the channel measured |
| `io/matrix/knowledge/standing/ModelRevisionBinding.java`, `ModelRevisionLineage.java` | the revisions a measurement about one occurrence may be made under: the occurrence's own revision and the model-only successors of it in the durable chain |
| `io/matrix/knowledge/OccurrenceBinding.java` | the circumstances one act of observing was made in: the assignment, the epoch, the environment and the revision |
| `io/matrix/knowledge/KnowledgeStore.java` | schema **v25**: `evidence_attestation`, `occurrence_standing`, `source_failure_domain`, and — since the correction of 2026-12-05 — `occurrence_binding` and `attestation_assignment`; the writers, the readers, the idempotent replay, the conflict on reuse, the derived `caseStanding`; and the WRITER that decides for itself: `submitAttestation` evaluates the policy and writes only what its own evaluation admits, and returns the EFFECTIVE standing of the occurrence. Since the second correction of 2026-12-05 the projection carries the CONFLICT (`occurrence_standing.conflict_state`) and is written by the projection rule, not overwritten in place |
| `io/matrix/knowledge/KnowledgeWorkbench.java` | the occurrence-scoped write: caller-minted identifiers and an explicit case projection |
| `io/matrix/knowledge/SnapshotCoverage.java` | the three new tables join the observation family |
| `io/matrix/cognitive/CognitiveKernel.java` | the live path: the measurement is taken BEFORE the observation is applied; a refuted occurrence is quarantined; the family verdict requires ADMITTED evidence |
| `io/matrix/cognitive/CognitiveService.java` | the wiring seam for the channel |
| `io/matrix/cognitive/MicroWorldCodec.java` | `applyOccurrenceStandings` — the restoration asks about OCCURRENCES |
| `io/matrix/cognitive/WorldAdaptationMechanism.java` | the family verdict MUST carry the reason it rests on: the overload that took the verdict's words from the mechanism itself is gone, and a verdict without a reason is refused |

### Research tree (matrix-core, `src/test/java`)

| path | what it is |
|---|---|
| `io/matrix/crj/hf/HfIndependentWitness.java` | the independent measurement channel: it reads the world's own truth table and nothing else |
| `io/matrix/cognitive/Crj01Ea1AcceptanceTest.java` | the controls A–J on the served route |
| `io/matrix/cognitive/FamilyVerdictEvidenceTest.java` | the ledger's words are the reader's only proof: a family verdict without a reason is REFUSED |
| `io/matrix/knowledge/standing/OccurrenceStandingBindingTest.java` | the BINDINGS: a measurement at another assignment and a measurement under an unrelated revision are refused, a measurement without an assignment is left open, and a later model-only revision stays valid |
| `io/matrix/knowledge/OccurrenceStandingWriterAuthorityTest.java` | the AUTHORITY of the writer: a malformed, unauthorised, misbound or unrelated submission establishes nothing, and the rule is the store's own |
| `io/matrix/knowledge/OccurrenceStandingPrecedenceTest.java` | the PRECEDENCE of the standing: an inconclusive measurement does not erase a decisive standing, two decisive measurements that disagree leave the occurrence UNRESOLVED in either order, the conflict is durable and is not settled by a third measurement, a replay changes nothing, an independent second confirmation keeps the occurrence ADMITTED, and the legacy writer obeys the same rule |
| `io/matrix/crj/ea1/PackagedWitnessInjector.java` | the TEST-ONLY artifact that writes the independent measurement into the durable store of the PACKAGED application, from OUTSIDE the process. It is not a route, not a provider and not a permission, and nothing in the production artifact calls it |

### Documentation and evidence

| path | what it is |
|---|---|
| `docs-v2/engineering/CRJ-01-EA1-STATUS.md` | the wave report |
| `docs-v2/engineering/CRJ-01-EA1-EVALUATION-POLICY.md` | the policy FROZEN before the acceptance run, with the dated amendments |
| `docs-v2/engineering/CRJ-01-EA1-CHECKPOINT.md` | this file |
| `docs-v2/engineering/evidence/crj01-ea1/` | the acceptance rows, the JUnit XML, the packaged-restart log and the manifest |
| `scripts/redis-acceptance-stub.py` | the Redis TEST DOUBLE the packaged journey needs on a machine without a Redis server |
| `scripts/crj01-ea1-packaged-standing-journey.sh` | the PACKAGED control J: a real SIGKILL, a NEW process against the same database, the standing read back, the restored candidate state measured, the verdict semantics checked, the replay checked, and the artifact inspected for the witness — and, since the host review of §D.1b, the DURABILITY stage: the recovered process is read out, the expectations are frozen with the digest of the file, the process is killed again with a real SIGKILL, and a THIRD process is started against the same database with no injector and no writer between the two |

## 3. The tests

| scope | command | result |
|---|---|---|
| the acceptance controls | `flock /commission/gradle.lock ./gradlew --offline :matrix-core:test --tests "io.matrix.cognitive.Crj01Ea1AcceptanceTest"` | 11 tests, 0 failures |
| the standing rule and the durable standing | `flock /commission/gradle.lock ./gradlew --offline :matrix-core:test --tests "io.matrix.knowledge.standing.*" --tests "io.matrix.knowledge.OccurrenceStandingStoreTest"` | 17 tests, 0 failures |
| the affected packages | `flock /commission/gradle.lock ./gradlew --offline :matrix-core:test --tests "io.matrix.cognitive.*" --tests "io.matrix.knowledge.*"` | BUILD SUCCESSFUL (≈14 min) |
| the packaged restart | `flock /commission/gradle.lock env W45_KEEP=1 bash scripts/w45-cognitive-recovery-journey.sh` | 37 checks, 0 failed |
| the acceptance controls, after the verdict gate | `flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:test --tests "io.matrix.cognitive.Crj01Ea1AcceptanceTest" --tests "io.matrix.cognitive.FamilyVerdictEvidenceTest"` | 16 tests, 0 failures |
| the RED evidence of the verdict gate | the same command with the admitted-evidence gate disabled | **7 of 14 controls FAIL** — the RED run is retained |
| the affected packages, after the verdict gate | `flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:test --tests "io.matrix.cognitive.Crj01Ea1AcceptanceTest" --tests "io.matrix.cognitive.FamilyVerdictEvidenceTest" --tests "io.matrix.cognitive.DynamicWorldAdaptationServedTest" --tests "io.matrix.cognitive.DwaMeasuredRowsTest" --tests "io.matrix.cognitive.WorldModelRevisionServedTest" --tests "io.matrix.cognitive.HypothesisFormationServedTest" --tests "io.matrix.cognitive.CognitiveContradictionDurabilityTest" --tests "io.matrix.cognitive.microworld.*" --tests "io.matrix.knowledge.standing.*"` | 152 tests, 0 failures, 1 skipped |
| the kernel's own consumers | `flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:test --tests "io.matrix.cognitive.CognitiveKernelTest" --tests "io.matrix.cognitive.CognitiveResourceTest" --tests "io.matrix.cognitive.IdempotencyRegistryTest"` | 27 tests, 0 failures |
| the PACKAGED control J | `flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:quarkusBuild -x test` and then `EA1_KEEP=1 bash scripts/crj01-ea1-packaged-standing-journey.sh` | 36 checks, 0 failed (16 of them the reconstruction of §D.1a, 20 of them the durability stage of §D.1b) |
| the BINDINGS and the writer's authority | `flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:test --tests "io.matrix.knowledge.standing.*" --tests "io.matrix.knowledge.OccurrenceStanding*" --rerun-tasks` | 33 tests, 0 failures |
| the acceptance controls, after the correction | the same command with `--tests "io.matrix.cognitive.Crj01Ea1AcceptanceTest"` | 14 tests, 0 failures — the original controls A–J, unchanged |
| the affected packages, after the correction | `flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:test --tests "io.matrix.cognitive.*" --tests "io.matrix.knowledge.*" --rerun-tasks` | **1617 tests, 0 failures, 15 skipped** |
| the RED evidence of the correction | the same scopes with the assignment and revision gates disabled | **6 of 14 tests FAIL** — the RED run is retained (`CRJ-01-EA1-RED-BINDINGS.log`) |
| the PACKAGED control J, after the correction | the same two commands as above | 36 checks, 0 failed — re-run because the persistence changed |
| the chain isolation, after the correction | `flock /commission/gradle.lock bash scripts/w45-chain-isolation-check.sh` | 32 checks, 0 failed |
| the PRECEDENCE of the standing — the new scope `SCOPE-CRJ01-EA1-PRECEDENCE` | `flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:test --tests "io.matrix.knowledge.OccurrenceStandingPrecedenceTest" --tests "io.matrix.knowledge.OccurrenceStandingStoreTest" --tests "io.matrix.knowledge.OccurrenceStandingWriterAuthorityTest" --tests "io.matrix.knowledge.standing.*" --tests "io.matrix.cognitive.Crj01Ea1AcceptanceTest"` | 54 tests, 0 failures |
| the RED evidence of the precedence | the same gate before the correction, and with the projection overwritten in place again (ONE edit) | **6 of 7 tests FAIL** before the correction, **5 of 7 FAIL** with the one-edit reproduction — both runs are retained |
| the affected packages, after the precedence correction | `flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:test --tests "io.matrix.cognitive.*" --tests "io.matrix.knowledge.*" --rerun-tasks` | **1624 tests, 0 failures, 15 skipped** |
| the PACKAGED control J, after the precedence correction | the same two commands as above | 36 checks, 0 failed — re-run because the persistence changed (schema v25) |
| the chain isolation, after the precedence correction | `flock /commission/gradle.lock bash scripts/w45-chain-isolation-check.sh` | 32 checks, 0 failed |
| the evidence manifest, after the precedence correction | `sha256sum -c MANIFEST.sha256` in `docs-v2/engineering/evidence/crj01-ea1/` | 51 of 51 OK |

**No full suite was run.** The full `matrix-core` suite requires the owner's approval
(OD-041), and it was not requested here.

## 4. The independent review this needs

The change touches the trust boundary of knowledge standing, the durable schema and the
model revision, so it needs the stronger verification the mandate asks for:

1. **A reviewer who did not write it** must read `OccurrenceStandingPolicy` and the kernel's
   observe path, and answer one question: can a verdict be produced by evidence that does
   not stand? The places to look are the order of the rules in the policy, the gate on the
   family verdict, and the standing pass in the restoration path.
2. **The scenario review** must answer: does any consumer still exclude a candidate, a case
   or a family on evidence with no standing? The consumers are the live apply path, the
   family verdict, the adaptation ledger and the restoration path.
3. **The security review** must confirm that the new tables carry no secret, that the
   attestation cannot be forged by a caller (the id is derived and a re-use is a conflict),
   and that the research instrument cannot read the labels, the family or the arm — the
   harness asserts the last one structurally.
4. **The scientific review** must confirm that the frozen policy was frozen BEFORE the
   acceptance run, that the amendments are dated and reasoned, and that no arm, budget,
   partition or assertion was moved to make a control pass.
5. **The review of the second correction** must answer one question about the PRECEDENCE: can
   a measurement that settles nothing move a standing that is already settled, and can two
   decisive measurements that disagree produce a standing that depends on the order in which
   they arrived? The places to look are `OccurrenceStandingPolicy.project`, the writer in
   `KnowledgeStore.writeOccurrenceStanding`, and the effective verdict the kernel asks the
   store for before it applies an observation. The reviewer should also say whether leaving a
   conflict OPEN is the right reading of the frozen control H, which this milestone answers
   with "an explicit conflict, settled by a review".

## 5. The CI requirements

| requirement | why |
|---|---|
| `:matrix-core:test` on the full package set | the two production packages changed |
| the schema migration chain from v22 → v23 | `SourceRevisionSelectionTest` pins the version and the chain |
| the schema migration chain from v23 → v24 → v25 | the second correction of 2026-12-05 adds the column `occurrence_standing.conflict_state`; the chain must stay idempotent, and the migration tests that rewind a database and migrate it forward again are the ones that hold that invariant |
| the acceptance harness | it is the evidence of the milestone; it must be green on the merge commit |
| `bash scripts/formal-gate.sh` | the wave touches the durable schema; the formal specifications must still hold |
| the packaged journey | the durability of the standing must survive a real kill |
| the chain isolation gate | the research instrument must not leak into chain B |

**A merge is not ready until CI is green on the merge commit** and the required reviewers
have approved. The worker could not push, could not open a pull request and could not run
CI: this branch is local.

## 6. The next host action

1. Read the wave report `docs-v2/engineering/CRJ-01-EA1-STATUS.md` and the frozen policy
   `docs-v2/engineering/CRJ-01-EA1-EVALUATION-POLICY.md` (including its two dated
   amendments).
2. Push `codex/crj01-ea1`, open a pull request into `develop`, and let CI run the scopes of
   §5. The branch is local and unpushed.
3. Obtain the four reviews of §4. **The family-verdict gate and the standing pass in the
   restoration path are the two places where a mistake would be invisible to the tests.**
4. Merge into `develop` under the existing governance, verify the resulting HEAD and the
   post-merge CI, and update the canonical registers (`PROJECT-STATE.md`, `ROADMAP.md`,
   `DECISION-REGISTER.md`) with the wave — the coordinator could not merge and did not touch
   the registers.
5. **Only after the acceptance holds** may the canonical HYPOTHESIS-FORMATION Stage 2 be
   resumed: its specification, the A–D synthesis comparison, the construction-provenance
   requirements, the successor promotion rules and the restart evaluation are to be RECOVERED
   from the canonical design, not invented.

## 7. What was NOT done, and what is blocked

| item | state |
|---|---|
| the full `matrix-core` suite | not run — it needs the owner's approval (OD-041) |
| the push, the pull request, the CI run, the merge | not done — the worker is network-isolated |
| the canonical registers | not updated — the merge is the host's action |
| the standing half of control J at the PACKAGED level | **PROVED** — `scripts/crj01-ea1-packaged-standing-journey.sh`: 36 checks, 0 failed. The standing is written while the application is down, by a test-only artifact in its own process, and the restarted application reads it back and rebuilds its model without the refuted act of observing (1 candidate before the kill, 2 after) |
| the DURABILITY of an ALREADY-ADJUDICATED standing across a process death | **PROVED** — the same harness, the durability stage: the recovered process is read out (the exact bound standings, the attestations, the ledger, the candidate state derived independently), the expectations are FROZEN with the digest of the file, the process is killed again with a real SIGKILL (`status=137`), and a THIRD process is started against the same database with NO injector and NO writer between the two. The third process preserves the standings, the attestations and the ledger EXACTLY, rebuilds EXACTLY the frozen candidate set (`h-0001`), answers the completed request with the byte-for-byte identical stored payload while the durable digest stays unchanged, and the act of observing it makes carries NO standing. No production code changed, and no new trust boundary was opened |
| the INDEPENDENCE of the packaged channel | not proved, and not provable in the packaged application: it serves a world that does not lie, so the disagreement is SUPPLIED by the harness on purpose. The independence claim belongs to the in-process controls A–I, and the failure domains are declared in the durable store |
| a production authority for attestations | deliberately NOT built: this wave is research-only, and the mandate forbids a permanent production truth authority |
| the BINDINGS of a measurement | **CLOSED** — the assignment and the revision are bound and checked (`OccurrenceStandingBindingTest`, `OccurrenceStandingWriterAuthorityTest`), the circumstances of the occurrence are durable (`occurrence_binding`, `attestation_assignment`), and the writer of a standing decides for itself (`KnowledgeStore.submitAttestation`) |
| the formal gate | **NOT EXECUTED** — the gate checks the pinned formal tool with `awk`, and this machine has no `awk`; the gate refuses to run rather than run with a different tool. Unchanged from §D.1 |
| the legacy case-level adjudication | **OPEN** — `KnowledgeStore.adjudicateObservation` can still move a CASE to REJECTED irreversibly and is not standing-gated. It is the pre-existing decision semantics that the mandate says to preserve, and this correction did not touch it. It is named for the host |
| the resolution of a CONFLICT between two decisive measurements | **OPEN, on purpose** — the correction of 2026-12-05 gives the conflict a state (the occurrence stands UNRESOLVED), a durable record (`occurrence_standing.conflict_state`) and a code that names it, but no way of SETTLING it: a third measurement does not settle it, because no rule of this milestone says that two measurements outweigh one. Settling it is a review, and the review is the host's |
| the canonical Stage 2 of HYPOTHESIS-FORMATION | not started — it requires this milestone's acceptance |
