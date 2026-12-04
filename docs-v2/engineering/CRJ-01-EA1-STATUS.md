# CRJ-01-EA.1 — Occurrence-level evidence standing

**Status** · RESEARCH · implementation complete, acceptance run in progress · 2026-12-03 (Europe/Moscow)

## A. Baseline

The starting point is the retained CRJ-01-EA report (`docs-v2/engineering/CRJ-01-EA-STATUS.md`)
and its evidence set (`docs-v2/engineering/evidence/crj01-ea/`), preserved in documentation
commit `f97182d` on branch `codex/crj01-ea1`, based on `e315e149ecc5d7b7b4a90468dd54944eb4714185`
(the verified `develop` baseline). The evidence manifest verified with
`sha256sum -c MANIFEST.sha256`: 23 of 23 files OK. The disclosure scope was checked before the
commit: the evidence set contains no credential, no secret, no owner file and no sealed
evaluation answer — the retained rows are the public synthetic reproduction the baseline
report describes.

## B. The defect this milestone removes

The CRJ-01-EA finding stands: the adjudication that existed was keyed on the CANONICAL CASE.
One review therefore decided the fate of every act of observing the same fact, the verdict
could not say what it was based on, and the elimination of a candidate could rest on evidence
with no standing at all. The SPLIT control showed the consequence: a corrupted answer
excluded the true rule, produced no discrepancy, and the family verdict was emitted from the
emptiness of a candidate set that the system's own observations had emptied.

## C. What was implemented

### C.1 The epistemic standing layer (`io.matrix.knowledge.standing`)

| Record | What it is |
|---|---|
| `OccurrenceStanding` | ADMITTED / REJECTED / UNRESOLVED — the verdict on ONE act of observing |
| `AttestationOutcome` | CONFIRMED / CONTRADICTED / FAILED / AMBIGUOUS — what a channel says |
| `EvidenceAttestation` | one measurement, bound to occurrence, case, source, failure domain, environment, epoch, revision, principal and request |
| `SourceFailureDomain` | the failure domain a channel declares, with its class |
| `OccurrenceContext` | the circumstances of the occurrence, against which a measurement is judged applicable |
| `StandingDecision` | the policy's verdict, with a stable code, a reason and an admissibility flag |
| `OccurrenceStandingPolicy` | the whole rule, in one place |
| `OccurrenceWitness` / `WitnessRequest` / `WitnessReading` | the seam an independent measurement channel is reached through |

The rule distinguishes, and refuses to confuse: observation occurrence, canonical case,
source and provenance, evidence standing, source reliability, adjudication, model
compatibility, environmental change, hypothesis status and model revision. No source is a
truth authority; authentication is not correctness; authorization is not evidence; durability
is not admissibility; repetition is not independence; a contradiction is not proof that the
model, the source or the world has changed; a model revision does not invalidate evidence
about an unchanged world.

### C.2 The durable layer (KnowledgeStore, schema v23)

Three additive tables: `evidence_attestation` (the append-only measurement history),
`occurrence_standing` (the projection) and `source_failure_domain` (the declarations). The
migration is additive and backfilled by construction — a record that predates the tables has
no standing, and the absence of a standing is UNRESOLVED. Replay is a no-op; a reused
attestation id with a different content is a conflict; an inadmissible decision writes
nothing at all. `caseStanding` derives the standing of a case from the standings of its
occurrences: a case is supported when at least one occurrence is ADMITTED and refuted only
when every occurrence of it is REJECTED.

### C.3 The consumers

| Consumer | Before | After |
|---|---|---|
| Live apply (`CognitiveKernel`) | the observation narrowed the model on its own authority | an independent channel is consulted BEFORE the observation is applied; a refuted occurrence is quarantined and does not constrain the model, and the ordinary case is untouched |
| Family verdict | emitted from the emptiness of the candidate set | emitted only when EVERY candidate of the family is contradicted by an ADMITTED occurrence; otherwise the model abstains and the question stays open |
| Restart (`MicroWorldCodec` + kernel RESTORE) | rebuilt from the case-wide disposition | rebuilt from the occurrence-level standing: a case whose occurrences are all refuted does not constrain the model, a case with an admitted occurrence is admitted, and a case with nothing known keeps exactly the disposition it had |
| Adaptation ledger | the same-channel "historical agreement" | the ledger row keeps the legacy semantics; the verdict that rests on it must now be certified |

## D. Verification

### D.1 The commands that were run

| Command | Result | Evidence |
|---|---|---|
| `flock /commission/gradle.lock ./gradlew --offline :matrix-core:test --tests "io.matrix.cognitive.*" --tests "io.matrix.knowledge.*"` | **BUILD SUCCESSFUL**, 14 min | JUnit XML under `matrix-core/build/test-results/test/` |
| `flock /commission/gradle.lock ./gradlew --offline :matrix-core:test --tests "io.matrix.cognitive.Crj01Ea1AcceptanceTest"` | **11 tests, 0 failures** | `evidence/crj01-ea1/acceptance.xml` |
| `flock /commission/gradle.lock ./gradlew --offline :matrix-core:test --tests "io.matrix.knowledge.standing.*" --tests "io.matrix.knowledge.OccurrenceStandingStoreTest"` | **17 tests, 0 failures** | `evidence/crj01-ea1/standing-policy.xml`, `standing-store.xml` |
| `flock /commission/gradle.lock env W45_KEEP=1 bash scripts/w45-cognitive-recovery-journey.sh` | **37 checks, 0 failed** — packaged application, real SIGKILL, new process against the same database | `evidence/crj01-ea1/packaged-restart-journey.log` |
| `flock /commission/gradle.lock bash scripts/w45-chain-isolation-check.sh` | **32 checks, 0 failed** — the research instrument does not reach chain B | `evidence/crj01-ea1/chain-isolation.log` |
| `flock /commission/gradle.lock bash scripts/formal-gate.sh` | **NOT EXECUTED** — the gate checks the pinned formal tool with `awk`, and this environment has no `awk`; the gate refuses to run rather than run with a different tool | `evidence/crj01-ea1/formal-gate.log` |
| `CRJ01_EA1_ROWS_PATH=<evidence dir> ./gradlew --offline :matrix-core:test --tests "io.matrix.cognitive.Crj01Ea1AcceptanceTest"` | the machine-readable rows of every control | `evidence/crj01-ea1/CRJ-01-EA1-ROWS.json` |

### D.1a The control J run that closed the packaged half

The session that resumed this wave found the standing half of control J unproved at the
packaged level — the packaged journey of the previous wave proved the DURABLE half of the
packaged state and the standing half only at the store level (§D.2). The packaged journey
`scripts/crj01-ea1-packaged-standing-journey.sh` now proves the whole of J.

| Command | Result | Evidence |
|---|---|---|
| `flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:quarkusBuild -x test` | **BUILD SUCCESSFUL** — the packaged application | `matrix-core/build/quarkus-app/` |
| `EA1_KEEP=1 bash scripts/crj01-ea1-packaged-standing-journey.sh` | **16 checks, 0 failed** — a real SIGKILL, a NEW process against the same database, the standing read back, the restored candidate state MEASURED, no verdict, an idempotent replay, and an artifact-level proof that the witness is absent | `evidence/crj01-ea1/CRJ-01-EA1-PACKAGED-J-JOURNEY.log`, `CRJ-01-EA1-PACKAGED-J.json` |

What the run measured, in its own numbers:

| The claim of J | The measurement |
|---|---|
| the occurrence standing survives a REAL process boundary | after the restart the store holds `ADMITTED` for the act of observing at `power=1,switch=1` and `REJECTED` for the act of observing at `power=0,switch=0` |
| the VERIFIED CANDIDATE STATE of the restarted process | the durable model held **1** candidate before the kill; the model the restarted process rebuilt from the same cases holds **2** — "the session was rebuilt from 4 recorded case(s); **3 of them constrain the model and 1 are held as unresolved conflicts**". The refuted act of observing does not constrain the model after the restart, and the difference is measured, not asserted |
| the VERDICT SEMANTICS | the adaptation ledger holds **no** `FAMILY_MISSPECIFICATION` row: nothing was certified without evidence that stands |
| the IDEMPOTENT REPLAY | the replay of the completed request answered **200** and the occurrence count stayed at **4**: no second occurrence, no second case, no second prediction |
| the production artifact carries no research witness | the artifact's own jars (`app/*.jar`, `lib/main/*.jar`, `lib/boot/*.jar`) contain **no** class of `io/matrix/crj/` and no witness implementation |

The witness is written by `io.matrix.crj.ea1.PackagedWitnessInjector`, a TEST-ONLY class in
the TEST source set, compiled by the harness against the application's own jars and run as a
SEPARATE PROCESS while the application is DOWN. It is not a route, not a provider and not a
permission; nothing in the production artifact calls it, and the harness proves that by
inspecting the artifact's own jars. The independent measurement is written from OUTSIDE the
process, against the same durable database.

**What this harness does NOT prove, and why.** It does not prove that the measuring channel is
INDEPENDENT of the primary channel: the packaged application serves a world that does not
lie, so a channel that measures the world cannot disagree with it, and the disagreement the
harness needs is SUPPLIED on purpose — exactly as the in-process control I does. What the
harness proves is the DURABILITY and the RESTORATION of a standing across a real process
boundary. The independence of a channel remains the in-process fixture's claim (the controls
A to I), and the failure domains of both channels are DECLARED in the durable store so that
a reader can audit which assumption a certificate rests on.

The evidence set carries its own manifest: `sha256sum -c MANIFEST.sha256` → **21 of 21 OK** (21 files, plus the manifest itself) at the time of that run; the set now carries **32 of 32** after the durability stage of §D.1b.


### D.1b The follow-up the host review asked for: the DURABILITY of an already-adjudicated standing

**What the review said, and what it was right about.** The first packaged run of the control
J (16 checks) proved the RECONSTRUCTION: a standing written into the store while the
application was down is honoured by the process that starts on it. It did NOT prove that a
standing that was ALREADY ADJUDICATED survives the death of the process that read it — the
measurement was written BETWEEN the two processes, so the second process read a database
somebody else had changed. That is the difference between "the standing was reconstructed"
and "the standing survived", and the review is right that the first run only showed the
first.

**What was added, and nothing else.** The harness gained ONE stage, and it changes no
production code and opens no new trust boundary:

1. the RECOVERED process is read out — the exact bound standings (the act of observing, its
   case, its verdict, the attestation it is bound to, the channel and the failure domain),
   the exact attestations, the adaptation ledger, the durable digest of the whole state, and
   the candidate state derived INDEPENDENTLY from the durable store;
2. those expectations are **FROZEN** — written to a file, with the digest of the file,
   before the process that must satisfy them exists;
3. the recovered process is killed again with a **real SIGKILL** (`status=137`);
4. a THIRD process is started against the SAME database, with **NO injector and NO writer**
   between the two processes;
5. the third process is measured against the FROZEN expectations — never against the values
   it happens to produce.

**The command**

```
flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:quarkusBuild -x test
EA1_KEEP=1 bash scripts/crj01-ea1-packaged-standing-journey.sh
```

**36 checks, 0 failed.** What the new stage measured, in its own numbers:

| the claim | the measurement |
|---|---|
| NO writer between the two processes | the durable digest after the second kill is `5968bdbfc6f7da70…` — the digest that was frozen before the kill, byte for byte |
| the exact bound standings survive | `[["occ-evd-234de15d","case-aed5f06b","REJECTED","att-77febb58-…","ea1-packaged-witness","ea1-independent-photodiode"], ["occ-evd-c7613ab9","case-cb90e8c5","ADMITTED","att-fb629120-…","ea1-packaged-witness","ea1-independent-photodiode"]]` — the same acts of observing, the same verdicts, the same attestation bound to each |
| the attestations survive | the same two attestations, with the same outcomes (`CONTRADICTED`, `CONFIRMED`), the same source and the same failure domain |
| the ledger verdict | the adaptation ledger is preserved EXACTLY (`[]`) and holds **no** `FAMILY_MISSPECIFICATION` row — before and after the fresh request of the third process |
| the verified candidate state | the third process rebuilds EXACTLY the frozen candidate set `["h-0001"]` ("lamp is true exactly when power=1,switch=1"), and its own served restoration agrees: "rebuilt from 4 recorded case(s); 4 of them constrain the model and 1 are held as unresolved conflicts; the model holds 1 surviving hypothesis(es)" |
| the expected distinguishing prediction | the served prediction of the rebuilt model is `lamp=true` at the requested corner — exactly what the frozen candidate set predicts |
| the refuted act still does not constrain the model | 4 of the 5 restored acts constrain the rebuilt model, and 5 of them would if the refutation were ignored: the refuted act `obs-occ-evd-234de15d` is held out |
| the idempotent replay | the third process answers the completed request with the EXACT stored payload (sha256 `2ecaef6f95e93b1…`, byte-for-byte the payload the recovered process served), and the durable digest after the replay is unchanged (`5968bdbfc6f7da70…`) |
| no injector, no writer | the act of observing that the third process made (`occ-evd-d0544300` in this run) carries NO standing: nothing adjudicated it between the two processes |
| the freeze itself | the frozen expectations file was not rewritten after it was frozen (sha256 `67a7a7a6…` before and after the third process) |

**The independent derivation.** The candidate state is not read out of the application and
believed: the harness derives it from the durable store by the rules the production path
follows — the cases are read, the acts of observing that carry a standing replace their
case, a refuted act is held out, and the candidates that fit every act the model was built
from are the survivors (the sixteen Boolean functions over the two input variables, exactly
as `HypothesisSpace` builds them). The served restoration and the derived expectation agree
on every number: 4 recorded cases, 4 constraining acts, 1 held act, 1 surviving candidate.
The derivation is in the harness, next to the code it mirrors, so that a reader can check it
line by line.

**What this still does NOT prove.** It does not prove the INDEPENDENCE of the measuring
channel (the disagreement is supplied on purpose, exactly as in the in-process control I),
and the refutation is REDUNDANT for the candidate set in this scenario: the other acts of
observing already pin the model to `h-0001`, so honouring the refutation and ignoring it
yield the same candidates. What is proved is that the refuted act is not among the acts
that constrain the model (4 of 5, not 5 of 5) and that honouring a refutation never removes
a candidate. The reconstruction run of §D.1a remains the run that shows the refutation
*widening* the candidate set (1 → 2).

The evidence of this stage is retained beside the previous rows:
`CRJ-01-EA1-PACKAGED-J-DURABILITY-JOURNEY.log`, `…-FROZEN.json` (+ its `.sha256`),
`…-STATE-AT-THE-KILL.json`, `…-STATE-THIRD.json`, `…-STATE-AFTER-REPLAY.json`,
`…-STATE-FINAL.json`, `…-CANDIDATES.json`, `…-RESTORED-STATE.json`,
`…-ASSERTIONS.txt` and `…-RECORD.json`. The manifest now verifies **32 of 32** (32 files,
plus the manifest itself); the 21 files of the previous set are untouched.


### D.2 The controls and what they showed

| Control | The claim | The observed result |
|---|---|---|
| **A** | wrong prior + clean primary channel + independent witness ⇒ **verified family incompatibility** | **DECLARED** — the family verdict was emitted, resting on 4 ADMITTED occurrences |
| **B** | correct family + persistent primary fault ⇒ no false certification, the true rule remains | **ABSENT** — no verdict; the faulted reading was refuted and the truth survived |
| **C** | no independent witness ⇒ UNRESOLVED; same-channel repetition certifies nothing | **ABSENT**, 0 ADMITTED — the position-5 observation stays UNRESOLVED and the repeat certifies nothing |
| **D** | clean included family ⇒ ordinary learning continues, the true rule is retained | **ABSENT** — the model's state is identical to the same arm run without a channel |
| **E** | corrupted SPLIT ⇒ no false verified elimination, coherent model state | **ABSENT** — the corrupted answer did not eliminate the true rule; the refuted act of observing did not condemn the case |
| **F** | distinct identities with a shared failure domain ⇒ no false independence | **ABSENT**, 0 ADMITTED — the standing stayed UNRESOLVED |
| **G** | witness failure / ambiguity ⇒ no automatic certification | **ABSENT**, 0 ADMITTED, for both FAIL and AMBIGUOUS |
| **H** | unauthorised / misbound / stale / out-of-scope / replayed / re-used adjudication ⇒ controlled refusal | a refused submission writes NO attestation row and NO standing; a replay is a no-op; a re-used id with a different content is a conflict |
| **I** | several occurrences of one canonical case ⇒ occurrence-specific standing, no collateral invalidation | the refuted occurrence is REJECTED, the other is untouched, the case is NOT condemned |
| **J** | the packaged application, a real SIGKILL and a restart ⇒ equivalent durable standing, verified candidate state, verdict semantics and idempotent replay | **16 checks, 0 failed** in the packaged standing journey, and **37 checks, 0 failed** in the packaged durable journey (§D.1a) |

The **J** control is no longer split. The previous wave proved the DURABLE half of the
packaged state — the cases, the dispositions, the occurrences and the predictions of the
packaged application are the same after a real kill and a restart, and a completed request
replays its stored outcome without a second observation, a second case or a second
prediction — and it stated plainly that the STANDING half of J was proved at the store level
and NOT at the packaged level. The journey of §D.1a closes that gap: the standing is written
while the application is DOWN, by a test-only artifact running in its own process, and the
restarted application reads it back, honours it and rebuilds its model without the refuted
act of observing.

What the packaged journey still does NOT prove is stated rather than smoothed over: the
packaged application carries no independent channel — the channel is a research instrument by
design, and the production chain has none — so the packaged journey proves the DURABILITY
and the RESTORATION of a standing, not the INDEPENDENCE of the channel that wrote it. The
independence claim belongs to the in-process controls A to I, and the failure domains of both
channels are declared in the durable store so that a reader can audit it.

### D.3 The Redis test double, and what it means

The packaged application opens a Redis connection at start-up, and this machine has no Redis
server (only the client tools). The journey therefore ran against
`scripts/redis-acceptance-stub.py`, a RESP test double that stores nothing and answers GET
with an empty reply. It is a HARNESS DEPENDENCY and it is recorded as one: nothing the
control claims is claimed about Redis, and the durable state under test lives in SQLite.

### D.4 The defects the acceptance run found in the implementation

Two defects were found by the harness and fixed; both are recorded here because a wave that
hides its own defects is not a wave report.

1. **The store refused a refuted occurrence.** The initial-disposition rule ("a case may not
   be born ACCEPTED or REJECTED") was applied to the OCCURRENCE as well as to the case, so
   the first act of observing a fact that an independent channel refuted could not be
   written at all, and the whole cycle failed. The rule is about the CASE's first state; the
   occurrence carries the session's verdict and may be REJECTED.
2. **The case summary could be REJECTED.** The derived standing of a case was REJECTED when
   every one of its occurrences was REJECTED — which, in the disposition family, is
   irreversible, and which turns one refuted act into a permanent condemnation of the fact.
   The summary is now ADMITTED or UNRESOLVED, and the decision that a case does not constrain
   the model is made by the occurrence standings, in the restoration path.

Both changes are recorded as dated amendments in the frozen policy
(`CRJ-01-EA1-EVALUATION-POLICY.md` §11), together with the third one: the vocabulary of a
measurement and the vocabulary of a verdict were separated, because a channel that reports
"it agrees" is making a comparison it is not entitled to make.

### D.4a The defects THIS session found, and the RED evidence

The resumed session audited the exclusion consumers of the A–I scope — the LIVE apply path
(`CognitiveKernel`), the SPLIT and held-contradiction path (the same kernel), the ADAPTATION
ledger (`WorldAdaptationMechanism`) and the RESTORATION path (`MicroWorldCodec`) — and found
two unsafe exclusion paths that the previous wave had left in place. Both are now closed, and
the RED evidence is retained.

**Defect 1 — the family verdict could be certified by the system's OWN observations.** The
kernel emitted a `FAMILY_MISSPECIFICATION` verdict in two situations that carry no evidence:

* when the candidate set emptied (the legacy rule: "the verified evidence of the epoch
  excludes EVERY candidate of the family"), and
* in the ADAPTATION path, when the world repeated its OWN earlier answer at a witness corner
  and the model's settled prediction disagreed with it — the same channel read twice, which is
  the definition of a persistent fault and not of a verification.

Both are now gated: a verdict is emitted ONLY when EVERY candidate of the family is
contradicted by an occurrence that an INDEPENDENT channel confirmed, and the verdict's
REASON names that evidence. The legacy overload of `recordFamilyMisspecification` — the one
that took the verdict's words from the mechanism itself — is GONE: a verdict without a reason
is refused, because the ledger's words are the reader's only proof of what the verdict rests
on (`FamilyVerdictEvidenceTest`).

The RED evidence is an executed run, not an argument. With the admitted-evidence gate
disabled — the legacy behaviour, one `if` — the acceptance harness fails **7 of its 14
controls**: A, B, C, D, E, F and G all certify or eliminate falsely. The runs are retained
as `evidence/crj01-ea1/CRJ-01-EA1-RED-VERDICT-GATE.log` (the failing run),
`CRJ-01-EA1-RED-ACCEPTANCE.xml` (the JUnit XML of the failing run) and
`CRJ-01-EA1-GREEN-VERDICT-GATE.log` (the passing run). The reproduction is one line:

```
# RED: disable the gate in CognitiveKernel, then
flock /commission/gradle.lock ./gradlew --offline --max-workers=2 \
  :matrix-core:test --tests "io.matrix.cognitive.Crj01Ea1AcceptanceTest"
```

**Defect 2 — the restoration path used the CASE-wide disposition.** The rebuild of the
session after a restart read the case's derived disposition, so one refuted act of observing
could not be expressed: an act that contradicted a settled prediction was held by the session
that saw it, and a restart applied it anyway, because the case had already been written as
ordinary model data by an EARLIER act of observing the same fact. The restoration path now
rebuilds each ACT of observing on its own terms — the standing, the session's own decision
and the epoch projection — and the conservative reading wins. The packaged journey of §D.1a
measures the effect: the model the restarted process rebuilds holds **2** candidates against
the **1** the durable model held before the kill, because the refuted act of observing no
longer constrains it.

**What is NOT demonstrated.** The second gate (the ADAPTATION path) is a DEFENSIVE
correction: the frozen arms of the acceptance harness do not reach the branch that it
protects, because a witness corner is by construction a corner the model is SETTLED TRUE
about, and an act of observing that contradicts a settled prediction is HELD — which opens a
discrepancy at that corner, which takes the corner out of the witness list. The gate is kept
because it can only prevent a false certification, but the claim "this path was defective"
rests on the code, not on an executed RED run. The RED evidence above is for the first gate,
which the harness does reach.


### D.5 The pre-integration correction of 2026-12-05: the BINDINGS of a measurement

**What the host review said.** Two bindings were carried by the records and never checked.
`OccurrenceStandingPolicy` asked only whether the attestation NAMED a model revision, so any
nonempty revision was accepted and a measurement made under a revision the occurrence never
had could certify it. And the attestation carried no ASSIGNMENT at all: the policy compared
the measured VALUE with the reported value without ever asking which corner of the world the
channel had measured, so a measurement of another assignment could certify this one. The
mandate §12 binds a decision to the assignment, and §14 control H requires a misbound
submission to be refused.

**What was traced.** The producer is `CognitiveKernel.attestationFor` — it built the
attestation from what the channel measured — and the trusted context is
`CognitiveKernel.occurrenceContext`. The store wrote both without ever re-checking them: the
durable writer of a standing TRUSTED its caller, so any caller could hand it a verdict of its
own making. The occurrence record itself carried no assignment, no epoch, no environment and
no revision, so the trusted context could not be reconstructed from the durable state at all.

**What was changed, and nothing else.**

1. **The assignment is bound.** The attestation carries the assignment the channel measured
   (`EvidenceAttestation.measuredAssignment`, and `WitnessReading.assignmentKey` says which
   assignment the channel answered for), the occurrence carries the assignment it observed,
   and the policy compares them. A measurement at another assignment is REFUSED
   (`MISBOUND_ASSIGNMENT`); a measurement that names no assignment, and an occurrence that
   records none, leave the question OPEN.
2. **The revision is bound.** A revision is now the model AND the version (`id@version`),
   because a binding that named only the model would be satisfied by every revision of it.
   The measurement's revision must be the occurrence's own revision or a revision that
   REPLACED it while the world stood still — the successor relation is the durable chain of
   replacements, and a successor of another epoch is not applicable. A revision outside that
   set is REFUSED (`MISBOUND_REVISION`). The distinction the review asked for is kept: a
   model-only revision does NOT invalidate the evidence about an unchanged world, and the
   earlier evidence survives it.
3. **The circumstances of the occurrence became durable.** Two new tables — `occurrence_binding`
   and `attestation_assignment` — carry the assignment, the epoch, the environment and the
   revision. The migration is ADDITIVE and no existing table changes shape. The LEGACY rows
   carry no binding, and none is invented for them: a measurement judged against an occurrence
   whose circumstances are unknown leaves the question open, and the standing the legacy rows
   were given is not rewritten.
4. **The writer of a standing now decides.** `KnowledgeStore.submitAttestation` evaluates the
   policy itself, against the trusted context and the principals that may ask, and writes
   only what its own evaluation admits; the legacy writer refuses a submission whose standing
   contradicts what the channel said (an admitted standing rests on a confirmation, a rejected
   one on a contradiction) and a malformed one (no principal, no request, no assignment).
   The kernel asks the STORE for its verdict, so the verdict and the durable record are made
   by the same rule, and the failure domains already counted for the occurrence are the ones
   the store holds — repetition is now visible on the normal path.

**The RED evidence is executed, not argued.**

| run | what it shows | evidence |
|---|---|---|
| the revision gate, before the fix | an attestation under `wm-other@v9` was ADMITTED: the test that refuses it failed | `CRJ-01-EA1-RED-REVISION-BINDING.log` |
| the assignment and revision gates, disabled | 6 of 14 tests of the two new scopes fail: a measurement at another assignment certifies, an unrelated revision certifies, a measurement without an assignment certifies, and the writer writes what it is told | `CRJ-01-EA1-RED-BINDINGS.log`, `CRJ-01-EA1-RED-BINDINGS.xml`, `CRJ-01-EA1-RED-WRITER-AUTHORITY.xml` |

**The GREEN evidence.**

| scope | result | evidence |
|---|---|---|
| the bindings and the writer's authority | 14 tests, 0 failures | `CRJ-01-EA1-GREEN-BINDINGS.xml`, `CRJ-01-EA1-GREEN-WRITER-AUTHORITY.xml` |
| the acceptance controls A–J | 14 tests, 0 failures — the original controls, unchanged | `CRJ-01-EA1-GREEN-ACCEPTANCE.xml` |
| the affected packages (`io.matrix.cognitive.*`, `io.matrix.knowledge.*`) | **1617 tests, 0 failures, 15 skipped** | the JUnit XML under `matrix-core/build/test-results/test/` |
| the PACKAGED control J | **36 checks, 0 failed** — re-run because the persistence changed | `CRJ-01-EA1-PACKAGED-J-BINDINGS-JOURNEY.log`, `CRJ-01-EA1-PACKAGED-J-BINDINGS.json` |
| the chain isolation | **32 checks, 0 failed** — the research instrument still reaches no chain B class | `chain-isolation.log` |

**What the packaged run measured with the bindings in force.** The measurement is written from
OUTSIDE the process against the durable state, and the trusted context it is judged against is
read back from the DURABLE record of the act of observing: the assignment it observed, the
epoch it was observed in and the revision of the model that was in force. The run shows
`[["occ-evd-5248c6e6", "case-15f46a18", "REJECTED", ...], ["occ-evd-5d7c31e9", "case-cb90e8c5",
"ADMITTED", ...]]` — one occurrence admitted and one refuted, each bound to its own
attestation, and the case of the refuted act NOT condemned.

**What was NOT done, and what remains.** The formal gate was NOT executed: it checks the
pinned formal tool with `awk`, and this machine has no `awk` — the gate refuses to run rather
than run with a different tool. The full `matrix-core` suite was not run (it needs the
owner's approval, OD-041). The legacy case-level adjudication (`KnowledgeStore.
adjudicateObservation`) can still condemn a CASE outright and is NOT standing-gated: it is the
pre-existing decision semantics, which the mandate says to preserve, and it was left alone
deliberately — it is named here as an open item for the host, not as a claim that it is safe.


### D.6 The pre-integration correction of 2026-12-05: the PRECEDENCE of the standing

**What the host review said.** `KnowledgeStore.recordAttestation` → `writeOccurrenceStanding`
wrote the projection with `ON CONFLICT … DO UPDATE`, so whatever the policy decided about the
LAST measurement became the standing of the occurrence. The policy returns an admissible
UNRESOLVED for a measurement that FAILED, that was AMBIGUOUS, that was bound to another epoch or
environment, that shares a failure domain and that repeats one — so a new inconclusive
submission silently ERASED an ADMITTED or a REJECTED standing that an independent channel had
already established. And when two decisive measurements disagreed, the last one won: the
standing depended on the order in which the measurements arrived, which is a race and not a
finding. The same overwrite made `submitAttestation` return the EVALUATION of the submission
where a consumer expected the state of the occurrence: a replayed measurement, whose evaluation
is `REPEATED_FAILURE_DOMAIN`, was reported as UNRESOLVED while the occurrence stood ADMITTED.

**What the rule is now.** The projection is the projection of the HISTORY and it is not
overwritten in place. The rule is the second half of `OccurrenceStandingPolicy` — the same
class that holds the first half, because a rule written in prose and enforced in two places is
enforced differently by each of them:

| the state the occurrence is in | the measurement that arrives | the state afterwards |
|---|---|---|
| nowhere yet | any | what the measurement settles |
| UNRESOLVED, nothing known | decisive | what the measurement settles |
| UNRESOLVED, nothing known | settles nothing | UNRESOLVED (the row keeps the evidence it names) |
| ADMITTED or REJECTED | settles nothing | **unchanged** — the absence of evidence moves nothing |
| ADMITTED or REJECTED | decisive, the SAME standing | the same standing, the certificate now names the newest decisive measurement |
| ADMITTED or REJECTED | decisive, the OPPOSITE standing | **UNRESOLVED, with an explicit CONFLICT** |
| UNRESOLVED because of a conflict | any | UNRESOLVED — the conflict stands |

**Why the conflict is UNRESOLVED and not a refusal.** The two measurements are both admissible
and both decisive, and each of them is kept in the append-only history, so the conflict is
auditable rather than hidden. The occurrence is neither certified nor condemned while the two
disagree: `OccurrenceStanding.UNRESOLVED` certifies nothing and refutes nothing, and that is
the conservative reading the standing layer has always had. The conflict is NOT settled by a
third measurement, because no rule of this milestone says that two measurements outweigh one
and inventing such a rule here would be inventing science; it is settled by a review, which is
what this layer leaves to the reader. The state is DURABLE: schema **v25** adds the column
`conflict_state` to `occurrence_standing`, additively, with nothing backfilled and no legacy
row rewritten.

**What the consumer sees.** `submitAttestation` now returns the EFFECTIVE standing of the
occurrence after the submission — the same standing the durable record holds — and not merely
the evaluation of the submission. The code says which it is: the evaluation of a submission
that settled nothing arrives at a standing that is already settled, the returned decision
carries `STANDING_KEPT_OVER_INCONCLUSIVE_EVIDENCE`; a submission that contradicts a decisive
standing returns UNRESOLVED with `CONFLICTING_DECISIVE_EVIDENCE`; a replay returns the standing
that stands, with `STANDING_AS_RECORDED`. The kernel asks the store for that effective verdict
(`KnowledgeStore.effectiveStanding`) BEFORE it applies the observation, so the act of observing
it holds out of the model is the act of observing the durable record will hold out — a
consumer cannot act on a sign contrary to the state the store holds.

**The RED evidence is executed, not argued.**

| run | what it shows | evidence |
|---|---|---|
| the precedence test, BEFORE the fix | **6 of its 7 tests fail**: an inconclusive measurement erases an ADMITTED standing, erases a REJECTED standing, two conflicting decisive measurements leave the occurrence REJECTED (the last writer wins), the conflict is not durable, the legacy writer erases the standing too, and a replay reports UNRESOLVED where the occurrence stands ADMITTED | `CRJ-01-EA1-RED-PRECEDENCE.xml` |
| the precedence test, with the projection overwritten in place again (ONE edit) | **5 of its 7 tests fail** — the reproduction is one line in `writeOccurrenceStanding` | `CRJ-01-EA1-RED-PRECEDENCE.log`, `CRJ-01-EA1-RED-PRECEDENCE-REPRODUCTION.xml` |

**The GREEN evidence.**

| scope | result | evidence |
|---|---|---|
| the standing scopes and the acceptance controls A–J | **54 tests, 0 failures** — the controls A–J are the original ones, unchanged | `CRJ-01-EA1-GREEN-PRECEDENCE.log`, `CRJ-01-EA1-GREEN-PRECEDENCE-TEST-io.matrix.knowledge.OccurrenceStandingPrecedenceTest.xml`, `CRJ-01-EA1-GREEN-PRECEDENCE-TEST-io.matrix.cognitive.Crj01Ea1AcceptanceTest.xml` |
| the affected packages (`io.matrix.cognitive.*`, `io.matrix.knowledge.*`) | **1624 tests, 0 failures, 15 skipped** | the JUnit XML under `matrix-core/build/test-results/test/` |
| the PACKAGED control J | **36 checks, 0 failed** — re-run because the persistence changed | `CRJ-01-EA1-PACKAGED-J-PRECEDENCE-JOURNEY.log`, `CRJ-01-EA1-PACKAGED-J-PRECEDENCE.json` |
| the chain isolation | **32 checks, 0 failed** | `chain-isolation.log` |
| the evidence manifest | **54 of 54 OK** | `MANIFEST.sha256` |

**What was NOT done, and what remains.** The formal gate was NOT executed: it checks the
pinned formal tool with `awk`, and this machine has no `awk` — the gate refuses to run rather
than run with a different tool. The full `matrix-core` suite was not run (it needs the owner's
approval, OD-041). The legacy case-level adjudication (`KnowledgeStore.adjudicateObservation`)
is still not standing-gated, for the reason §D.5 gives. And a CONFLICT is left open on purpose:
this milestone gives it a state and a durable record, but no way of settling it, because
settling it is a review and not a rule.


### D.7 The ShellCheck diagnostics of the packaged journey

The CI of the draft pull request runs ShellCheck over every shell file of the repository
(`.github/workflows/fast-pr.yml`: `find . -name "*.sh" -exec shellcheck {} +`). The packaged
journey is a NEW file of this pull request, so every diagnostic it carries is a NEW
diagnostic; the host's scan of this file (24 findings) was the input of the fix.

| the diagnostic | what it was | the fix | the semantics |
|---|---|---|---|
| **SC2034** (line 85) | `ASSIGNMENT_REFUTED` was declared and never read | it is READ now: the journey prints the two assignments of the micro-world (the lamp is ON at `power=1,switch=1`, OFF at `power=0,switch=0`) | unchanged — the corner the harness asks at is still the one the durable store names |
| **SC2317** (lines 120-135) | the body of `cleanup` reads as unreachable: the EXIT trap is its only caller and ShellCheck cannot see the trap | an explicit `# shellcheck disable=SC2317` on the function, with the reason written next to it | unchanged — the body is byte for byte the same |
| **SC2064** (lines 140-141) | the INT and TERM traps expanded `EXIT_BY_SIGNAL` when the trap was SET | the traps are written with single quotes, so the number is expanded when the signal ARRIVES | unchanged — `EXIT_BY_SIGNAL` is `readonly` and set to 128 before the traps are installed, so the journey still exits 128 |
| **SC2317** (line 508) | the helper `json_field` was never called by this version of the journey | the one inline `python3 -c` that read a field of the restored-state document now calls the helper | unchanged — the same value is read from the same document |

**What was measured here.**

| scope | result | evidence |
|---|---|---|
| the syntax of the changed harness | `bash -n` — **OK**, exit 0 | — |
| the PACKAGED control J, re-run against the EXISTING artifact (the harness is not the artifact; no rebuild was needed and no build lock was taken) | **36 checks, 0 failed** — the same gate, the same frozen expectations, the same two real SIGKILLs and the same third process | `CRJ-01-EA1-PACKAGED-J-SHELLCHECK-JOURNEY.log`, `CRJ-01-EA1-PACKAGED-J-SHELLCHECK.json` |
| the diagnostics themselves and the fix | the host's scan, the three kinds, the mapping and the limits | `CRJ-01-EA1-SHELLCHECK-FIX.log` |
| the evidence manifest | **54 of 54 OK** | `MANIFEST.sha256` |

**What was NOT done here, and why.** ShellCheck itself was NOT run: this worker is
network-isolated and the tool is not installed in the sandbox, so the host's diagnostic file
was the input and the fix was checked by `bash -n` and by the executed journey. The host
reruns ShellCheck over the repository; the expectation of this fix is that this file reports
no finding. The frozen CI (`.github/workflows/**`), the other scripts and the production
code were NOT touched, and no other script was modified.


## E. Limits
- The witness is a RESEARCH instrument. It declares a laboratory assumption about failure
  domains; nothing in the code verifies that two channels fail independently, and the
  declaration is recorded so that a certificate can be audited against it.
- The production system has no independent channel by default. It behaves exactly as it did
  before this wave and cannot certify anything.
- The packaged application carries no channel, so the packaged journey proves the DURABILITY
  and the RESTORATION of a standing, not the INDEPENDENCE of the channel that wrote it
  (§D.2, §D.1a).
- The second of the two family-verdict gates (the ADAPTATION path) is a defensive correction
  whose branch the frozen arms do not reach; the RED evidence of §D.4a is for the first gate.
- The family verdict is a statement about a FAMILY under a DECLARED fault model. It is not a
  statement about the world, and it does not enlarge the family: a family that is refuted is
  refuted, not replaced by a bigger one.
- A successful bounded experiment in the lamp microworld does not establish unrestricted
  intelligence.
- A CONFLICT between two decisive measurements is left OPEN on purpose: the occurrence stands
  UNRESOLVED, the conflict is durable and auditable, and nothing in this milestone settles it.
  A third measurement does not settle it either, because no rule here says that two measurements
  outweigh one.
- The precedence rule is about the STANDING of one occurrence. It does not decide what a
  conflicted occurrence means for the CANONICAL CASE it observes: the case summary still
  follows the rule of §C.2 (a case is supported when one of its occurrences is ADMITTED), so a
  conflicted occurrence neither supports nor refutes its case.

## F. Git, telemetry and the state of the tree

| | |
|---|---|
| branch | `codex/crj01-ea1`, based on `e315e149ecc5d7b7b4a90468dd54944eb4714185` |
| commits | `f97182d` (documentation: the retained baseline report and evidence), `faf4773` (the production standing layer and its wiring), `a7c0aa4` (the research instrument, the acceptance harness and the frozen policy), `7453d12` (the wave report, this checkpoint, the acceptance evidence, the Redis test double and the WAL entry), `1df0767` (the canonical decision register and the test catalogue), `dc81971` (the wave report names the wave's commits), `0bce24b` (**the packaged control J and the two family-verdict gates**: the packaged standing journey, the admitted-evidence gate in the kernel, the refusal of a verdict without a reason, the occurrence-level restoration, the two new controls and the retained RED evidence), and the final documentation commit (this report's §D.1a and §D.4a, the decisions `CD-EA1-05` and `CD-EA1-06`, the exact commit list and the manifest count) — the SHA of that commit is the HEAD of the branch and is recorded in the terminal handoff `/commission/evidence/TERMINAL.md` |
| the commits of the two pre-integration corrections | `e3b8ea3` (**the BINDINGS of a measurement**: the assignment and the revision are bound, the circumstances of the occurrence became durable, and the writer of a standing decides for itself), `4f53123` (the checkpoint names that commit), `050ceb8` (the packaged control J and the chain isolation re-measured against the corrected tree), and **`5da2476` — the PRECEDENCE of a standing**: the projection of the measurement history is not overwritten in place, a measurement that settles nothing never moves a standing that is already settled, two decisive measurements that disagree leave an explicit and durable CONFLICT instead of the last writer, and the writer returns the EFFECTIVE standing of the occurrence. The RED and the GREEN evidence are retained in `evidence/crj01-ea1/`, and the final documentation commit names this commit |
| push | none — the worker is network-isolated |
| the owner's tree | the files under `docs-v2/engineering/evidence/crj01-*` and `docs-v2/engineering/C2A-*` that changed during this session were NOT written by this work and were NOT staged, committed or reverted; they are a fact of the tree, not a change of this wave |
| telemetry | the observed counts of this session are recorded in the checkpoint; they are NOT the provider's billed consumption, which was not observable from here |
| the canonical registers | the DECISION REGISTER carries the SEVEN coordinator decisions of this wave (`CD-EA1-01`…`CD-EA1-07`; `CD-EA1-07` is the PRECEDENCE of a standing) and the TEST CATALOGUE carries the three new scopes and the refreshed cognitive-knowledge scope; `PROJECT-STATE.md` and `ROADMAP.md` are the host's to update at the merge, because they describe `develop` and this branch is not merged |

## G. What comes next

The acceptance of CRJ-01-EA.1 is the precondition of the canonical HYPOTHESIS-FORMATION
Stage 2, whose specification, comparison requirements, provenance requirements and restart
evaluation are to be recovered from the canonical design rather than invented. Before that,
this wave needs its independent review and its CI run — see the checkpoint.

