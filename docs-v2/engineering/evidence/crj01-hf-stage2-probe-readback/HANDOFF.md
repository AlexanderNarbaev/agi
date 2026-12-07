# TERMINAL — CRJ-01 / HYPOTHESIS-FORMATION Stage 2: the `probeProposals` READBACK DEFECT, and the research-only WITNESS question

Mandate: `/commission/control/TASK.md`. Baseline: clean **`6ab73d1e`**; worktree
`/commission/hf-stage2`, branch `codex/crj01-hf-stage2`.
2026-12-07 · offline · one Gradle worker under `flock /commission/gradle.lock` · no parallel agents ·
**no commit, no push, no merge, no deploy, no GPU, no live data, no full suite.**

---

## 1. The defect, confirmed against the writer and the record BEFORE any edit

| what | measured |
|---|---|
| the **record** | `ActiveDiscovery.Proposal` declares `(String id, long sequence, String episodeId, String workspaceId, …)` — `ActiveDiscovery.java:567` |
| the **writer** | `CognitiveStore.recordProbeProposal` binds the NAMED columns `workspace_id ← proposal.workspaceId()` and `episode_id ← proposal.episodeId()` — `CognitiveStore.java:2749-2750` |
| the **content check** | `probeProposalContentOf` emits `workspaceId()` then `episodeId()` and `probeProposalContent(id)` SELECTs `workspace_id, episode_id` in that order — consistent, unaffected |
| the **reader** | `probeProposals(workspaceId)` constructed the record with `rs.getString("workspace_id")` in the **episode** position and `rs.getString("episode_id")` in the **workspace** position |

**CONFIRMED** — the retained finding is real and its shape is exactly as recorded. The reader's
`WHERE workspace_id = ?` predicate and its `id`, `sequence` and `assignment_key` were always
correct; only the two identity components of the returned record were transposed.

### 1.1 The defect is NOT confined to `probeProposals` — measured, not assumed

All four durable records of one journey declare `episodeId` **before** `workspaceId`
(`ActiveDiscovery.java:567` Proposal, `:639` Authorization, `:701` Execution, `:760` Revision) and
all four writers bind the columns by name, but **all four list readers transposed the two columns
in the same way**:

| reader | record | writer |
|---|---|---|
| `probeProposals` | `Proposal` (`:567`) | `recordProbeProposal` `:2749-2750` |
| `probeAuthorizations` | `Authorization` (`:639`) | `recordProbeAuthorization` `:2970-2971` |
| `probeExecutions` | `Execution` (`:701`) | `recordProbeExecution` `:3121-3122` |
| `probeRevisions` | `Revision` (`:760`) | `recordProbeRevision` `:3398-3399` |

Two neighbouring readers were checked and are **correct**, so the correction was not spread further
than the defect: `Prediction` declares `workspaceId` before `episodeId` (`Prediction.java:20-23`)
and `WorldModelRevision` likewise (`WorldModelRevision.java:68-72`); `RegulatoryEventRecord`
(`CognitiveStore.java:5033`) too.

**Why the widening was forced by the mandate's own "preserve existing callers" clause.** The only
existing caller that reads these fields is the retained
`ActiveDiscoveryServedTest.theJourneyRunsOnTheServedRoute` (`ActiveDiscoveryServedTest.java:205-206`),
which asserts `proposal.episodeId() == authorization.episodeId() == execution.episodeId()` — a
cross-reader invariant that held **only because all three readers transposed identically**. With
`probeProposals` corrected alone the invariant broke (measured, §3.2). Correcting the four readers
together preserves that caller and makes its assertion true instead of accidentally true.

---

## 2. The change

| file | change |
|---|---|
| `CognitiveStore.java` *(edited)* | `probeProposals` hands `episode_id` to the record's episode position and `workspace_id` to its workspace position (`:2914`); the same correction in `probeAuthorizations` (`:3076`), `probeExecutions` (`:3242`) and `probeRevisions` (`:3489`). A comment at each site states the record order and the writer's column binding. No SQL, no column, no writer, no signature, no ordering was changed. |
| `HypothesisValidationRequirement.java` *(edited, comment only)* | the comment that documented the workaround ("the store's proposal reader maps workspace and episode in the opposite order, so that field is not the episode") is now false and was corrected. **No behaviour change**: the reading still binds the pre-execution marker by the proposal's identifier. |
| `CognitiveStoreProbeProposalReadbackTest.java` *(new)* | 8 focused round-trip cases with **distinct** episode/workspace values (§3). |

No change to a frozen or protected trust path, no new witness authority, no route, no publishing.

---

## 3. Measured results

### 3.1 RED — the retained defect, before any edit

`CognitiveStoreProbeProposalReadbackTest` (4 cases at that point), Gradle **exit 1**:

```
the identity fields survive a REAL restart of the store over the same file FAILED
a proposal read back from the durable record carries its OWN episode and its OWN workspace FAILED
the whole record survives the round trip FAILED
the reader filters by the workspace COLUMN … FAILED
4 tests completed, 4 failed
```

### 3.2 RED — the sibling readers, measured separately

With the three sibling readers reverted and the proposal reader corrected, **exactly** the four
sibling cases fail and the four proposal cases pass (Gradle **exit 1**, `8 tests completed, 4 failed`):

```
the authorization read back carries its OWN episode and its OWN workspace FAILED
the execution read back carries its OWN episode and its OWN workspace FAILED
the revision read back carries its OWN episode and its OWN workspace FAILED
the four records of ONE episode agree on the episode … FAILED
```

and, in the same run, the retained caller broke exactly as predicted:

```
ActiveDiscoveryServedTest > the journey runs on the SERVED route … FAILED
    expected: "microworld" but was: "ep-sig-token-1"   (ActiveDiscoveryServedTest.java:205)
```

### 3.3 GREEN — the focused regression, **196 tests, 0 failures, 0 errors, 0 skipped** (Gradle exit 0)

| suite | tests | fail | err | skip |
|---|---|---|---|---|
| `CognitiveStoreProbeProposalReadbackTest` **(new)** | 8 | 0 | 0 | 0 |
| `HypothesisFormationConfirmationTest` | 5 | 0 | 0 | 0 |
| `HypothesisFormationValidationScopeTest` | 2 | 0 | 0 | 0 |
| `HypothesisFormationActivationValidationTest` | 6 | 0 | 0 | 0 |
| `HypothesisFormationAtomicWriterTest` | 5 | 0 | 0 | 0 |
| `HypothesisFormationDurableReviewTest` | 4 | 0 | 0 | 0 |
| `HypothesisFormationServedCycleTest` | 5 | 0 | 0 | 0 |
| `HypothesisFormationVerdictApplicabilityTest` | 6 | 0 | 0 | 0 |
| `FamilyVerdictEvidenceTest` | 2 | 0 | 0 | 0 |
| `HypothesisFormationChainATest` (**unchanged**) | 9 | 0 | 0 | 0 |
| `HypothesisFormationStage2Test` (frozen) | 7 | 0 | 0 | 0 |
| `HypothesisFormationStage2ControlsTest` (frozen) | 10 | 0 | 0 | 0 |
| `HypothesisFormationStage2ControlsFollowupTest` | 2 | 0 | 0 | 0 |
| `HypothesisFormationAutonomousAcquisitionTest` | 1 | 0 | 0 | 0 |
| `Crj01Ea1AcceptanceTest` | 14 | 0 | 0 | 0 |
| `BoundedHypothesisConstructorTest` | 13 | 0 | 0 | 0 |
| `HypothesisSuccessorActivationTest` | 7 | 0 | 0 | 0 |
| `ActiveDiscoveryServedTest` (**unchanged**) | 21 | 0 | 0 | 0 |
| `WorldModelRevisionServedTest` | 24 | 0 | 0 | 0 |
| `InformationGuidedAcquisitionServedTest` | 11 | 0 | 0 | 0 |
| `CognitiveStoreIdentityTest` | 15 | 0 | 0 | 0 |
| `OccurrenceStandingPolicyTest` | 13 | 0 | 0 | 0 |
| `OccurrenceStandingBindingTest` | 6 | 0 | 0 | 0 |
| **TOTAL** | **196** | **0** | **0** | **0** |

No success test was changed to accept a refusal; the frozen suites and `ChainATest` were
re-executed unchanged, and the original control-6 false promotion is where it was.

The 8 new cases: (1) the proposal's own episode and workspace; (2) the whole record equals the
record written, component by component; (3) the workspace filter and per-proposal identity;
(4) identity across a real store restart; (5)–(7) the authorization, execution and revision
readers; (8) the four records of one episode agree on the episode and each reports the workspace
it was written under. Every asserted value is distinct from every other, so a transposition cannot
be masked.

### 3.4 The exact command

```
cd /commission/hf-stage2
EV=/commission/evidence/stage2-probe-readback
CRJ01_HF_CHAIN_A_EVIDENCE_PATH=$EV/reruns CRJ01_HF_STAGE2_ROWS_PATH=$EV/reruns \
CRJ01_HF_STAGE2_CONTROLS_ROWS_PATH=$EV/reruns CRJ01_HF_MATCHED_ROWS_PATH=$EV/reruns \
CRJ01_HF_VALIDATION_SCOPE_EVIDENCE_PATH=$EV/reruns CRJ01_HF_SERVED_EVIDENCE_PATH=$EV/reruns \
CRJ01_HF_ROWS_PATH=$EV/reruns CRJ01_EA1_ROWS_PATH=$EV/reruns \
flock /commission/gradle.lock ./gradlew --offline --max-workers=1 :matrix-core:test \
  --tests "io.matrix.cognitive.CognitiveStoreProbeProposalReadbackTest" \
  --tests "io.matrix.cognitive.HypothesisFormationConfirmationTest" \
  --tests "io.matrix.cognitive.HypothesisFormationValidationScopeTest" \
  --tests "io.matrix.cognitive.HypothesisFormationActivationValidationTest" \
  --tests "io.matrix.cognitive.HypothesisFormationAtomicWriterTest" \
  --tests "io.matrix.cognitive.HypothesisFormationDurableReviewTest" \
  --tests "io.matrix.cognitive.HypothesisFormationServedCycleTest" \
  --tests "io.matrix.cognitive.HypothesisFormationVerdictApplicabilityTest" \
  --tests "io.matrix.cognitive.FamilyVerdictEvidenceTest" \
  --tests "io.matrix.cognitive.HypothesisFormationChainATest" \
  --tests "io.matrix.cognitive.HypothesisFormationStage2Test" \
  --tests "io.matrix.cognitive.HypothesisFormationStage2ControlsTest" \
  --tests "io.matrix.cognitive.HypothesisFormationStage2ControlsFollowupTest" \
  --tests "io.matrix.cognitive.HypothesisFormationAutonomousAcquisitionTest" \
  --tests "io.matrix.cognitive.Crj01Ea1AcceptanceTest" \
  --tests "io.matrix.cognitive.hypothesis.*" \
  --tests "io.matrix.cognitive.ActiveDiscoveryServedTest" \
  --tests "io.matrix.cognitive.WorldModelRevisionServedTest" \
  --tests "io.matrix.cognitive.CognitiveStoreIdentityTest" \
  --tests "io.matrix.knowledge.InformationGuidedAcquisitionServedTest" \
  --tests "io.matrix.knowledge.standing.*" \
  --console=plain --rerun-tasks
```

---

## 4. Impact on confirmation and provenance — reviewed, and measured to be nil

Both readers that consume `probeProposals` bind the pre-execution marker by the proposal's
**identifier**, never through the transposed fields:

* `HypothesisConfirmation.java:386-389, 439-453` — `proposalById.get("prp-" + occurrence.episodeId())`,
  then `marker.assignmentKey()` and `marker.sequence()`.
* `HypothesisValidationRequirement.java:462-465, 521-536` — the same binding, the same three
  fields.

`id`, `sequence` and `assignment_key` were never affected by the transposition, and no main-source
or test caller reads `episodeId()`/`workspaceId()` from any of the four list readers other than the
retained cross-reader assertion named in §1.1 (measured by grep over `matrix-core/src`; no other
module calls the four readers at all). The confirmation and provenance decisions are therefore
**unchanged by construction**, and that is measured: `ConfirmationTest` 5/5,
`ValidationScopeTest` 2/2, `ActivationValidationTest` 6/6, `AtomicWriterTest` 5/5,
`DurableReviewTest` 4/4, `ServedCycleTest` 5/5, `VerdictApplicabilityTest` 6/6 — all green with the
readers corrected, including the refusal paths (`SEPARATE_VALIDATION_DUPLICATE_ROW`,
`SEPARATE_VALIDATION_MISMATCHED_ROW`, `SERVED_CYCLE_CONFIRMATION_CONTRADICTED`,
`SERVED_CYCLE_CONFIRMATION_BUDGET_EXHAUSTED`, `SERVED_CYCLE_CONFIRMATION_INCONCLUSIVE`).

---

## 5. The approved research-only witness — can it be reused directly through the packaged lifecycle?

**Answer: NO — not directly, and not under the existing server-side authorization alone.**
Nothing was built, wired or widened in this session; this section is identification only.

### 5.1 The exact source

| item | exact location |
|---|---|
| the approved research-only channel | `io.matrix.crj.hf.HfIndependentWitness` — `matrix-core/src/test/java/io/matrix/crj/hf/HfIndependentWitness.java` (**test source set**) |
| its constants | `SOURCE_ID = "hf-witness-photodiode"`, `FAILURE_DOMAIN_ID = "hf-independent-photodiode"`, `PRIMARY_CHANNEL_DOMAIN_ID = "primary-channel"` |
| the seam it implements (main) | `io.matrix.knowledge.standing.OccurrenceWitness.measure(WitnessRequest)` — `matrix-core/src/main/java/io/matrix/knowledge/standing/OccurrenceWitness.java:27-36` |
| its approval | **CD-EA1-04** — `docs-v2/governance/DECISION-REGISTER.md:373-377`: *"the channel is research-only. The production chain has no independent channel, and the mandate forbids a permanent production truth authority … whether a production measurement authority is ever named is the owner's decision and is not taken here."* Introduced by `a7c0aa4` ("add the research-only independent measurement channel and the frozen acceptance policy"), `docs-v2/engineering/CRJ-01-EA1-CHECKPOINT.md:14, 178`. |

### 5.2 Why it cannot be reused directly — three measured blockers

1. **It is not in the packaged artifact.** Measured: the class exists only under
   `matrix-core/build/classes/java/test/io/matrix/crj/hf/`; there is **no** `io/matrix/crj` under
   `matrix-core/build/classes/java/main/`; and a scan of
   `matrix-core/build/quarkus-app/app/*.jar` and `matrix-core/build/quarkus-app/lib/main/*.jar`
   finds **no** `HfIndependentWitness`, no `io/matrix/crj/hf` and no
   `PackagedServedBridgeInjector`. The bridge harness asserts the same property
   (`scripts/crj01-hf-stage2-packaged-bridge.sh:256-260`; note its check greps for the injector
   class name — the absence of the witness follows from the source sets, measured above).
2. **Nothing in main sources ever configures a channel.** Measured grep over
   `matrix-core/src/main/java`, `matrix-api-gateway`, `matrix-brain-runtime`:
   `CognitiveService.occurrenceWitness(...)` is **declared** (`CognitiveService.java:156`, package
   private) and its field is **passed** to the kernel it builds (`CognitiveService.java:523`), but
   **no main-source caller exists**. Every caller is a test. In a packaged process the field stays
   `null`, so `CognitiveKernel` never measures (`CognitiveKernel.java:1541`,
   `if (occurrenceWitness != null)`), no attestation is built, no standing is written.
3. **The lifecycle already states the consequence.** `HypothesisFormationServedLifecycle` (main,
   `@ApplicationScoped`, boots on `StartupEvent`): *"A packaged deployment with no independent
   measurement channel admits no occurrence, so the verdict that triggers a construction cannot
   stand, and the cycle says so instead of proceeding."* (`HypothesisFormationServedLifecycle.java:47-49`)
   — which is the open item 1 of `crj01-hf-stage2-confirmation/HANDOFF.md`.

### 5.3 What already exists and would NOT need new authority

Everything downstream of a configured channel is main-source and unchanged:

* `CognitiveKernel` measures inside the ordinary observation path, builds the attestation and
  evaluates the effective standing **before** the observation is written
  (`CognitiveKernel.java:1534-1566`), then submits it (`CognitiveKernel.java:1635-1642`).
* `KnowledgeStore.submitAttestation` / `effectiveStanding` re-evaluate against the trusted context
  and write only what their own evaluation admits (`KnowledgeStore.java:4921, 4952`).
* The confirmation reader requires the occurrence to stand `ADMITTED` **now** and binds its act and
  pre-execution marker (`HypothesisConfirmation.java:380-453`).
* The served lifecycle acquires through the ordinary served route `service.observe(assignment)` —
  the existing probe issuer and the unconditional authorization gate
  (`HypothesisFormationServedLifecycle.java:213-231`, bounded by `MAX_CONFIRMATION_ROUNDS` `:116`
  and `MAX_ACQUISITION_ATTEMPTS` `:119`; its own contract `:34-38`).

### 5.4 The existing server-side authorization, stated exactly (not widened here)

* The kernel measures under a **fixed** principal: `witnessPrincipal = AuthorizationFilter.LOCAL_PRINCIPAL`
  (`CognitiveKernel.java:251`; the constant is `"local"`, `AuthorizationFilter.java:63`). There is
  no setter for it.
* `witnessPrincipals` is the registry of principals that may request a measurement
  (`CognitiveKernel.java:240-246`): **empty means no principal check is made**, and a deployment
  that has a registry must say so there.
* `OccurrenceStandingPolicy.evaluate` (`OccurrenceStandingPolicy.java:69-238`) then requires, in
  order: occurrence / case / workspace binding (`MISBOUND_*`); a non-blank principal
  (`MISSING_PRINCIPAL`) that is in the registry when one exists (`UNAUTHORIZED_PRINCIPAL`); a
  non-blank request id (`MISSING_REQUEST_ID`); the measured assignment to equal the observed
  assignment (`MISBOUND_ASSIGNMENT`); environment (`INAPPLICABLE_ENVIRONMENT`), epoch
  (`STALE_EPOCH`) and model-revision applicability (`MISBOUND_REVISION`); a channel that failed or
  could not decide produces **no evidence** (`WITNESS_FAILED`, `WITNESS_AMBIGUOUS`); and
  independence — the primary failure domain must be declared (`UNDECLARED_PRIMARY_DOMAIN`), the
  channel's domain must differ from it (`SHARED_FAILURE_DOMAIN`) and must not already be counted
  (`REPEATED_FAILURE_DOMAIN`). Only then does agreement give `ADMITTED`
  (`CONFIRMED_BY_INDEPENDENT_SOURCE`) and disagreement `REJECTED`
  (`CONTRADICTED_BY_INDEPENDENT_SOURCE`).

### 5.5 Prerequisites for any reuse — all of them are owner decisions, none taken here

1. An **owner decision amending CD-EA1-04** to name a production measurement authority. Today the
   register says the opposite, and this session did not touch it.
2. A **main-source artifact** for the channel. Moving `HfIndependentWitness` (or any equivalent)
   out of the test source set is precisely the "permanent production truth authority" CD-EA1-04
   declines, and would widen witness authority — **not performed**.
3. A **main-source deployment wiring** that calls `CognitiveService.occurrenceWitness(witness,
   primaryFailureDomainId, principals)` once, from server-side configuration fixed before the
   process starts and never from a request, header or stored flag (the seam's own contract,
   `CognitiveService.java:138-163`). The method is package-private today and has no main caller.
4. The channel must be given the **world's own truth table** keyed by canonical assignment key (its
   only constructor argument), and it must declare a failure domain **different from the primary
   channel's** (`primaryFailureDomainId`) or the policy answers `SHARED_FAILURE_DOMAIN` and nothing
   is admitted. A channel that shares the world's implementation can only CONFIRM — the limit the
   packaged bridge already states.
5. The registry in `witnessPrincipals` must contain `AuthorizationFilter.LOCAL_PRINCIPAL` (`"local"`),
   or be empty by an explicit deployment decision; otherwise every attestation is
   `UNAUTHORIZED_PRINCIPAL`.

**Conclusion.** The plumbing that would carry a witness through the packaged lifecycle exists in
main sources and needs no new authority; what does not exist is a production channel and a
production wiring, and both are the owner's decision under CD-EA1-04. Nothing in this session
invented, moved or widened witness authority.

---

## 6. What remains open

1. **Packaged confirmation acquisition** — unchanged and still open: a packaged deployment that
   needs a confirmation has no approved independent witness, so the acquired act never stands
   `ADMITTED` and the cycle promotes nothing (§5).
2. The packaged bridge's independent channel shares the world's implementation, so it can only
   CONFIRM.
3. The corrected readback is a **behaviour change for any external consumer** of the four list
   readers that read `episodeId()`/`workspaceId()` from them. Measured: none exists in this
   repository. A persisted record written before this change needs no migration — no column,
   writer or SQL changed; only the reader's positional mapping.
4. No commit, no push, no PR; no full `matrix-core` suite (OD-041 not assumed); no other module;
   no packaged application run; ShellCheck / trufflehog not run (no network, no tool).

---

## 7. Evidence — new, and separate from everything archived

`/commission/evidence/stage2-probe-readback/` — `MANIFEST.sha256` (**42 entries; the manifest file
itself is excluded from the hashing; all 42 verify OK**):

| what | where |
|---|---|
| RED, the retained defect (4/4 failing) | `red/console.txt`, `red/TEST-…ReadbackTest.xml` |
| RED, the sibling readers (4/8 failing) | `red-siblings/console.txt`, `red-siblings/TEST-…ReadbackTest.xml` |
| GREEN console and 23 JUnit XML files | `green/console.txt`, `junit-xml/` |
| retained suites' reruns | `reruns/` |

**Archived evidence was not written by this session and is unchanged:**
`/commission/evidence/stage2-confirmation-budget/`, `stage2-exact-verdict-support/`,
`stage2-packaged-bridge/`, `stage2-served-integration/`, `stage2-served-review/`,
`stage2-p3-durable-review/`, `stage2-validation-controls/`, `crj01-*`, `ea1-*`,
`TERMINAL-stage2-*.md`, `TERMINAL-hf-stage2.md`, and the repo records under
`docs-v2/engineering/evidence/`.
