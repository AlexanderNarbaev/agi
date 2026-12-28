# CDP native build, conditional tests and CI

Verification on 27–28 December 2026 for [PR #112](https://github.com/AlexanderNarbaev/agi/pull/112)
into `develop`. See the [architecture review](CDP-ARCHITECTURE-REVIEW.md)
for program scope and [Level 2](CDP-LEVEL2-STATUS.md) for the baseline.
The owner authorized commit, push, PR, CI and corrective work. Approval for
the wizard template was limited to the unused `RED` binding. This PR leaves owner
configuration, release permissions and evaluation rules unchanged.

## Full core and native verification

### Shared concepts in the retention experiment

The [OD-092 record](evidence/cdp-native/retention-comparison.json) covers
two built-in workspaces and three session limits. Each row was replayed
after restart. Counts and scores agreed with a separate grouping of SQLite
outcomes from the [previous experiment](#retention-after-a-session-change).
Coverage is measured concepts divided by available concepts. The paired
columns list dataset order first and error-driven selection second.

| Workspace | Session limit | Coverage | Later attempts | Common concepts | Mean scores |
|---|---:|---|---|---:|---|
| Photosynthesis | 1 | 0/5 and 0/5 | 0 and 0 | 0 | Insufficient data |
| Photosynthesis | 3 | 1/5 and 2/5 | 9 and 9 | 1 | 0 and 0.429 |
| Photosynthesis | 20 | 5/5 and 5/5 | 38 and 41 | 5 | 0.8714 and 0.7958 |
| Logic | 1 | 0/6 and 0/6 | 0 and 0 | 0 | Insufficient data |
| Logic | 3 | 2/6 and 3/6 | 4 and 5 | 2 | 0.5 and 1 |
| Logic | 20 | 6/6 and 6/6 | 19 and 20 | 6 | 0.9285 and 0.873 |

The 20-session limit allowed both policies to finish earlier. With a
three-session limit, the intersection omits concepts measured under only
one policy. Changing the limit changes both the observations and which
concepts enter the mean. The scripted trials cannot identify a winner.

A further check varied the limit by one session at a time through
completion and included a limit of 20. All 18 responses matched in reverse
order after restart. Independent counts and scores from the 72 temporary
SQLite databases agreed with both arms. On photosynthesis at seven sessions
the two common concepts scored 0.2955 and 0.75 on average. Restricting
that same run to the single concept already shared at session three gave
0.591 and 0.5. Including the second concept reverses the ranking. This
fixed subset is a diagnostic, separate from the reported policy means.
The runs reuse the same script and examples. They are dependent observations.

Three targeted JVM checks and one interface check failed before the fix.
The focused runs then passed 16 JVM and 12 interface checks. Separate native
runs passed 22 application and 79 configuration checks. The nine HTTP results,
twelve PostgreSQL checks and six later-attempt scenarios remained unchanged.

The full integration run on module tree `13df0498` produced 1,498 JUnit
XML files. Of 10,650 cases, 10,451 passed and 199 skipped. There were no
failures or errors. Three comparison tests were added. The earlier test
about the final concept now checks that more attempts can coexist with a
lower average. The conditional tests and native runs remain separate.

### Retention after a session change

The [OD-091 record](evidence/cdp-native/retention.json) compares two native
executables on six isolated SQLite workspaces. Each row describes the
retention score for one concept. A dash means no measurement.

| Initial attempts | Later attempts | Earlier score | Corrected score | Counted now |
|---|---|---:|---:|---:|
| Two correct | None | — | — | 0 |
| Two correct | Another concept only | 1.0 | — | 0 |
| Two correct | One wrong | 1.0 | 0.0 | 1 |
| Two correct | One correct | 1.0 | 1.0 | 1 |
| Two wrong | One correct | 0.0 | 1.0 | 1 |
| Two correct | Two correct, then one wrong | 1.0 | 0.667 | 3 |

The first two rows display insufficient data on the progress page.
`retentionPending` in the assessment and state responses identifies the
affected concepts. Sparse measured states stay separate. One later
success earns practice credit. It cannot use the initial session's
held-out item or variant to satisfy a competence threshold.

Both versions repeated their results after restart. Opening copies of the
earlier databases with the new executable preserved 19 outcomes and 27
transitions. Each copy accepted one further incorrect attempt, preserved
the existing history and reopened with the same scores and transitions.
The experiment used generated examples. No owner database was upgraded.

**Before OD-092.** At `a4a2d984` the scripted experiment offered two policies
up to 20 sessions each. The summary fields described the last
measured concept in name order. They cannot establish an overall advantage.
An independent recount grouped the SQLite outcomes by concept, excluded
its first session and matched each stored score and count. Both policies
finished after ten sessions on photosynthesis and six on logic.

| Corpus | Policy | Attempts | Later attempts | Concepts with a later attempt | At competence | Count displayed for the last concept |
|---|---|---:|---:|---:|---:|---:|
| Photosynthesis | Dataset order | 50 | 38 | 5 | 3 | 2 |
| Photosynthesis | Error-driven | 50 | 41 | 5 | 2 | 3 |
| Logic | Dataset order | 30 | 19 | 6 | 5 | 2 |
| Logic | Error-driven | 30 | 20 | 6 | 4 | 2 |

A test named for higher retention checked the evidence count and differing
stages of the final concept. More attempts do not establish higher scores.
These observations use a scripted learner that fails the first attempt
on each item. They support no conclusion about human learning.

The native build passed 22 application and 79 configuration checks. Nine
HTTP results and twelve PostgreSQL checks matched earlier controls.
The first three regression tests failed before the correction. A separate
JVM run passed 26 tests including a six-case diagnostic. The interface
passed all 11 checks. Reproduce the committed retention tests with
`./gradlew :matrix-core:test --tests 'io.matrix.knowledge.Retention*Test'`
and the interface with `node --test scripts/tests/workbench-assessment.test.mjs`.

The integration run on module tree `501c1566` produced 1,497 JUnit XML
files. Of 10,647 cases, 10,448 passed and 199 skipped. None failed or
errored. Compared with `817015c5`, two graph checks and five retention
checks passed in addition to the earlier cases. The separate native tests
and conditional reruns are excluded from these totals.

### First read and withdrawal

**First read failed the finite-proof comparison.** The [retained record](evidence/cdp-native/proof-roots.json)
separates that failure from the recovery tests on production code at
`817015c5`. All inputs are synthetic, public development controls. No
serving rule changed in this follow-up.

| Three inferred claims, one persistent testimony | Graphs | Conclusions with a finite proof | Extra conclusions on first read | Graphs with extras |
|---|---:|---:|---:|---:|
| Any subset of twelve possible single-premise implications | 4,096 | 9,216 | 1,974 | 1,045 |
| One AND or OR rule per claim with two distinct other premises | 216 | 408 | 240 | 88 |

A conclusion counts once per graph. The independent check follows each
branch back to testimony and stops at a repeated ancestor. In the first
family even the 512 graphs without self-loops gave 111 extra conclusions.
In the second family each rule chooses two of the other three nodes.
Neither family includes negation. Both retained all finitely supported claims.

Reproduce the comparison with
`./gradlew :matrix-core:test --rerun-tasks --tests io.matrix.knowledge.RootedProofTest --tests io.matrix.knowledge.RevisionDependencyTest`.
The two JUnit XML files contain 41 passes. Each graph also receives three
direct implications from a second testimony. Before withdrawal all three
claims are available. After withdrawal the remaining claims agree exactly
with the finite proofs. Reversing rule order, reversing binary premises
and projecting again gave the same decisions. The first-read counts are
diagnostics in `RootedProofTest` XML under `system-out`. Requiring zero
extra conclusions separately produced **two failed assertions**. Neither
run changes the historical full-suite totals below.

Six fresh SQLite workspaces used the same native executable and one
restart each. The [example](CDP-ARCHITECTURE-REVIEW.md#where-a-proof-starts)
covers 108 HTTP requests. The first authorized report returned 201.
Replay returned 200 and the same digest in every workspace.

| Input before the first request | Answer and report | Target steps | Target items | Regular grade |
|---|---|---:|---:|---|
| Direct chain, independent route into the cycle, or surviving alternative after correction | Answered | 1 | 6 | 0.8 gain |
| Cycle only | Answered without a finite proof | 1 | 6 | 0.8 gain |
| Last premise corrected, or rule absent | Abstained | 0 | 0 | Insufficient data |

`python3 -B scripts/check_cdp_evidence.py --retained PATH` additionally
checks the stored edges, claim status, both XML runs, HTTP payloads and
report digests. The same bytes came from different graphs, so replaying
a matching file alone would miss the error.

### Lessons and measurements

[Decisions OD-089 and OD-090](CDP-ARCHITECTURE-REVIEW.md#when-a-teaching-step-loses-support)
cover current evidence and measured gain. A [separate record](evidence/cdp-native/teaching.json)
keeps the two thresholds, per-concept probe counts and forecast digests.
All inputs were public development fixtures or synthetic examples.

**Delivery.** The previous native image failed 14 of 94 calls across two
workspaces and two service starts. The missing JSON types affected answers,
claim evidence, individual capability and nonempty question history. The
same 94 calls now return 200. A separate test verifies an answer and a
refusal of a false premise, with each question recorded once. Registration
also covers the lesson and the nested results of both teaching experiments.

**Current support.** In five JVM cases an archived statement appeared in a
lesson after the answer and exercises were withheld. A sixth case combined
an unsupported statement and a current one in the same paragraph. All six
now pass, as do the original and independent proof controls. A direct caller
that resubmits the earlier plan with its old keys cannot reinstate an exercise.

The native service received 54 requests in three private workspaces. We
reopened each database and repeated the requests. A missing rule and a
missing intermediate rule each produced a warning, zero steps, no answer
and no eligible exercises for the target. A complete alternative kept one
step and six exercises. The unrelated lesson remained available in all three.
The original evaluator could score three held-out items on the alternative.
The rebuilt evaluator lacked the paired measurements it requires there.

**Measured gain.** The earlier serialization-only prototype let us observe
the old scoring rule. It remained local. We compared each concept at two
thresholds before and after restart. All forecast digests and phase counts
used in the comparison matched. These counts describe one pass over the
19 concepts, without counting the restart twice.

| Criterion | Earlier rule | With OD-090 |
|---|---:|---:|
| Met a declared threshold of zero | 19 | 2 |
| Met the default gain threshold of 0.2 | 2 | 1 |
| Concepts with measured pre and post phases | 2 | 2 |

The [workbench checks](../../scripts/tests/workbench-assessment.test.mjs)
cover missing data, mixed lessons, a failed request, selection changes and
a measured comparison. All ten passed in the Node harness.

**Full regression.** Core tree `7ecda2eb89f7f17b2c7c1e6614a77597d4933778`
produced 1,495 JUnit XML files with 10,640 cases, 10,441 passes, 199 skips
and no failures or errors. Ten new JVM cases passed. Both new conditional
tests ran in the separate native suite, where all 22 application tests
and 79 configuration checks passed. Nine HTTP controls and 12 PostgreSQL
checks matched the previous build. Separate runs do not increase the
pass count of the full run.

### Native package loading

On `eca9fb06`, both bundled workspaces returned HTTP 500 on load. Jackson
could not construct [KnowledgePack](../../matrix-core/src/main/java/io/matrix/knowledge/KnowledgePack.java)
in the native executable. Neither attempt left claims in the private test
database. The fault reproduced after reopening it.

The [repeat test](../../matrix-core/src/test/java/io/matrix/MatrixIT.java)
uses the same JSON resources as the importer. The only production change
registers the package and its nested entry types for native reflection.

| Package | Concepts | Claims | Evidence links | Representations | Authored items |
|---|---:|---:|---:|---:|---:|
| Photosynthesis | 8 | 17 | 18 | 13 | 22 |
| Logic | 11 | 28 | 28 | 8 | 14 |

Each first load returned 200. Each second load after restart returned 409
without replacement consent. The [retained comparison](evidence/cdp-native/bundles.json)
checked seven responses per package before and after restart, including the
sources, revisions and assessment items. The contents matched. The separate
native run passed 20 application tests and 79 configuration checks. Nine
HTTP controls and 12 PostgreSQL checks matched the earlier run.

Core tree `89d074ca2979163137e4a10e53f0ca422688903a` produced 1,495
JUnit XML files with 10,431 passes, 197 conditional skips and no errors
or failures across 10,628 cases. The new package test required a native
executable and passed in the separate run. All 10,627 prior results
matched by test name, multiplicity and outcome.

### Transfer of source definitions

[OD-088](CDP-ARCHITECTURE-REVIEW.md#how-definitions-travel) preserves
the source of a definition in a separate table. On `17c79d32` the ten
new tests produced nine assertion failures and an error reading a missing
definition. All ten then passed, including a legacy row with two candidate
claims and a forced failure while inserting a definition.

Each native build received the four public H2 documents in both orders.
The [four runs](evidence/cdp-native/definition-transfer.json) used
14 HTTP requests each. We stopped the service to replace a claim key in
a disposable database, tried a transfer, then restored the key before
testing two valid transfers and a restart.

| Observation in both orders | Earlier build | With OD-088 |
|---|---|---|
| Broken reference | HTTP 200, four sources and 59 claims written | HTTP 400, no recipient or graph rows |
| Definitions at sender, first and second recipient | 3, 0, 0 | 3, 3, 3 |
| Valid receipt on each hop | 4 sources, 59 claims, 59 links | Same counts |
| Searchable concept definitions in the fixture | 0 | 0 |
| Report after restart | One refuting observation | Same observation and file digest |

An empty database after failure could also mean rollback. To distinguish
the two, a SQLite trigger interrupted the first attempt to insert the
recipient. It fired with a valid quotation, stayed silent with a mismatched
quotation and fired again after restoration. The three responses were
500, 400 and 500. Removing the trigger allowed a 200 with all three
definitions. Both 500 responses were injected test failures.

Core tree `e49bfaa12babf2381cb81526a577a427bc240b24` produced
**10,431 passes and 196 skips** in 1,495 JUnit XML files with integration
enabled. All 10,617 previous outcomes matched by name and multiplicity.
The ten new cases passed, bringing the total to 10,627 with no failures
or errors. The separate native run passed all 19 server tests and 79
configuration checks. The nine HTTP and 12 PostgreSQL comparisons matched
the previous results. The injected faults above are separate controls.

### Document transfer and replay

The [transfer controls](evidence/cdp-native/document-transfer.json)
use an imported document, a correction and alternative proof paths.
Of nine direct cases on `be8a6afb`, two passed, six failed assertions and
one could not find the expected observation. All nine passed after the
[change to document keys](CDP-ARCHITECTURE-REVIEW.md#what-crosses-a-workspace-boundary).

The native endpoint exposed a second failure. Both the earlier binary
and the first build with corrected keys committed the graph to SQLite
and returned HTTP 500. The serializer lacked metadata for
`KnowledgeTransfer.TransferResult`. The new native test reproduced that
failure. After registering the record, the endpoint returned 200 and a
receipt for one source, 18 claims and 18 links. The recipient's report
cited its own refuting observation. Replay after restart returned the
same file digest. A second transfer to the occupied workspace returned
400. Reimport of the same bytes preserved the keys.

Two separate runs each made 66 native HTTP requests across three fresh
workspaces. Each recipient began with an empty assessment and no outcomes.
A JVM fixture generated local items with the service stopped. On restart
the native service rejected all six sender keys in every case. With a
missing rule on the conclusion or on its premise, both current and named
views abstained and no target items were available. A complete alternative
preserved both answers and all six local items, split equally between
practice and assessment. Each workspace retained eight items for an
unrelated concept. One such submission succeeded in each case. A further
restart confirmed the recipient's one, one and seven outcomes respectively.
The sender kept its single outcome. Submissions used known key terms.
This checks eligibility and persistence, without measuring learning.

The core tree `8fe9509848986fb83b56440da563ca574bb390ca` at `17c79d32` produced
**10,421 passes and 196 skips** across 10,617 cases in 1,494 JUnit XML
files with integration enabled. There were no failures or errors.
All outcomes from `cdf26c44` matched by name and multiplicity. The
first build added 25 passes. The final build added one conditional skip
for the new native receipt test.

That case passed in the separate native run with the binary supplied.
All 19 server tests and 79 configuration checks passed. The nine HTTP
report checks and 12 PostgreSQL checks matched the earlier results.
Of the 196 skipped case identities, 173 belong to the
[original inventory](evidence/cdp-native/reconciliation.csv). The remaining
23 passed in separate runs with the required fixtures or executable.
They cover eleven weight imports, three ONNX cases and nine native cases.
The original inventory still includes two intentional failures and eight
archived methods. Separate passes do not change the full-run count.

The additional two JVM probes over four H2 files are recorded separately
in the [architecture review](CDP-ARCHITECTURE-REVIEW.md#what-crosses-a-workspace-boundary).

### Missing inference rules

The [owner decision](CDP-ARCHITECTURE-REVIEW.md#inference-without-a-rule)
covers an imported conclusion that still has its quotation and verdict.
In the synthetic archive, removing the rule for the conclusion left
both the answer and six exercise keys available, even after correction
and restart. Removing the evidence as well triggered the existing import
rejection. These cases test different conditions.

The first three [controls](evidence/cdp-native/inference.json) reproduced
acceptance with no rule, an empty premise list and a missing intermediate
rule. The next control recorded an undecided rule and found that this
alone reopened practice. The revised check requires a positive verdict
before the rule can restore access. All 135 targeted cases passed,
including a rejected verdict and restoration through an alternative.

At `54d0c285` a full module run yielded 10,392 passes and 195 skips in
1,490 XML files. Relative to `acac56fd` it added eight passes and one
skip. The new case
`MatrixIT.nativeAssessmentReturnsTheRecordedOutcomeAndLearningState`
requires `MATRIX_TEST_NATIVE_RUNNER`. It passed separately on the native
build. The full comparison retains its skipped result.

We then opened a separate SQLite workspace for each proof path on each
native build. Every workspace contained the old questions. The client
requested a report, a named historical view and a replay. It submitted
all six saved keys directly and tried an unrelated item.

| Path | Before | After | New outcomes from the six keys |
|---|---|---|---|
| Conclusion lacks a rule | Answered | Withheld with the missing-rule reason | 0 |
| A premise lacks its own rule | Answered | Withheld with the lost-premise reason | 0 |
| Another complete proof remains | Answered | Answered with a citation | 6 |

On both builds the three views agreed within each path. Every file
matched its declared digest. The corrected service rejected each held
key with HTTP 400, acknowledged every eligible key with 200 and recorded
one unrelated control per workspace. The [evidence](evidence/cdp-native/inference.json)
also records the separate 97 native and configuration checks and the
unchanged HTTP report and PostgreSQL comparisons.

The full run with integration enabled on module tree
`cdf26c44d3b0fae979706bac248762b82928271a` produced **10,396 passes and
195 skips** in 1,490 JUnit XML files. No test failed or errored. Every
case from `54d0c285` retained its outcome and multiplicity. The four
additional cases in `RevisionDependencyTest` passed. The XML total is
10,591. Gradle's suite journal omitted four skipped entries, so its
total of 10,587 is not the evidence count. The separate native run
passed the conditional assessment test again.

### Assessments after withdrawal

At `acac56fd` the full core suite with integration enabled produced 1,490
JUnit XML files. Of 10,578 cases, 10,384 passed and 194 were skipped.
There were no failures or errors. The results matched `23bcc0c5` plus
14 new passing cases by name, outcome and multiplicity. This run predates
the [change to assessment eligibility](CDP-ARCHITECTURE-REVIEW.md#practice-after-withdrawal).

The [three native builds](evidence/cdp-native/practice.json) used the same
synthetic inputs. Each row started with a fresh SQLite workspace and six
previously generated questions for one conclusion. The client tried all
six saved IDs, then one question on another concept. The table counts
only submissions for the conclusion. The status applies to every one of
the six requests in that cell.

| Current evidence | Before, status / writes | Eligibility fix, status / writes | Final, status / writes |
|---|---|---|---|
| Premise removed | 500 / 6 | 400 / 0 | 400 / 0 |
| Same phrase, new revision awaiting validation | 500 / 6 | 400 / 0 | 400 / 0 |
| Another complete proof | 500 / 6 | 500 / 6 | 200 / 6 |

Every build retained all eight unrelated items and saved the control
answer once per workspace. The first two builds returned 500 after each
successful write because the native serializer lacked metadata for
`LearningState`. The [native test](../../matrix-core/src/test/java/io/matrix/MatrixIT.java)
now compares the returned outcome with the stored row and checks the
learning state. An HTTP error in an older installation therefore cannot
by itself establish that no outcome was saved.

On application tree `f5d067559331dddf11cf257274a06511ffcb4f5c`, 18 native
server tests and 79 configuration tests passed. All nine report requests
matched the JVM controls and all twelve PostgreSQL observations matched
the earlier recovery test. The interrupted intermediate JVM run is
excluded from the results.

The final JVM run covered `io.matrix.knowledge.*` and
`io.matrix.cognitive.*` with integration enabled. In 291 XML files,
1,838 cases passed and 15 were skipped. Every earlier case in those
packages kept its outcome. The eight additional regression cases passed.
The first attempt had also blocked legitimate questions about a
misconception. All seven affected tests passed after distinguishing
the contrary example from a withdrawn claim.

### Advisory selection and launch

The [owner decision](CDP-ARCHITECTURE-REVIEW.md#when-no-estimate-fits)
preserves the preference for a method within budget. The graph solver
and report route each lacked a separate dispatch warning in the first
test. The [record](evidence/cdp-native/launch.json) includes both failures,
the corrected controls, the source digests and the XML manifests.

Three separate JVMs ran the same graph with a new ledger per row.
The numbers below describe synthetic prior costs. Each method had one
recorded success before selection. The chosen method gained one call.

| Estimate (ms) | Budget (ms) | Selection | Launch warnings | Answer |
|---:|---:|---|---:|---:|
| 1 | 250 | COMPLETED | 0 | 1.0 |
| 250 | 250 | COMPLETED | 0 | 1.0 |
| 1,000 | 250 | RESOURCE_LIMITED | 1 | 1.0 |

Each run chose Bellman-Ford. The result was identical in all three JVMs.
The tests also cover a large estimate whose conversion to milliseconds
previously risked overflow, denied consent, a conflicting write and a replay
with a new estimate. No elapsed-time threshold was measured.

The following checks share application tree `59d72354171536f5959e7e88bdb427bc8647e2a4`.

* A targeted Gradle run with integration enabled passed **313** cases in
  **65** XML files with zero errors, failures or skips. These include the
  [evaluator checks](CDP-EVALUATION-STATUS.md) and the four new controls.
* A fresh Quarkus build using GraalVM 25 passed **17** server checks and
  **79** native configuration checks. The HTTP comparison agreed with
  all nine JVM records. All twelve PostgreSQL checks, including loss of
  connectivity and recovery, matched the previous observations.
* The finite report-budget tests inject a budget in the JVM. The native
  service checks exercise the ordinary configuration. The earlier full
  module run below belongs to `23bcc0c5`.

To reproduce the JVM run, add the following filters to the evaluator
command in a clean test checkout. Each line continues the same command.

```sh
--tests 'io.matrix.cognitive.algorithms.*' --tests 'io.matrix.cognitive.report.*' \
--tests 'io.matrix.cognitive.CognitiveSolverTest' --tests 'io.matrix.knowledge.ArtifactReportResourceTest' \
--tests 'io.matrix.knowledge.*ReportJourney*'
```

### Corrections and joint validation

The [comparison](evidence/cdp-native/withdrawal.json) starts at `4f414fb1`.
The native builds and both full runs share the application tree
`605d29eae135c092eb1d00b6ff8fa6ebdc6d1ada`. The final module tree including tests
is `3481dcb861f7de6536e3864d6a66141adda96b38`. This run used the same integration
flags as the preceding one. Its 1,490 JUnit XML files contain
10,564 cases, 10,370 passes, 194 skips and zero errors or failures.
The initial service invocation selected a Java runtime without a compiler.
It stopped before the test task. The repeat pinned the local JDK 25.0.5.1
and verified the compiler before launch. The nine additional tests passed.
The previous test identities and
outcomes were preserved, including the conditional skips.
The updated Quarkus image passed 17 application and 79 configuration
checks. It repeated the nine report and twelve PostgreSQL controls below.
A fresh standalone diagnostics build on the same source tree passed all
25 binary checks and both configuration checks. The XML case identities
and outcomes match the preceding native run. The Gradle listener recorded
10,560 cases with 190 skips. The same four
additional skips appear in XML as in the earlier run below.

The [evidence checker](../../scripts/check_cdp_evidence.py) also reads the
saved responses and Markdown files when given the local capture directory
with `--retained`. It verifies the file name and digest on both requests
and compares the citations, disclosure and reason for abstention with
the recorded outcomes. The public record contains the summarized controls.
Temporary databases and private service logs stay local.

**What the first run caught.** In the first full run one test failed.
The restricted reader had already removed the unsupported conclusion
before either rule in [the historical comparison](CRJ-01-EPISTEMIC-CLOSURE.md)
could judge it. The test now checks both refusals on the current path.
It also evaluates the original lexical anchor and the dependency rule on
the same lexical evidence, using prerequisites from the full recorded graph.
Only this test changed between full runs. With `CRJ01_CLOSURE_RED=true`
the dependency rule admitted the scope on the ordinary assessment path.
A second negative run moved only the order of one assertion in a temporary
copy. It showed that the historical comparison detected the same error.
This control does not change the historical measurements or the default
procedure policy.

**Withdrawing a premise.** A temporary SQLite workspace was populated,
corrected, closed and read by a native HTTP server. Each row was delivered
twice. The first delivery returned 201, the repeat returned 200 and the
file matched its SHA-256 on both reads.

| Condition | Earlier result | Current result |
|---|---|---|
| No correction | Answer | Answer |
| Only premise superseded, no document history | Answer | Abstention with reason |
| Same correction with unchanged document version | Answer | Abstention with reason |
| Reasoning check before the correction | Answer | Abstention with reason |
| Independent complete proof remains | Answer | Answer |

**Reporting shared validation.** In the second fixture a question about
a ridge retrieved document B. A previously learned statement on the same
concept came from A. A missing statement below means that the file and
its evidence list omitted it. Each request and its repeat matched the
file digest.

| Case | Learned statement from A | Sources listed | Scope notice in file and response |
|---|---|---|---|
| Procedure reads B, validation covers A and B | Present | B and A | Once in each |
| Only A in the validation set | Absent | B | None |
| The learned statement was subsequently corrected | Absent | B | None |
| Full reference reader, validation covers both | Present | B and A | None |

The first image in this comparison added the claim while listing only B.
The intermediate image explained the extension on the procedure path.
A separate control exposed the incomplete reference source list. The
final image lists both documents whenever it cites both. A forced-method
JUnit control also checks the selected method ID across restarts.
The fixtures supply synthetic learned records. They test serving and
disclosure, with no new promotion or independent evaluation.

Reproduce the JVM controls with
`./gradlew :matrix-core:test --rerun --tests io.matrix.knowledge.RevisionDependencyTest --tests io.matrix.cognitive.report.LearnedClaimScopeTest --tests io.matrix.knowledge.EpistemicClosureRedReproduction`.
The [architecture review](CDP-ARCHITECTURE-REVIEW.md#when-can-a-procedure-cite-another-document)
describes the decision and its limits.

### Earlier verification at `8f82f545`

The [verification record](evidence/cdp-native/service-verification.json)
links the XML digests, binaries and individual service checks to their source.
The full run used `-PincludeIntegration :matrix-core:test --rerun-tasks --continue`
in an isolated copy of `8f82f545`. The native builds used `0b2eb316`.
The two revisions share application tree `fee1bad37f6260f991afa2ccdcfbc77359b788c3`.
Only the display of recall test arguments changed between them. Each of
two separate JVMs passed 104 checks and listed the same 100 query names.
The full run contains those names as well.

| Scope | XML files | Cases | Passed | Skipped | Failed or errored |
|---|---:|---:|---:|---:|---:|
| Full core with integration | 1,490 | 10,555 | 10,361 | 194 | 0 |
| Native application and configuration | 4 | 96 | 96 | 0 | 0 |
| Native diagnostics | 8 | 25 | 25 | 0 | 0 |
| Diagnostics configuration | 1 | 2 | 2 | 0 | 0 |

The full run still skips the [original 173 cases](evidence/cdp-native/reconciliation.csv).
In separate runs 163 passed, two negative controls failed as intended
and eight archived methods expanded into 23 cases with seven failures.
The 21 additional skips comprise eleven weight imports, three ONNX cases
and seven native cases including the dashboard. Each passed in its required
environment. These executions overlap. The Gradle listener recorded
10,551 cases and 190 skips. The four additional XML skips are
the same methods identified at the [earlier checkpoint](#integrated-verification-through-c8af1853).

The 96 checks in the second row include 17 against the application and
79 JVM checks of its configuration. Nine report requests matched the JVM
results. The 12 PostgreSQL checks reproduced the readiness sequence
200 → 503 → 200 → 503 while the live probe stayed available. A duplicate
tensor name disabled the affected chain. Across conflict, correction,
recurrence and recovery the available layer counts were 0, 1, 0 and 1.

Both [fast-pr](https://github.com/AlexanderNarbaev/agi/actions/runs/52276499254)
and the [documentation build](https://github.com/AlexanderNarbaev/agi/actions/runs/52276499240)
passed on `8f82f545`. Workflow conditions skipped the Web UI job and site
deployment. Browser observations below were made locally.

## Native Workbench dashboard

With a clean Chrome profile and the previous native image, the metrics
request returned HTTP 500. The image lacked serialization metadata for
coverage, question statistics and individual dimensions. The new native
test checks all three, including the explicit state of an unmeasured
dimension. The focused JVM suite now passes all nine cases.

In Chrome an injected SQLite write failure interrupted preparation
after the document had been committed. The page showed the saved source
and warning. Both assessment and next exercise returned 503. After the
fault was removed, uploading the same file retained the source ID,
cleared the warning and restored eight items. Both endpoints returned
200. Metrics returned 200 before the fault, 503 during the interruption
and 200 after recovery. No request in the repeated scenario returned 500.

## What may reuse a report key

A [native replay check](evidence/cdp-native/report-key.json) on `2f6de34e`
used a private workspace, an authorized file root and a one-sentence
document. Each row below uses the original key unless explicitly changed.
The control re-read the original file and verified its digest after every
request. The earlier [risk verdict](CRJ-01-RISK-VERDICT.md) describes the
baseline and its different result.

| Change | Before restart | After restart |
|---|---|---|
| Exact delivery | 200, same digest | 200, same digest |
| Different question | 409 | 409 |
| Level from INTRODUCTORY to ADVANCED | 409 | 409 |
| File name changed to `replacement.md` | 409 | 409 |
| Exact delivery after the conflicts | 200, same digest | 200, same digest |
| Corrected the supporting claim in the same workspace | Outside this phase | 409 |
| Same question with a new key after the correction | Outside this phase | 201, new digest and corrected text |

The first request created the report. The twelve controls followed it.
A refusal preserved the existing identity. This experiment changed a cited
claim and does not show what every unrelated workspace edit should do.

## Sensitivity of the review probes

**R-EPIS-10.** Two tests of `DecisionPathImportExemptionTest` passed in
the full `fca4d2aa` run. A planted read remains blocking in a class that
only imports the annotation. The annotated member retains its exemption.
The established baseline and OD-080 remain in effect.

**R-EPIS-11.** The [census and paired controls](evidence/cdp-native/probe-sensitivity.json)
count the current classes in JUnit XML. Eleven Java files contain twelve
classes, including `AdversarialProbeRound2Test` in the premise test file.
The full run executed 53 of 54 cases successfully. The migration requiring
a copy of the owner's database was skipped.

We first selected one method in each class. Each passed with its
original input and failed with one deliberate change. Of the other 41
methods, 40 detected the selected change. The remaining test printed
four definitions on reimport after storing three. It checked the
contents through a second read while the printed count escaped the
check. The [reimport test](../../matrix-core/src/test/java/io/matrix/knowledge/HardReviewP1DefinitionsTest.java)
now checks the displayed count and the contents of the same list.

At `f2ff174a` we ran all 53 available methods against one compiled
application with the JUnit Platform launcher. All 53 passed on their
original inputs. In private test copies, one input or reported value per
method was changed without editing any assertions. All 53 failed at
an assertion, with zero errors or skips. These are checks of sensitivity
to one selected change per method. Other faults may still escape. The
owner-store migration and independent evaluation remain outside the result.

To reproduce the comparison, select the 53 `test` entries from
`perturbed.failures` with JUnit Platform `--select-method`. Run the original
classes first. In a separate copy, replace each recorded `original`
expression with `perturbed` on the named line. Compile the eleven copies
into a separate output directory and prepend it to the same classpath.
Run the same methods in a fresh JVM. Match the failing method, assertion
type and source line against the record. A nonzero process exit alone
does not establish detection.

## VALUE_CHECKPOINT

These are local engineering and DEV results. The coordinator performed
the review. Independent scientific adjudication, per-task tokens, energy
and CI cost are NOT_INSTRUMENTED. Times are observations from the build
journal or test XML. The runs overlap in coverage and do not form a speed
comparison.

| Task and classification | Evidence and measured change | Boundary and decision |
|---|---|---|
| COG-00 · RESEARCH_INFORMATION_GAIN | [Caller check](CDP-ARCHITECTURE-REVIEW.md#which-requests-reach-the-cognitive-kernel) on the native server. One accepted observation produced two predictions. The six counters stayed fixed across agent inference, ordinary chat, streaming chat and a workbench report. | CONTINUE with additional callers. The check observes only one kernel workspace. |
| COG-02 · PRODUCT_GAIN | [Document preparation](evidence/cdp-native/assessment-recovery.json). HTTP 500 on import became 200 with an explicit warning on an injected failure, then 503 while pending. All 33 focused JVM cases passed in 1.084 s. | CONTINUE with the existing recovery policy. No retroactive certification of old imports. |
| CRJ-01.1 · PRODUCT_GAIN | [Keyed native observation](evidence/cdp-native/observation-replay.json). First delivery and repeat changed from 500 and 409 to 200 and 200. The native build took 155 s with five compiler threads and a 12 GiB heap limit. | CONTINUE with the retained format and change-of-payload conflict. No automatic retry of historical interrupted work. |
| CRJ-01.2 · ENGINEERING_MAINTENANCE | [Probe pairs](evidence/cdp-native/probe-sensitivity.json). All 53 original inputs passed in 32.343 s. All 53 deliberate changes caused assertion failures in 20.641 s. | CONTINUE with other failure modes. The owner-store migration and independent review remain open. |

## Replaying a native observation

The native service at `fca4d2aa` committed a valid observation, then returned
500 when `OutcomeSnapshot.encode` tried to serialize `CognitiveOutcome`.
The next delivery returned 409. The JVM handled that request correctly.
The new image registers the outcome and its nested record types for
reflection. The JSON format and admission rules are unchanged.

[The regression and restart controls](evidence/cdp-native/observation-replay.json)
use a fresh private database and one key. With `power=1,switch=0`, the first
delivery and the repeat return 200. Changing the assignment to
`power=0,switch=1` returns 409. After a process restart the original
episode ID still resolves, and the same conflict is refused. The native
integration test also compares the full JSON result before and after a
conflicting delivery. An input from a different domain
(`alpha=0,beta=1,gamma=0`) produced a repeatable 409 with status `REFUSED`
and no new claim. A changed assignment under that key returned a conflict
without the earlier episode. Historical interrupted requests remain subject to
the existing recovery policy. A client cannot infer from a 500 alone that
the first attempt had no effect.

## When exercise preparation fails

The Workbench receipt now keeps the saved source ID visible and explains
that practice is paused. Retry the same upload after recovery. A pending
response clears the previous form and suggested exercise. An earlier
response cannot restore them after an import or a workspace switch.
The server remains responsible for blocking learning.

Run `node --test scripts/tests/workbench-assessment.test.mjs` to exercise
the page script with a simulated DOM and HTTP responses. All five cases
failed against the previous page and passed at `738131e2`. The native
server returned HTTP 200 for `/workbench/index.html` with exactly the
tested bytes. The [dashboard follow-up](#native-workbench-dashboard) follows the same upload through a local browser.

A native multipart upload returned HTTP 500 after SQLite had committed the
source, claim and evidence. Jackson could not read the bundled assessment
file in the native executable. The HTTP handler also ran the same generator
twice. The image now registers the assessment types and the handler uses
the result of one preparation.

| Request | Result | What a client can do |
|---|---|---|
| POST `/v1/workbench/workspaces/{id}/documents` completes | 200 with `assessmentReady=true` | Use the reported counts. |
| Document committed, preparation failed | 200 with the source ID, `assessmentReady=false`, `assessmentWarning=ASSESSMENT_PREPARATION_INCOMPLETE` and zero newly prepared items | Keep the ID. The source and its evidence are available. |
| GET `/v1/workbench/workspaces/{id}/assessment` while pending | 503 with the same diagnostic | Suspend practice in this workspace. |
| Retry the same upload after repair | 200 with the same source ID and `assessmentReady=true` on success | Fetch the assessment again. Local callers can also invoke `generateAssessment`. |

SQLite schema 26 adds a per-workspace revision and a pending flag. Import
commits both with the document. A second transaction writes the complete
batch of practice and held-out items and clears the matching flag. A stale
writer, aborted row or ignored insert cannot publish a partial pair. Snapshot
format 4 carries the flag. The upgrade preserves prior content and makes
no retroactive assertion about old imports.

[Recovery controls](evidence/cdp-native/assessment-recovery.json) include a
failed native upload, interrupted and ignored inserts, a populated v25
upgrade, a cached dataset, a second workspace, restart and a snapshot
restore. The native HTTP test installs an aborting trigger in its private
database, checks the warning and refusal, removes the trigger and retries.
A refusal before the document commit does not start a new preparation.

## Model cache at startup

With no application arguments, the HTTP server checks
`models/hf_cache/qwen05b` for `config.json` and either `model.safetensors`
or `model.bin`. A missing model leaves this cache unavailable. By default
this observer neither creates a cache directory nor starts a downloader.

Set `MATRIX_HF_DOWNLOAD_ON_STARTUP=true` or
`-Dmatrix.hf.download-on-startup=true` on the server process to authorize
an attempt on a cache miss. With this option the external `hf` executable
can use its own credentials. The observer discards both output streams,
records a status code and checks the files even after exit 0. Presence of
those files establishes neither tensor validity nor model quality.

The setting has no effect on command invocations. In particular it cannot
grant `train-all` permission to download or write examples. The two
[regressions and 13 focused JVM tests](evidence/cdp-native/startup-cache.json)
used a local stand-in for the downloader. No live download is required.

The native comparison used private directories and a substitute `hf`
command that wrote distinct markers to stdout and stderr. It made no
network requests. A cache hit here means the expected files existed.

| Startup scenario | Earlier calls to `hf` | Current calls | Current result |
|---|---:|---:|---|
| Missing cache, default settings | 1 | 0 | No cache directory created |
| Missing cache, explicit false | 1 | 0 | No cache directory created |
| Present cache, explicit true | 0 | 0 | Local files found |
| Allowed, command exits 17 | 1 | 1 | `CLI_EXIT_17` |
| Allowed, exit 0 with missing files | 1 | 1 | `CACHE_INCOMPLETE` |
| Allowed by system property, files written | 1 | 1 | Completion reported |
| Top-level help with server grant | 1 | 0 | Help succeeded |
| Training help with server grant | 0 | 0 | Help succeeded |

The earlier default run copied command output into the log. The rebuilt
image logged neither marker in any of the eight trials. All six server
processes answered the live probe. No real weights were fetched.

## Integrated verification through `c8af1853`

This section preserves the earlier checkpoint. Each row below is one run. Rows overlap. The full runs used
`-PincludeIntegration :matrix-core:test --rerun-tasks --continue` in isolated
copies. The latest one used core tree `ce87f44b496c3b5170e87f8e978b269758e6854d`.
Both native executables were built at `738131e2`. The application subtree
`46ad4bb8b8efb7b373d6114bc679d1df60ed0eca` is identical at `c8af1853`. The two subsequent core
changes concern only the test fixtures.
Raw reports and generated research files remain in disposable workspaces.

| Scope | XML files | Cases | Passed | Skipped | Failed or errored |
|---|---:|---:|---:|---:|---:|
| Full core at `8ca9c7c2` | 1,483 | 10,497 | 10,309 | 188 | 0 |
| Full core at `a428e27d` | 1,488 | 10,535 | 10,345 | 190 | 0 |
| Full core at `3b868ef8` | 1,489 | 10,542 | 10,351 | 191 | 0 |
| Full core at `fca4d2aa` | 1,490 | 10,548 | 10,356 | 192 | 0 |
| Full core at `c8af1853` | 1,490 | 10,549 | 10,356 | 193 | 0 |
| Provisioned regression at `4ed27fc8` | 50 | 273 | 273 | 0 | 0 |
| Separate ONNX checks with provisioned fixtures | 3 | 3 | 3 | 0 | 0 |
| Quarkus native HTTP and build configuration at `738131e2` | 4 | 95 | 95 | 0 | 0 |
| Standalone native diagnostics at `738131e2` | 8 | 25 | 25 | 0 | 0 |
| Diagnostics configuration at `738131e2` | 1 | 2 | 2 | 0 | 0 |

The intervening full run on `2f6de34e` failed. Its 1,490
JUnit XML reports contained 10,355 passes, 193 skips and
one failure. The concurrent entry test could call the loop before its
asynchronous run had acquired the flag or after it had already returned.
At `afc17a4e`, both concurrency tests wait for the worker to enter the
first sensor read. They release it in a `finally` block and check the
result of the asynchronous run. The runtime code is unchanged. All 22
class tests and 200 repetitions of the two cases passed. Disabling the
entry guard in a private copy caused the expected assertion to fail.

The [run manifest](evidence/cdp-native/verification.json) records the source
and XML digests, process exits and individual additional skips. All 173
[original case identities](evidence/cdp-native/reconciliation.csv) still occur
among the skips. In separate runs 163 passed, two opt-in negative controls
failed as designed and eight archived methods expanded into 23 cases with
seven failures. The archive and the scientific thresholds are unchanged.

There are 20 further skips. Eleven import cases passed with local
weights and three model checks passed in isolated ONNX runs. Six HTTP
and command tests ran on the provisioned native application. A separate
pass leaves the full-run skip intact. The latest Gradle listener counted
10,545 cases and 189 skips. JUnit XML additionally records
one skipped method of `Exp002SyntheticBringUpTest` and three of
`TsetlinGranmoReferenceTest`. Passed counts agree.

Two native report tests initially failed with `output_root_unavailable`.
The default umask of 0002 made the fixture directory group-writable.
The service refused the unsafe destination. The test now creates a
private temporary directory. With the same executable and umask, both
tests passed. The runtime permission check is unchanged.

The Quarkus row includes 16 tests against the native application and 79 JVM
checks of build configuration. Separately, nine native report requests
matched the JVM outcomes, including historical proofs and refusals.
The 12 PostgreSQL checks reproduced the ready status sequence
200 → 503 → 200 → 503. The live probe remained available. In a live weight
reload exercise the chain had zero, one, zero and one available layers
through conflict, repair, recurrence and recovery. All four live probes
succeeded. No production connection or public endpoint was required.

The [fast PR workflow](https://github.com/AlexanderNarbaev/agi/actions/runs/52270219390)
and [documentation build](https://github.com/AlexanderNarbaev/agi/actions/runs/52270219366)
passed on `738131e2`. Web UI tests and site deployment were skipped by their
workflow conditions. Neither run constitutes a release.

To inspect the published evidence run `python3 -B scripts/check_cdp_evidence.py`.
With the retained directory available, append `--retained /path/to/run-root`.
The checker reads `logs/<run>.rc` and `xml/<run>/**/TEST-*.xml`. It recomputes each
XML manifest in relative path order, verifies suite counters against individual
test cases and joins conditional results by exact class and case name.
It also checks the retained failure, paired controls, page bytes and Node
reports in the `development28` directory. It
does not execute the application or regenerate a scientific baseline.

## What train-all can do

The Quarkus application now registers `train-all` in its Picocli command tree.
It prepares training inputs. The weight stage imports and counts projections
in memory. The pair stage appends eligible examples to the configured JSONL
corpus. Completing either stage says nothing about fitting a model, promoting
its output or improving predictions. The standalone diagnostics binary has
a separate command set.

| Requested operations | Arguments after the application executable |
|---|---|
| Inspect the available options | `train-all --help` |
| Download and project catalog weights | `train-all --weights-only --allow-download` |
| Append eligible pairs from recorded chats | `train-all --pairs-only --allow-write-pairs` |
| Run both stages in order | `train-all --allow-download --allow-write-pairs` |

The owner selected separate explicit permissions. A missing grant or two
conflicting stage selectors returns 2 before either operation. Automatic
training and the periodic chat trainer sit out this invocation. Downloads
use a fresh directory under `--model-dir`. The MiB selection budget uses
catalog estimates. It cannot guarantee a disk limit. A failed model or
duplicate name stops the command before the pair stage. Existing downloads
are left in place. A zero-element tensor retains its name and contributes
zero neurons.

The checked pair writer requires the recorded assistant verdict
`APPROVED` and applies the existing length and feedback filters. It keeps
prior approved context only. An unreadable input or history beyond the
10,000-record limit causes refusal before appending. Truncating a conversation
would change the learner's turn indexes. The command checks existing
keys while holding the output file lock. A retry can skip previously
completed pairs. Earlier records are read as stored. The command cannot
independently reconstruct how their original verdicts were assigned.

### What the built application caught

On the image built from `4ed27fc8`, the pair command returned 2 instead of
appending a synthetic example. The Quarkus build had discarded the handler
resolved through Picocli. Startup also tried to run an unrelated downloader
before permissions were checked. The executable was unavailable and no
weights were fetched.

The handler is now retained. During this command, startup skips automatic
model fetching, training, drop-folder monitoring and chain state writes.
The [rebuilt image test](evidence/cdp-native/training-startup.json) puts a local
downloader stub on the test path. It checks the help text, both denials,
the absence of a download attempt, one explicitly authorized synthetic pair
and the same pair after restart. The file still contains exactly one row.
All four command tests passed against the rebuilt Quarkus executable.

### Conflicting model sets

A repeated tensor name in one model invalidates the entire candidate set
for that chain. A diagnostic identifies `duplicate_tensor_name` without
echoing the key. No layer from the previous or partial candidate may
answer. A repaired file requires an explicit reload or restart. Different
models may still use the same name. The active runner holds one snapshot
of layers, source, model and native settings. A reload reads the input
even if the path, size and modification time stayed the same.

[Source and JUnit digests](evidence/cdp-native/chain-and-cli.json)
record six original chain failures and four failures to find the command.
Nine chain cases then passed. Three other model-dependent cases skipped
in this fixture-free run. The command and pair suite passed all 24 checks.
The tests used a local weight source, synthetic exchanges and temporary
storage. No real owner conversations or network downloads were needed.

## When a model is missing

[Case identities, source digests and XML manifest digests](evidence/cdp-native/imports.json)
separate the results below. The same class and method must skip when the
input is absent and pass when the input is available. This audit identified
13 methods that used to return successfully before exercising their model.
A fourteenth already reported a missing teacher. These rows overlap with
other suites. The historical list of 173 stays unchanged.

| Scope | Passed | Skipped | Failures or errors |
|---|---:|---:|---:|
| Original methods without models at `fcb4626d` | 16 | 1 | 0 |
| Explicit assumptions and a fixture discovery test | 4 | 14 | 0 |
| Wider import, command and research checks without models | 92 | 14 | 0 |
| Import with local Qwen2.5-0.5B weights | 27 | 0 | 0 |
| ONNX with Qwen and FFN16 in separate workers | 3 | 0 | 0 |
| Load classifier with FFN16 only | 2 | 0 | 0 |

### Memory and tensor identity

Four regressions exposed the original [name collision](CDP-ARCHITECTURE-REVIEW.md#which-tensor-did-the-projection-come-from).
All four passed after correction. The command check invoked the handler
directly. At `afd34968` the top-level CLI did not register `train-all`, so
this result alone cannot demonstrate a usable command.

Reading the actual shard then exposed the
cost of eagerly expanding each group of 14 signs. We stopped that attempt
before exhausting the 8 GiB heap. Its results are excluded.

The Qwen header describes 288 tensors in layers 0–23 with 357,897,216
elements. Rounding each tensor up separately gives 25,564,128 groups.
Storing 16,384 bits per group would require 52,355,334,144 bytes for the
tables alone. The new projection stores 51,128,256 bytes of signs plus
cache slots, input buffers and object overhead. A query builds and caches
its table. Accessing every table can still exhaust memory. The
[reference test](../../matrix-core/src/test/java/io/matrix/imports/BitLinearProjectorTest.java)
compares all cells of seven representative groups including a short tail.
The real shard check covers every group count and samples a query.

### Worker exit and CUDA

A combined worker crashed with exit 139. Other attempts stalled during
shutdown, including one with three successful method results. We excluded
these runs. The load classifier now runs the ONNX group in a separate
process with a 32 MiB stack and checks process exit. At both zero and four
load threads that group passed two cases and aborted one without Qwen.
The remaining research group passed 501, skipped 34 and aborted 50 in
each condition. The classifier covers 13 selected groups.

With both inputs installed, each ONNX class ran in its own test worker.
The GPU request registered the CUDA provider without fallback. This does
not establish kernel placement, speedup or the reliability of sharing one
worker across all three classes. To reproduce with local fixtures and the
CUDA libraries on the library path, run each class separately.

```bash
for test in Exp065GpuVsCpuBenchmarkTest ExpMatrix0BaselineBenchmarkTest ExpMatrix1DistillationTest
do
  ./gradlew :matrix-core:test --rerun -PincludeIntegration -Dmatrix.research.enabled=true \
    --max-workers=1 --no-parallel --tests "io.matrix.research.$test" || exit 1
done
```

## Recheck after the teacher change

[XML digests and database responses](evidence/cdp-level2/teacher-verification.json)
cover production sources at `7d679929` and the subsequent DEV control.
All counts below are scoped. The two core JVM runs overlap.

| Scope | Passed | Failures, errors or skips |
|---|---:|---:|
| Distillation and EXP-MATRIX.1, CPU teacher present | 57 | 0 |
| Brain runtime including ledger, registry, ONNX and inference guard | 67 | 0 |
| Core suite above plus developmental loop and promotion tests | 72 | 0 |
| Rebuilt Quarkus image smoke and native configuration tests | 89 | 0 |
| Rebuilt CLI binary | 25 | 0 |
| CLI build configuration | 2 | 0 |

The wider brain runtime package on [CI run 52231529047](https://github.com/AlexanderNarbaev/agi/actions/runs/52231529047)
first exposed four failures outside the focused suites. The follow-up at
`ba34842a` restored the three-field usage summary and partial-read warning,
used the existing explicit organic-role predicate and put both teachers on
a common ten-answer panel. The local package rerun recorded 1,018 cases,
997 passed, zero failures or errors and 21 skipped. Those cases require
an actual episodic log, machine state or opt-in collection. They belong
to a different module from the 173 original core skips.

The Quarkus image also passed 12 PostgreSQL checks with disposable services.
Readiness returned 503 during loss of the reactive connection. Liveness
remained 200. Readiness and the audit route returned 200 after recovery.
The CPU teacher ran. Loading the CUDA provider failed on `cudaLibraryGetKernel`
in the local CUDA runtime, so these results establish no GPU performance.
The [architecture review](CDP-ARCHITECTURE-REVIEW.md#can-practice-look-like-progress)
explains why a successful test can still record a failure to generalize.

## Accounting

The denominator is the **173 distinct skipped XML cases in 67 classes** from
the full JVM run with integration. That run contained 10,449 cases with
10,276 passes, no failures and no errors. Its historical result is unchanged.
Follow-up scopes run whole classes. They also contain methods which already
passed and may expand parameterized methods. Adding their totals to the
historical run would double count cases.

| Original cases | Prerequisite and follow-up |
|---:|---|
| 58 | Qwen tokenizer, ONNX exports and provider-dependent experiments |
| 32 | BitNet checkpoint and sufficient memory to unpack it |
| 18 | External safetensors weights, production corpus and Boolean chains |
| 44 | C library, disposable Redis, Python research opt-in, teacher model, corpus and private fixture copies |
| 10 | Seven REST requests and three CLI scenarios against the actual Quarkus image |
| 1 | The load-sensitive assertion classifier on a clean fixture-free checkout |
| 2 | Opt-in negative reproductions of unsafe assertions |
| 8 | Retired Tsetlin and H-035 experiments, including parameterized methods |

### Disposition of all original skips

| Original records | Result in follow-up scopes |
|---:|---|
| 163 | Passed after provisioning or corrections. No regular case remains unaccounted for. |
| 2 | Both deliberately unsafe assertions failed as expected. |
| 8 | Archived methods, exercised separately. The 23 expanded cases include seven failures. |

The [joined list](evidence/cdp-native/reconciliation.csv) has one row per
original skip. The [manifest](evidence/cdp-native/manifest.csv) binds scope
totals to the SHA-256 of each XML file. Negative and archive runs retain
exit code 1. Normal conditional gates remain in place. The opt-out check
left the two demo methods skipped and the opt-in run passed all four
records in their class. The load classifier completed all 13 candidate
groups in a clean fixture-free worktree. The completed support and teacher
runs passed 61 and two tests respectively.

### Post-write reliability on the report route

The owner approved the response contract for this route on 28 December.
A readback must bind the action identity, name, digest and length to the
committed file. A mismatch returns HTTP 503 with `artifact_verification_failed`.
An interrupted history append preserves the saved bytes and response status
with an explicit warning in `limitations`. An incomplete run adds no learning
payload. This does not invalidate a previous, complete observation.

Four failing checks on the previous implementation covered changed bytes,
another name with identical bytes and failed inserts at VERIFY and RETAINED.
After the correction, 152 cases in 31 XML files passed. Reproduce with
`:matrix-core:test --tests 'io.matrix.knowledge.*Report*Test' --tests 'io.matrix.cognitive.report.*' --tests 'io.matrix.actions.*'`.
The [packaged replay](evidence/cdp-native/journey.json) on the final
code revision passed all 20 checks
of `scripts/crj01-journey-demonstration.py` using the existing build in
an isolated export. An additional HTTP request with a temporary SQLite
trigger aborting the RETAINED insert returned 201. Its file matched the
digest, the warning was present, VERIFY persisted and RETAINED was absent.
The demonstration uses public development material.

### Native creation and replay of a report

An executable built with the Java sources at `d207cb6a` passed the database
checks and still returned 500 `REFUSED_WRITE_FAILED` on a real report request.
The directory contained the lock and no index. The same error occurred in
a second workspace using the H2 magnetic anomalies document without revisions.

The writer serializes its journal entry through a private Jackson mapper.
The response and its nested records also cross a JSON boundary on replay.
The fix registers these record types for construction and accessor calls in
the native image. It changes no data format, response code, consent gate
or directory policy.

The [image and XML digests](evidence/cdp-native/native-report.json) cover
11 executable checks and 79 JVM checks of native configuration. The new
`MatrixIT` test imports a temporary document, closes the writer, launches
the executable, and verifies HTTP 201, attribution, file bytes and both
index states. Repeating the request returns 200 with the same evidence and
digest. The index contains exactly the same lines.

Nine further HTTP calls exercised the [dependency cases](CDP-ARCHITECTURE-REVIEW.md#when-a-premise-disappears).
Each of three fresh databases received a current request, a historical
request and a replay of the current request. Missing and held premises
produced explained abstentions. A complete independent path kept the
answer. All nine file digests matched. The earlier view always answered.
The 12 checks of PostgreSQL failure and recovery agreed across both images.

Reproduce the executable regression with `scripts/build-native.sh --build`
and `scripts/build-native.sh --test` using the isolated services described
below. Run `scripts/verify-postgres.py --native-runner PATH OUTPUT` against
a disposable service pair. No production database is needed.

### Document replacement and restart

The owner chose abstention until separate revalidation. The original test
excluded stale citations but an empty evidence list satisfied that assertion.
The first stronger probe found an empty list. A second negative control
(`revisionRed`) demonstrated the missing reason. A packaged check then
found that even the earlier revision abstained. During successor import,
the general validator had superseded old claims before the new document
could be selected. The history check (`historyRed`) reproduced this.

On `29684c9f` automatic validation defers duplicate groups involving a
registered revision. The selected view checks repeated propositions and
support links to a predecessor. The restriction affects the reading and
its replay fingerprint. It does not edit the original claims. The earlier
procedure cannot run on a missing support set even when explicitly forced.
A question about a different document still receives an answer. A separate
review of the new evidence is required. Running ordinary validation over
the entire archive does not meet that requirement. The change does not
reconstruct overwritten history from imports made before this correction.

The [HTTP outcomes](evidence/cdp-native/revision.json) are for the same
question in an isolated workspace. After the service opened the prepared
database, current and repeated requests abstained with an explanation
and no citations. The historical request answered with one citation.
All three output digests matched. The 117 tests of `historyGreen` include
ingestion, restart, reference selection, forced refusal, missing commit
after rename and preservation of old claim records. To repeat the core
regressions, select `CRJ01H2ServedTransferTest`, `SourceRevisionSelectionTest`
and `ClosedLoopReportJourneyTest` in `io.matrix.knowledge`.

## What was corrected

* The Gradle research switch reaches the test JVM only when set to `true`.
  Leaving it absent on opt-out also protects older presence-based gates.
  The demo uses the repository script from the Gradle module, a bounded
  subprocess, a temporary directory and a required zero exit code. Previously
  a missing script could return a successful test.
* Redis tests require `MATRIX_TEST_REDIS_URI`. A configured connection failure
  fails the test. The suite closes its connections. A missing URI leaves the
  suite conditional and protects an unrelated local service.
* Experiment 347 now sorts candidate paths and shares the tensor-prefix
  lookup with experiment 344. It still requires three usable models.
* The teacher test closes ONNX session options. A native provider probe
  reproduced a stack fault inside `libonnxruntime.so` in a separate JVM.
  With a 32 MiB stack the two probes passed together. The higher reservation
  applies to tests explicitly run with `-Dmatrix.research.enabled=true`.
  CUDA registration alone does not establish GPU execution of any model.
* The two image types below have different entry points. Some tests used to
  accept expected text even if the diagnostic process exited with status 1.
  The CLI suite now checks completion, exit status and output.

## Two native products

| Target | How to verify | What it covers |
|---|---|---|
| Quarkus service and commands | `scripts/build-native.sh --build` then `--test` with isolated services | Real help, simulation, evolution and the HTTP API on loopback, in temporary working directories |
| Standalone diagnostics | `:matrix-core:nativeCompile` then `:matrix-core:nativeBinaryTest` and `:matrix-core:nativeBuildConfigTest` | Local diagnostic commands, launch, file size and configuration. No assertion of REST availability |

A GraalVM CE 25 installation was available outside PATH. The earlier search
missed it. [W49](W49-NATIVE-BUDGET.md) traced an analysis failure to the optional
PDFBox handler. The runtime dependency is now managed by the current Quarkus BOM.
The first successful build still failed at startup because Kafka loaded a
serializer by name. Quarkus generates metadata under the root native-image
directory, so the application-specific registrations have their own namespace.
The original wildcard also selected resources across the dependency classpath.
The narrower list retains application data and the SQLite library.

The first attempt to resolve reachability metadata for the separate CLI
waited for GitHub despite offline mode. The matching repository archive was
staged from Maven Central. The initial CLI build saw all 32 logical CPUs.
Its compiler was restricted to four via process affinity. Subsequent builds
set native-image parallelism explicitly.

### Executed on commit `29684c9f`

| Scope | Passed | What was measured |
|---|---:|---|
| Quarkus native | 10/10 | Seven HTTP requests and three commands on the executable |
| Native configuration in the JVM suite | 79/79 | Separate configuration and compilation contracts |
| Standalone CLI | 25/25 | Native executable diagnostics |
| Standalone build configuration | 2/2 | Separate Gradle task |
| [Native PostgreSQL](evidence/cdp-native/postgres-native.json) | 12/12 | Health, audit, loss and restoration without restarting, final outage |
| [JVM PostgreSQL](evidence/cdp-native/postgres-jvm.json) | 8/8 | Health, audit and final outage |

The [binary manifest](evidence/cdp-native/journey.json) includes sizes and
SHA-256 values. The Quarkus runner was 154,274,120 bytes. The diagnostic
CLI was 91,228,416 bytes plus the 33,000-byte management library.
GraalVM still reported deprecated and experimental options and a field
offset warning in Kafka's shaded protobuf code. External broker behavior
and deployment remain unverified. A disposable Docker subnet collision
prevented the first JVM fixture launch. It ran after the native check had
released its subnet.

## Reproduction and boundaries

Use a disposable checkout with JDK 25 and the Gradle wrapper. Run one heavy
Gradle task at a time. Native builds need GraalVM and `native-image` on PATH.
Use only isolated test credentials and a loopback Redis URI. The disposable
service setup in `scripts/verify-postgres.py` supplies PostgreSQL and Redis.
The Quarkus smoke checks expect `DB_HOST`, `DB_PORT`, `DB_PASS`,
`DB_USER` and `MATRIX_TEST_REDIS_URI`. Use a private working directory.
Keep weights, databases, logs, generated reports and test credentials out of Git.

For retries, select the exact class from the reconciliation table with
`./gradlew :matrix-core:test --tests <class> -PincludeIntegration --no-parallel --max-workers=1`.
Supply only the appropriate fixture. The C fixture uses
`scripts/w51-native-kernel-bench.sh --build-only` after compiling the module.
The Python demo needs NumPy and fastavro. The BitNet follow-up used an 18 GiB
test heap and one fork per class after 8 GiB proved insufficient. JVM stack
configuration for ONNX is separate from this heap limit. The load study
uses `-Dcrj01.loadSensitive=true` with no private model fixtures.
No direct access to a live owner database is required. Hashes were compared
before and after each private copy was prepared.

## Integration history

Direct Git connections timed out. Publication used GitHub's Git data API,
matching each complete tree to its local Git tree before updating the branch.
The commit metadata and commit IDs differ. The local integration worktree
was aligned to the GitHub history after object and tree verification. The
original implementation commits are preserved in a local archive branch. PR #111 was closed after CI rejected
the original branch prefix. PR #112 uses `feat/cdp-verification-20261227`.
The ShellCheck job scanned every shell script. Its findings included a
top-level `local`, unsafe splitting, unguarded directory changes and traps.
The cleanup functions are called by EXIT traps. Only those indirect calls have
specific warning annotations. The summary limit in `train_local.sh` became
a named constant after CI detected an increase from 271 to 272 literal
candidates. The baseline and frozen workflows were left intact.

The [intermediate fast-pr](https://github.com/AlexanderNarbaev/agi/actions/runs/52163604125)
and [documentation check](https://github.com/AlexanderNarbaev/agi/actions/runs/52163604128)
passed on `c0f9141e`. The [build correction](https://github.com/AlexanderNarbaev/agi/actions/runs/52218206154)
also passed. The [post-write change](https://github.com/AlexanderNarbaev/agi/actions/runs/52218850437)
passed on retry. The first attempt had received HTTP 429 from Maven Central
while resolving Jackson for the audit dependency of the brain runtime.
[Documentation](https://github.com/AlexanderNarbaev/agi/actions/runs/52218850461)
passed too. Both [fast-pr](https://github.com/AlexanderNarbaev/agi/actions/runs/52220692819)
and [documentation](https://github.com/AlexanderNarbaev/agi/actions/runs/52220692818)
passed at `29684c9f`. See PR checks for later revisions. No merge or release is asserted.

## How to read the retries

The [case list](evidence/cdp-native/reconciliation.csv) joins each original
class and JUnit display name to the applicable run with its prerequisite.
The wider `sourceGates11` regression returned 65 passes and five skips.
Those five cases require private SQLite, backup or event log inputs. All
five match passing XML records in `support3`. Those private copies had
already been removed for the wider regression. The
temporary-directory parameters changed the signatures of the demo and image
tests. Those joins use the method name within the class. The
[scope totals](evidence/cdp-native/scopes.json) include full classes and
the [manifest](evidence/cdp-native/manifest.csv) records the underlying XML
digests. Raw output can contain local paths and private data, so it stays local.

* The first BitNet run ran out of heap. The split retry passed 32 of 32.
  In the model group the first run skipped the three-model case. After fixing
  prefix discovery, all seven records from the two affected classes passed.
* All 82 records in the 23 ONNX-related classes passed. Of these, 58 had been
  skipped. The execution profile in OnnxRuntimeGpuTest recorded both
  CPUExecutionProvider and CUDAExecutionProvider for its probe. This does not
  characterize every operation in the research pipeline.
* Two support runs stopped responding after their last class and were
  terminated. Their XML is excluded. The teacher probe had reported a CUDA
  library mismatch. It was isolated from the database and C tests and given
  the same provider library path as the ONNX scope. The C build script now
  makes the selected mode read-only after parsing its arguments. Its
  build-only output was byte-identical to the library used in the tests.
* With `CRJ01_HF_RED=true` and `CRJ01_NECESSITY_RED=true`, the two deliberate
  assertions failed at their intended checks. One demanded certification
  without an evidence review. The other demanded refusal without deriving a
  prerequisite. Seven other tests passed in this scope. Keep the switches off
  for normal CI. A failed unsafe claim is a useful control, never a green test.
* Only for the three archived classes, an isolated JUnit launch deactivated
  DisabledCondition. Eight historical methods expanded to 23 cases, with
  16 passes and seven failures. All four synthetic DNF cases at widths 8, 12,
  16 and 20 missed the 0.70 balanced accuracy threshold. Two OR seeds and
  noisy XOR also failed. The three five-seed tests reuse the same parameter
  display names. Their split follows the five values per method in source and
  the method in each failure stack. The old H-035 comparison passing does not
  resolve the superseded hypothesis. No threshold or archive annotation changed.

Kafka's default JWT class signatures required the managed jose4j dependency
even with type-only registration. Two attempts failed during analysis before
that dependency was supplied. This change does not configure a new identity
provider or grant network authority.

## Isolation and failure handling

The Quarkus checks use a fresh working directory and a private home. The HTTP
test selects an isolated snapshot directory with the `matrix.snapshot.dir`
JVM property. The service keeps its existing default when this property is
absent. The test checks where the file was written and requires the returned
identifier to match the subsequent read. It uses test-only credentials.

With Docker images for PostgreSQL 17 and Redis 7 already cached, reproduce the
native dependency journey from the repository root with the following command.
Use an output directory that does not exist. When default Docker network pools
are exhausted, set `MATRIX_TEST_SUBNET` to an unused private subnet.

```sh
python3 scripts/verify-postgres.py /tmp/matrix-native-results --native-runner matrix-core/build/matrix-core-1.0.0-runner
```

This checks the API, denies new connections to the disposable database and
disconnects only its sessions. The administrative connection uses the other
database in that temporary container. Readiness must change to 503 while
liveness stays at 200. Reopening the database must restore readiness to 200
and audit reads in the same process. Finally the container is stopped to
check separation of readiness and liveness again. No external Kafka broker
was provided. No broker delivery conclusion follows.

The initial load classifier stalled at JVM shutdown for the reasoning
package. Its thread dump showed 18 pool threads after the main thread
finished. BrainLoopService allocated an ActionArena but had no matching
release. It now closes the arena at CDI teardown and supports scoped use in
tests. The classifier writes each worker transcript to a temporary file,
bounds the wait, rejects an abnormal exit or missing measurement, and
deletes the transcript. The interrupted run is excluded.
