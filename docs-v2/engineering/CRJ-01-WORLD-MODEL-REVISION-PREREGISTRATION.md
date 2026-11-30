# CRJ-01 / WORLD-MODEL-REVISION — preregistration

**Status:** **PREREGISTERED — written BEFORE the family was commissioned, BEFORE the mechanism
was implemented and BEFORE any arm was executed.** This document is the contract the wave is
held to; the report (`CRJ-01-WORLD-MODEL-REVISION.md`) is the account of what happened against
it.

**Baseline:** `77b55b9a7bb063c9300125b436333423bccf07d5` (`develop`, detached) — *WAL: evaluate
information-guided acquisition on the served corpus journey (#95)*.
**Date:** 2026-11-30. **Family:** the micro-world (`io.matrix.cognitive.microworld`) with the
`LampEnvironment`, reached through the served cognitive route `POST /v1/cognitive/observe`.
**Predecessors read for this wave:** `CRJ-01-INFORMATION-GUIDED-ACQUISITION.md`,
`CRJ-01-ACTIVE-DISCOVERY.md`, `evidence/crj01-iga/WORLD-MODEL-REVISION-GAP.md` (the P4 trace),
`governance/COGNITIVE-DEVELOPMENT-PROGRAM.md`, `governance/PROJECT-STATE.md`,
`governance/ROADMAP.md`, `governance/DECISION-REGISTER.md`, `governance/OPEN-QUESTIONS.md`.

---

## 1. What this wave is, and what it is not

**It is.** A **DEV mechanism wave** on the smallest existing non-document family that supports
an informative probe and a post-revision task. It builds the *versioned* half of the world-model
mechanism that the P4 trace showed to be missing, and it measures that mechanism on a
**restricted, independently commissioned** hypothesis family so that two things the unrestricted
family cannot show become visible: that the **selector's choice is a discrimination** and not a
documented tie-break, and that a **misspecified** family is detected rather than silently
believed.

**It is not.** Not a new capability claim. Not a superiority claim. Not a sealed evaluation. Not
a change to any default. Not a physical-domain extension. Not a second kernel, a second store, a
second authorization gate, a second information-gain formula, a second disposition rule, a new
simulator or a new world.

**The wave is DEV-only.** The reserved evaluation assignment is scored inside the DEV tree and
the result is DEV evidence. It is not a held-out benchmark and it is not reported as one.

**Explicitly OUT OF SCOPE — the learning-episode probe bypass.** The second production call site
of `MicroWorldEnvironment.probe` (`io.matrix.learning.env.MicroWorldEpisodeRunner:219`) consults
no authority and writes no durable record. The IGA wave measured and disclosed that bypass; this
wave **does not close it, does not claim it is closed, and does not use that route** to obtain
any measurement. Every measurement here is taken on the **served** route, where the gate is
unconditional.

---

## 2. The five distinctions this wave must keep apart

The task names them and they are not the same thing. Each gets its own instrument.

| # | the distinction | what it is | the instrument | what it may NOT be used for |
|---|---|---|---|---|
| **D1** | **restriction / inductive bias** | a **smaller, versioned, frozen** candidate family the learner starts from — a prior, fixed **before** any observation | the commissioned family catalogue, frozen with SHA-256 and provenance | it is **not** a result and **not** evidence of anything; a restriction that happens to contain the truth is a *lucky prior*, and the wave says so |
| **D2** | **revision** | the **narrowing** of the surviving candidates produced **by an observation**, with a durable version, a parent and the observation's provenance | the `cognitive_world_model_revision` chain in the existing `CognitiveStore` | it is **not** the restriction: a revision that happens to reproduce the restricted family is still a revision and is measured as one |
| **D3** | **independent validation** | a check that does not run through the learner's own path | the **existing** test-only `io.matrix.crj.microworld.LampTruthOracle` (four literal rows) and its `crosscheck` | it is **not** the environment: the oracle is a separately written table, and a disagreement voids the run |
| **D4** | **untouched evaluation** | an assignment **reserved before the experiments**, never probed, never used for selection or learning, and answered **prediction-only** after a restart | the reserved assignment of the frozen split | it is **not** a selection signal, **not** a learning input, and its answer is **never fed back** — there is no evaluation feedback channel |
| **D5** | **misspecification** | the case where the **family does not contain the world's rule** — the prior is wrong | a second, differently-derived restricted family, frozen with the same provenance discipline | it is **not** a failed experiment to be tuned away: a misspecified family that is **detected** is a result, and a misspecified family that is **not** detected is a falsification that is retained |

**A prior that contains the truth and a revision that finds it are different claims.** The wave
reports the family identity and version on every durable revision precisely so that a reader can
tell which of the two produced the answer.

---

## 3. The commissioning protocol — the family and the split are frozen BEFORE the mechanism

### 3.1 The rules of the commissioning

1. **An independent author** (a separate agent, not the implementer) writes the family
   catalogue. It is given: the input variables, the canonical assignment keys, the candidate
   identifier convention, the **Gini** expected-information-gain formula
   (`gain = 1 − (p² + q²)` over the survivors' own split), and the requirement that the
   catalogue declare, for every family, a **selection rule that does not refer to the world's
   hidden rule**.
2. **The true lamp rule and the oracle are NOT disclosed to the author.** The author is
   forbidden to read, and does not read:
   `LampEnvironment.java` (the private rule), `LampTruthOracle.java` (the four literal rows),
   `LampHeldOutSplitTest.java` (the fixture's expected outputs), `ActiveDiscoveryServedTest.java`
   (it names the conjunction), `HypothesisSpace.java` (its javadoc names the conjunction),
   `MicroWorldSessionTest.java` and `DomainExhaustionTest.java`. The catalogue records the
   forbidden list and the author states that it did not read them.
3. **The catalogue is frozen by SHA-256 before the mechanism is implemented.** The frozen file
   is a tracked DEV experimental input; the manifest in
   `docs-v2/engineering/evidence/crj01-wmr/` pins its digest and the digests of the production
   files it was authored against.
4. **The split is reserved in the same frozen artefact**, by a declared rule that does not refer
   to the truth: one assignment is the **reserved** one (never probed, never learned from, never
   used for selection) and the rest are the **learning** ones.
5. **Whether a family is well-specified is determined AFTER the freeze**, by the wave owner,
   against the oracle — never by the author, who cannot know. The determination is a *finding
   about the frozen artefact*, not an input to it.

### 3.2 What the catalogue must contain

For every family: an id, a version, the **selection rule** in prose, the **assumptions** the
family embodies, the **scope** it claims (variables, assignment count, what it does and does
not cover), and the candidates as explicit truth tables. The catalogue also carries the
**reserved assignment** and the learning assignments.

### 3.3 The families the catalogue must contain

* **one restricted family** — a proper restriction of the sixteen unrestricted candidates, chosen
  by a declared blind rule; the wave's **primary** arm;
* **at least one further restricted family**, chosen by a **different** declared blind rule, for
  the **misspecification** control — whether it is well-specified is decided after the freeze;
* the catalogue must not contain the unrestricted sixteen: that is the **equal-score control**
  and it is the production default, unchanged.

### 3.4 The selection rule must be blind AND must make the choice discriminating

The restricted family must **discriminate**: at the first proposal the expected information gain
must be **unequal** across the candidate assignments, and the assignment the system proposes
must be the **unique** maximum. This is a property of the family and the assignment set alone —
it is computable **without** knowing the truth, so it is a legitimate blind criterion. The
unrestricted family cannot satisfy it (its gain is the constant `0.5` at every step, which is
the **equal-score control**), and that contrast is the point of the restricted family.

---

## 4. The mechanism to be built — the minimal versioned integration

Everything is **opt-in** and **off by default**. With the switch off, the served route behaves
exactly as it does at the baseline: the unrestricted sixteen candidates, the constant `"v1"`
prediction basis, no new durable row, no new column value.

### 4.1 One new durable artefact

`cognitive_world_model_revision` in the **existing** `CognitiveStore` (the existing SQLite file,
the existing `migrate()` path). **Additive**: a new table, `SCHEMA_VERSION` 4 → 5, the
repository's own `(id, version)` identity and its own `"v" + n` version convention, written on
the **existing** `cognitive.probe` sequence counter. Its columns carry:

| the requirement | the column |
|---|---|
| workspace / model / environment / **family** identity and version | `workspace_id`, `model_id`, `environment_id`, `family_id`, `family_version` |
| **parent** | `parent_version` |
| **survivors** | `surviving_hypothesis_ids`, `survivor_count`, `prior_surviving_count` |
| **observation provenance** | `observation_id`, `case_id`, `assignment_key`, `episode_id`, `sequence` |
| **reason / disposition** | `reason`, `disposition` (the existing `ObservationDisposition.name()`) |
| **assumptions / scope** | `assumptions`, `scope` |
| the revision's own state | `state` (`ACTIVE` / `SUPERSEDED` / `INSUFFICIENT`) |

### 4.2 The wiring

* The kernel writes the revision **at the moment the model is revised** — after the observation
  is committed and after the `OBSERVATION_COMMITTED` checkpoint, so that an interruption between
  the commit and the revision is a state the wave can produce and repair.
* `Prediction.basis` / `Prediction.basisVersion` carry the **actual durable producer**: the
  model identity and the **version** of the revision chain that produced the answer, instead of
  the constant `"surviving-hypotheses"` / `"v1"`. The version named **exists** in the durable
  chain — the chain starts at `v1`, the **initial model** of the frozen family, so every
  prediction names a row that is really there.
* The durable **proposal** carries the **model version it was computed from**, so that the
  proposal, the prior prediction and the model version are all **precommitted before** the
  authorised probe.
* **Atomic revision plus activation**: the new version and the retirement of its parent happen
  in **one transaction**.
* **Idempotency**: writing the same version with the same content again has **no second effect**.
* **Version replay**: writing a version that exists with **different** content is an explicit
  conflict (`CognitiveConflictException`, `IMMUTABLE_RECORD`).
* **Stale model version**: a revision whose `parent_version` is not the currently active version
  is refused — a stale writer cannot overwrite a newer model.
* **Isolation**: the durable revisions are read **per workspace**; one workspace's chain is
  invisible to another.
* **Restart and crash recovery after a durable observation**: on restore the kernel compares the
  restored model with the last recorded revision. If they differ — the signature of a request
  that died between the commit and the revision — the kernel writes a **reconciled** version
  that names the discrepancy, **without probing the world again**. The recovery never re-probes.

### 4.3 The three model states the mechanism must tell apart

| the state | the trigger | the durable effect |
|---|---|---|
| **consistent narrowing** | an **admissible** observation (its disposition constrains the model) that leaves survivors | a new version; the survivors are a **strict** subset of the parent's; the eliminated candidates are exactly those the observation contradicts |
| **admissible observation exhausting the model** | an admissible observation after which **no** candidate of the family remains consistent | a new version in the state **`INSUFFICIENT`**, with an explicit reason; the system **declares insufficiency** and abstains. It does **not** settle on a candidate and it does **not** crash |
| **ineligible / conflicting observation** | the observation's disposition does **not** constrain the model (a held contradiction, an unresolved conflict) | **NO model mutation at all** — no version, no change of the active version, no change of the survivors |

The authorization gate and the conflict gates are **preserved**: a refused probe writes no
revision, and a conflicting observation constrains nothing.

### 4.4 The reserved assignment

The reserved assignment is **excluded from the learner's proposal pool** — it is never a
candidate for learning and never a selection signal. When the served route is asked about it,
the cycle serves a **prediction-only** answer: a durable prediction naming the model version,
**no probe, no observation, no case, no revision, no model mutation**. The world is not asked at
all.

---

## 5. Hypotheses and falsifiers

Each hypothesis is a claim that can go **red** against the durable record, not against a
fixture's internals.

| id | the hypothesis | the falsifier — the check that can go red | the mechanism by which it goes red |
|---|---|---|---|
| **H1** | the model revision is **durable, versioned and attributable** | every committed observation that constrains the model has a revision row; the row's `parent_version` is the previously active version; the survivors of the row are a strict subset of the parent's; and `Prediction.basisVersion` names a version that **exists** in the chain | the row is missing (the write is after the commit and something failed), the chain forks (two rows claim the same parent), the survivors do not narrow (the observation was held), or the basis is still the constant `"v1"` |
| **H2** | the revision and its **activation** are atomic | after any number of interruptions and restarts, exactly **one** version per model is `ACTIVE` (or `INSUFFICIENT`), and no version is both `ACTIVE` and `SUPERSEDED` | a crash between the insert and the retirement leaves two active versions; a retirement without an insert leaves none |
| **H3** | the recovery after a durable observation **does not re-probe** | the world's own probe counter does **not** advance across the recovery, and the reconciled version names the discrepancy in its reason | the recovery path reaches `environment.probe`; the reconciliation silently rewrites a version instead of writing a new one |
| **H4** | the **selector's choice is a discrimination** | recomputed from the durable `prior_surviving_hypothesis_ids`, the expected information gain (Gini) is **unequal** across the candidate assignments and the proposed assignment is the **unique** maximum | the restricted family's gains are equal (the restriction is too symmetric) or the proposal is not the maximum (the tie-break, not the gain, chose) |
| **H5** | the **equal-score control** behaves differently | on the **unrestricted** sixteen the gain is equal at every candidate and the proposal is the **documented tie-break** (the canonically first key) | a change to `proposeExperiment` that silently prefers a key over the gain |
| **H6** | the **precommitment** is real | the durable proposal's sequence is **below** the authorization's and the execution's; it carries the **prior prediction** and the **model version**; and the model version it names is the one the revision chain had active at that position | the model version is written after the probe; the proposal's sequence is not below the execution's; the basis names a version that does not exist |
| **H7** | the three **model states** are told apart | consistent narrowing produces a new active version with fewer survivors; an admissible observation that empties the model produces an `INSUFFICIENT` version and an **abstention**; an ineligible/conflicting observation produces **no** version at all and leaves the active version untouched | the mechanism writes a version for a held observation; the exhausted model settles on a candidate instead of abstaining; the exhausted model crashes |
| **H8** | a **misspecified** family is **detected** | on the misspecified arm the mechanism reaches the `INSUFFICIENT` state (or a wrong settled model that the reserved assignment exposes) — and the detection is **recorded**, not silently absorbed | the misspecified arm settles on a rule and the durable record shows no insufficiency |
| **H9** | the reserved assignment is **untouched** | the reserved assignment appears in **no** proposal, **no** execution, **no** observation and **no** case; and the prediction-only answer writes a prediction and **nothing else** | the reserved assignment is proposed; it is probed; a case is written for it; the model is mutated by it |
| **H10** | the answer on the reserved assignment is **scored independently** and **abstains on disagreement** | the answer is scored against the **existing** test-only oracle; when the model disagrees the system **abstains** and says so | the scoring uses the learner's own path; the system asserts a value it does not hold |
| **H11** | **no evaluation feedback** | after the reserved assignment is answered, the durable chain of the model contains **no** version whose provenance is the reserved assignment, and the survivors are **unchanged** by the answer | the answer is applied to the model; the reserved assignment produces a revision |
| **H12** | the **authorization and conflict gates** still hold | a refused probe (wrong / missing / stale authority) leaves the world's counter, the chain and the survivors **untouched**; a conflicting observation constrains nothing | the refusal still writes a revision; the conflict still narrows the model |
| **H13** | the **defaults are unchanged** | with the mechanism off, the served route behaves exactly as at the baseline: the unrestricted sixteen, the constant basis `"surviving-hypotheses"` / `"v1"`, **no** row in the new table, and the historical named suites stay green | a default path writes a revision or changes the basis; a historical fixture has to be edited |
| **H14** | the **family never expands** | every version in the chain carries the **same** `family_id` and `family_version`, and the family's candidate count is constant | a version carries a different family; the family grows |
| **H15** | **isolation** | a revision written into another workspace is invisible to this workspace's read-back and does not change the active version | the read-back ignores the workspace; the active version is workspace-independent |

---

## 6. The executable controls

Every control is a named test in **`io.matrix.cognitive.WorldModelRevisionServedTest`** — the
acceptance gate — or a verified named regression the gate orchestrates. Every one of them goes
through the **served route** (`CognitiveResource` → `CognitiveService` → `CognitiveKernel`).

| id | the control | what must be true |
|---|---|---|
| **C1** | **unrestricted exhaustion** | on the unrestricted sixteen the model narrows `16 → 8 → 4 → 2 → 1` and the domain is exhausted — the existing exhaustion theorem, unchanged |
| **C2** | **misspecified family** | the family that does not contain the world's rule reaches the explicit insufficiency state; the answer on the reserved assignment **abstains** |
| **C3** | **equal scores** | on the unrestricted sixteen the gains are equal and the proposal is the documented tie-break |
| **C4** | **revision disabled** | with the mechanism off there is **no** revision row, the basis is the legacy constant, and the probe journey is the legacy journey |
| **C5** | **wrong / missing / stale authorization** | each of the three refusals: the world is not asked, **no** revision is written, the active version is unchanged |
| **C6** | **incorrect observation** | an observation that contradicts a **unanimous** prediction is **held**: **no** model mutation, no version, the survivors unchanged |
| **C7** | **conflicting observation** | the world's own fault injector produces a flagged observation that is quarantined: no model mutation |
| **C8** | **stale model version** | a revision whose parent is not the active version is **refused** |
| **C9** | **model replay** | the same version with the same content has no second effect; with **different** content it is an explicit conflict |
| **C10** | **workspace separation** | another workspace's revision is invisible here |
| **C11** | **interrupted observation-to-revision** | the request is interrupted between the durable observation and the revision; after a restart the model is repaired by a **reconciled** version and the world is **not** asked again |
| **C12** | **side-effect-free prediction-only** | the reserved assignment's answer writes a prediction and **nothing else**: no probe, no case, no evidence, no revision, no model mutation |

---

## 7. The acceptance criteria

The wave is **accepted** when:

1. **`io.matrix.cognitive.WorldModelRevisionServedTest` is GREEN** and it exercises the **served
   route** for the journey, the evaluation and every control C1–C12.
2. Every hypothesis H1–H15 has a **recorded verdict** — supported, **falsified**, or
   **not established** — with the evidence path that decided it. A falsified hypothesis is
   **retained**, not tuned away.
3. The **retained evidence** (the JUnit XMLs, the per-case rows, the frozen catalogue, the
   manifest with SHA-256 digests) is on disk and every published number is re-derivable from it.
4. An **independent review** has read the state and its **material findings** are either fixed
   and re-measured or recorded as open.
5. The **canonical project records** are updated **only** for what was demonstrated, and the
   next experiment is **designed** (independently specified worlds, a controlled real rule
   change).

The wave is **not** accepted if the reserved assignment was used for selection or learning, if
the mechanism changed a default, if a historical fixture had to be edited, or if the answer on
the reserved assignment came from the learner's own path.

---

## 8. What this wave will NOT claim

* **No superiority.** There is no comparison arm and no p-value. The restricted family is a
  *different instrument*, not a better one.
* **No sealed claim.** The reserved assignment is DEV evidence. It was reserved before the
  experiments and it is untouched, but it is **not** a sealed set and it is **not** reported as
  one.
* **No generalisation.** One world, four assignments, one family catalogue, one evaluation
  assignment. The denominator of the reserved evaluation is **1**.
* **No universal enforcement.** The learning-episode route is **outside** the gate and this wave
  does not close it (§1).
* **No calibration claim.** The confidence field is not calibrated and nothing here measures it.
* **No claim that the restriction helped.** A restricted family may contain the truth or not; the
  wave reports which, and reports the misspecification case as a **detection** result, not as a
  win.

---

## 9. A stated deviation from the P4 trace's recommendation

The P4 trace (`evidence/crj01-iga/WORLD-MODEL-REVISION-GAP.md` §6.3) recommended that the wave
**not change the columns of the five probe tables**. This wave **adds two columns** to
`cognitive_probe_proposal` — `model_id` and `model_version` — through the store's own established
`addColumnIfMissing` path, with `''` as the default for every row written before the change.

**Why the deviation is necessary.** The task requires the **model version to be precommitted
before the authorised probe**. Without the columns, the version a proposal was computed from
could only be *inferred* from the revision chain by a reader who reconstructs the chain's
ordering — an inference, not a precommitment. The gap's own §6.2 says the *wiring* is the
missing thing; the columns are the smallest way to make that wiring legible in the durable
record. The change is **additive**, the default path writes `''`, and no existing row, index or
fixture is rewritten.

---

## 10. The commands this wave runs

Named offline Gradle tests only, under the repository's lock, with the pinned JDK:

```bash
env -u GIT_CONFIG_COUNT JAVA_HOME=$HOME/jdk25 GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.cognitive.WorldModelRevisionServedTest" --console=plain
```

The retained evidence is the **JUnit XML** under `matrix-core/build/test-results/test/`, copied
into `docs-v2/engineering/evidence/crj01-wmr/`. The manifest pins the digests.
