# CDP native build, conditional tests and CI

Verification on 27–28 December 2026 for [PR #112](https://github.com/AlexanderNarbaev/agi/pull/112)
into `develop`. See the [architecture review](CDP-ARCHITECTURE-REVIEW.md)
for program scope and [Level 2](CDP-LEVEL2-STATUS.md) for the baseline.
The owner authorized commit, push, PR, CI and corrective work. Approval for
the wizard template was limited to the unused `RED` binding. This PR leaves owner
configuration, release permissions and evaluation rules unchanged.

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
