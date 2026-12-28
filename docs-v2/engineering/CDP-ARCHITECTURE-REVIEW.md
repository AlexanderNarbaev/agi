# MATRIX architecture review · 28 December 2026

**What can the system do today?** In the packaged local workbench a user can give
a source, ask a question, authorize a report, inspect the resulting artifact
and repeat the request after restart. On a small development set, some later
questions use a procedure learned from earlier episodes. The experiments do
not establish a general improvement over the reference method. The authority
to certify independent observations in the field remains open.

This review covers the [develop proposal](https://github.com/AlexanderNarbaev/agi/pull/112)
based on `befe5d51`. The [program](../governance/COGNITIVE-DEVELOPMENT-PROGRAM.md)
sections 1–5 and [roadmap](../governance/ROADMAP.md) lines 10–36 supply the acceptance
criteria. The [decision register](../governance/DECISION-REGISTER.md) and
[open questions](../governance/OPEN-QUESTIONS.md) retain authority. Source
anchors below use the proposed tree. No new capability level, release, network
authorization or evaluation freeze follows from this review.

The [full regression](CDP-NATIVE-STATUS.md#full-core-and-native-verification)
covers local operation. A [workspace transfer](#what-crosses-a-workspace-boundary)
keeps an imported observation usable under the recipient's identifiers. [Server startup](CDP-NATIVE-STATUS.md#model-cache-at-startup)
can use a cached model. Permission to fetch a missing model does not authorize
training. If exercise preparation fails, the [native Workbench](CDP-NATIVE-STATUS.md#native-workbench-dashboard)
keeps the source available and suspends practice until a successful retry.

**Open evidence gap.** A [cycle without an initial premise](#where-a-proof-starts)
can supply a report and its own answer keys. A learner can improve against
those keys while the answer itself remains unsupported.

## Three horizons

| Horizon | What has been achieved | Work in progress | Decision or test still needed |
|---|---|---|---|
| H1 · coherent local behavior | Packaged report journey with consent, bounded write, independent readback, persisted trace and restart replay. Separate served observation and revision path. | Connecting a verified effect to later evidence and the ordinary solver. | Check implicit dependencies and additional callers beyond the explicit proofs and learned report evidence tested here. |
| H2 · development of competence | Learned procedure selected for a different question. Exact-key replay and forced-method controls are executable. | Source-bound scoring, two-domain preparation, separation of training and evaluation, and revision of a changing world. | Independent freeze and a blind gain on novel tasks against both reference and replay at a declared budget. No comparative win has been established. |
| H3 · distributed cognition | Signed candidate exchange, local adjudication and bounded task handling. Release and cancellation have regression tests. | Evidence binding across nodes, recovery, revocation and controlled backend comparisons. | Named network authority, isolated peers, authenticated transport and evidence that a specific workload benefits end to end. |

## From the first prototype to the current tests

The [original vision](../vision/BRAIN-LIKE-SYSTEM.md) gives interpretation,
deliberation and action separate jobs. The useful test is what happens on
the **next** attempt. A system can remember the last answer, repeat a
procedure, or improve at a skill. Those outcomes need different controls.

| Starting point in Git | What survived | What remains to be demonstrated |
|---|---|---|
| Truth table and decision tree, `2289baf9`, then genetic operators, `5979a25b` | The [Boolean unit](../levels/L1-BirUnit-Legacy.md) supports several executable representations. [MPDT evolution](../algorithms/MPDT-GA.md) remains in `evolution/MpdtGaProducer.java`. | An executable form can reproduce stored labels. Transfer requires predictions on different inputs. |
| A simulated agent in GridWorld, `ac9f46be` | A bounded report now has a real effect that another reader can check after a restart. A revision can invalidate its use. | Feed a verified failure into a later choice. Hold the task fixed, remove the feedback in the comparison arm and test whether the next choice improves. |
| Layered designs, `ad430198`, reorganized in `111768a2` | The [mediator](../levels/L4-Mediator.md) and [local memory rules](../levels/L6-Memory.md) describe who may share information. The bridge can return a bounded proposal for local adjudication. | Show that a remote peer cannot obtain a local-only fact or restore revoked evidence through replay after a restart. |
| Practice with decreasing assistance | [Machine development](../specifications/SPEC-000-developmental-loop.md) has scenario selection, feedback, competence estimates, hints and maturity criteria. The [learning program](../levels/L15-LearningProgram.md) also describes education for people. | Show unassisted transfer in the ordinary application. The program for people and the machine's curriculum have different participants and measures. |

A numbering change can look like missing work. At `ad430198`, the file named L22.md
carried heading L21 and the file named L23.md carried heading L22. The subjects
survive as [academic partnerships](../levels/L22.md) and
[corporate engagement](../levels/L23.md). Their presence documents plans.
It supplies no evidence of actual partnerships.

### When a teaching step loses support

The [native workbench](CDP-NATIVE-STATUS.md#native-package-loading)
can load either curated package. Reading a package gives access to its
history. A lesson has a different duty. It puts a statement in front of a
learner and asks the learner to practise it.

**OD-089.** Suppose the lesson says a lighthouse emits a violet signal
and stands on a basalt cliff. If the first statement loses its only
premise, the original paragraph survives in the archive. The active plan
can still teach the location, cite the source for that claim and warn
that other material needs review. With no established claim left, a known
concept gets an empty plan with a reason. An unknown concept still returns
404. A second complete proof keeps a supported conclusion available.

[TeachingComposer](../../matrix-core/src/main/java/io/matrix/knowledge/TeachingComposer.java)
uses the current graph for this decision. The original evaluator can use
newly generated questions that match the surviving claims. A saved lesson
and its old key cannot authorize each other. The rebuilt evaluator's
authored questions refer to an entire concept. It suspends that comparison
when the question cannot be tied to the remaining proof.

### What counts as measured gain

**OD-090.** The experiment needs at least one measurement before the lesson
and one after it. Without that pair, the returned result reports insufficient
data and `gainMeasured=false`. The service leaves the expectation unmet and
withholds credit for the highest capability stage. A missing measurement
does not mean the learner answered incorrectly. The phase counts and
forecasts remain available. The interface shows a dash for an unmeasured
accuracy.

Among the 19 concepts in the two bundled workspaces, 13 had no probe, four
had only partial measurements and two had both phases. The Calvin-Benson
cycle had one post-lesson probe and no pre-lesson probe. That was enough
to meet the old default gain threshold of 0.2. The new comparison retains
the observation without claiming improvement. The two complete comparisons
still use the declared gain threshold. The [controls](CDP-NATIVE-STATUS.md#lessons-and-measurements)
measure a synthetic learner on development material. They cannot establish
human learning, lasting retention or general transfer.

### What a later attempt measures

A learner answered two questions correctly, then missed the next question
on the same concept in a later session. At `78351cff` the retention score
was 1.0. The evaluator counted both initial successes and omitted the
latest attempt. Answering a question about a different concept also
turned those initial successes into evidence of retention.

**OD-091.** For each concept, identify its first session with an eligible
attempt. Score only attempts on that concept in subsequent sessions.
A different item on the same concept may supply evidence. A retired item,
a different concept or another answer in the initial session cannot.
Without a later attempt the reader sees insufficient data. A measured
wrong answer has a score of zero. The competence thresholds are unchanged.

The evaluator uses the recording order of rows in the existing local
SQLite table. It never compares session names or reads the clock to
decide whether an attempt is later. Attempts with a missing or blank
session identifier cannot establish a delay. The public outcome history
keeps its original sort order. The result measures separation by session.
It cannot establish a particular elapsed interval or solve a new task
on behalf of the learner.

The [replay and comparison](CDP-NATIVE-STATUS.md#retention-after-a-session-change)
distinguish the current state from earlier historical verdicts. A previously
recorded claim of competence remains inspectable. A new attempt can produce
a regression with an explicit cause.

### Comparing retention across concepts

**OD-092.** The earlier summary kept overwriting its result while visiting
concepts in name order. On photosynthesis, that left two and three later
attempts on screen out of 38 and 41. The full outcomes were still present.

Each policy now reports the stage, score and count of later attempts for
every concept. Coverage counts concepts with at least one such attempt.
The aggregate count sums all later attempts. The legacy stage describes
the group only when all stages agree. A mixed group returns `UNKNOWN`.

The experiment pairs concepts by identifier. It gives each concept measured
under both policies one vote in each arithmetic mean, using the displayed
three-decimal scores. A measured zero counts. A concept measured on one
side remains visible but cannot affect either mean. With no intersection
the two means are absent and the response explains why.

In the [native replay](CDP-NATIVE-STATUS.md#shared-concepts-in-the-retention-experiment)
a higher attempt count coexisted with a lower average. This is a comparison
of two schedules for one scripted learner. It cannot establish which
schedule helps a person learn, or which transfers to unseen topics.

### Can practice look like progress?

In [this executable control](../../matrix-core/src/test/java/io/matrix/devloop/DevLoopTest.java)
a four-bit table rehearses odd parity. It reproduces all ten examples.
The hints decrease and the curriculum selects the next exercise. On the
six remaining inputs the table is correct three times, exactly as often
as a constant false answer. The test applies a local criterion requiring
a gain, records a counterexample, raises the support level and keeps the
learner at MA-0. The test connects these components explicitly. A search
of Java production sources at `7d679929` found no direct reference to
`io.matrix.devloop` outside that package. There is also a separate class
called `neuron.CurriculumEngine`.

The same distinction matters for [teacher conversion](../specifications/SPEC-001-weight-conversion.md).
In [EXP-009B](../research/reports/EXP-009-report.md) the earlier 99.90%
measured repeated inputs. Across five DEV splits the table matched the
teacher **1,528 times in 3,000 held-out trials**. It never predicted true.
The new [ledger contract](../research/DISTILLATION-LEDGER.md) separates
coordinates, withholds scores when evidence is missing and keeps older
measurements readable. Fixing the measurement left the result unchanged.

A useful next trial gives the learner a worked example, withdraws the hint,
then changes one precondition. Record correct independent answers, supported
refusals, mistakes, hints and cost separately. Compare with the same budget
against reference inference and exact replay. Repeating a task with the
same key tests recovery. It cannot settle this question.

## What runs where

**Chain A** lives under `matrix-core/src/main/java/io/matrix/`. The route
`POST /v1/workbench/workspaces/{id}/reports` enters
`knowledge/ArtifactReportResource.java:68`. It joins the report planner,
the permissioned action, the independent observer and the journey trace.
The separate `cognitive/CognitiveKernel.java:73` owns observation and revision.
A working report route alone cannot demonstrate default delegation to the
kernel or reuse in inference.

**Chain B** keeps learning history, quarantine and policy experiments in
`matrix-brain-runtime`. `brain/runtime/research/LearningWindowExperiment.java:41`
is an offline comparison. It does not install a policy. Each chain owns its
database. The gateway in `matrix-api-gateway` is the explicit exchange boundary.
Sharing a store would invalidate that isolation. See the [caller analysis](CRJ-01-REACHABILITY.md)
and the [initial map](CDP-LOCAL-STATUS.md).

### Which requests reach the cognitive kernel?

We traced four paths in Chain A and checked their effects on the native
service. [The caller probe](evidence/cdp-native/observation-replay.json)
read `GET /v1/cognitive/summary` in a fresh database after each request.
It counted claims, evidence, predictions, errors, procedures and tasks in
the kernel workspace. A workbench document and report were stored in a
separate workspace in that same local database.

| Request | Path under `matrix-core/src/main/java/io/matrix/` | Observation |
|---|---|---|
| POST `/api/v1/agent/infer` with sensor bits 6 | `api/MatrixResource.java:263` calls `agent/AgentBrainService.java:479`, which invokes `decide` | No counter changed. |
| POST `/v1/chat/completions` with `Hello` | `api/OpenAIChatResource.java:264` invokes `reasoning/BrainLoopService.tick` when available. The trace supplies a response header at line 454. The streaming branch returns at line 230. | The ordinary reply came from `pure-bir` and included a trace. The stream came from `brain-decision` without that trace. Neither changed the six counters. |
| Workbench import and authorized report | `knowledge/ArtifactReportResource.java:556` asks the planner for a method and executes it at line 593. It consults the cognitive store for the journey. | The answered report matched its file digest. All six counters were still zero. |
| POST `/v1/cognitive/observe` with `power=1,switch=0` | `cognitive/CognitiveResource.java:80` calls `CognitiveService.observe`. For a new cycle `cognitive/CognitiveService.java:702` calls `kernel().process`. | One claim, one evidence record, two predictions and one task appeared. Replaying the same key across a restart preserved them. |

These counters cover one workspace and six record kinds. They cannot rule
out other state changes. The positive observation control shows that the
probe can detect a new episode here. A chat trace alone cannot establish
kernel delegation, learning from the report or transfer of a learned procedure.

## Seven outcome contracts

Paths in the first six rows start in Chain A unless qualified. The last
column names a concrete way a stronger assertion could fail.

| Program contract | Implementation and observation | Open test |
|---|---|---|
| Perception and concept formation | `knowledge/KnowledgeWorkbench.java:38` imports attributed candidates. Premise and conflict probes check outcomes. [Definitions](#how-definitions-travel) retain their source after transfer. | Two sources use identical text for different referents. Require the correct source and span even when the answer string matches. |
| Epistemic and hierarchical memory | Current and historical views coexist. After document replacement, the current report abstains pending separate revalidation and the earlier view retains its answer. `knowledge/standing/ModelRevisionLineage.java:90` now walks the bounded ancestry. A matching endpoint cannot excuse a foreign model, environment or epoch in the middle. | Check indirect dependencies outside [explicit derivations](#when-a-premise-disappears) and under procedure rollback. |
| World models and causal inference | Authorized probes, discrepancy retention, versioned revisions and epoch changes work in named synthetic worlds. The revised temporal experiment below separates three measurement modes. | Match the histories of a wrong prior and a faulty channel. Establish independent, revocable, occurrence-bound measurement before choosing between them. |
| Metacognition and method selection | `cognitive/report/ReportJourneyPlanner.java:40` and `cognitive/KernelSelector.java:22` select methods with explicit prerequisites. The reference remains available when learned support is absent. | Hold cost history fixed. Separate binding limits and refusals from the [advisory cost forecast](#when-no-estimate-fits) on each branch. |
| Learning and consolidation | `cognitive/report/ReportProcedureLearner.java:60` and `ReportClaimLearner.java:62` produce versioned candidates. Observed procedure support survived restart. The combined path refused a missing validation citation. | Evaluate previously unseen inputs and rollback without test leakage. Dependent C rows after the refusal are unexecuted. |
| Authorized action and observation | `actions/ArtifactActionService.java:49` and `cognitive/report/ArtifactObserver.java:31` separate consent, effect and observation. Replay and changed payload are distinguished. [COG-02](CDP-NATIVE-STATUS.md) rejects mismatched readback with 503 and excludes incomplete traces from learning. | Check external effects with an observer independent of the acting process. Local readback cannot certify a remote effect. |
| Federation and heterogeneous computation | Gateway `api/bridge/TaskBridge.java:54` checks the signed matching delivery before releasing stored answers. Conditional claims protect cancellation. `PeerRecoveryStudy.java:21` and core `cognitive/algorithms/BackendComparison.java:14` compare offline alternatives. | Test revocation during an in-flight operation, stale completion after cancellation, and two writers. A signed response alone cannot prove an external effect. |

## Measurements and limits

* **Action and retention.** All 20 checks of the packaged demonstration
  passed on `51d4f5b0` and `29684c9f`. Aborting the late history write returned the file
  with a warning. Both learner inputs were empty in the corresponding
  regression tests. The [evidence](evidence/cdp-native/journey.json) records
  the HTTP outcome, the phases that survived and both binary hashes.
* **Development transfer.** The [retained run](CDP-VERIFY-STATUS.md) includes
  five validation, five novel and two unsupported cases. The reference met
  12/12, exact replay on fresh keys 0/12, primed repeat 12/12, forced learned
  procedure 10/12 and ordinary selection 12/12. Ordinary selection used the
  procedure ten times and fell back twice. On the five novel cases reference
  and procedure both met 5/5. The legacy oracle can resolve some IDs by text.
  Treat this as evidence of routing and reuse only.
* **Source changes.** On `29684c9f` a repeated statement after replacement
  received an [explicit abstention](evidence/cdp-native/revision.json).
  Automatic duplicate handling no longer overwrites the selected predecessor
  in this case. The active procedure survived reopening both stores, but a
  request forcing its use on the new view returned 422. This demonstrates
  inapplicability. The [follow-up](#when-a-premise-disappears) tests explicit proof chains.
  Releasing a direct hold still needs separate review.
* **Cost estimates.** [OD-085](#when-no-estimate-fits) keeps an over-budget
  forecast advisory. The solver and report path identify the actual launch
  separately from the estimate. They retain preconditions and permissions.
* **World change.** [Control 2](CDP-LEVEL2-STATUS.md) remains **FAIL**
  after seven probes. The final P2 is the only discriminating reading after
  the switch. The startup instrument rejects it. An eighth, authorized
  reading in a separate experiment lets a contemporaneous synthetic
  witness establish a change at P2. The [follow-up](#what-can-establish-a-change)
  also checks a discrepancy that directs the investigation to another point.
* **Infrastructure.** PostgreSQL backs the reactive readiness check, audit,
  event and guardrail repositories. Redis is a separate cache. The tests
  exercise loss and restoration of the database. Local Kafka replay and
  serialized offset assignment do not prove remote delivery. A five-second
  metadata wait can reject a slow publication. See [verification details](CDP-LEVEL2-STATUS.md).
* **Evaluation modes.** In `matrix-core/src/test/java/io/matrix/crj/runner/`,
  `Crj01ObservedLearning.java:25` distinguishes `LEGACY_DEBUG`,
  `PROCEDURE_ONLY` and `PROCEDURE_AND_CLAIMS`. The first uses synthetic
  support. `Crj01EvaluationReview.java:26` separates DEV from the assisted
  single-owner review. Neither is an independent sealed oracle. CPU reference,
  native, GPU and FPGA are explicit backend options. Building an executable
  does not measure a cognitive speedup.

### What can establish a change?

On 28 December the owner defined the evidence needed to infer a new epoch
in the hypothesis formation experiment. At one assignment the kernel must
have an earlier observation, a different value and a repeat of that value.
Every act must have its own applicable admission. The experiment charges
each probe even when evidence is missing. This rule concerns inferred
change. The separate policy for trusted announcements is unchanged.

In the EXCLUDED arm P5 prompted an investigation at P3. All three modes
produced the same primary observations. Before the fix all advanced to e2
and recorded P5 as the boundary. The [measurements and XML digests](evidence/cdp-level2/control-followups.json)
include the failing regression, the follow-up rows and the native checks.

| Independent readings at P3 | Epoch after reopening | Cost through the decision |
|---|---|---|
| Three admissions | e2 from the first changed P3 | Six probes, two for the investigation |
| One admission, two rejections | e1, insufficient evidence | Six probes, two for the investigation |
| Channel absent | e1, insufficient evidence | Six probes, two for the investigation |

Withholding any single admission also kept e1. In the longer stale-channel
arm three investigation probes exhausted the allowance. The ledger recorded
exhaustion once. A separate validation attempt lacked P7 and wrote no
successor. Synthetic channels leave independence in the field unproved.

**Control 3.** The historical P3 fault elicited no verdict and remains
`NOT_EXECUTED`. The follow-up fault at P2 produced a rejected reading.
The chain committed predictions, validated at P6 and P7, and activated two
candidates on probe seven. The test reconstructed v3 using the cold-start
reader. Both candidates agreed with the later correction at probe eight.
Inverting that correction would refute both. This checks one constructed
case and the reader used by the test.

**Control 10.** Original exact replay passed. Its supplemental keyless
row has the label `NOT_EXECUTED` but measured ten probes against eight
planned. Each unnamed request starts a new episode. With a serial test
issuer limited to eight durable grants, replay of five keyed requests
left five observations. Changing a keyed payload returned 409. Five
fresh keyless calls returned 200, 200, 200, 409 and 409 across restarts.
The [overlap experiment](CDP-LEVEL2-STATUS.md#the-eighth-grant-in-control-10)
found nine observations when two kernels shared that database. The test
issuer now reserves the slot before issuing the authority. The same schedule
produced eight observations. An interruption after the eighth binding left
seven observations and no free slot. Only the synthetic issuer enforces this
limit. Production policy and the original measurements are unchanged.

**Reproduction.** Set `CRJ01_HF_CHAIN_A_EVIDENCE_PATH` and
`CRJ01_HF_STAGE2_CONTROLS_ROWS_PATH` to a fresh absolute directory. Run

```sh
./gradlew --max-workers=1 :matrix-core:test --rerun \
  --tests 'io.matrix.cognitive.HypothesisFormation*Test' \
  --tests 'io.matrix.cognitive.DynamicWorldAdaptationServedTest' \
  --tests 'io.matrix.cognitive.WorldModelRevisionServedTest' \
  --tests 'io.matrix.crj.hf.*'
```

JUnit recorded 151 passes and one opt-in negative control skipped.
The original control verdicts stand independently of JUnit success.
The rebuilt Quarkus executable passed 10 smoke cases and 12 database
checks including outage and recovery. The standalone CLI passed 25
binary checks. JVM configuration checks passed 79 and two respectively.
The Quarkus service needs Redis even to start with `--help` in this setup.
The first standalone invocation without services failed. Running with
disposable Redis and PostgreSQL succeeded. Earlier full-suite counts
remain attached to their original snapshot.

### Which path supplied the chat reply?

An exhaustive check of the old four-bit topic router with four example texts
returned `chat` 64 times. Its bit table was read as a packed Boolean output.
Twelve of the sixteen inputs even disagreed with the intended two-bit code.
No independent evidence connected such a code to a topic. The owner chose
to expose the execution path separately. `X-Matrix-Topic` and the
`topic-router` registry endpoint now return `unknown`. The Java compatibility
method returns −1. Chat does not evaluate either withheld classifier.

`X-Matrix-Response-Source` names the producer of the final reply. A QA
hit can be short enough to require a fallback. A loaded chain can produce
no candidate. Only the branch that supplied the retained answer gets credit.

| Header | Observation |
|---|---|
| `qa-corpus` | Answer retrieved from the local QA index |
| `pure-bir` | Template selected by the Boolean generator |
| `boolean-chain` | Imported chain supplied the template selection |
| `text-generator` | Character generation replaced a short candidate |
| `brain-decision` | Brain action selected a template, including ordinary streamed replies |
| `empty-input`, `ethical-refusal` | Direct response before generation |
| `generation-error` | Generation failed before a response could start |

Previously an injected failure produced an approved assistant record. Four
identical stream requests with no executor produced four different fallback
codes. Both paths now return HTTP 503 and JSON error code
`generation_unavailable` before any stream opens. The incoming message
remains in the log. The failed request creates no assistant example and
adds no turn to conversation memory. A failure after SSE transmission starts
cannot change the HTTP status already sent.

An eleventh identical reply formerly triggered a random model reset even
across conversations. The response now retains its content and adds
`X-Matrix-Warning: repeated-response` after ten consecutive repeats in the
same conversation. A different reply starts a new count. The warning uses
the last generated reply for each of up to 128 recently served conversations
in this process. Eviction and restart clear that history. The warning has
no authority to change weights, routing or eligibility for training.

[Regression evidence](evidence/cdp-native/response-source.json) distinguishes
the injected JVM faults from the real HTTP checks on a native server.
The header describes how a reply was produced. It cannot establish that
the reply is true, useful, or learned.

### Can a bit label a conversation?

The bundled [historical table](../../matrix-core/src/main/resources/distilled-models/sentiment-classifier.json)
has 65,536 entries. For every index the output equals the parity of its
set bits. In the previous JVM application, changing a single bit changed
the label for the same text from negative to positive. The native application
failed to read the classpath definition and retained another placeholder.
Neither route had independent evidence that its label described the text.

The owner chose to withhold sentiment pending an independent assessment.
The chat header `X-Matrix-Sentiment` now reports `unknown`. The registry
returns `unknown` and `independent_validation_required` for the old classifier
name. The integer convenience method returns −1. Direct bit evaluation and
dynamic registration under that name are refused. The actual producer is reported separately.

For a demonstration, explicitly evaluate `parity-demo` at
`POST /v1/models-registry/parity-demo/eval` with `{"bits":7}`. Its value is 1
because the low 16 bits contain three ones. The response identifies the
demonstration. No demonstration runs on an ordinary chat request.

[Evidence and source digests](evidence/cdp-native/sentiment.json) preserve the
original table hash and the failing controls. The corrected JVM tests compare
the demonstration to every archived cell and exercise both ordinary and
streaming responses. The native HTTP test checks a completion, a withheld
prediction and the explicit demonstration. The archive was left intact.
Agreement with a parity table supplies no estimate of sentiment accuracy.

### Which tensor did the projection come from?

At `fcb4626d` the loader returned `F32` as both the name and the type of
`block.b`. Independent projections with that type overwrote each other.
The aggregate counter could exceed the number of neurons one could
recover from the map. Four controls failed before the fix.

A new import keeps the decoded JSON key, its spelling and case, and the
dtype separately. The importer checks all shard headers of a model before
building projections. A repeated name aborts the import. The resource returns
HTTP 422 and `duplicate_tensor_name`. The training command returns 2 before
the next training stage. A different model may reuse the same tensor name.
The compatibility check reads old zero-padded headers with their original
payload offsets. No historical weights, scores or reports were rewritten.

Six checks in [WeightIdentityTest](../../matrix-core/src/test/java/io/matrix/imports/WeightIdentityTest.java)
and one in [TrainOnAllDuplicateTest](../../matrix-core/src/test/java/io/matrix/cli/TrainOnAllDuplicateTest.java)
passed. They include an escaped alias in one header, a duplicate across
shards, distinct same-type tensors and reuse across models. These tests
exercise the resource and command in process with local inputs. No model
download, network invocation or change to the evaluation split is involved.

### What did each episode contribute?

We kept the same two successful report journeys in seven isolated copies
of one logical H2 workspace. The first observation cited both relevant
documents. The second cited one of those documents. Withholding an episode
from the learner leaves it in the archive. Five other cases check agreement
before promotion. The five novel cases enter only after both stores reopen.
All arms use the same questions and keys. Only primed replay has an earlier
report under the evaluation key.

| Admitted observations or control | Promotion | Route on H2-A08 through H2-A12 | Grounded |
|---|---|---|---|
| Neither | No proposal | Reference | 5/5 |
| H2-A01 | Accepted | Learned procedure | 5/5 |
| H2-A02 | Rejected on H2-A03 | Reference | 5/5 |
| Both | Accepted | Same procedure as H2-A01 | 5/5 |
| Forced reference | None | Reference | 5/5 |
| Forced replay, fresh key | None | Refused | 0/5 |
| Forced replay, primed key | None | Exact replay | 5/5 |

The prediction that either single observation would be insufficient failed.
The first already provided the entire source set. Withholding it changed
the selected method. The fallback recovered the same five grounded outcomes.
This comparison isolates admission to the learner. It does not remove memory
from the system. There is no observed gain over the reference in this sample.

**Why the method varied across runs.** Before the correction, one Gradle run
selected the procedure once in five requests with both episodes admitted.
Two local runs selected it five times each. A controlled reproduction then
changed the duration of one successful call. The selector had substituted
a whole-journey measurement pooled by method ID for the cost of the
version's restricted reading.

On 28 December the owner pinned the selection cost to the procedure version.
The workbench reads the stored median for that workspace, ID and version.
A legacy procedure without a calibration keeps its declared estimate.
Ordinary calls still record timings and outcomes. The reference and replay
retain their existing cost rules. A separate validation can calibrate a
successor after retirement. A quarantined validation case blocks promotion.
Reopening the store preserves both measurements and the old retirement.
This does not authorize lifting a source review hold.

[Case results, source digests and the earlier variation](evidence/cdp-native/admission.json)
cover public development data. A direct run and two Gradle runs agreed on
all 35 routing and outcome records per run after excluding timings. The
first Gradle run passed 319 tests across 50 classes. After adding the
successor calibration test the focused rerun passed 43 across seven classes.
The suites overlap. The regression uses matched outcomes and
different durations to check the selection against the same calibration.
A new calibration or a change in eligibility can still change the decision.
The experiment supplies no speed claim and no evidence on unseen domains.

Run `./gradlew :matrix-core:test --rerun` with separate `--tests` filters for
`io.matrix.knowledge.CRJ01H2ServedTransferTest`,
`io.matrix.cognitive.report.ReportProcedureCostBasisTest` and
`io.matrix.cognitive.report.ReportProcedureMeasuredCostTest`.
The new H2 draft is written to
`matrix-core/build/crj01/dev/run-*/CRJ-01-H2-ADMISSION.json`.
Verify retained records with `python3 -B scripts/check_cdp_evidence.py`.

### First request after restart

The [isolated H2 comparison](CDP-EVALUATION-STATUS.md#first-request-after-restart)
gave each method a fresh database for each question. The ordinary planner
chose the learned procedure for all five new questions after restart. With
the same episodes retained but withheld from learning, it chose the reference
on all five. Both paths met all five checks. On two further questions outside
the validated sources the planner used the reference. Forcing the procedure
there produced two explicit refusals.

**A correct citation can coexist with a poor answer.** On H2-A08 the ordinary
route cited one claim about cooling lava. The answer had twelve paragraphs,
including one about the distance between two measurement sites. Across the
six reports that asserted an answer, 68 of 83 paragraphs had no verbatim
match among the claims cited in their own report. The seventh report rejected
a refuted premise. The span check asks whether the required evidence was
present. It cannot establish the relevance or provenance of every sentence.

The retriever selects claims for citation and renders concept descriptions
separately. The next review should trace each displayed assertion to its
current evidence, including when the source has never been corrected.
Preserve the original DEV readings when comparing changes in rendering.

**Can a reader follow the citation?** The [location audit](CDP-EVALUATION-STATUS.md#can-the-reader-locate-a-cited-sentence)
found the literal text of all 59 claims. Stored ranges for 22 of them extended
past the source. Four of those claims appeared in the measured reports.
Exact wording, a usable location and relevance to the question require
separate checks. The audit leaves the original comparison intact.

### What remains valid after a premise is corrected?

One source states that a glacier is retreating. In a synthetic workspace
two explicit rules lead from that observation to a claim about a lighthouse
signal. These deliberately unrelated sentences make it easy to tell which
statement was retrieved. They do not model a real physical relationship.

Correcting the observation without replacing the file left the signal
in the answer. A preceding reasoning check could also change the status
of the rules and hide the dependency. The
[current view](../../matrix-core/src/main/java/io/matrix/knowledge/SourceRevisionView.java)
now follows recorded dependencies even when a previous check rejected
a rule. Only valid rules can establish a surviving proof. A second complete
proof keeps the signal available. Reasoning over a narrowed graph cannot
overwrite the original premises. This applies to a reader restricted to
selected documents even when the workspace has no revision log.

### When can a procedure cite another document?

Suppose the procedure reads document B. The owner allows a learned
statement from A when it belongs to the same concept and its validation
included A and an actual citation in B. The
[serving check](../../matrix-core/src/main/java/io/matrix/cognitive/report/LearnedClaims.java)
matches the workspace, claim, concept, statement and original source.
Superseded or refuted statements and those awaiting revalidation stay
out of the evidence. Historical promotions stay in the store.

The report lists both documents. The procedure names the extra claim,
its source and the shared validation sources in the file and in the HTTP
limitations. These sources are determined from the initial retrieval.
Adding A cannot make a statement from C eligible. The statement of the
answer and its support score stay unchanged. The full reference reader
lists both sources without the procedure-specific notice.

The [native comparisons](CDP-NATIVE-STATUS.md#corrections-and-joint-validation)
test this rule on synthetic records. The experiments do not measure how
often learned claims improve an answer or establish that two sources are
independent.

### When a premise disappears

The owner approved this COG-02 rule on 28 December. If a premise disappears
or awaits review after document replacement, withhold its dependent answers
and explain the missing support. Keep an answer when another complete proof
still holds. Preserve the earlier claims, rules and source events.

At `6b7c0c93`, asking about a two-step conclusion after reopening SQLite
returned it with support 1.0 in both failure cases. Removing a rule had left
the conclusion itself available. All five initial controls failed.

`SourceRevisionView` now follows affected conclusions, then checks which
ones still follow from current, established evidence. An AND rule needs
every premise. An OR rule can keep a surviving branch. Invalid rules,
disputed testimony, a citation attached to an inference and an ungrounded
cycle cannot supply a second proof. A missing fact never proves its negation.
The same check runs again when a procedure may read fewer documents.
The projected view changes. The stored history stays intact.

[The JUnit summary](evidence/cdp-native/revision-dependencies.json) records
31 passes across five classes, including a chain extended by 2,048 links,
three revisions, a surviving alternative and a historical read between
two current reports. Both current files explain the abstention. The earlier
file contains the answer. The report test invokes the real handler in process.
Reproduce with `./gradlew :matrix-core:test --rerun` and one `--tests` filter
per class listed under `corrected.casesByClass`.

This result covers explicit derivations. It cannot recover missing links,
prove independence of real-world sources or authorize a fresh validation.
The direct hold on repeated text remains in force.

### Where a proof starts

Consider two inferred claims. The harbour turns on its warning protocol
because the lighthouse shows a violet signal. The lighthouse shows that
signal because the protocol is on. Each step has a recorded rule and a
quotation. Neither rule explains why either event occurred in the first place.

In the [native experiment](CDP-NATIVE-STATUS.md#first-read-and-withdrawal),
this pair gave the same answer, report and exercise scores as a pair backed
by a separate premise. The answer scored 1.0 and the regular lesson scored
a gain of 0.8 on three keys from the workspace. The second evaluator had no
probes and declined to confirm a gain. OD-090 checks that both measurements
exist. A measured change against the workspace's own keys cannot establish
that those keys are correct.

The order of events matters. When a correction withdrew a premise that
had supported this same cycle, the service withheld the answer. When a
different proof survived, the answer remained available. In
`SourceRevisionView.lostSupport`, withdrawal triggers a search for finite
proofs of affected claims. On first read with no withdrawal, the claims
can bypass this search. OD-087 addresses a missing rule. Here both rules
are present.

[Q-CDP-01](../governance/OPEN-QUESTIONS.md#q-cdp-01) remains open. The
control tests finite positive proofs in synthetic graphs. It establishes
neither source independence nor the semantic validity of the supplied rules.

### What if the document stays and a claim changes?

A correct citation can sit next to a false explanation. In a public H2 case
the question asked what cooling lava reveals about the magnetic field.
We corrected the cited claim in place, retaining the document, prior report
and learned procedure. Forcing that procedure returned 422. Ordinary selection
correctly fell back to the reference path, but the file still repeated the
superseded sentence about the field direction. Even a replacement saying
only that the item needed review was cited as support for that sentence.

The owner's decision applies to the shared retriever and report path.
For a concept with a superseded claim or recorded correction, retrieval
uses the words and lemmas of the proposition itself. An explanation, a
concept label and a definition can no longer lend it missing terms. The
configured coverage threshold and the citable statuses are unchanged.
When a correction is relevant, the answer uses current matching claims.
If none qualifies it explains why it withheld the earlier account.

| Replacement | Ordinary and reference | Forced old procedure | Earlier report |
|---|---|---:|---|
| A statement about the magnetic orientation of cooling lava | Answered with the replacement and its one citation | 422 | Same digest |
| A request for further review | Abstained with a reason and no citations | 422 | Same digest |

Both rows held immediately and after reopening the workbench and cognitive
store. The [two failing controls and the 108-test regression](evidence/cdp-native/claim-corrections.json)
check the written answer section, evidence IDs, report digest, restricted view
and the earlier snapshot. A byte-identical original report is still available.
The change does not edit an old document or promote a procedure. Lexical
coverage remains a relevance test. It cannot establish semantic entailment.
These are two interventions on one open question, outside the matched H2 score.

### Can the system keep the source and suspend practice?

Yes, for workbench document imports. The source and its evidence become
readable together with a pending assessment revision. Learning waits for
the complete practice and held-out batch for that revision. A restart or
a cached dataset cannot lift the block. The [native upload and retry](CDP-NATIVE-STATUS.md#when-exercise-preparation-fails)
exercise both states in one workspace. Readiness describes the integrity
of the write. It does not certify the scientific quality of the exercises.

The import receipt and the assessment panel share this boundary. The
receipt retains the source ID and directs the user to retry the same
upload after recovery. The page discards earlier forms, exercises and
in-flight responses when the user changes workspaces or imports a file.
The [page controls](../../scripts/tests/workbench-assessment.test.mjs) use
synthetic responses. The server also blocks direct API access to the
incomplete set.

In a separate [native correction replay](evidence/cdp-native/assessment-recovery.json),
a relevant correction replaced the old text in both the answer and citation.
An unrelated amendment led to explained abstention. Both results survived
a process restart, and the earlier report retained its original digest.

### Practice after withdrawal

**Owner decision OD-086, 2026-12-28.** A conclusion can lose its only
premise after the learner has already practised it. In a synthetic
example the current answer was withheld, yet three practice questions
and three held-out questions still rewarded the old answer after a
restart. Regenerating the questions repeated the error.

The workbench now checks the current proof before offering an exercise,
accepting an answer or running a teach-back experiment. Old outcomes stay
in the history. If a different complete proof keeps the same claim valid,
its exercises remain available. A confirmed correction can generate a
new key. A provisional correction cannot supply that key.

The precision of this check depends on the data. A packaged question
names a concept without identifying the particular claim. During review
the whole affected concept is held for that package. An explicit
counterexample taught as a misconception can still be used when the
package has a valid explanation and only contrary evidence for the
counterexample. Generated items must match what can currently be built
from the remaining claims. Other concepts stay accessible.

The [native comparison](CDP-NATIVE-STATUS.md#assessments-after-withdrawal)
counts actual writes as well as status codes. The [regression tests](../../matrix-core/src/test/java/io/matrix/knowledge/RevisionDependencyTest.java)
also cover a previously cached package, reopening SQLite and changing the
selected revision without importing a new file. These checks establish
eligibility on the example. They do not measure learning gains.

### Inference without a rule

**Owner decision OD-087, 2026-12-28.** A saved inference can retain both a
quotation and the verdict `DERIVED_VALID` after losing the record that
names its premises. In the synthetic example, correcting an earlier
observation then left the conclusion and six exercises available after
restart. The missing dependency cannot be reconstructed from that quotation.

The archive keeps the original claim, verdict and evidence. For active use
the workbench checks claims marked `INFERRED` or `DERIVED_VALID` for a
validated rule with recorded premises. When no such rule exists, answers
explain the hold and the exercise filter excludes practice and evaluation.
The check applies to current and named historical queries. A historical
query computes an answer from that view. Reading the original archive
still returns the recorded facts and verdicts.

The existing proof traversal propagates the hold to dependent claims and
retains an independent complete path. An undecided or rejected rule does
not release the hold. The [restart and revalidation cases](../../matrix-core/src/test/java/io/matrix/knowledge/RevisionDependencyTest.java)
exercise a positive check recorded through the store. No rule is invented
at import. Dependencies that have neither a recorded link nor a marker
of inference remain outside this check.

### What crosses a workspace boundary?

A question about a selected revision can reduce `A OR B` to `B`. The
answer may cite B, but writing that result back over the rule removed A
even from earlier views. We reproduced the loss after reopening SQLite.
The verdict now belongs to the response in a versioned workspace. The
original rule, timestamp and premises remain available. Workspaces without
source selections retain their existing verdict recording.

The assessment endpoint used to return `SUPPORTED` for a dependent claim
after its only premise was removed or repeated without revalidation. A
separate case found a stale citation even with an independent proof.
Both assessment entry points now use the selected sources. A held claim
returns an explanation without a citation. A complete alternative remains
usable with current support.

The owner chose to keep every source version and the complete proof graph
when transferring knowledge. The recipient gets new identifiers for sources,
selection events, claims, evidence, derivations and conflicts. The name of a
logical rule stays the same. Ordered premises and references to earlier
events follow their new identifiers. The transfer checks the graph, the
destination and global keys before inserting rows in one SQLite transaction.
An ambiguous reference or occupied destination causes refusal. An assessment,
learner goal or external authorization never travels with this graph.

[JUnit scope and digests](evidence/cdp-native/revision-boundaries.json)
record six initial failures. Two of those probes asked for a blanket refusal
of a versioned transfer. The owner chose lossless transfer instead. The
updated suite checks the historical answer and current hold after transfer,
an independent proof, collisions, unresolved links and two competing writers.
All 37 checks passed in a local Jupiter run with disposable databases.
This establishes a local store contract. Cross-node authority remains open.

A transferred row can still lose its meaning. On the public H2 document
about magnetic anomalies, the recipient stored all 18 claims and links.
The observation resolver recognized **0 of 18**. The report rejected the
premise but lost its supporting quotation. Importing the same bytes at the
destination then created a second source and 18 more claims.

The importer, resolver and transfer now agree on how to identify an
observation. The transfer checks the sender's document and claim keys
before deriving their equivalents for the recipient. Matching text alone
cannot turn a manual claim into a document observation. An occupied key
that must remain reproducible causes refusal before insertion.

In the [new controls](CDP-NATIVE-STATUS.md#document-transfer-and-replay)
the recipient resolved all 18 observations. Its own evidence refuted the
premise in H2-A11. Reimport kept the identifiers and row counts, while
updating timestamps on claims, links and representations. The existing
[location defect](CDP-EVALUATION-STATUS.md#can-the-reader-locate-a-cited-sentence)
travels with this evidence. The recorded end is 2,108 in a normalized text
of 2,107 code points. A working link does not establish an exact range.

### How definitions travel

At `17c79d32` a JVM probe imported the four H2 documents in both orders.
All 59 observations and four source selections remained accessible across
two transfers. The three source-bound definitions in `concept_definition`
sit outside the snapshot. Neither recipient received these records.
Reimport restored three definitions at the second destination. The
importer reads this separate table.

**Owner decision OD-088, 28 December 2026.** Transfer the definition with
new references. Refuse before writing if the connection is ambiguous.
[OD-060](../governance/DECISION-REGISTER.md) still keeps definitions out
of the retriever's searchable text.

`KnowledgeTransfer.plan` now prepares the snapshot and its definitions
using the same identifier maps. The original concept, source, quotation
and supporting link must agree. A recorded claim key must identify that
claim. If an older row lacks a key, the transfer requires exactly one
matching supported claim. A different recorded key cannot be repaired by
guessing from similar text. The sentence, offsets, extraction rule and
recording time are preserved. No assertion about the accuracy of old
offsets follows from copying them.

`KnowledgeStore.transferWorkspace` checks the destination, including
definitions left there without a workspace row, and writes both parts
under the same SQLite lock. A failure during insertion rolls back the
graph. The [native comparison](CDP-NATIVE-STATUS.md#transfer-of-source-definitions)
checks two hops, refusal before insertion and replay. The portable export
format is unchanged. This evidence applies to local workspace transfer.

### When no estimate fits

**Owner decision OD-085, 2026-12-28.** Prefer a method that fits the
declared budget. If every admitted method exceeds it, keep the estimate
advisory. Record a launch separately from the selection. The owner chose
this behaviour over refusal and a separate bounded-only mode.

The [original two-vertex probe](evidence/cdp-native/budget.json) used a
250 ms budget. Each fresh ledger contained one successful call per method.
With a 1 ms history the selector reported `COMPLETED`. With 1,000 ms it
reported `RESOURCE_LIMITED`. Both cases ran Bellman-Ford and returned 1.0
in three repetitions. The selector classified a forecast before dispatch.

| Stage | What a reader can establish |
|---|---|
| Selection | `RESOURCE_LIMITED` here means no admitted estimate fit. The reason gives the selected estimate and limits in milliseconds and search nodes. Estimation alone leaves the ledger untouched. |
| Dispatch | `STARTED_WITH_OVER_BUDGET_ESTIMATE` names the method actually started. The graph solver puts it in `notes`. A report puts it in the plan trace and response limitations, or in error notes on handled failures after dispatch. |
| Outcome | The solver can return a complete result, a bounded result or a failure. A report still requires consent and verification. No elapsed time or proof of exhaustion follows from the launch marker. |
| Replay | The saved answer excludes the per-attempt marker. A later replay has its own cost estimate and can receive its own warning. Earlier trace events remain visible. |

The estimate uses the existing wall-time and node policy. Method-specific
limits, storage quotas, probe budgets and evaluation stopping rules remain
in force. The graph solver's budget is still 250 ms. The ordinary report
route defaults to an unbounded compute budget. The report controls supply
a finite budget directly to the route in a test workspace. A client gains
no authority to set it or force a method. The [verification report](CDP-NATIVE-STATUS.md#advisory-selection-and-launch)
separates the forecast controls from the native service regression.

### Source identity and scoring in DEV

The [follow-up on saved observations](CDP-EVALUATION-STATUS.md) found a
second gap after live scoring. The reader accepted all 54 substituted
citation IDs in copies of the public evidence. It now rejects each one.
New DEV drafts preserve the oracle input. The separate evaluator command
checks the input bundle and the imported workspace on synthetic fixtures.
The independent two-domain evaluation still needs an isolated evaluator.

The [CRJ-01 protocol](CRJ-01-PROTOCOL.md) §4.1 requires the document's own
claim ID. Two controls failed at `e82f391b`. A second document with the same
sentence earned one match even though the verdict rejected it. H2 accepted a
correct claim ID paired with a different source. Both paths now match the
filename, byte digest, workspace, source, claim ID and literal proposition.
Repeated citations remain in the raw count and earn credit once. A broken
instrument or inconsistent paired row withholds the comparison.

Two further controls exposed inconsistent rows and wrong metric populations.
M-A1 uses the manifest's positive flag, including the positive paraphrase.
The older two-arm DEV evidence has 12 eligible observations across 18
questions in the two measured arms. Only an actual answer with no verified
match counts against M-A3. The historical negative cases have no independently
verified citation binding, so the historical M-A3 rate remains unavailable.
The original JSON files, seeds, oracle source and acceptance criteria are unchanged.

The [JUnit XML summary and instrument digests](evidence/cdp-native/dev-scoring.json)
cover 63 passing tests in 18 classes, no failures, errors or skips. To reproduce,
run `./gradlew :matrix-core:test --rerun` with one `--tests` filter for each of
`io.matrix.crj.evidence.*`, `io.matrix.crj.runner.*`,
`io.matrix.knowledge.CRJ01H2ServedTransferTest` and
`io.matrix.knowledge.SourceRevisionSelectionTest`. New DEV drafts go under
`matrix-core/build/crj01/dev/run-*/` on each run, including H2. Historical
working copies and retained exhibits stay in place.

Across 60 H2 rows, the five novel questions still yield 5/5 grounded answers
for the reference, 5/5 for forced and normally selected procedures, and 0/5
for unprimed replay. Primed replay recovers 5/5 on repeats. This is a
regression check. No comparative advantage, independent evaluation, remote
authority or change to the serving path follows.

### EPISTEMIC.13 · Where nine missing claims leave the path

The [historical review](EPISTEMIC-FINAL-REPORT.md) suspected a citation
selection problem from diagnostic ranks. The [new trace](evidence/cdp-native/citation-paths.json)
replays all 38 published C2A questions in order. Two isolated readers also
receive the raw questions, one at 0.25 and one at zero. The diagnostic
requires the exact imported source, claim ID and proposition. The historical
text-based judge and its results stay intact.

| Reading on 19 positives | Required claims present / 33 | Questions with all required claims / 19 | Total claims returned |
|---|---:|---:|---:|
| Workbench answer | 24 | 12 | 124 |
| Standalone retriever at 0.25 | 24 | 12 | 124 |
| Standalone retriever at zero | 30 | 16 | 2,048 |

The ordinary retriever and the workbench agreed on all 33 required
claim memberships. The workbench abstained on all six negative controls.
The diagnostic readings do not establish that a looser floor is safe.

* **Six losses at the coverage filter.** The ranks at zero were 8 (H-P05),
  134 (H-P06), 17 (H-P08), 117 and 11 (H-P10), and 26 (H-P17). For each
  claim an isolated reader included it when the floor equalled its score and
  excluded it at the next larger representable value. None reached the
  ordinary reader's output. A downstream citation limit cannot explain
  those omissions by itself.
* **Three with no direct match.** One claim apiece in H-P10, H-P11 and H-P13
  had no direct score and was absent even at zero. H-P10 spans both failure
  modes. The table counts each question once.
* **Alternatives.** With one extra review slot per question, the reference
  proposed nothing. `ADD_RANKED`, `ADD_VALID_PREMISES_FIRST` and
  `ADD_SAME_SEGMENT_FIRST` made the same 16 proposals each. None recovered a
  missing required ID. H-P03, H-P04, H-P17 and the six negatives were
  ineligible. The proposals never entered the answer or training. There was
  no acquisition request. This budget is a development choice.

Two separate runs each passed 24 tests by JUnit XML and produced identical
JSON. Reproduce with `./gradlew :matrix-core:test --rerun` and one
`--tests` filter per class under `io.matrix.knowledge` for
`concept.CitationPathTest`, `KnowledgeRetrieverTest`,
`SourceRevisionSelectionTest` and `OfflineEvidenceComparisonTest`.
Compare the generated `matrix-core/build/epistemic/citation-*/paths.json`
files. Claim counts repeat on each row of a multi-claim question. Sum once
per case for the last column. Rows are from developer-inspected inputs.
EPISTEMIC.13 remains open. A candidate remedy must preserve negative
controls and show the extra evidence cost on independent questions.

## Interpreting the inventory

The [registry](../architecture/CAPABILITY-REGISTRY.yml) contains 60 records,
including historic claims and removed paths. Counting its fields separately gives
the following snapshot. The only reclassification is W48-NATIVE-IMAGE.
[Local verification](CDP-NATIVE-STATUS.md) changes BLOCKED to IMPLEMENTED and
UNTESTED to TESTED. Both binaries remain outside production (ISLAND, DORMANT).

| Axis | Recorded values |
|---|---|
| Implementation | 55 IMPLEMENTED, 5 UNKNOWN |
| Integration | 31 INTEGRATION_TESTED, 15 INTEGRATED, 10 ISLAND, 4 UNKNOWN |
| Operation | 32 SERVED, 5 ACTIVE, 7 EXPERIMENTAL, 7 DORMANT, 7 UNKNOWN, 2 REMOVED |
| Verification | 33 TESTED, 17 MEASURED, 4 INTEGRATION_TESTED, 3 UNKNOWN, 2 REJECTED, 1 FORMALLY_VERIFIED |

The same entry appears on all four axes. These counts cannot be summed into a
completion percentage. [DESIGN-58](../designs/DESIGN-58-capability-levels-roadmap.md)
lines 5–15 records historical L0–L6 experiments in substrate, conditioning,
core knowledge, cross-modal binding, sensorimotor interaction, grounding and
composition. Their individual tests do not establish integrated general competence.
The engineering approvals cover Bridge, lineage and report handling.
These permissions have no effect on the developmental scale.

## Dependency order for the next review

1. **COG-00/02 · maintainers of Chain A.** Extend the [caller check](#which-requests-reach-the-cognitive-kernel)
   to additional routes, including dependencies without a rule or an inference marker.
   Resolve [first-read support](#where-a-proof-starts) before interpreting
   workspace grades as evidence of external correctness. Test an ungrounded
   cycle beside one with an independent premise, then repeat after restart.
2. **COG-01 · evaluation owner.** Freeze independent domains, source spans,
   partitions, budgets, evaluator and an untouched additional corpus. Keep
   development evidence separate. No freeze has been performed here.
3. **COG-03/04 · cognition and evaluation.** Run the served journey against
   the frozen cases. Compare reference, exact replay and observed learning.
   Report refusals, cost, rollback and unexecuted rows separately.
4. **Measurement owner.** Specify provenance, scope, revocation and failure
   assumptions for the independent instrument. Re-run the matched fault and
   prior controls before assigning a cause in the field.
5. **COG-05/06 · owner and gateway maintainers.** Decide durable peer evidence
   and network permissions. Verify the two-node lifecycle under those constraints.
   Profile an actual bottleneck before promoting an alternative backend.

The [operating protocol](../governance/AGENT-OPERATING-PROTOCOL.md) still applies.
The engineering result does not authorize autonomous external actions or change
the protected ethics, schemas, workflow definitions or scientific criteria.
