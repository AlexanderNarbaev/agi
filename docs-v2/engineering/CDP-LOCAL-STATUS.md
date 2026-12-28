# MATRIX local implementation handoff

**Wave CDP-LOCAL · 2026-12-27 · IMPLEMENTATION ONLY · UNVERIFIED**

See the subsequent [verification wave](CDP-VERIFY-STATUS.md) for scoped measurements.
The owner deferred all trials, builds, CI and publication to a separate verification stage.
This record indexes code for that stage. No experiments, new efficacy results, promotions,
new authority, network execution, capability status changes or releases are recorded here.
The coordinator owns integration. The branch of record is [develop at befe5d51](https://github.com/AlexanderNarbaev/agi/tree/befe5d51e36aa7c8af92db777ddd9c10239e63d5).
The working source is an **uncommitted reconstruction** from local upstream
`1585e85daabd702bb33e1499bb6141002bcaeb2f` and the GitHub changes for merged PRs
[#103](https://github.com/AlexanderNarbaev/agi/pull/103), [#105](https://github.com/AlexanderNarbaev/agi/pull/105)
and [#107](https://github.com/AlexanderNarbaev/agi/pull/107). A direct Git read timed out.
Tree and mode equivalence remain to be established. [PR #108](https://github.com/AlexanderNarbaev/agi/pull/108)
was open at intake and is outside this base. Reconcile its timing control before integration.

## Reachability at intake

Paths below start at `matrix-core/src/main/java/io/matrix` unless qualified. SERVED describes
an existing caller in source. No runtime was invoked here. See [reachability](CRJ-01-REACHABILITY.md)
and [the scientific contract](CRJ-01-PROTOCOL.md) for their historical baselines.

| Link | Existing caller and boundary | New use |
|---|---|---|
| Text → attributed claim → answer | SERVED on Chain A. `knowledge/KnowledgeWorkbench.java` importDocument and ask, with current or historical source projection in `knowledge/ArtifactReportResource.java:518–540` | Offline comparison of supplied snapshots. A token, candidate or missing premise cannot by itself establish an entity. |
| Question → prerequisites → method | SERVED. `POST /v1/workbench/workspaces/{id}/reports` in `ArtifactReportResource.java:65,302,541–584` calls `cognitive/report/ReportJourneyPlanner.plan`. Forced methods are counterfactual controls. | Keep DEV control decisions separate from the default portfolio. |
| Consent → action → effect → episode | SERVED. The report resource uses the permissioned writer, `ArtifactObserver.observe` at lines 608 and 736 and `ReportJourneyTrace.appendAll` at 1260. | Scratch-only action fixtures preserve refusals, altered payloads and interleaved replay. |
| Episode → candidate → later task | `cognitive/report/ReportProcedureLearner.observationsFrom` and `ReportClaimLearner.observationsFrom` read retained episodes. The route reads applicable procedures and claims. Automatic organic promotion from any report is UNKNOWN. | TEST-ONLY. A procedure and a learned claim have distinct admission criteria. A repeated answer cannot establish transfer. |
| Proposal → authority → observation → hypothesis → revision | SERVED on the separate cognitive observe path in `cognitive/CognitiveKernel.java`, including optional occurrence measurement around line 1555. The learning runner is a separate caller. | Optional scratch study and read-only temporal review. The physical producer is absent. No change of epoch or family follows from these diagnostics. |
| Chain B history → fit → policy | Separate brain runtime and quarantine ledger. No report database sharing. | OFFLINE. No model installation, credential handling or dispatch. |
| Bridge → recipient → local judgement | Governed envelope and local adjudication remain separate. Live H3 activation is outside this wave. | OFFLINE. No message is sent. Optional hardware execution stays DORMANT. |

## Implementation and dependency order

The [roadmap](../governance/ROADMAP.md), [program](../governance/COGNITIVE-DEVELOPMENT-PROGRAM.md)
and [decision register](../governance/DECISION-REGISTER.md) remain authoritative. These are
local alternatives over existing contracts. None is a new DESIGN-58 capability.

| Task and writer | Changes and alternatives | Prerequisite and falsifier for the verification stage |
|---|---|---|
| COG-00 → COG-01, coordinator | Under `src/test/java/io/matrix/crj/runner`, `Crj01FreezeRecord` probes an isolated lamp. `Crj01EvaluationReview` reads a manifest and independent receipt in DEV or SINGLE_OWNER_AI_ASSISTED mode. It checks pins, isolation declarations, chronology, instrument, order, budgets, seed schedule and threshold. | OD-081 through OD-083. Reject a mutated manifest, role overlap, late publication, wrong observation binding or retuned threshold. Receipt consistency cannot prove actual isolation. |
| COG-01 → COG-03/04, coordinator and scoring reviewers | `Crj01ArmRunner` remains an in-process DEV debugger. Bind a source, its imported digest, claim and proposition in the matching workspace. Keep drafts in fresh directories under `matrix-core/build/crj01/dev`. Limit `Crj01DomainBRunner` to the DEV seed prefix. | Reused keys, wrong source, missing arm, duplicate pair, changed instrument, wrong prior or priming failure must remain visible. Keep historical comparisons separate. |
| COG-01 partition review, coordinator | `Crj01PartitionReview` takes evaluator-owned documents, imported snapshot, prior text, training, DEV and regression exclusions, pilot questions and UTF-8 byte spans. It returns issue codes. | Missing history, reused keys and documents, shared four-token sequences, invalid spans or wrong workspace IDs preclude admission. Semantic class labels, provenance of the historical inventories and independent authorship remain externally reviewed. |
| COG-04 observed alternatives, coordinator | `Crj01ArmRunner.run` accepts `Crj01ObservedLearning.Mode`. LEGACY_DEBUG retains synthetic support. PROCEDURE_ONLY and PROCEDURE_AND_CLAIMS use an ordered split of candidate questions, verified retained effects, separate validation, the existing learners, then reopen the cognitive store before evaluation. `Crj01StudyPlanner` checks the forced method alone on declared costs. | A failed prerequisite, refusal or absent version prevents the learned run. Retain the failed rows. These requests are synthetic and the workspace disposable. Never export the fitted state. |
| COG-01 paired reduction, learning writer | `Crj01PairedReview` checks the ordered A, B novel, B repeat and C observations. Keeps failed rows, computes separate rates, paired intervals and exact McNemar results on eligible data. Historical `Crj01Metrics` stays separate. | Withhold estimates on missing or unmatched observations. No comparative claim from the DEV runner. Opposition provenance and full resource accounting are unavailable in legacy rows. |
| COG-01 lamp, peer writer | `Crj01LampComparison` runs the authorized scratch study with GREEDY or EXPLORATORY order, full or short diagnostic bounds, distinct databases and one shared logical identity. It separates A acquisition, B retention and verification, C training, restoration and inference. | Unequal trajectories or stale scratch directories invalidate the comparison. A cache miss or unsettled model is inapplicable. No transfer denominator is manufactured from observed inputs. |
| COG-02, acquisition writer | `knowledge/HardReview*`, `knowledge/concept/definitions/HardReview*` and `knowledge/AdversarialProbe*` JUnit edits for P1, P2 and premise, conflict and ambiguity probes. | Verify branch-specific assertions against original fixtures and independent mutations before reclassifying R-EPIS-11. OD-079 changed-payload and OD-080 Article I corrections are inherited. No red reproduction was repeated here. |
| EPISTEMIC.13 → AD-II, acquisition writer | `knowledge/OfflineEvidenceComparison` reads one JSON input on stdin. Supply snapshot, question, level, minimumCoverage, citationBudget and acquisitionBudget. The request is optional. `OfflineCitationReview` compares reference, ranked, valid-premise-first and same-segment-first additions. `OfflineAcquisitionReview` crosses gain, coverage, support and challenge with imported or modal-pair scope. Reuse `AcquisitionEpisode` candidate derivation. | Compare per-claim retrieval and citation omissions, false additions, coverage and conflicts on DEV. Never turn a proposal into an offer, fact or grant. The inspected release cases are regression material. Q-AD-II-01 and -03 remain open. |
| Q-AD-II-01, coordinator | `knowledge/AcquisitionForecastReview` compares COMMITTED_PRIOR, DEVELOPMENT_FREQUENCY and ABSTAIN using recorded offers. Pass a single policy and corpus per comparison. | A separate fit partition, ordered proposal, authorization and execution are required. Reject overlapping request IDs and count excluded replays. No offer outcomes are generated. Fulfilment is distinct from truth. |
| AD-06 → optional acquisition, coordinator | `learning/env/LampEpisodeStudy` shares the runner loop. PLAN_ONLY and REQUIRE_ISSUED_AUTHORITY use a separate scratch context. Greedy and seeded exploration stay explicit. | Missing, stale or interrupted grants must leave no unauthorized probe. No global switch of `MicroWorldEpisodeRunner.run()`. Q-AD-II-02 remains open. |
| WMR-06, DWA-09, EA.1 and HF Stage 2, coordinator | `knowledge/standing/ModelRevisionLineage` exposes bounded continuous successor checking to the offline reviewer. `cognitive/hypothesis/TemporalEvidenceReview` reads the persisted joins with PASSIVE, RECHECK_CONTRAST or RECHECK_COVERAGE. Test fixture `crj/hf/HfRegimeInstrument` compares absence, startup, post-transition and at-probe timing. | Reject disconnected revisions, reserved contamination and missing joins. Disagreement over time motivates investigation. It cannot identify the failure mode. The fixture shares latent state, assumes synchronous reads and only models a primary readout fault. A synthetic variation separates otherwise identical trigger values. |
| C2A.4/.5 → EPISTEMIC.11, learning writer | `matrix-brain-runtime/src/main/java/io/matrix/brain/runtime/research` contains `LearningWindowExperiment`, `ArithmeticOutcome`, `LearningLabelExperiment` and `RepresentationComparison`. Compare tail, uniform and stratified windows, wide rejection, informative bits or XOR fold, proxy or checked arithmetic and text or pipeline control. | Frozen copy plus sibling quarantine ledger, held-out identities and representative admitted observations. Refuse malformed or overlapping records. Exclusion and fold changes can move the old P3 results. Recompute separately and retain the historical values. Arithmetic correctness has a restricted domain. |
| EPISTEMIC.15, coordinator | Render the existing absolute values in `designs/DESIGN-20-enriched-neurons.md` and the grep expression in `research/PUBLICATION-CANDIDATES.md` within their intended cells. Update navigation, the risk and question pointers and work log. | Remaining cross-wave rows need individual content decisions or historical errata. No automatic repair, historical rewrite or table census in this stage. |
| E3 → COG-05, peer writer | `matrix-api-gateway/.../api/bridge/PeerRecoveryStudy` separates digest-only, hypothetical retention and loss reporting. `contract/bridge/TaskEnvelopeInspection` and `cognitive/distributed/DispatchContinuityStudy` model abstention, bounded retry and local read-only fallback. | A digest cannot restore a payload. A signature cannot establish the proposition. Check revocation, stale grants, subject mismatch, duplicate delivery and independent local evidence before any dispatch design change. |
| COG-06, peer writer | `cognitive/algorithms/BackendComparison` consumes declared availability and paired whole-task records for CPU_REFERENCE, NATIVE, GPU and FPGA. Scope is unindexed membership and shortest path. | No backend activation. Refuse unmatched workloads, fallback labelled native, missing measures, quality loss or overlapping cost intervals. A CPU profile, independent outputs and provenance are external dependencies. E4 remains deferred. |

## Scientific limits and owner boundaries

* The legacy `ModelRevisionLineage.applicableTo` walks untrusted parent links using
  `List.add` as a membership test. On a disconnected cycle it may never terminate.
  It also compares the parent version without qualifying the origin model and tests only
  endpoint contexts. The optional `progress/OPTIONAL-lineage-level2.patch` delegates to the
  strict traversal after the main delta. It changes served standing, including ordering,
  requires explicit approval, and remains separate. A malformed store must stay offline.
* The two-domain plan remains **NOT FROZEN**. The existing lamp measures cost and retention.
  A new third corpus, isolated author, oracle, implementer and freezing reviewer, unexposed cases,
  evaluator-controlled gold, frozen validation rules, reviewed negatives, independently recomputed
  hashes and publication before first use are external prerequisites. Inspected cases cannot return
  to the hidden pool. Retain every refusal, null result, unsupported answer and resource overrun.
* OD-081 fixes the minimum difference at two additional cases against each of A and B.
  Compare no memory, novel exact replay, repeated replay separately and governed C. A budget
  declaration does not prove enforcement. A shared cost or an unobserved effect cannot support
  a cost claim. Neither sample size nor significance is inferred from fixture counts.
* The DEV harness's synthetic procedure support was selected using validation answers. Treat it
  as a historical instrument control. It cannot establish organic provenance or independent
  transfer. New-generation candidates must come from disjoint, attributable observations.
* Q-WMR-01/02 and Q-DWA-01/02 need independently designed, discriminating worlds and
  untouched reserved outcomes. Keep the original matched-history control. The timed witness
  has a separate synthetic environment binding for the served adapter. Its observations
  cannot resolve common-mode failure. HF validation and reserved areas stay disjoint.
* The measurement producer, revocation and same-occurrence binding, data retention after a peer
  crash, network authority, a global scope/extraction change and the live fold choice remain
  separate owner decisions. The existing remote subject binding in `TaskBridge` needs review
  before treating task identity as a statement about a proposition. No default is inferred.
* Older ROADMAP §4.16 and §4.17 rows must be read with OD-079…083 and later dated milestones.
  The remaining definition, ambiguity, paraphrase and calibration questions require evidence.
  Keep historical reports and locked instruments unchanged. No new release baseline. No revival
  of ROADMAP §§5, 7 or 8 by implication. CI and publishing, including C2A.7 credentials, are deferred.

## VALUE_CHECKPOINT and recovery

**ENGINEERING_MAINTENANCE · CONTINUE to verification only when separately authorized.**
All rows above share the same source-only resource budget. Writers had disjoint files and no
build or experiment budget. The coordinator reviewed caller contracts, the peer writer reviewed
learning admission, and the learning writer reviewed evaluation boundaries. Independent acceptance
is outstanding for all rows. Runtime, denominators, effect, token allocation by task and CPU time
are NOT_INSTRUMENTED. Host load, memory, swap and free disk are recorded in the local
`progress/load.log`. No JUnit XML, benchmark, packaging, security, formal, regression or CI evidence
was produced. No full suite has been authorized.

**Local recovery.** The isolated directory contains `base/`, `implementation/` and `progress/`.
Read `progress/ORIGIN.md`, `timeline.md` and the patch headers for the exact file inventory.
`upstream.patch` reconstructs the base from the older remote-tracking ref. It is separate from the
implementation delta. The primary checkout at `e5290575142b7436348e7f723997b7ec6f0d3098`
had local edits in `.dsh-project-memory/admission-shadow.jsonl` and `wal/SESSION_WAL.md`.
Preserve those files, the writer's freeze record, the CRJ-01-EA working directory, and the
owner files in PROJECT-STATE §9. No claim about ignored file counts. No change to any live database.

**Next task CDP-VERIFY.** Read this record, ROADMAP, PROJECT-STATE, DECISION-REGISTER,
OPEN-QUESTIONS and the protocol. Start in a clean, isolated Git checkout with
`git rev-parse --show-toplevel HEAD && git status --porcelain=v2 --branch`.
Establish the exact upstream tree and reconcile newer changes before applying the delta.
Do not run artifact-generating controls in an owner checkout. Serialize all heavy jobs,
retain fresh XML by module and invocation before another invocation can replace it,
and explicitly register missing, filtered, skipped and failed cases. Qualify each experiment
by the data and code hashes. A later verification release requires a separate decision.

### Exact planned commands for the separate verification stage

These are pending, with no exit status or test counts. Use a disposable checkout. Archive
`<module>/build/test-results/test/*.xml` after each command, including an unsuccessful one.
The HF route manipulates process properties. Run it in isolation. Keep fresh data out of the
owner's databases, research logs and retained evidence directories.

```sh
./gradlew --max-workers=1 :matrix-core:test --tests 'io.matrix.crj.runner.Crj01*ReviewTest' --tests 'io.matrix.crj.runner.Crj01ObservedLearningTest' --tests 'io.matrix.crj.runner.Crj01ArmRunnerTest' --tests 'io.matrix.crj.runner.Crj01ProvenanceTest' --tests 'io.matrix.crj.runner.Crj01FreezeRecord*Test' --tests 'io.matrix.crj.evidence.SourceSpanOracleTest'
./gradlew --max-workers=1 :matrix-core:test --tests 'io.matrix.learning.env.LampEpisodeStudyTest' --tests 'io.matrix.crj.runner.Crj01LampComparisonTest' --tests 'io.matrix.crj.runner.Crj01DomainBRunnerTest' --tests 'io.matrix.crj.hf.HfRegimeInstrumentTest' --tests 'io.matrix.knowledge.standing.ContinuousRevisionLineageTest' --tests 'io.matrix.cognitive.hypothesis.TemporalEvidenceReviewTest'
./gradlew --max-workers=1 :matrix-core:test --tests 'io.matrix.cognitive.HypothesisFormationServedCycleTest'
./gradlew --max-workers=1 :matrix-core:test --tests 'io.matrix.knowledge.OfflineEvidenceComparisonTest' --tests 'io.matrix.knowledge.AcquisitionForecastReviewTest' --tests 'io.matrix.knowledge.HardReview*' --tests 'io.matrix.knowledge.concept.definitions.HardReview*' --tests 'io.matrix.knowledge.epistemic.HardReview*' --tests 'io.matrix.knowledge.epistemic.AdversarialProbe*'
./gradlew --max-workers=1 :matrix-brain-runtime:test --tests 'io.matrix.brain.runtime.research.LearningWindowExperimentTest'
./gradlew --max-workers=1 :matrix-core:test --tests 'io.matrix.cognitive.algorithms.BackendComparisonTest' --tests 'io.matrix.cognitive.distributed.DispatchContinuityStudyTest' --tests 'io.matrix.contract.bridge.TaskEnvelopeInspectionTest'
./gradlew --max-workers=1 :matrix-api-gateway:test --tests 'io.matrix.api.bridge.PeerRecoveryStudyTest'
```

Separate follow-up includes the previous P3 and report regressions, Article I negative
control, idempotency, provenance, isolation, document integrity, packaging and applicable
formal, security and CI checks. Do not update old measurements to match new outputs.
Run resource-sensitive, full or publication work only within its own approved stage.

**Public Research Impact Check (OD-048).** No new publishable result or supporting evidence.
No capability claim is promoted. The DEV controls could become a reproducible instrument after
verification. Isolated review of the hidden corpus, oracle and independent failure model remains
a concrete opportunity. No outreach or publication occurred.
