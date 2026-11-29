# CRJ-01 / ACTIVE-DISCOVERY — the served lamp-mechanism pilot

**Status:** **EXECUTED — a MECHANISM-ONLY pilot over ONE instance. No comparative claim is made
and none is established.**
**Baseline:** `621a74f4c03b5f0eb6a8499d51e80954313bb353` (`develop`) · **Date:** 2026-11-30
**Preregistration:** `docs-v2/engineering/CRJ-01-ACTIVE-DISCOVERY-PREREGISTRATION.md` (written
before the run; its §9 holds every amendment) · **Next wave's assignment:**
`docs-v2/engineering/CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md`

> **What this document is.** The measured results of a pilot whose whole scope was **one
> mechanism on one synthetic world**, with every falsifier registered in advance, every control
> exercised against the **served** route, and every claim that the preregistration forbade left
> forbidden.

---

## 1. The served gate, named exactly

**The gate is `POST /v1/cognitive/observe`** — `io.matrix.cognitive.CognitiveResource.observe`
(`matrix-core/src/main/java/io/matrix/cognitive/CognitiveResource.java:72-74`) → `CognitiveService`
→ `CognitiveKernel.process` → the **PROPOSE → AUTHORIZE → PROBE → OBSERVE** phases.

**The authorization gate inside it** is `ActiveDiscovery.decide(...)`
(`matrix-core/src/main/java/io/matrix/cognitive/ActiveDiscovery.java`), called from
`CognitiveKernel.authorizeProbe` (`CognitiveKernel.java:1695`) and reached from the served route
only through `CognitiveKernel.java:873`; the refusal branch is `CognitiveKernel.java:877` — the
`if (!authorizationDecision.allowed())` that closes the episode **without touching the
environment**. The single call of `environment.probe` in the cognitive route is
`CognitiveKernel.java:1619`, and it is reachable **only** after that check.

**What the gate reads.** It reads the **persisted issued authority** — the `CognitiveTask`
(the grant: who may do what, in which workspace, while it is open) **and** the
`ActiveDiscovery.Authority` the issuer wrote down beside it (what the permission was bound to:
the workspace, the environment, the experiment, the assignment, the state revision, the action
and the capability). The `Action` the issuer returns is a **candidate**, and a candidate that
describes itself is not evidence of what it was permitted to do. The gate therefore compares
the candidate with the issued authority and refuses a candidate that says anything else.

**The regression that proves it:** `io.matrix.cognitive.ActiveDiscoveryServedTest` —
**21 tests, 0 failures** (`docs-v2/engineering/evidence/crj01-active-discovery/TEST-io.matrix.cognitive.ActiveDiscoveryServedTest.GREEN.xml`).

**The RED reproduction:** the same class against the kernel **as it was before the correction**
— **21 tests, 12 failures**
(`docs-v2/engineering/evidence/crj01-active-discovery/TEST-io.matrix.cognitive.ActiveDiscoveryServedTest.RED.xml`).

**The EARLIER RED reproduction is kept, not replaced.** The acceptance corrections changed the
source, so the earlier run — **12 tests, 7 failures** against the source as it stood before
them — is retained under its own name
(`…/TEST-io.matrix.cognitive.ActiveDiscoveryServedTest.RED.pre-acceptance.xml`) and is pinned by
the manifest in its own right. **A RED that is silently replaced is a RED that proves
nothing**, and the two files are told apart by their names, their test counts and their
timestamps.

## 2. The exact commands

```
# GREEN — the served regression (the NAMED targeted regression of this wave)
env -u GIT_CONFIG_COUNT GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.ActiveDiscoveryServedTest" --console=plain
# → BUILD SUCCESSFUL — 21 tests, 0 failures

# RED — the same regression against the pre-correction kernel
env -u GIT_CONFIG_COUNT GRADLE_USER_HOME=$PWD/.gradle/dsh-home ./gradlew --stop
env -u GIT_CONFIG_COUNT CRJ01_DISCOVERY_RED=true GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.ActiveDiscoveryServedTest" --console=plain
# → BUILD FAILED — 21 tests, 12 failed (on purpose)

# the retention and the verification of the published figures
python3 scripts/active-discovery-retain.py --write
python3 scripts/active-discovery-retain.py --check
```

`GIT_CONFIG_COUNT` is unset in every git invocation of this environment. **No git write, no
commit, no push and no grant is performed by this wave** — the integration is Codex's.

## 3. The measured rows

Retained at `docs-v2/engineering/evidence/crj01-active-discovery/CRJ-01-ACTIVE-DISCOVERY-ROWS.json`.
**The rows carry no timestamp, no wall clock and no random value**, so an ordinary re-run produces
byte-identical rows — the numbers do not move because the machine was busy.

| step | assignment | role | gain | prior → post survivors | split (T/F) | prior prediction | observed | discrepancy | settled | the durable case |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | `power=0,switch=0` | the training set | 0.5 | 16 → 8 | 8/8 | `false` (not unanimous, 8 disagreeing) | `false` | — | — | `case-aed5f06b` |
| 2 | `power=0,switch=1` | the training set | 0.5 | 8 → 4 | 4/4 | `false` (not unanimous, 4 disagreeing) | `false` | — | — | `case-b4842762` |
| 3 | `power=1,switch=0` | **the system's proposal** | 0.5 | 4 → 2 | 2/2 | `false` (not unanimous, 2 disagreeing) | `false` | — | — | `case-15f46a18` |
| 4 | `power=1,switch=1` | **the held-out observation** | 0.5 | 2 → 1 | 1/1 | `false` (not unanimous, 1 disagreeing) | **`true`** | **the model predicted lamp=false and the world answered lamp=true** | **lamp is true exactly when power=1,switch=1** | `case-cb90e8c5` |

**The narrowing is read from the DURABLE APPLIED REVISION** (`cognitive_probe_revision`), and the
**case** is the identity the observation became. The raw execution record carries the
**prediction** and the **observed answer** and nothing else; the revision carries the case, the
post-observation survivor count and the settled rule, and it exists **only** because the
observation was committed.

Every step was **authorized** (`ALLOWED`) and **executed** (`EXECUTED`); the durable positions
run `proposal 1 < authorization 2 < execution 3`, `4 < 5 < 6`, `7 < 8 < 9`, `10 < 11 < 12`.

### 3.1 The two purposiveness measures — both DEGENERATE, and measured

| the measure | the measured value | is it discriminating? |
|---|---|---|
| **F4a — the expected information gain** | **0.5 at every step, for every unobserved assignment** | **NO** |
| **F4b — the split of the survivors on the chosen assignment** | **8/8, 4/4, 2/2, 1/1 — exactly even, every step** | **NO** |

The record names the kind the rationale rests on (`rationaleKind = INFORMATION_GAIN`) and carries
the split, so a reader can see that **both** measures are degenerate rather than being unable to
tell which measure the rationale used. **The proposal is therefore decided by the session's
documented tie-break — the canonical assignment key** — and "purposeful" on this world is a
**tie-break and not a discriminating choice**.

**No discriminating measure was substituted for a degenerate one.** That substitution is the
defect this wave's prior milestone found, and repeating it here would have been the same defect
in a new place.

## 4. The falsifiers — each verdict, each with its denominator

| id | the hypothesis | the verdict | the measured value | the denominator |
|---|---|---|---|---|
| **F1** | the journey reaches an out-of-sample observation | **FALSIFIED as an untouched evaluation — the promotion is `IN_SAMPLE`** | the promotion records `ValidationKind.IN_SAMPLE`; the independent set is **empty** | the independent set's size — **0** |
| **F2** | the revision improves the outcome on a distinct task | **NOT EXERCISED — UNDEFINED** | after the revision the domain is exhausted; there is no distinct task left to measure | **empty → UNDEFINED, not a guess** |
| **F3** | the prediction was explicit and prior | **HOLDS** | the `Proposal` carries the prediction for the probed assignment **and** the prediction for the requested assignment, each with its own assignment key; the proposal's durable position is **lower** than the execution's, and the execution's `predictedLamp` equals the proposal's `probedPredictionValue` on every step | **four proposals** |
| **F4** | the observation was purposeful | **HOLDS, and the purposiveness is DEGENERATE** | the probed assignment equals the proposed assignment on every step; the rationale is present and its kind is named; both measures are degenerate | **four proposals** |
| **F5** | the observation was authorized | **HOLDS** | every executed probe carries an `ALLOWED` authorization decision in the durable record | **four authorizations** |
| **F6** | a refused authorization produces no effect | **HOLDS** | across **eight** refusals (absent, mismatched, stale, wrong capability, wrong workspace, unbound, self-describing, wrong action) the **environment's own probe counter does not advance**, and no observation is recorded | **one refused authorization per refusal kind** |
| **F7** | the durable record orders the journey | **HOLDS** | `proposal < authorization < execution < revision` on every step, read from the store **after a real restart** against a temporary store | **four per-request episodes in one journey** — each `POST /v1/cognitive/observe` is its own episode, and the order holds inside each of the four |
| **F8** | the prior prediction at the held-out assignment is a recorded disagreement | **HOLDS** | the prediction made for `(1,1)` while the model still held **four** candidates was **not** unanimous and the **two** disagreeing hypotheses are **named** in the `Proposal`; the later prediction for the same assignment, made with **two** candidates left, names the **one** that disagreed | **the surviving hypotheses at that assignment — four** (and two, for the later prediction) |
| **F9** | the model narrows exactly as the domain allows | **HOLDS** | 16 → 8 → 4 → 2 → 1 | **the sixteen candidates of the unbiased space** |
| **F10** | the revision settles on the conjunction | **HOLDS** | one survivor remains and its statement is **lamp is true exactly when power=1,switch=1** | **one** |
| **F11** | a failed execution fabricates nothing | **HOLDS** | the failed probe's execution record carries status `FAILED`, **no observation id** and **no case**, and the authorization that preceded it is present | **one failed execution** |
| **F12** | a replayed request does no work | **HOLDS** | the repeated delivery of the idempotency key returns the **first** outcome, does **no** probe and creates **no** second episode; the rephrasing control produces the **same canonical key** and no new observation | **one replayed delivery, one rephrasing** |
| **F13** | a conflicting observation is held, not absorbed | **HOLDS — measured on the SERVED route** | the contradicting world is answered on the served route; the survivor count **does not change** (`postSurvivingCount == priorSurvivingCount == 1`), the discrepancy is **recorded**, a prediction error is recorded with disposition `UNRESOLVED`, and the case carries the `UNRESOLVED` disposition | **one conflicting observation** |
| **F14** | the promotion is not an independently validated one | **HOLDS** | the recorded `ValidationKind` is `IN_SAMPLE` | **one promotion** |
| **F15** | the in-sample control is honest | **HOLDS — the note names its own denominator** | the `validationNote` says the agreement was measured over **the cases the model was built from** | **one promotion** |

**F1 is a falsification, and it is reported as one.** The journey *does* reach an observation the
pre-revision model was not built from — but observing it **revises** the model, and after the
revision **the domain is exhausted**. The promotion is therefore `IN_SAMPLE`, and the wave's
prior milestone's rule applies: an empty denominator is **UNDEFINED**, and **the measurement is
not extended to manufacture a denominator**.

## 5. The controls — each one exercised against the served route

| id | the control | the verdict | what the counter witnessed |
|---|---|---|---|
| **N1** | the unauthorized probe | **HOLDS** | no probe, no observation, no case; the episode ends in a refusal that **names the missing authorization**; the world's counter did not move |
| **N2** | the mismatched authority | **HOLDS** | an authority that binds a different environment is refused; the world's counter did not move |
| **N3** | the stale authority | **HOLDS** | an authority issued against a state revision the world has left behind is refused; the world's counter did not move |
| **N4** | the replayed request | **HOLDS** | the repeated idempotency key returns the first outcome; **one** probe, **one** episode, **one** execution |
| **N5** | the in-sample control | **HOLDS** | the promotion records `IN_SAMPLE` and the note names the cases the model was built from |
| **N6** | the no-revision control | **HOLDS** | with the revision not applied the model does **not** settle and **no** procedure is promoted |
| **N7** | the conflicting observation | **HOLDS — on the served route** | the survivors stand, the case is `UNRESOLVED`, the prediction error is recorded, the discrepancy is named |
| **N8** | the failure ordering | **HOLDS** | the failed execution is recorded as `FAILED` with **no observation** and **no case**; the authorization is present |
| **N9** | the rephrasing | **HOLDS** | `power=1, switch=1` and `power=1,switch=1` produce the **same canonical key** and the same four cases |
| **N10** | the grant of **another capability** | **HOLDS** | a grant that names the investigation task's own permission — a real permission, and **not** the probe's — is refused; the world's counter did not move |
| **N11** | the grant of **another workspace** | **HOLDS** | a permission that belongs to another workspace is not a permission here; the world's counter did not move |
| **N12** | the grant that **binds nothing** | **HOLDS** | a permission that names no experiment, assignment and state revision is a permission to do anything its kind allows, and it is refused; the world's counter did not move |
| **N13** | the candidate that **describes itself differently** from the authority issued for it | **HOLDS** | the issued authority wins over the candidate's own account of itself; the world's counter did not move |
| **N14** | the candidate that is a **different action** from the one issued for | **HOLDS** | an authority does not travel from one action to another; the world's counter did not move |
| **N15** | the observation that was **never committed** | **HOLDS** | the raw observation is in the durable record, the applied revision is **absent**, the truth survives a **real restart**, and a **resume** does not probe the world a second time |
| **N16** | the same assignment under **two different idempotency keys** | **HOLDS** | the observation set stays a **set**: no assignment becomes two cases, and the second request probes the system's **own** next proposal |

**The RED run is the proof that these controls can fail.** Twelve of the twenty-one tests go
red against the pre-correction kernel, and the retained RED XML is the record. **The earlier
RED run is kept as well** — 12 tests, 7 failures, against the source as it stood before the
acceptance corrections — so that the reader can see both the defect and the corrections that
closed it.

## 6. What the wave MAY claim, and what it may NOT — checked against the preregistration

### 6.1 The claims that are made

1. The **mechanism** exists and is executable **on the served route**: an initially unknown rule,
   an explicit and **prior** prediction, a purposeful assignment proposed by the system with a
   recorded rationale, a separately recorded observation the pre-revision model was not built
   from, a **model revision** that settles the rule, and an **authorization decision** attached to
   the probe that refuses **without an effect**.
2. The **durable record** orders the journey, and that order **survives a real restart** against
   a temporary store.
3. The two purposiveness measures are **degenerate on this world**, and their measured values are
   retained.
4. The refusals — absent, mismatched, stale, **wrong capability**, **wrong workspace**,
   **unbound**, **self-describing** and **wrong action** — happen **without a probe and without
   an observation**, and the witness is the **environment's own counter**, not the system's
   record.
5. The **raw actual observation** and the **durable applied revision** are **two different
   records**: the first says what the world answered, the second says what became durable, and
   a failure between them leaves the first and **not** the second. **No rollback of an observed
   effect is claimed** — the world was asked and it answered, and that answer stays in the
   record whatever happened to the commit that followed it.

### 6.2 The claims that are NOT made — each with its reason

| # | the forbidden claim | why it is not made |
|---|---|---|
| 1 | any comparison between arms, any p-value, any rate, any effect size | the journey consumes **all four** assignments of this world, so the discordant-pair denominator of the exact McNemar binomial is **at most one** and the exact binomial returns **p = 1.0** however the arms behave. `p ≤ 0.05` needs **n ≥ 6**. **The comparison is NOT ESTABLISHED** — and **NOT ESTABLISHED is not evidence of equivalence**. |
| 2 | that the held-out observation is an **untouched evaluation** | it is held out **relative to the pre-revision model** and it is **consumed** by the revision |
| 3 | that an independent post-revision evaluation was performed | it was **NOT EXERCISED** — the domain is exhausted |
| 4 | that the promotion is independently validated | the recorded `ValidationKind` is `IN_SAMPLE` |
| 5 | that "purposeful" is a **discriminating** choice on this world | it is a **documented tie-break**; both measures are degenerate |
| 6 | that the closed gaps generalise beyond this finite domain | **M3 is closed only to the finite-domain extent; M4 is an immutable limit of the domain and is NOT closed** |
| 7 | that the sealed evaluation was executed | it was **NOT EXECUTED**, and no sealed gold was read or transmitted by this wave |
| 8 | that a replay or a rephrasing is a new observation | both are **rejected** by the served path |
| 9 | that a prediction is an observed fact | the prediction and the observation are **separate fields** of separate records, and the discrepancy is a third |
| 10 | any **new** capability level | the mechanism is a **pilot**; the capability registry row added by this wave is marked as a **pilot**, not as a capability that generalises |

## 7. The independent adversarial review — what it found and what was done about it

The review was run against a stable diff, the GREEN and the RED runs, and the preregistration.
Its verdict was **FIX-FIRST — four MATERIAL findings**. Every one of them was fixed and every
fix was re-measured; the amendments are recorded in the preregistration's §9.

| the finding | the severity | the fix |
|---|---|---|
| the served gate was **switchable by an environment variable** read by the production wiring | **MATERIAL** | the switch moved **out of the production code** into the test class alone; the served path's gate is now **unconditional** — no environment variable, no system property, no configuration |
| the retained XMLs did **not correspond to the delivered test source** (the stack traces named line numbers that did not exist) | **MATERIAL** | both runs were **repeated on the delivered tree** and the XMLs re-retained; the manifest was rewritten |
| **F3** was not exercised by any assertion, and the prior prediction was not readable from the durable records | **MATERIAL** | the `Proposal` now carries the prediction **for the probed assignment** and **for the requested assignment**, each with its own assignment key; the test asserts the durable order and that the execution's prediction equals the proposal's |
| **F13 / N7** was exercised against the session's internals and not against the served route, and its measure was absent from the durable records | **MATERIAL** | the control now runs **through `POST /v1/cognitive/observe`** against a world that contradicts itself once, and asserts the survivor counts, the recorded discrepancy, the recorded prediction error and the case's disposition |
| the authority's task stayed **OPEN** forever; the public service seams allowed substituting the world; the trace attributed the kernel's counter to the environment; the execution was recorded **after** the commit; a non-probe action was refused as "mismatched"; two fields always held the same value; the test name claimed two measures where one was measured; the wording claimed "one independent out-of-sample observation" | MINOR / NIT | all nine fixed: the authority is closed at the end of the episode (normal, refusal and failure paths); the seams are package-private; the trace says "the kernel asked the world N time(s)"; the execution is recorded **before** the commit; the code is `REFUSED_UNAUTHORIZED`; the duplicate field is gone; **both** measures are now measured and asserted; the wording names the pre-revision model |
| a second `environment.probe` call exists in production, outside the gate | MINOR | **disclosed, not fixed** — see §8 |

**What the review did NOT find broken:** the schema and its migration (`CREATE TABLE IF NOT
EXISTS` — an existing database opens and gains the **five** probe tables; the one table whose
shape changed is **rebuilt** by the migration, and the rebuild was reproduced over SQLite
3.46), `LampEnvironment`'s public
surface (**not** changed — the test counts the probes through a wrapper), every existing test
assertion, the idempotency and the restart, and the transactional ordering of the positions
(one counter, `synchronized`, its own transaction, `UNIQUE(episode_id, sequence)`).

### 7.1 The acceptance corrections — what the owner's review asked for and what was done

The owner's acceptance review raised three things. All three are addressed, and each is
measured by the same served regression.

**(a) The gate accepted any capability the grant named, and it read the candidate's own
description of itself.** The gate now requires:

| the check | what it reads | the refusal |
|---|---|---|
| the **exact** probe capability | `action.requiredCapability()` must be **exactly** `PROBE` — a capability that merely happens to be in the grant's allow-list is not the probe's permission | `REFUSED_UNAUTHORIZED` |
| the **capability the issuer granted** | the persisted `Authority.capability()` must be `PROBE` too | `REFUSED_UNAUTHORIZED` |
| the **allow-list** | the persisted `CognitiveTask.allowedActions()` must contain `PROBE` | `REFUSED_UNAUTHORIZED` |
| the **workspace** | the grant's workspace, the binding's workspace and the expected workspace must be the **same** one | `REFUSED_UNAUTHORIZED` / `REFUSED_MISMATCHED` |
| the **issued action** | the persisted `Authority.actionId()` must be the action the probe would be | `REFUSED_MISMATCHED` |
| the **issued environment / experiment / assignment** | the persisted binding's own values must be the ones the probe is about | `REFUSED_MISMATCHED` |
| the **issued state revision** | the persisted binding's revision must be the current one | `REFUSED_STALE` |
| the **candidate's own account** | the candidate's target and parameters must **agree with** the issued authority | `REFUSED_MISMATCHED` |

**The issuer now writes the binding down** (`ActiveDiscovery.Authority` →
`cognitive_probe_authority`) before the probe is attempted, and the gate reads it back. A
candidate that describes itself perfectly is still refused when the authority issued for it
says something else — that is control **N13**, and the world's counter is the witness.

**(b) The `EXECUTED` row claimed a case and a post-revision count before the commit.** The
execution row is now the **raw actual observation** and carries **no** case, **no**
post-observation survivor count and **no** settled rule; the **durable applied revision** is a
**separate record** (`cognitive_probe_revision`) written **only after** the observation was
committed. The order on the served route is now:

```
probe → the world answers → EXECUTION (raw observation) → checkpoint EXPERIMENT_EXECUTED
      → the model's reaction → the observation is COMMITTED → REVISION (durable) → checkpoint OBSERVATION_COMMITTED
```

**Control N15** injects the failure at `EXPERIMENT_EXECUTED` with the product's own
`RequestFailpoint` contract and asserts all of it: the world **was** asked and its answer is
in the durable record; there is **no** applied revision; there is **no** case; **after a real
restart** the same is true; and a **resume** of the same idempotency key does **not** probe the
world a second time. **No rollback of an observed effect is claimed anywhere** — the world
answered, and the answer stays in the record whatever happened to the commit.

**(c) The concurrency and the resume.** The assessment, under the **existing** idempotency
contract and with no new mechanism:

| the situation | what the existing contract does | the evidence |
|---|---|---|
| the **same** idempotency key, delivered twice | `REPLAY` — the first outcome is returned and **no work** is done | control **N4** |
| the **same** key, delivered while the first is running | `IN_PROGRESS` — the second **waits for the owner** and is then answered from the record; if the owner does not finish within the registry's wait, the second is told the request is **still running** (`409`), and it is **never** a second probe | the registry's own contract (`IdempotencyRegistry.await`) — **no test of this branch is claimed** |
| a request **interrupted** after a durable effect | `INDETERMINATE` — the outcome cannot be established and the request is **not** executed again | the durable-checkpoint classification |
| the **same** assignment under **two different** keys | they are **two logical requests**; the case identity is derived from the **content**, so the observation set stays a **set** and no assignment becomes two cases | control **N16** |

**What is NOT claimed:** that the micro-world's probe is free of side effects for a
**stateful** environment. The probe of this world is a pure deterministic computation, and the
checkpoint contract says so; a future stateful environment must raise its own barrier.

### 7.2 The independent review of the corrections — its verdict and what it changed

A second independent, adversarial, read-only review was run against the corrections, the
stable diff, the two RED runs and the artefacts. **Its verdict was ACCEPT — no MATERIAL
defect.** It confirmed, with evidence: the gate cannot be bypassed; the raw observation and the
durable applied revision are two records and the order is honest; the migration is correct and
**idempotent** (it was reproduced over SQLite 3.46); **none of the eight negative controls is
vacuous** — each one asserts the **denied effect** through the world's own counter, and **all
eight go red** in the RED run; the idempotency assessment is honest; the artefacts agree with
the report; the governance scope is respected; and **no external caller** of the changed APIs
exists outside this wave's own files.

It raised **sixteen findings — no MATERIAL, ten MINOR and six NIT** — and every one of them was
addressed:

| the finding | the fix |
|---|---|
| **D1** — four stale line citations in the report and in the registry | re-read from the delivered source: `authorizeProbe` is `CognitiveKernel.java:1719`, the refusal branch `:879`, the environment's probe `:1643` |
| **D2** — §3 listed the durable order **without** the revision | the order is now `proposal < authorization < execution < revision` with all four positions |
| **D3** — the four-element order was **asserted by no test** | both the journey and the restart now assert `execution.sequence() < revision.sequence()`, and the checker verifies the four-element order in the retained rows |
| **D4** — "the 12-test served regression" | **21 tests** |
| **D5** — the ROADMAP's COG-01 cell contradicted its own §4.17 rows | both now say **21/0** and **21/12** |
| **D6 / D7** — "three tables" and "gains the three tables" | **five** tables, and the migration is described as it is: it adds the missing columns and **rebuilds** the one table whose shape changed |
| **D8** — the revision table had **no** `UNIQUE(episode_id, sequence)` index and no workspace index | both added, so the durable order of the revision is proven by the same mechanism as the other three |
| **D9** — `probeAuthority` took a workspace and **ignored** it | the read is now **workspace-scoped**, exactly like `store.task(...)`; the gate's own workspace comparison stays as the second line of defence |
| **D10** — F7's denominator change was **not registered** in the preregistration's §9 | it is registered, and §4.1's F7 row now says the denominator is **four per-request episodes in one journey** and names the fourth record |
| **D11** — the §9.3 frame list belonged to the **pre-acceptance** RED | both frame lists are shown, and the pre-acceptance one is explicitly **not** presented as a frame list for the delivered source |
| **D12** — F6 still said "three refusals" | **eight** |
| **D13** — the research assignment named three record types | five record types and five tables |
| **D14** — the `IN_PROGRESS` row was **unconditional** | it now says the second **waits for the owner** and is told the request is **still running** (`409`) if the owner does not finish — and that **no test of this branch is claimed** |
| **D15** — the broader `io.matrix.cognitive.*` package was **not** re-run | §9.2 now says so plainly: the acceptance round's evidence is the named regression and the three named kernel regressions, and **the broader package is not a claim this wave makes** |
| **D16** — the refusal path closed the episode **without** the `EPISODE_CLOSED` checkpoint | the checkpoint is emitted there too, so the durable checkpoint sequence and the episode's life agree |

**What the review explicitly did NOT call a defect**, and why it is worth saying: a revision
cannot claim a case that does not exist (the revision row is written only after the commit);
an observation is **not** rolled back; the gate cannot be switched off in production (the three
seams are package-private and only the test calls them); **N15 passing in the RED run is
expected and honest** — it tests the commit window, not the gate, and the RED reproduction
proves the gate; and the order is proven after a restart because every one of the four records
is read from the reopened database.

## 8. The limits that remain — named, not buried

1. **N = 1.** One instance, one world, one mechanism. **The comparison is NOT ESTABLISHED** and
   no comparative claim is made.
2. **M4 is an immutable limit of the domain, not a defect.** The hypothesis space is the set of
   all functions of the world's inputs; each observation of a distinct assignment eliminates
   exactly half of the candidates; a settled model has therefore seen the whole domain. **M3 is
   closed only to the finite-domain extent; M4 is NOT closed.**
3. **The gate covers the cognitive route only.** `POST /v1/cognitive/observe` is authorized
   before every probe. A **second** `environment.probe` call exists in production —
   `io.matrix.learning.env.MicroWorldEpisodeRunner.java:219` — on the **learning** path, which
   this wave did not touch. **M1 is therefore closed on the served cognitive route and NOT on the
   learning-episode route.** Closing it there is a separate assignment.
4. **The purposiveness measures are degenerate.** The mechanism works, and on this world it
   cannot be *shown* to choose for a reason.
5. **No sealed evaluation.** It was **NOT EXECUTED**, and no hidden sealed gold was read or
   transmitted by this wave. The prior milestone's retained verdict on isolation is reused as it
   stands and not re-probed.
6. **The promotion is in-sample.** Nothing here independently validates the settled rule.
7. **The review is a single review.** It was an independent, AI-assisted adversarial review
   against a stable diff; it is not a substitute for the owner's own reading.

## 9. What was changed — and what was preserved

### 9.1 The new and changed sources

| the file | what it is |
|---|---|
| `matrix-core/src/main/java/io/matrix/cognitive/ActiveDiscovery.java` | **new** — the authorization contract, the decision, and the three durable record types |
| `matrix-core/src/main/java/io/matrix/cognitive/CognitiveKernel.java` | the **PROPOSE → AUTHORIZE → PROBE** path, the gate, the refusal path and the three records |
| `matrix-core/src/main/java/io/matrix/cognitive/CognitiveService.java` | the serving wiring: the issuer, the unconditional gate, the two package-private test seams |
| `matrix-core/src/main/java/io/matrix/cognitive/CognitiveStore.java` | three new tables, their insert-only API and reads, and the task close |
| `matrix-core/src/test/java/io/matrix/cognitive/ActiveDiscoveryServedTest.java` | **new** — the served regression, **21 tests** |
| `scripts/active-discovery-retain.py` | **new** — the retention step and the verifier that re-derives the published figures |

**`LampEnvironment` is NOT changed** — its public surface is a guard of its own
(`LampEnvironmentTest`: "THE RULE DOES NOT LEAK"), and the test counts the probes through a
wrapper instead of widening the production class.

### 9.2 The prior evidence — preserved, and one disclosure

**The prior milestone's suites publish into `docs-v2/engineering/` and rewrite the prior rows,
the prior `CHECKSUMS.sha256` and the prior summaries on every run.** They were **not** run in
this wave's acceptance round: the acceptance round is scoped to the **named targeted
regression** (`io.matrix.cognitive.ActiveDiscoveryServedTest`), and running the broad
publishers would have rewritten the owner's local bytes for no measurement. **What this means
honestly:** the acceptance round's evidence is the named regression and the three named kernel
regressions beside it — `CognitiveKernelTest`, `CognitiveRequestLifecycleTest` and
`CognitiveContradictionDurabilityTest`, all green — and **the whole `io.matrix.cognitive.*`
package was NOT re-run against the corrected source**. The static check found **no external
caller** of the changed APIs outside this wave's own files, and the corrections add two durable
records and four trace steps per probe and change no existing assertion; **but the broader
package is not a claim this wave makes.** The verification that the prior evidence is intact
is:

```
$ sha256sum -c docs-v2/engineering/evidence/crj01-closure/MANIFEST.sha256
… 39 files … 39 OK, 0 failed
```

**The three local legacy JSONs are left exactly as they are.**
`docs-v2/engineering/CRJ-01-EVIDENCE.json`,
`docs-v2/engineering/CRJ-01-EVIDENCE-DOMAIN-B.json` and
`docs-v2/engineering/CRJ-01-FREEZE-RECORD.json` carry the owner's **locally dirty** bytes,
which the owner has restored. **This wave does not restore tracked owner files from `HEAD`,
and it did not touch these three files** — they are the owner's bytes, not this wave's.

**The disclosure.** `docs-v2/engineering/CRJ-01-H2-EVIDENCE.json` is **untracked** in this
repository — it is not in `HEAD` — and it is rewritten by the `CRJ01H2ServedTransferTest` with
**fresh measured nanosecond counts** on every run. Its **canonical copy** is
`docs-v2/engineering/evidence/crj01-h2-served-transfer/CRJ-01-H2-EVIDENCE.json`
(`sha256 1f532576336325317536bd22db532ec84e9005161a5b4db7156aba1ff9633c57`), and the working
copy was **restored from it** after the earlier run. **No prior evidence was altered by this
wave's acceptance round.**

### 9.3 The evidence chain of this wave

```
docs-v2/engineering/evidence/crj01-active-discovery/
├── CRJ-01-ACTIVE-DISCOVERY-ROWS.json                     the measured rows (deterministic)
├── TEST-io.matrix.cognitive.ActiveDiscoveryServedTest.GREEN.xml            21 tests, 0 failures
├── TEST-io.matrix.cognitive.ActiveDiscoveryServedTest.RED.xml              21 tests, 12 failures
├── TEST-io.matrix.cognitive.ActiveDiscoveryServedTest.RED.pre-acceptance.xml
│                                                           12 tests, 7 failures — the EARLIER
│                                                           source, kept and not replaced
├── MANIFEST.sha256                                       the digests of every retained artefact
└── MANIFEST.sha256.sha256                                the manifest's own digest
```

**The manifest's own digest:**
`sha256 7a31251d0df3a70d0ae641b74dde5bca78d795133941d449a28042f8dbcbe0a2`.

`python3 scripts/active-discovery-retain.py --check` verifies the seven pinned artefacts **and
re-derives every published figure of this report from the retained rows** — the four assignments,
the narrowing `16 → 8 → 4 → 2` then `8 → 4 → 2 → 1`, the constant gain of 0.5, the held-out
prediction against the observation, the discrepancy, the settled statement and the durable
ordering — and compares them with the XMLs' own counts. A silent edit of an artefact **breaks
the check** rather than quietly changing a number.

**A note on immutability.** The JUnit XMLs carry a `timestamp` and a `time`, so their **bytes**
move on any re-run; the **rows** do not, because they carry neither. The manifest is what pins
them, and the rule is that a retained artefact is **never silently overwritten** — a change is a
**finding** and is reported as one.

**The retained evidence is bound to the delivered code, and the binding is checkable.** Every
line number the retained RED XML names as a stack frame exists in the delivered test source:

```
$ grep -o 'ActiveDiscoveryServedTest\.java:[0-9]*' …RED.xml | sort -u
196, 445, 478, 518, 538, 673, 696, 717, 738, 756, 809, 861   ← every one of them EXISTS in
                                                                the delivered test source
$ grep -o 'ActiveDiscoveryServedTest\.java:[0-9]*' …RED.pre-acceptance.xml | sort -u
195, 434, 463, 503, 523, 579, 630                             ← the EARLIER source; the frames
                                                                name the source as it stood
                                                                BEFORE the acceptance
                                                                corrections, and are not
                                                                claimed to match the
                                                                delivered one
```

This check exists because the independent review found the **previous** retained XMLs naming
line numbers that the delivered source did **not** contain — the source had been re-laid-out
after the run. Both runs were repeated on the delivered tree, and the check above is how a
reader confirms it. **The pre-acceptance run is a record of the defect as it was, against the
source as it was; it is kept, and it is not presented as a frame list for the delivered
source.**

## 10. The next experiment — and the owner's decisions

### 10.1 The assignment

`docs-v2/engineering/CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md` answers the prior
milestone's §6.5 question with a **counterexample and a recommendation**:

> **No single existing family satisfies all five requirements.** The corpus report journey
> (**F2**) has independent instances, disjoint splits, distinct later tasks and the passive /
> fixed / learning arms — but **no discriminating probe**. The micro-world (**F1**) has a
> discriminating probe — but **no instances** and **no disjoint splits**.

The assignment is therefore **F2 with three missing integrations**: **A1** a discriminating
acquisition (the acquisition must be chosen by what it **separates**, not by what is
**uncovered**), **A2** an **enforced** `EvidenceAcquisition.offer` — which today has **no
production caller** and is therefore **dead on the served path** — and **A3** a durable journey
record. The document carries an **executable acceptance specification** (AC1–AC7) with concrete
existing fixtures and **four required tests**.

**No new simulator and no expansion of the scope are proposed.** Option **C** (a new environment)
is explicitly **out of scope**.

### 10.2 The owner's decisions — asked for, and NOT blocking

| the decision | what it is | the recommendation | does it block the DEV-only work? |
|---|---|---|---|
| **OD-A** | the **sealed evaluation's isolation** — whether a comparison may use the sealed set at all, and under what isolation | the prior milestone's rule is reused as it stands; **the comparison is not extended to manufacture a denominator** | **NO** — the DEV-only work below does not touch the sealed set |
| **OD-B** | the **family** for the next wave | **A — the corpus report journey** with A1–A3. It is the smallest **existing** family with independent instances and disjoint splits | **NO** — the recommendation is already stated, and the DEV-only work is on the **dev** split |
| **OD-C** | whether the **learning-episode route** (`MicroWorldEpisodeRunner.java:219`) is brought under the same gate | the gate's scope is stated to be the served cognitive route; extending it is a separate, bounded change | **NO** — it is a separate change and it is not part of the next experiment |

**These three decisions are asked for, and they are NOT a prerequisite for the DEV-only
follow-up.** The next experiment below is a **development** measurement on the **dev** split; it
reads no sealed gold, it publishes no comparative claim, and it needs none of the three
answers to begin. **No owner question was added to the governance register** for them: this
wave's governance edits are limited to `PROJECT-STATE`, `ROADMAP` and `CAPABILITY-REGISTRY`,
and a question that does not block anything is a question that does not belong in the register
of the questions that do.

### 10.3 The concrete next experiment

**The next experiment is the corpus journey with a discriminating acquisition (A1) and the
enforced `EvidenceAcquisition.offer` (A2)**, on the **dev** split only, with the **sealed** split
untouched. It must produce: a durable record that orders **acquisition → proposal → observation
→ revision**, a promotion whose `ValidationKind` names the split it was measured on, and a
**counterexample** for the acquisition that separates nothing.

**It does not wait for OD-A, OD-B or OD-C.** It is a DEV-only measurement and it can start on
the recommendation already stated in §10.2.

**And the first thing to do, before any of it: the owner reads §4's table of falsifier verdicts
and says which of them they do not accept.**
