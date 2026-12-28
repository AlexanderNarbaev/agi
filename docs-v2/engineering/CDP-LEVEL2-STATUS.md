# CDP Level 2 integration and verification

Historical verification on local branch `verify/cdp-develop-20261227` at `befe5d51e36aa7c8af92db777ddd9c10239e63d5`.
The owner authorized both Level 2 deltas, the full core JVM run, PostgreSQL and
control 2 repair on 2026-12-27. This stage was local. The [subsequent verification](CDP-NATIVE-STATUS.md)
records PR #112, current native results and CI. The [earlier review](CDP-VERIFY-STATUS.md)
retains the original architecture inventory and pre-integration results.
The original implementation, optional patches and owner checkouts remain separate.

## Final local result

Both Git remote lookup and the GitHub CLI returned `befe5d51` for develop
after verification. The assembled distribution and the comprehensive run
use identical production sources. Only the detector fixture and handoff
files changed after packaging. No integration class was filtered out of
the last run. Its Git tree was `1afe20146052496b07be320c28ebd1c1b5261b6c`.
See the [machine-readable results](evidence/cdp-level2/run.json) for source
hashes, XML manifests, skipped suites, health responses and paired observations.

| Final scope | XML files | Test records | Passed | Skipped | Failures | Errors |
|---|---:|---:|---:|---:|---:|---:|
| Core JVM with integration | 1,477 | 10,449 | 10,276 | 173 | 0 | 0 |
| API Gateway Bridge | 12 | 51 | 51 | 0 | 0 | 0 |
| Native build configuration | 1 | 2 | 2 | 0 | 0 | 0 |

The 140 integration records across 18 classes are included in the core row.
All passed, using PostgreSQL 16, Redis 7 and Kafka 7.6 where required.
The default Kafka topics fixture used 7.9. A separate PostgreSQL 17 run
passed 17 tests. The additional run is excluded from the table. JUnit XML
contains 173 skips, including four more skipped records than the live Gradle
listener. Skips are not passes. They include owner-store, external model
and native prerequisite cases. No owner data was supplied to enable them.

The integrated tree preserves the original scientific outcome of control 2.
The separate eight-probe experiment addresses a different acquisition condition.
The first expanded run had one failed randomized detector input. The complete
repeat after its repair supplied the first row above. Generated differences
from tests that rewrite retained evidence stayed in disposable checkouts.
The private recovery directory retains reconstructed source patches, test
output deltas and original XML. Diagnostic and repeated runs remain distinct.

## What changed

* Bridge now checks a signed matching delivery before releasing a recorded answer.
  The inbox conditions the execution claim on ACCEPTED. A cancellation cannot be
  replaced by a later stale completion. A committed effect still needs an accurate
  report from the executor. The shared receiver's decision metadata, distributed
  multi-writer operation and network exposure remain outside the local proof.
* `ModelRevisionLineage.applicableTo` uses the bounded traversal shared with the
  comparison study. A matching endpoint cannot excuse a path through another
  model, epoch or environment. Conflicting declarations fail closed. This changes
  which earlier occurrences can support the current revision.
* PostgreSQL is required for the reactive readiness check and for the audit,
  event and guardrail repositories. The default host mapping is 5433, the dev
  mapping is 5432, and Compose clients use the internal postgres service on 5432.
  Host invocations can set `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASS` and
  `REDIS_URI`. Compose supplies the reactive URL alongside JDBC. An ignored
  native property purporting to exclude the driver was removed.
* The first audit read blocked a Vert.x event-loop thread. Each repository
  now shares asynchronous setup across concurrent first requests
  and allows retry after failure. Nullable event and blocked-output fields survive
  tuple construction. PostgreSQL timestamps use UTC offsets. The synchronous
  EventJournal interface still requires a worker thread. Guardrail decisions
  and the frozen ethics implementation are unchanged.
* The lease test's child process now keeps diagnostic stderr separate from its
  stdout protocol. JVM option banners previously masked acquisition of the lease.
  The assertion still requires refusal while the other process owns the lease.

### Other failures exposed by the expanded run

* Offline broker metadata stalled each send for 60 seconds and two attempts
  exhausted the drain test's 120-second timeout. The producer now waits at most
  five seconds for metadata or buffer space per send. This local engineering
  choice can reject a publish sooner when the broker is slow. Local replay and
  drain remain available. Neither is proof of delivery or a durable retry queue.
* A four-writer test reproduced offsets pointing at a different replayed event.
  Allocation, replay insertion and drain insertion now share one lock. The lock
  is released before publication. The embedded Avro schema is byte-identical.
  The end-to-end fixture now gives each test its own topic, waits for the expected
  batch and scopes its database count to the producing instance.
* Classic and ReAct loops used the enum position of SAFETY against a snapshot
  in configured order. A single high safety driver was ignored. Both modes now
  match by configured type, retain the strict threshold and preserve snapshot
  order. The ReAct trace names the corresponding driver and uses a fixed locale.
* A randomly generated "normal" truth table was all zeros. The resulting warning
  was correct. The test now enumerates all 254 nonconstant three-input tables
  and retains both constant-table controls. Detector behavior is unchanged.

## Control 2

The [preregistered condition](CRJ-01-HF-STAGE2-PREREGISTRATION.md) **still fails**.
The original test, fixtures, grading rule, partition and retained evidence have
not been edited. The rerun produced the same control 2 row as the previous local
run, including seven probes. The last P2 is the only observation after the switch
that can distinguish regimes. The startup snapshot rejects it. The old model
remains unanimously wrong at P2 and P3. Reserved P1 and P8 are invariant.
Controls 3 and 10 still contain NOT_EXECUTED rows.

A separate follow-up used the INCLUDED prior and the original seven requests.
The initial failure reproduced with a witness sampled at the probe. Two admitted
values at the same input were pooled as if simultaneous. That excluded every
deterministic member and caused the next request to be refused.

The kernel now withholds that family verdict. In the explicitly enabled HF
research path the existing issuer can grant one repeat on the next ordinary
request. The kernel checks the distinct pre-discrepancy, discrepancy and repeat
occurrences against their applicable admitted acts. The new epoch begins at the
first confirmed discrepancy, with the existing family reopened. The experiment
does not supply a regime label, trigger time or gold answer to the decision path.
The investigation charges every discrimination, including repeats at the same
input. A pending candidate cannot bypass exhaustion.

| Separate follow-up, eight actual probes per arm | P2 standing in order | Epoch after restart | Observed inputs unanimously wrong |
|---|---|---|---|
| Sampled at the probe | admitted, admitted, admitted | e2 | none |
| Startup snapshot | admitted, rejected, rejected | e1 | P2, P3 |
| No reading | none, none, none | e1 | P2, P3 |

All arms have the same primary answers. Reserved requests spend no probes.
Denial of the eighth grant leaves the epoch at e1. Reopening the whole family
removes the old unanimous errors. It does not demonstrate identification of the
new rule, correct prediction, production independence or generalization.
The separate conditional fixture uses a synthetic independent channel. A physical
authority with trustworthy occurrence binding, revocation, evaluator isolation
and a stated failure model remains open. No new DESIGN-58 level is claimed.

### The eighth grant in control 10

Two services in a single JVM can share the process writer lock. Each has its
own kernel. The old test issuer counted the decisions the kernels had already
recorded. After seven probes the first service bound the eighth authority,
then paused before recording the decision. The second still saw seven
decisions. Both requests returned 200. After reopening SQLite we counted
nine permitted probes and nine observation records.

The [follow-up fixture](../../matrix-core/src/test/java/io/matrix/cognitive/HypothesisFormationStage2ControlsFollowupTest.java)
now reserves a sequence number in the arm database before it binds an
authority. Only the first eight reservations can issue grants. The sequence
counts attempts. Actual probes are counted separately by the instrument
and cross-checked against the execution records and observed episodes.

| Synthetic control after seven probes | Issued | Permitted | Observations after reopening | Result |
|---|---:|---:|---:|---|
| Two kernels, first binding held open | 8 | 8 | 8 | First request 200, competing request 409 |
| Exception after binding, before decision | 8 | 7 | 7 | Injected failure 500, next request 409 |
| Two different keys on one kernel | 8 | 8 | 8 | One 200 and one 409. Each key replays its own outcome after restart. |

An interrupted reservation stays spent. An issued authority alone proves
neither permission nor execution. The interruption here is an injected
exception, followed by closing and reopening the stores. A separate writer
lock test waits for the child JVM to finish opening its store and checks
its PID against the recorded owner. It tests refusal of a second process
and recovery after killing the holder.

[Source and result digests](evidence/cdp-level2/grants.json) retain the
two failures against the previous issuer. The extended run passed 217 of
218 cases in 25 JUnit XML files. The skipped opt-in control ran separately
with `CRJ01_HF_RED=true`. Its assertion that the system certified a family
without a review failed as intended. Three further runs of the four grant
and eight writer-lock checks on two logical CPUs yielded identical grant
rows. The earlier seven follow-up records matched. The historical control
2 failure and the unexecuted labels in controls 3 and 10 still stand.

To reproduce, set `CRJ01_HF_CHAIN_A_EVIDENCE_PATH`,
`CRJ01_HF_STAGE2_CONTROLS_ROWS_PATH` and `CRJ01_HF_MATCHED_ROWS_PATH` to a
fresh absolute directory. Use a disposable checkout and JDK 25.

```sh
./gradlew --no-parallel --max-workers=1 -PincludeIntegration :matrix-core:test --rerun-tasks \
  --tests 'io.matrix.cognitive.HypothesisFormation*Test' \
  --tests 'io.matrix.cognitive.DynamicWorldAdaptationServedTest' \
  --tests 'io.matrix.cognitive.WorldModelRevisionServedTest' \
  --tests 'io.matrix.cognitive.ActiveDiscoveryServedTest' \
  --tests 'io.matrix.cognitive.CognitiveConcurrencyTest' \
  --tests 'io.matrix.cognitive.CognitiveStoreConcurrencyTest' \
  --tests 'io.matrix.cognitive.CognitiveWriterLockTest' \
  --tests 'io.matrix.cognitive.CognitiveRequestLifecycleTest' \
  --tests 'io.matrix.cognitive.CognitiveServiceIdentityTest' \
  --tests 'io.matrix.cognitive.IdempotencyRegistryTest' --tests 'io.matrix.crj.hf.*'
python3 -B scripts/check_cdp_evidence.py
```

The eight-grant limit belongs to this synthetic experiment with one world
per new database. Production probe policy, network authority and historical
data are unchanged. This run establishes no multi-node quota.

## Evidence

Local evidence is retained outside the source tree in the sibling `level2/`
directory. The report uses Gradle JUnit XML from fresh runs. The interrupted
first attempt and focused repeats are kept separately. Gradle runs were
serialized with one worker and one test fork, a maximum 8 GiB test heap and
four logical processors. Heavy tests ran in separate disposable worktrees
because some fixtures write under the historical evidence tree.

Run `python3 scripts/verify-postgres.py NEW_DIRECTORY` after packaging to exercise
the local JVM with fresh loopback services, cached PostgreSQL 17 and Redis 7
Alpine images, temporary storage and no owner volumes. On hosts without an
available default Docker pool, set `MATRIX_TEST_SUBNET` to an unused local subnet.
The script checks live, ready, combined health, two audit reads, a missing entry
and a deliberate PostgreSQL outage. It removes the services after inspection.

### Reproduction and interpretation

The 84-file input from [CDP-VERIFY](CDP-VERIFY-STATUS.md) has Git tree
`f92c07a29e0285dae1dcef41dd4c18774626da01`. Apply `integrated.patch`
to the clean develop commit at the top of this report, or apply
`after-verification.patch` once to that exact input. Both include the two
authorized proposals. Avoid applying any of the optional patches again.

The package uses JDK 25 and Gradle 9.6.0 with a read-only secondary dependency
cache. The local build used `assemble :matrix-api-gateway:installDist -x test`.
The default core test task excludes integration classes. The comprehensive
run uses `-PincludeIntegration :matrix-core:test --rerun-tasks` with cached
Docker images. It also excludes the separate native scopes.
The configuration task requires no native runtime. The executable test task
was blocked at that point. The search missed GraalVM outside PATH. The
[subsequent verification](CDP-NATIVE-STATUS.md) distinguishes the Quarkus runner
from the standalone CLI and records the executable tests.

The first diagnostic run stopped before XML emission. A complete default JVM
run at tree `2249efcf409e085b7971adcf55288beffcdf3f4a` had 10,132 passes,
173 skips and no failures or errors in 1,459 XML files. It predates the
Kafka, driver and test-fixture fixes. Its counts do not enter the final totals.
The control 2 row and the eight-probe follow-up came from a separate targeted
run with evidence output directed to a fresh directory.

The service test used real disposable databases. Both clean deployments of
the final package produced byte-identical check records. The two list reads
returned 200 and the absent ID returned 404, replacing three 500 errors.
Ready returned 200, then 503 after database shutdown. Live stayed at 200.
This demonstrates local dependency handling. The operator still has to provide
the service and credentials. No live database was migrated or made public.

Earlier in this verification, the packaged report journey passed 20 checks.
The served lifecycle, packaged Bridge and confirmation laboratory passed 19,
29 and 58 respectively. Those journeys use acceptance doubles for Redis.
The W45 interruption journey passed 37 checks with real disposable Redis and
PostgreSQL. Its durability subject is still SQLite. Chain isolation passed
32 checks and its negative controls passed 19. All 15 formal specifications
passed. These checks are reported separately from JUnit.
