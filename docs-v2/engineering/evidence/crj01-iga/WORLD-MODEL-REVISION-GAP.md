# CRJ-01 / ACTIVE-DISCOVERY II — P4: the WORLD-MODEL-REVISION gap

**Role:** INDEPENDENT TRACER. **Scope:** read-only trace of the smallest existing **non-document**
family that supports (a) an informative probe and (b) untouched post-revision work, plus the
exact minimal **versioned** integration gap a future **WORLD-MODEL-REVISION** wave would close.

**Status:** **TRACE ONLY — nothing was implemented, nothing was proposed for adoption, no git
write was performed, no file other than this one was created or modified.** The lamp fixtures
were read and measured; none of them was touched.

**Baseline of the trace:** `d7e1d49d` (`WAL: serve an authorized active discovery lamp pilot
(#94)`) — the tree as it stood when this trace ran.
**Date:** 2026-11-30.
**Companions:** `docs-v2/engineering/CRJ-01-INFORMATION-GUIDED-ACQUISITION-PREREGISTRATION.md`
(this wave's contract) · `docs-v2/engineering/CRJ-01-ACTIVE-DISCOVERY-PREREGISTRATION.md` (the
served lamp pilot) · `docs-v2/engineering/CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md` (the
family counterexample) · `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-NEXT-JOURNEY.md` (§6.5,
the gaps M1–M4).

> **How to read this document.** §1 names the family and proves it is the smallest one that
> satisfies the two requirements, and says why each rejected family fails. §2 lists every
> production caller of the probe/observation path. §3 lists the fixtures, and says exactly how
> the lamp family is preserved. §4 states the falsifiers of the informative-probe property.
> §5 names the existing executable controls and the NEW test class that would carry the
> property. §6 states the exact minimal versioned integration gap. §7 states the material
> environment changes as **separate proposals, none implemented**. §8 states the limits.
> §9 states the commands run and their outcomes.

---

## 1. The family

### 1.1 The chosen family: the **micro-world** (`io.matrix.cognitive.microworld`, the `LampEnvironment`)

**The family's own files** — `matrix-core/src/main/java/io/matrix/cognitive/microworld/`, twelve
files:

| file | what it contributes |
|---|---|
| `LampEnvironment.java` | the world: two inputs, one output, one **private** rule (`LampEnvironment.java:126-128`), the probe (`:83-88`), the fault injector (`:102-107`), the probe counter (`:65`) |
| `MicroWorldEnvironment.java` | the one-method interface: `probe(WorldInput)` |
| `MicroWorldSession.java` | the learner: the hypothesis set, the prior prediction, the **proposal** with its rationale, the disposition decision |
| `HypothesisSpace.java` | the candidate rules, the exact consistency test, the **computed** expected information gain (`:201-225`) |
| `RuleHypothesis.java` | a candidate rule as a truth table over the assignment keys |
| `Experiment.java` | the proposal record: the assignment, the **computed** gain, the rationale (`:41-68`) |
| `Observation.java` | the raw answer: assignment, outcome, adversarial flag, instant, disposition |
| `ObservationDisposition.java` | the epistemic state of an observation and the legal transitions |
| `HypothesisPrediction.java` | the prior forecast: value, `unanimous`, **named** disagreeing hypotheses |
| `PredictionError.java`, `RejectedHypothesis.java` | what was ruled out and why; what contradicted a belief |

The family's **satellites** (same mechanism, other packages): `io.matrix.cognitive.ActiveDiscovery`
(the authorization gate and the four journey records) · `io.matrix.cognitive.MicroWorldCodec`
(the codec to the durable case, the content-derived case id) · `io.matrix.cognitive.MicroWorldComputation`
· `io.matrix.cognitive.MicroWorldReferenceMethod` · `io.matrix.cognitive.MicroWorldSettledModelMethod`
· `io.matrix.cognitive.worldstate.MicroWorldStateAdapter` · `io.matrix.learning.env.MicroWorldEpisodeRunner`.

### 1.2 Why this family and not another

**(a) — an observation whose outcome separates two hypotheses.** The micro-world *computes* the
gain instead of asserting it: `HypothesisSpace.informationGain(input, survivors)` returns
`1 − (p² + q²)` over the survivors' actual split (`HypothesisSpace.java:201-225`); the session
picks the unobserved assignment of **maximal** gain (`MicroWorldSession.java:436-464`) with a
declared tie-break (the canonical key order, `:430-432`); the rationale **names the hypotheses
on both sides** (`:611-632`); and the prior forecast names the disagreeing hypotheses
(`HypothesisPrediction.java:28-30`). Measured on the lamp (§9, command 4): the outcome of the
probe at `power=1,switch=0` eliminates **exactly half** of the surviving hypotheses (4 → 2).
That is an observation that *separates*, not one that merely covers a gap.

**(b) — a later task the revised model answers, which was not developed against.** After
**three** observations the model has been revised (16 → 8 → 4 → 2 survivors) and exactly **one**
assignment of the domain — `power=1,switch=1` — has **not** been observed. Measured (§9,
command 5): the revised model answers that later task as a **named disagreement**
(`unanimous = false`, `disagreeingHypothesisIds = [h-0001]`), and the independent oracle says the
truth is `true` (`LampTruthOracle.java:53`, `:172-179`) — the truth is covered by the
disagreeing hypothesis `h-0001`. **Denominator: 1.** The untouched slot closes at the fourth
observation, and that closure is a theorem, not a defect: the domain is exhausted exactly when
the model settles (`DomainExhaustionTest.java:82-121`).

**The number of instances the family has.** This is the honest limit of the family and it is
stated here rather than discovered later:

| dimension | count | evidence |
|---|---|---|
| environment classes in production | **1** (`LampEnvironment` is the only production `MicroWorldEnvironment`) | `LampEnvironment.java:44`; the only other implementations are in `src/test` (`ActiveDiscoveryServedTest.java:1464`, `:1520`; `CognitiveKernelTest.java:421`; `CognitiveCycleBudgetTest.java:220`; `CanonicalContractCoverageTest.java:105`; `CognitiveContradictionDurabilityTest.java:537`; `InformationGuidedAcquisitionServedTest.java:452`) |
| worlds | **1** — the lamp | `LampEnvironment.java:44` |
| assignments per world | **4** (`power`, `switch`) | `WorldInput.java:36`; `HypothesisSpace.unbiased().allAssignments()` |
| hidden rules per world | **1**, private | `LampEnvironment.java:126-128` |
| candidate rules in the space | **16** (= 2^(2^2)) | `HypothesisSpace.java:41`, `:80-82`; `DomainExhaustionTest.java:62` |
| served routes | **1** — `POST /v1/cognitive/observe` | `CognitiveResource.java:72-74` |
| production `environment.probe(...)` call sites | **2** | `CognitiveKernel.java:1643`; `MicroWorldEpisodeRunner.java:219` |
| durable probe tables | **5** | `CognitiveStore.java:559-669` |
| independent oracles | **1** (`LampTruthOracle`, four literal rows) | `LampTruthOracle.java:32-180` |
| **untouched later tasks available** | **1** | §1.2(b) above, measured |

### 1.3 The rejected families, and the exact reason each fails

| the family | where | fails | why, with the evidence |
|---|---|---|---|
| **the corpus report journey** (documents → claims → answers) | `io.matrix.cognitive.report.*`, `ArtifactReportResource.journey` | **excluded by the task's own definition** (it is *the document family*), **and (a)** | The assignment's counterexample is explicit: the corpus family's acquisition is a *document import chosen by uncovered terms*, not an experiment that separates competing hypotheses — "The corpus family has no hidden rule to discover: the rule is the answer" (`CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md:55`); the request it builds is `EvidenceAcquisition.forUncoveredTerms` (`EvidenceAcquisition.java:293-306`). |
| **the active-discovery probe route** | `io.matrix.cognitive.ActiveDiscovery`; the five `cognitive_probe_*` tables | **(a) and (b)** — it is a **contract, not a family** | `ActiveDiscovery.decide(...)` (`ActiveDiscovery.java:315-509`) observes nothing and owns no environment; it decides whether a *candidate* action may run against the *recorded* authority. Its only environment binding is the micro-world's: `ActiveDiscovery.java:248-250` returns `MicroWorldStateAdapter.ENVIRONMENT_ID` = `"micro-world.lamp"` (`MicroWorldStateAdapter.java:38`). It is the micro-world's probe route with the world removed — so it fails (a) and (b) on its own and must be **reused**, not re-chosen. |
| **the logic package** (entailment / plausibility over propositions) | `io.matrix.knowledge.EntailmentChecker`, `Derivation`, `DerivationStatus`; the portfolio wrapper `io.matrix.cognitive.algorithms.EntailmentMethod` | **(a)** and **(b)** | `EntailmentChecker.entails(goal, facts, rules)` (`EntailmentChecker.java:77-124`) is a **bounded exhaustive enumerator over ground propositional models**: its verdict is a function of the premises and the rules alone. There is no environment, no observation and no outcome, so there is nothing whose outcome could separate two hypotheses; the "hypotheses" are the premises, and no world can answer. It has no model revision and no later task. **It is nevertheless the right decision procedure for the future wave** — see §6. |
| **the learning adapter** (`io.matrix.learning.env.*`) | `MicroWorldEpisodeRunner` | **not served** — it cannot carry a wave | The assignment records the adapter's serving path as "none" (`CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md:66-69`). It is the micro-world family **without** a served route. It is, however, where the **existing bound** that leaves a later task untouched lives (`MicroWorldEpisodeRunner.java:144-147`, the `stepLimit` parameter) — see §6. |
| **the causal mechanisms** (`io.matrix.consciousness.CausalEmergence`) | `io.matrix.consciousness` | **not served**; no production caller | same citation (`CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md:66-69`). Fails (a) and (b) for the same reason: nothing observes, nothing is revised. |
| **the knowledge/claim family** (`Claim`, `Case`, `Evidence`, `ContradictionDetector`, `ClaimConflictDetector`, `InformationGuidedAcquisition`) | `io.matrix.knowledge` | **(a)** | Its claims are *extracted from documents* — it is the document family in another shape. `InformationGuidedAcquisition` does compute an expected information gain in bits (`InformationGuidedAcquisition.java:261-287`), but its candidates are **claims already in the workspace**, not possible observations of a world, and it binds itself to the corpus environment (`InformationGuidedAcquisition.java:67`, `ENVIRONMENT_CORPUS = "knowledge.corpus"`). It is **this wave's own family**, and it is excluded by the task's definition. |

**The counterexample, restated:** the corpus family satisfies the *instances* group and fails the
*probes* group; the micro-world satisfies the *probes* group and fails the *instances* group
(`CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md:73-90`). The micro-world is therefore the
**smallest** existing non-document family that can carry an informative probe **and** a
post-revision task at all, and the only one whose remaining shortfall is **one** untouched
later task rather than an absent mechanism.

---

## 2. The actual production callers of the probe/observation path

### 2.1 The two `environment.probe(...)` call sites — the complete list

There are **exactly two** production calls to `MicroWorldEnvironment.probe` in the whole tree
(verified by `grep -rn "\.probe(" --include=*.java matrix-core/src/main matrix-*/src/main`, §9
command 3).

**(1) The SERVED route — `matrix-core/src/main/java/io/matrix/cognitive/CognitiveKernel.java:1643`**

```java
private io.matrix.cognitive.microworld.Observation probeTheWorld(...) {   // :1636
    try {
        return environment.probe(probed);                                   // :1643
    } catch (RuntimeException failure) {
        store.recordProbeExecution(new ActiveDiscovery.Execution(..., FAILED, ...));  // :1645-1656
        throw failure;                                                      // :1657
    }
}
```

* **What it does with the observation.** The observation is the raw answer of the world. It is:
  1. compared with the prior forecast — `probedPredictionDisagrees` (`CognitiveKernel.java:941`);
  2. written as the **raw actual observation** into `cognitive_probe_execution`, *before* the commit (`ActiveDiscovery.Execution`, `:942-953`, `store.recordProbeExecution` at `:953`);
  3. applied to the model — `session.applyOutcome(observed)` (`:1009`), whose disposition is then read (`session.dispositionOf(observed)`, `:1011`) and turned into the `contradicts` flag (`:1030`);
  4. written as a durable **case** with the content-derived id `MicroWorldCodec.caseIdFor(observed.input(), observed.lamp())` (`:1001`) and as evidence on the model claim (`workbench.recordObservation(...)`, `:1031-1039`);
  5. written as the **durable applied revision** `ActiveDiscovery.Revision` (`:1050-1054`, `store.recordProbeRevision` at `:1054`) — the record that exists *only* after the commit and carries `postSurvivingCount`, `settledStatement` and the disposition;
  6. applied to the **world-state memory** as a transition caused by the action (`world.apply(MicroWorldStateAdapter.fact(observed, Cause.ACTION, ...))`, `:974-982`);
  7. compared with the reference method to decide whether a **procedure** may be promoted (`:1424-1485`);
  8. turned into an `ErrorSignal` and a bounded investigation task when the world contradicted a unanimous prediction (`:1079-1107`);
  9. put into the answer string (`:1342-1359`).

* **The gate in front of it.** `authorizeProbe(...)` (`CognitiveKernel.java:1719-1765`) issues the
  authority, **reads it back from the store** (`:1731-1737`), and calls
  `ActiveDiscovery.decide(...)` (`:1738`). A refusal returns before the world is touched
  (`:879-910`): the execution is recorded as `NOT_EXECUTED` (`:881-891`) and the episode ends
  `REFUSED` (`:906-909`).
* **How the route is reached.** `CognitiveResource.observe` (`CognitiveResource.java:74`,
  `POST /v1/cognitive/observe` at `:72-73`) → `CognitiveService.observe`
  (`CognitiveService.java:413` for the one-argument overload, `:430` for the two-argument one)
  → `CognitiveService.build()` (`:347-401`), which supplies `new LampEnvironment()`
  (`:349`), the `ActiveDiscovery.MicroWorldIssuer` (`:377-380`) and the **unconditional** gate
  (`:388`; the RED switch lives in the test alone).

**(2) The NOT-SERVED learning route — `matrix-core/src/main/java/io/matrix/learning/env/MicroWorldEpisodeRunner.java:219`**

```java
Observation observation = environment.probe(input);   // :219
session.applyOutcome(observation);                    // :220
```

* **What it does with the observation.** It applies it to the session's hypothesis set, records
  it in the trajectory with the prediction and the gain that preceded it (`EpisodeStep`,
  `:223-224`), and lets the loop continue (`:196-232`).
* **What it does NOT do.** It consults **no** authority, writes **no** durable record, and holds
  **no store at all** — the IGA wave's own served regression *measures* this bypass rather than
  asserting it: `InformationGuidedAcquisitionServedTest.java:419-446` runs the runner over a
  counting world and asserts by reflection that the runner holds no `CognitiveStore` field while
  the world's probe counter still advances. This is falsifier **F16** of the wave's
  preregistration (`CRJ-01-INFORMATION-GUIDED-ACQUISITION-PREREGISTRATION.md:147`).

### 2.2 The producers of the world instance (production code)

| `file:line` | what it does with the lamp |
|---|---|
| `matrix-core/src/main/java/io/matrix/cognitive/CognitiveService.java:349` | the **served** default: `new LampEnvironment()` when the service was not given one |
| `matrix-core/src/main/java/io/matrix/w51/W51Demonstration.java:227` | the W51 demonstration of one cognitive cycle end to end |
| `matrix-core/src/main/java/io/matrix/w51/W51Demonstration.java:431` | the W51 demonstration of the procedure (it walks the whole domain in order, `:441-445`) |
| `matrix-core/src/main/java/io/matrix/w51/W51Demonstration.java:538` | the W51 demonstration of one episode of learning in the environment |
| `matrix-core/src/main/java/io/matrix/benchmark/w51/W51Benchmarks.java:262-263` | the JMH benchmark's episode runner over the lamp |

### 2.3 The other entry points into the observation path

| `file:line` | what it does |
|---|---|
| `matrix-core/src/main/java/io/matrix/cognitive/CognitiveKernel.java:563-565` | the **restore** path: `MicroWorldCodec.readCases(...)` → `sessionFactory.create(episodeId, remembered)` — the session is rebuilt from the durable cases, so the model survives a restart |
| `matrix-core/src/main/java/io/matrix/cognitive/MicroWorldCodec.java:188-210` | reads the cases back, each **with its disposition**; a case whose disposition cannot be established is `UNRESOLVED` (`ObservationDisposition.java:223-225`) |
| `matrix-core/src/main/java/io/matrix/cognitive/microworld/MicroWorldSession.java:150-158` | `DefaultFactory.create` replays the restored observations through `session.observe(...)` (`:154`) |
| `matrix-core/src/main/java/io/matrix/cognitive/microworld/MicroWorldSession.java:234-242` | `applyOutcome` — the experiment-driven entry point: `observe` + "the proposal for this assignment is answered" |
| `matrix-core/src/main/java/io/matrix/cognitive/canonical/CanonicalCycleBuilder.java:284` | maps the internal observation onto the canonical contract observation |
| `matrix-core/src/main/java/io/matrix/cognitive/microworld/LampEnvironment.java:102-107` | the **fault injector** `adversarialProbe` — it has **no production caller**: only `LampEnvironmentTest.java:58`, `MicroWorldSessionTest.java:170` and the delegating wrapper `ActiveDiscoveryServedTest.java:1483-1484` |

---

## 3. The concrete fixtures — and how the lamp family is preserved

### 3.1 The fixtures that already exist

| # | fixture | path | what it contains | what it exercises |
|---|---|---|---|---|
| **L1** | **the lamp environment** | `matrix-core/src/main/java/io/matrix/cognitive/microworld/LampEnvironment.java` | the conjunction `power ∧ switch`, **private** (`:126-128`); the probe (`:83-88`); the probe counter (`:65`); the fault injector (`:102-107`) | that the world answers, that the rule is unreachable, that a probe of an unknown assignment is refused (`:136-141`) |
| **L2** | **the lamp environment's own test** | `matrix-core/src/test/java/io/matrix/cognitive/microworld/LampEnvironmentTest.java` | 12 tests | the rule, the probe counter, the adversarial probe, the refusal of an unknown assignment |
| **L3** | **the domain-exhaustion proof** | `matrix-core/src/test/java/io/matrix/cognitive/microworld/DomainExhaustionTest.java` | 2 tests; the survivor counts `16 >> k` (`:74-78`) | the theorem: each distinct assignment halves the space; the model settles exactly when the domain is exhausted (`:82-121`) |
| **L4** | **the executable held-out split** | `matrix-core/src/test/java/io/matrix/crj/microworld/LampHeldOutSplitTest.java` | 4 tests; the fixture's four assignments and their expected outputs (`:37-44`); the claim that the gain is **constant 0.5** for every unobserved assignment at every step (`:97-127`); the held-out split with the survivors `4 → 2 → 1` (`:129-185`); the exhaustion (`:187-214`) | that the fixture is executable, that the proposal is a **documented tie-break**, that the held-out observation settles the rule |
| **L5** | **the independent truth oracle** | `matrix-core/src/test/java/io/matrix/crj/microworld/LampTruthOracle.java` | the truth table written out as **four literal rows** (`:117-123`, `:172-179`), *not* as an expression copied from the world; the cross-check (`:145-163`) with `agrees()` = 4 assignments, 4 agreements (`:86`) | that the world and an independently written table agree; a disagreement makes the run `VOID` with `INSTRUMENT_MISMATCH` (`:44`) |
| **L6** | **the oracle's own test** | `matrix-core/src/test/java/io/matrix/crj/microworld/LampTruthOracleTest.java` | 4 tests | the oracle against the world, on all four assignments |
| **L7** | **the hypothesis space** | `matrix-core/src/test/java/io/matrix/cognitive/microworld/HypothesisSpaceTest.java` | 15 tests | the sixteen candidates, the exact consistency test, the gain |
| **L8** | **the session** | `matrix-core/src/test/java/io/matrix/cognitive/microworld/MicroWorldSessionTest.java` | 13 tests | the proposal, the prior prediction, the hold-on-contradiction rule (`:170`), the restored session |
| **L9** | **the value objects** | `matrix-core/src/test/java/io/matrix/cognitive/microworld/MicroworldValueObjectsTest.java` | 11 tests | `Observation`, `ObservationDisposition`, `WorldInput`, `RuleHypothesis` |
| **L10** | **the served gate of the lamp pilot** | `matrix-core/src/test/java/io/matrix/cognitive/ActiveDiscoveryServedTest.java` | 21 tests, GREEN | the journey on the served route; the durable order after a real restart (`:402-465`); the refusals N1–N16 |
| **L11** | **the retained lamp evidence** | `docs-v2/engineering/evidence/crj01-active-discovery/` | `CRJ-01-ACTIVE-DISCOVERY-ROWS.json`; `TEST-io.matrix.cognitive.ActiveDiscoveryServedTest.GREEN.xml` (**21 tests, 0 failures**), `…RED.xml` (**21 tests, 12 failures**), `…RED.pre-acceptance.xml`; `MANIFEST.sha256` (+ `.sha256.sha256`) | the pilot's immutable evidence chain (artefacts → manifest → registry) |

**L1–L11 are the lamp family. Nothing in §7 proposes changing any of them.**

### 3.2 How the lamp family is preserved — explicitly

1. **No deletion, no rewriting.** Every fixture above keeps its current bytes. The manifest
   `docs-v2/engineering/evidence/crj01-active-discovery/MANIFEST.sha256` pins the digests of
   `ActiveDiscovery.java`, `ActiveDiscoveryServedTest.java`, the rows and the three XMLs; the
   trace changed none of them, so the manifest still verifies.
2. **The world's rule stays private.** `applyHiddenRule` stays `private`
   (`LampEnvironment.java:126-128`) and the class stays `final` (`:44`). A world whose rule can
   be read is not a world.
3. **The default behaviour of every lamp class stays byte-identical.** The proposals of §7 are
   **additive**: a new *constructor* or a new *sibling class*, never a change to
   `applyHiddenRule`, to `WorldInput.KNOWN_VARIABLES` (`WorldInput.java:36`), to
   `HypothesisSpace.unbiased()` (`HypothesisSpace.java:80-82`) or to the four-row truth table.
   `LampTruthOracle.crosscheck` must therefore keep reporting `{assignments: 4, agreements: 4}`
   and `DomainExhaustionTest` must keep asserting `16 >> k`.
4. **The corpus wave's own fixture is not touched either.** The IGA partition files
   (`docs-v2/engineering/evidence/crj01-iga/authors/PARTITION-*.json`) and the corpora under
   `matrix-core/src/test/resources/crj01-iga/` belong to the document family; this trace read
   them only to establish what the document family is and does not propose to change them.

---

## 4. The falsifiers of the informative-probe property

Each of these is a check that **can go red**, with the mechanism by which it goes red. They are
written against the durable record and against the production classes, not against a fixture's
internals.

| id | the hypothesis | the check (it can go red) | the mechanism by which it goes red |
|---|---|---|---|
| **WF-1** | the probe's outcome **separates** hypotheses | the survivor count strictly falls across the probe, and the number of eliminated candidates equals the number of surviving candidates whose truth-table entry disagrees with the observed outcome | The observation can be **recorded but not applied** — the hold path at `MicroWorldSession.java:212-219` quarantines an observation that contradicts a *unanimous* prior prediction. On that path the survivor count does not fall, and the eliminated set is empty while the outcome is present. The pilot's own control **N7** measures exactly this (`ActiveDiscoveryServedTest.java:864-920`). |
| **WF-2** | the proposal is **informative**, not merely uncovered | the durable `cognitive_probe_proposal.probed_split_true` and `probed_split_false` are **both > 0** and sum to `prior_surviving_count`; and `expected_information_gain` equals `HypothesisSpace.informationGain(probed, survivors_before)` recomputed from the surviving ids in the same row | If the probe were made at an assignment where **all** survivors agree, the split would be `(n, 0)` or `(0, n)` and the gain would be `0.0` — the row would then record a probe that carries **no** information, and the check goes red. The row's fields are written at `CognitiveKernel.java:816-843`; the gain is written at `:831`. |
| **WF-3** | the choice was made by **discrimination**, not by the canonical key | the assignment the system proposed is the one of **maximal** gain among the unobserved ones, computed independently from the surviving set — and the check must be allowed to report that the two criteria chose the **same** assignment | On the lamp the gain is **constant 0.5** for every unobserved assignment at every step (measured, §9 command 4; asserted by `LampHeldOutSplitTest.java:97-127`), so a coverage-only criterion and the gain criterion choose the same assignment and the discrimination is **vacuous**. The check is red on this world, and that is the honest result: "purposeful" here is a documented tie-break, not a discriminating choice (`CRJ-01-ACTIVE-DISCOVERY-PREREGISTRATION.md:112-118`). |
| **WF-4** | the prediction was **explicit and prior** | the durable `cognitive_prediction` for the probed assignment has a sequence **lower** than the `cognitive_probe_execution`'s, and it names the disagreeing hypotheses when the model is unsettled | A prediction written after the outcome would sit **at or above** the execution's position and would name nothing; the row would then be a description of what happened. This is the pilot's falsifier **F3** and the wave's **F6** (`CRJ-01-INFORMATION-GUIDED-ACQUISITION-PREREGISTRATION.md:137`). |
| **WF-5** | the observation **constrained** the model | `cognitive_probe_revision.disposition` is `ELIGIBLE`, `post_surviving_count < prior_surviving_count`, and the revision's sequence is **above** the execution's | On a held observation the disposition is `UNRESOLVED` (`ObservationDisposition.java:88-92`, `:323-324`) and the survivor count stands still; the revision row then claims a narrowing that did not happen. |
| **WF-6** | the later task is **untouched** | the later task's assignment is in **neither** `session.appliedObservations()` **nor** the world state's known situations (`world.knows(MicroWorldStateAdapter.entityId(input), PROPERTY_LAMP)`, `CognitiveKernel.java:624-625`) | The fourth observation puts it in both sets. This is the exhaustion boundary and it is the check that closes the untouched slot. |
| **WF-7** | the later task's answer is **attributable to a model version** | the durable answer names the **version** of the world model that produced it, and the version read back after a restart is the same version | **This one is RED today.** `io.matrix.cognitive.Prediction` requires that "`basis` names the model or procedure that produced the prediction, **with its VERSION**" (`Prediction.java:17-18`), but the kernel writes the **constant** `"surviving-hypotheses", "v1"` (`CognitiveKernel.java:603` and `:784`) — a literal that names no model and no version of one. The row therefore cannot be attributed to any revision, and the untouched status of the later task cannot be proven from the durable record. **This is the falsifier that names the gap of §6.** |
| **WF-8** | the **gate** covers the route the claim is made about | the environment's own probe counter does **not** advance across a refusal, and the world's route that is *not* covered is **disclosed** with the exact reason | The learning-episode route probes with no authorization decision at all (`MicroWorldEpisodeRunner.java:219`; measured at `InformationGuidedAcquisitionServedTest.java:419-446`). A claim that the gate is universal is red the moment that route is exercised. |

---

## 5. The executable controls

### 5.1 The **existing** test classes that would have to be run

| class | path | what it pins | measured now |
|---|---|---|---|
| `io.matrix.cognitive.microworld.LampEnvironmentTest` | `matrix-core/src/test/java/io/matrix/cognitive/microworld/LampEnvironmentTest.java` | the world, the private rule, the fault injector, the refusal of an unknown assignment | **12 tests, 0 failures** |
| `io.matrix.cognitive.microworld.HypothesisSpaceTest` | `…/cognitive/microworld/HypothesisSpaceTest.java` | the sixteen candidates, the exact consistency test, the gain | **15 tests, 0 failures** |
| `io.matrix.cognitive.microworld.MicroWorldSessionTest` | `…/cognitive/microworld/MicroWorldSessionTest.java` | the proposal, the prior prediction, the hold-on-contradiction rule | **13 tests, 0 failures** |
| `io.matrix.cognitive.microworld.DomainExhaustionTest` | `…/cognitive/microworld/DomainExhaustionTest.java` | **the exhaustion theorem** — the bound the untouched slot lives inside | **2 tests, 0 failures** |
| `io.matrix.cognitive.microworld.MicroworldValueObjectsTest` | `…/cognitive/microworld/MicroworldValueObjectsTest.java` | `Observation`, `ObservationDisposition`, `WorldInput`, `RuleHypothesis` | **11 tests, 0 failures** |
| `io.matrix.crj.microworld.LampHeldOutSplitTest` | `matrix-core/src/test/java/io/matrix/crj/microworld/LampHeldOutSplitTest.java` | **the executable held-out split** and the degeneracy of the two purposiveness measures | **4 tests, 0 failures** |
| `io.matrix.crj.microworld.LampTruthOracleTest` | `…/crj/microworld/LampTruthOracleTest.java` | the independent four-row oracle against the world | **4 tests, 0 failures** |
| `io.matrix.cognitive.ActiveDiscoveryServedTest` | `matrix-core/src/test/java/io/matrix/cognitive/ActiveDiscoveryServedTest.java` | the served gate of the lamp pilot: the journey, the durable order after a **real restart**, the refusals N1–N16 | retained GREEN: **21 tests, 0 failures**; retained RED: **21 tests, 12 failures** |
| `io.matrix.knowledge.InformationGuidedAcquisitionServedTest` | `matrix-core/src/test/java/io/matrix/knowledge/InformationGuidedAcquisitionServedTest.java` | this wave's own gate, including the **measured disclosure** of the learning-episode bypass | present (61 KB); not run by this trace |
| `io.matrix.cognitive.CognitiveContradictionDurabilityTest` | `matrix-core/src/test/java/io/matrix/cognitive/CognitiveContradictionDurabilityTest.java` | that a held observation stays held across a restart | present; not run by this trace |
| `io.matrix.learning.env.MicroWorldEpisodeRunnerTest` | `matrix-core/src/test/java/io/matrix/learning/env/MicroWorldEpisodeRunnerTest.java` | the runner's loop, its termination reasons, its determinism | present; not run by this trace |

**Total measured by this trace: 61 tests, 0 failures, 0 errors** (§9, command 6).

### 5.2 The **NEW** test class that would carry the property — name and contract only

**Name:** `io.matrix.crj.microworld.WorldModelRevisionTest`
(the package and the naming follow `io.matrix.crj.microworld.LampHeldOutSplitTest` /
`LampTruthOracleTest`).

**Contract (a name and a contract; no implementation):**

```
CRJ-01 / WORLD-MODEL-REVISION — the informative probe and the untouched later task.

FIXTURE — the EXISTING ones only:
  the existing LampEnvironment, the existing HypothesisSpace.unbiased(),
  the existing LampTruthOracle. No new simulator, no new environment, no new truth table,
  no new store, no new endpoint.

ARRANGEMENT — three observations and NO fourth:
  (power=0,switch=0), (power=0,switch=1), (power=1,switch=0).
  The model's basis is those three; the domain has four.

T1 (informative — WF-1): the probe's outcome eliminates exactly half of the surviving
    hypotheses (4 -> 2), and the eliminated candidates are exactly those whose truth-table
    entry disagrees with the observed outcome.
T2 (the proposal is informative — WF-2): the survivors split on the probed assignment
    (split_true > 0 AND split_false > 0), and the gain the durable proposal carries equals
    HypothesisSpace.informationGain(probed, survivors_before) recomputed from the row.
T3 (the untouched slot — WF-6): the later task's assignment is in neither
    session.appliedObservations() nor the world state's known situations.
T4 (the later task is ANSWERED): the revised model answers it as a NAMED disagreement —
    unanimous == false and the disagreeing hypothesis ids are non-empty — and the answer
    names the hypotheses on both sides.
T5 (attribution — WF-7): the durable answer names the world-model version that produced it;
    the version read back after a RESTART is the same version; and the version is the
    "v" + n of the repository's own convention.
T6 (the bound is exercised, not asserted): with a FOURTH observation T3 goes red and the
    untouched slot closes; the test asserts that it closes.
T7 (the oracle): the later task's answer is scored against LampTruthOracle — an INDEPENDENT
    four-row table — and the cross-check must report 4 assignments and 4 agreements.

NO COMPARISON. The denominator is 1. The test may not compute a p-value, an effect size,
a rate, or any superiority claim; an empty or single denominator is UNDEFINED, never a guess.
```

---

## 6. The exact minimal versioned integration gap for WORLD-MODEL-REVISION

### 6.1 What the wave would **reuse** (unchanged)

| the contract | where | why it is reused |
|---|---|---|
| `ActiveDiscovery.decide(...)` — the gate, 3 refusal codes (`REFUSED_UNAUTHORIZED`, `REFUSED_MISMATCHED`, `REFUSED_STALE`) | `ActiveDiscovery.java:315-322` (probe overload), `:346-350` (general overload), `:82-88` (the codes) | one gate, one kind of check; a second gate for a second action kind is the thing the class exists to prevent (`ActiveDiscovery.java:326-333`) |
| `ActiveDiscovery.MicroWorldIssuer` | `ActiveDiscovery.java:196-251` | the issuer is part of the serving wiring, never part of the request (`:161-171`) |
| `ActiveDiscovery.SEQUENCE = "cognitive.probe"` | `ActiveDiscovery.java:79` | **one** durable order for the corpus route and the micro-world route; a second counter would be a second order and a second thing to prove (`:70-79`) |
| the four journey records `Proposal` / `Authorization` / `Execution` / `Revision` and the issued `Authority` | `ActiveDiscovery.java:564-609`, `:633-651`, `:695-724`, `:754-763`, `:282-296` | the journey is already recorded in that order and it already survives a restart (the pilot's control, `ActiveDiscoveryServedTest.java:402-465`) |
| the five durable probe tables and their read-back | `CognitiveStore.java:559-669`; `probeProposals` `:2773`, `probeAuthorizations` `:2941`, `probeExecutions` `:3100`, `probeAuthority` `:3229`, `probeRevisions` `:3350` | the journey's durable home already exists |
| `EvidenceAcquisition.offer(request, channel, offered, view)` and its 5 dispositions | `EvidenceAcquisition.java:92-253`, `:40-53` | the one place that decides whether offered evidence may be counted; the corpus wave makes it enforceable (`CRJ-01-INFORMATION-GUIDED-ACQUISITION-PREREGISTRATION.md:299-325`) |
| `ObservationDisposition` — `constrainsModel()` `:109-111`, `canTransitionTo` `:180-198`, `canBeInitialDisposition` `:211-213`, `conservativeDefault()` `:223-225` | `ObservationDisposition.java:83-225` | the **one** authoritative rule of model eligibility; a second copy would be a second thing to disagree |
| `Derivation` + `EntailmentChecker.entails` / `.check` + `DerivationStatus` | `Derivation.java:25`; `EntailmentChecker.java:77-140`, `:53` (`DEFAULT_ATOM_BUDGET = 16`) | the **exact**, three-valued, auditable decision procedure — `DERIVED_VALID` / `DERIVED_INVALID` / `UNDECIDED`, never a score. It is the right instrument for the question "is the later task's answer entailed by the revised model?" `[speculative]` — the encoding of a truth-table hypothesis as a proposition is **not** existing code, so the mapping from `RuleHypothesis` to `Derivation` would be new work inside the wave, and it must not become a second reasoner. |
| the informative-probe computation | `HypothesisSpace.informationGain` `:201-225`; `Experiment` `:41-68`; `MicroWorldSession.proposeExperiment` `:436-464`, `rationaleFor` `:611-632` | the gain is computed, never asserted; the wave must not introduce a second formula |
| the micro-world runner and its **existing** bound | `MicroWorldEpisodeRunner.java:144-147` (`stepLimit`), `:196-232` (the loop), `:97` (`DEFAULT_STEP_LIMIT`) | the step bound is already a first-class parameter of the existing runner — the mechanism that leaves a later task untouched already exists |
| the content-derived case identity and the restore path | `MicroWorldCodec.caseIdFor` `:157-159`, `toCase` `:162-168`, `readCases` `:188-210` | the case id is derived from the observation's **content**, so a repeated observation is the same case and not a new one |
| `io.matrix.cognitive.Prediction` with its `basis` / `basisVersion` fields | `Prediction.java:20-31` (the rule at `:17-18`); the table at `CognitiveStore.java:332-344` (`basis_version`) | the **place** the model version belongs; the field exists and the rule that it must carry a version is already written down — it is simply not obeyed (§4, WF-7) |

### 6.2 The **ONE** new versioned artefact the wave must add

**Name:** `cognitive_world_model_revision`.
**Location:** `io.matrix.cognitive.CognitiveStore` — the **existing** store class, the **existing**
SQLite file, the **existing** `migrate()` path. **Not** a parallel store, **not** a new database,
**not** a new schema-meta mechanism.

**The repository's own convention for a versioned artefact** — the thing this shape follows:

1. a durable artefact is keyed by the **pair** `(id, version)` — `cognitive_procedure`
   (`CognitiveStore.java:775-797`, `PRIMARY KEY (id, version)`) and `cognitive_learned_claim`
   (`:305-321`); the comment at `:300-303` states the rule: *"a re-validation is a new version
   beside the old one, never an edit of it"*;
2. the version is a **string** `"v" + n` — `CognitiveKernel.nextProcedureVersion()`
   (`CognitiveKernel.java:1532-1546`) — and the store's `version` column is `TEXT`;
3. the **schema** version is an integer ladder written into `cognitive_schema_meta`
   (`CognitiveStore.java:99` `SCHEMA_VERSION = 4`; written at `:722-727`) — a new table is a
   schema change and bumps it to **5**;
4. a table in this store carries the repo's standard **two indexes** — the unique position index
   and the workspace index (the probe tables' pair: `CognitiveStore.java:715-718`).

**The shape:**

```sql
CREATE TABLE IF NOT EXISTS cognitive_world_model_revision (
    id                       TEXT    NOT NULL,   -- the model identity, e.g. "wmr-micro-world.lamp"
    version                  TEXT    NOT NULL,   -- "v1", "v2", ...   (the repo's convention)
    workspace_id             TEXT    NOT NULL,
    episode_id               TEXT    NOT NULL,
    sequence                 INTEGER NOT NULL,   -- from the EXISTING "cognitive.probe" counter
    environment_id           TEXT    NOT NULL,   -- "micro-world.lamp"
    hypothesis_space_id      TEXT    NOT NULL,   -- WHICH space the model was built from
    surviving_hypothesis_ids TEXT    NOT NULL,   -- the model's hypotheses, in identifier order
    survivor_count           INTEGER NOT NULL,
    prior_surviving_count    INTEGER NOT NULL,
    source_case_id           TEXT,               -- the case that caused this version
    disposition              TEXT    NOT NULL,   -- ObservationDisposition.name()
    recorded_at              TEXT    NOT NULL,
    PRIMARY KEY (id, version)
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_cognitive_world_model_revision_position
    ON cognitive_world_model_revision(episode_id, sequence);
CREATE INDEX IF NOT EXISTS idx_cognitive_world_model_revision_workspace
    ON cognitive_world_model_revision(workspace_id, sequence);
```

**The wiring — the gap in one sentence:** *the kernel must write the world-model revision row at
the moment the model is revised, and `Prediction.basisVersion` must carry **that** version
instead of the constant `"v1"`* (`CognitiveKernel.java:603`, `:784`) — so that a later task's
durable answer is attributable to the version of the model that produced it, and the version is
read back from the store after a restart, exactly as `nextProcedureVersion()` reads the
procedures (`CognitiveKernel.java:1532-1546`).

**Why a new table and not new columns on `cognitive_probe_revision`:** the probe revision is
keyed `id TEXT PRIMARY KEY` with `id = "rev-" + episodeId` (`CognitiveKernel.java:1051`, the
constructor; the record itself is `ActiveDiscovery.Revision`, `ActiveDiscovery.java:754-763`) —
one row per episode — and it carries **no** version and **no** hypothesis identity (only the
*count* `post_surviving_count`, `CognitiveStore.java:640-654`). Making the world model versioned
needs `(id, version)`; the repo's own precedent for that on a released table is a **table
rebuild** (`cognitive_procedure` → `cognitive_procedure_v2`, `CognitiveStore.java:743-811`), and
rebuilding a released table is a larger and riskier change than **adding** one new table.

### 6.3 What the wave must **NOT** add

* **no parallel kernel** — no second `CognitiveKernel`, no second cycle, no second
  `CognitiveService`; the revision is written by the existing cycle, at the existing point where
  the observation is committed (`CognitiveKernel.java:1047-1054`).
* **no parallel store** — no second SQLite file, no second `CognitiveStore`; the new table
  lives in the existing store and the existing file.
* **no new simulator and no new environment** — the lamp stays the only production
  `MicroWorldEnvironment`; `LampEnvironment.applyHiddenRule` stays private
  (`LampEnvironment.java:126-128`).
* **no new infrastructure** — no new endpoint, no new sequence counter (the wave writes on
  `ActiveDiscovery.SEQUENCE`, `ActiveDiscovery.java:79`), no new authorization gate
  (`ActiveDiscovery.decide` stays the only gate), no new schema-meta mechanism, no new
  dependency.
* **no second copy of anything that already exists** — no second information-gain formula, no
  second `ObservationDisposition`, no second case-id derivation, no second entailment reasoner.
* **no change to the five probe tables' columns**, and **no change to any lamp fixture**.

### 6.4 One decision the trace leaves to the owner (not a claim)

On the **served** route the kernel **always probes** when the model is unsettled:
`learning = unsettled && gain > 0.0` (`CognitiveKernel.java:754`), and `confirmingNew`
requires a *settled* model (`:755`). So the untouched later task's answer can be recorded
durably and **prior** (in `cognitive_probe_proposal.probed_prediction_*`, written at the
proposal's sequence, `:828-844`) but the same episode then probes that assignment. In the
**strict** sense ("a later task the model was never asked about, and never probed") the
untouched task exists only at the session level (`MicroWorldSession.predict`), which is where
`LampHeldOutSplitTest` exercises it (`LampHeldOutSplitTest.java:143-151`). Whether the future
wave needs a served "answer without probing" mode is an **owner's decision**; this trace does
not assume one and does not propose one.

---

## 7. The material environment changes — proposals only, **none implemented**

Each proposal is separate, with its own justification, its own risk and its own falsifier.

### ENV-1 — an **additive third input variable** in the existing lamp world

* **What.** `LampEnvironment` gains an *optional* third input, present only when a **new**
  constructor supplies it. The existing two-variable behaviour — the four rows, the conjunction,
  `WorldInput.KNOWN_VARIABLES`, `HypothesisSpace.unbiased()` — is **unchanged**, and every
  existing lamp fixture keeps exercising the two-variable world.
* **Justification.** The exhaustion argument is **general to every finite domain**
  (`CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md:81-90`): with `V` inputs there are
  `2^(2^V)` candidate rules and each distinct observation halves them, so the model settles
  only when the whole domain has been observed. The **only** way to get *N > 1* untouched later
  tasks is a domain larger than the journey's consumption — the assignment's option **B**
  (`:195`), which it names and does not make.
* **Risk.** A careless implementation would change the **default** and silently invalidate every
  retained artefact that depends on the lamp — `LampHeldOutSplitTest`, `LampTruthOracle`,
  `DomainExhaustionTest` and the closure manifest (`CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md:195`).
  The lamp's whole evidential value is that its bytes do not move.
* **Falsifier.** (i) the two-variable world must be behaviourally identical:
  `LampTruthOracle.crosscheck` must still report `{assignments: 4, agreements: 4}` and
  `DomainExhaustionTest` must still assert `16 >> k`; (ii) the extended world must **settle
  before** its own domain is exhausted — i.e. at some step the survivor count must fall while
  at least one assignment of the extended domain is still unobserved; (iii) the extension's own
  truth table must be written out **literally**, as `LampTruthOracle` does (`:172-179`), and
  cross-checked against the world before any arm runs.
* **Not implemented.** No file was touched.

### ENV-2 — a **sibling world** over the same four assignments with a different hidden rule

* **What.** A second `MicroWorldEnvironment` implementation over the **same** `{power, switch}`
  domain with a **different** hidden rule, and its own independently written truth-table oracle.
  No new machinery: the session, the hypothesis space, the runner, the kernel, the store and the
  gate are all unchanged.
* **Justification.** The family has exactly **one** world today (§1.2), so every instance count is
  1 and the discordant-pair denominator of an exact McNemar is at most 1 — `p ≤ 0.05` needs
  `n ≥ 6` (`CRJ-01-ACTIVE-DISCOVERY-PREREGISTRATION.md:205-215`). A sibling over the same domain
  and the same sixteen-function space is the cheapest way to make the family have more than one
  instance.
* **Risk.** In the letter of the assignment a new environment "needs an RFC" (option **C**,
  `CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md:196`), and a rule that is a simple transform of
  the conjunction gives four instances of *one* pattern rather than four worlds. **And it does
  not by itself create an untouched later task** — the exhaustion theorem still holds inside a
  four-assignment domain; ENV-2 buys *instances*, ENV-1 buys *untouched tasks*. `[speculative]` —
  whether a sibling counts as "a new simulator" in the assignment's sense is the owner's reading,
  not mine.
* **Falsifier.** The sibling's independently written oracle must agree with the sibling world on
  **all four** assignments (4/4; a disagreement is `INSTRUMENT_MISMATCH` and the run is `VOID`,
  `LampTruthOracle.java:30`, `:86-92`), and the model must narrow `16 → 8 → 4 → 2 → 1` on it
  exactly as on the lamp.
* **Not implemented.** No file was touched.

### ENV-3 — a **scheduled, deterministic** fault injection in the environment

* **What.** Extend the existing fault injector `LampEnvironment.adversarialProbe`
  (`LampEnvironment.java:102-107`) with a **named schedule** — "the world lies about assignment
  X at the N-th probe" — so that the wave can exercise the informative-probe property against a
  world that is **wrong**, deterministically.
* **Justification.** `adversarialProbe` has **no production caller** today (§2.3): the only way to
  exercise "the observation does not separate because the world is wrong" is to build a bespoke
  environment inside a test (`ActiveDiscoveryServedTest.java:1464`, `:1520`). The mechanism exists;
  only a *scheduled* form is missing.
* **Risk.** A fault schedule is a **hidden oracle**: if it were a function of the model's state it
  would leak the expected answer into the implementation. It must be a function of the **call
  count only**, and the faulted observation must stay flagged `adversarial` so the session holds
  it and the world-state adapter marks the fact `CONTESTED`
  (`MicroWorldStateAdapter.java:105-108`).
* **Falsifier.** (i) the schedule must be reproducible byte for byte from the call count alone —
  two runs of the same sequence must produce the same fault at the same position; (ii) the
  faulted observation must be `adversarial() == true` and must be **quarantined**, not applied —
  the survivor count must not fall across it (`MicroWorldSession.java:212-219`).
* **Not implemented.** No file was touched.

**Explicitly NOT proposed:** a non-deterministic world (a `Random` or a clock in a decision path
is forbidden by `CONSTITUTION` Article I and by the repository's own rules); a partial or
distributional outcome (it would break the `boolean lamp` contract of `Observation` and the
truth-table contract of `RuleHypothesis`); a second store, a second kernel or a second
authorization gate (§6.3).

---

## 8. The limits of this trace — stated plainly

1. **This trace does not establish that the wave will produce a comparable result.** The
   untouched later task's denominator is **1**. An exact McNemar over one instance cannot decide
   anything (`CRJ-01-ACTIVE-DISCOVERY-PREREGISTRATION.md:205-215`), and `NOT ESTABLISHED` is not
   evidence of equivalence.
2. **It does not establish that the information gain can RANK assignments on this world.** It
   cannot: the gain is the constant 0.5 for every unobserved assignment at every step (measured,
   §9 command 4). The micro-world's probe carries information; the micro-world's *choice* is a
   documented tie-break. Any future wave that claims a discriminating choice on the lamp is
   claiming something the world does not contain.
3. **It does not establish that the untouched later task's answer is "correct" in any general
   sense.** The oracle is a four-row literal table over **one** world
   (`LampTruthOracle.java:172-179`); it is independent of the world's code, which is what makes it
   a check, and it is not a general ground truth.
4. **It does not establish that the gate covers every route.** Two production `probe` call sites
   exist; the second one (`MicroWorldEpisodeRunner.java:219`) consults **no** authority and writes
   **no** durable record, and the wave's own regression measures that bypass rather than
   denying it (`InformationGuidedAcquisitionServedTest.java:419-446`).
5. **It does not establish that the durable order survives a restart.** That is a **measurement**
   the future wave must make; the pilot's control shows it can be made
   (`ActiveDiscoveryServedTest.java:402-465`), but this trace did not run it.
6. **It does not establish anything about the corpus family** — this wave's own family — beyond
   what §1.3 quotes from the assignment's counterexample.
7. **The numbers in §1.2 and §4 that are not quoted from an existing assertion were measured in
   a `jshell` session against the compiled production classes** (§9, commands 4 and 5). They are
   **not** committed assertions and no test pins them; the future wave must pin them in
   `WorldModelRevisionTest` (§5.2) before any of them may be quoted as a result.
8. **`[speculative]`** — the reuse of `Derivation`/`EntailmentChecker` for the later task's
   entailment (§6.1) is a *proposal of a reuse*, not a finding: the mapping from a truth-table
   hypothesis to a proposition is not existing code, and it must not become a second reasoner.
9. **`[speculative]`** — the reading of "untouched post-revision work" as covering **both** the
   strict sense (a task never observed; available at the session level) and the prior-answer sense
   (a durable answer recorded before the outcome, on the served route) is mine; the owner may
   restrict it to one of the two, and §6.4 is where that decision lands.

---

## 9. The commands this trace ran, and their outcomes

All commands were run from `/home/alexandr-narbaev/Projects/matrix-worktrees/dsh-writer`.
`GIT_CONFIG_COUNT` was unset in every git invocation, as the repository's own commands require.

| # | command | outcome |
|---|---|---|
| 1 | `pwd && ls -la` | the worktree root; 52 entries |
| 2 | `env -u GIT_CONFIG_COUNT git -C <worktree> log --oneline -5` and `… status --short` | `HEAD = d7e1d49d` ("WAL: serve an authorized active discovery lamp pilot (#94)"); the working tree already carried modifications to `ActiveDiscovery.java`, `CognitiveKernel.java`, `ArtifactReportResource.java`, `ContradictionDetector.java`, `ClaimExtractor.java` and to the CRJ-01 evidence JSONs — **these were not made by this trace** and were not touched by it |
| 3 | `grep -rn "\.probe(" --include=*.java matrix-core/src/main matrix-*/src/main`; the same for `new Observation(`, `.observe(`, `.applyOutcome(`, `adversarialProbe`, `implements MicroWorldEnvironment` | exactly **two** production `environment.probe(...)` call sites (`CognitiveKernel.java:1643`, `MicroWorldEpisodeRunner.java:219`); exactly **one** production `MicroWorldEnvironment` implementation (`LampEnvironment.java:44`); `adversarialProbe` has **no** production caller |
| 4 | `jshell --class-path matrix-core/build/classes/java/main` — walk the unbiased space with the production classes | `assignments = [power=0,switch=0, power=0,switch=1, power=1,switch=0, power=1,switch=1]`; `candidates = 16`; the proposal sequence `power=0,switch=0 → power=0,switch=1 → power=1,switch=0 → power=1,switch=1`; **gain = 0.5 at every step**; survivors `16 → 8 → 4 → 2 → 1`; `observedAssignments` = all four |
| 5 | `jshell --class-path matrix-core/build/classes/java/main` — stop after three observations and predict at the untouched assignment | `survivors after 3 = 2`; the survivors are `h-0000` ("lamp is never true") and `h-0001` ("lamp is true exactly when power=1,switch=1"); at `power=1,switch=1` they hold `false` and `true`; `prediction@(1,1) value=false unanimous=false disagreeing=[h-0001]`; `observedAssignments = [power=0,switch=0, power=0,switch=1, power=1,switch=0]` — **the fourth assignment was not observed** |
| 6 | `env -u GIT_CONFIG_COUNT GRADLE_USER_HOME=$PWD/.gradle/dsh-home flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks --tests "io.matrix.cognitive.microworld.*" --tests "io.matrix.crj.microworld.*" --console=plain` | **BUILD SUCCESSFUL** in 23 s, exit code 0. The retained JUnit XMLs: `LampEnvironmentTest` 12 tests / 0 failures · `HypothesisSpaceTest` 15 / 0 · `MicroWorldSessionTest` 13 / 0 · `DomainExhaustionTest` 2 / 0 · `MicroworldValueObjectsTest` 11 / 0 · `LampHeldOutSplitTest` 4 / 0 · `LampTruthOracleTest` 4 / 0 — **61 tests, 0 failures, 0 errors** |
| 7 | `python3` over `docs-v2/engineering/evidence/crj01-active-discovery/TEST-io.matrix.cognitive.ActiveDiscoveryServedTest.{GREEN,RED}.xml` | GREEN: 21 tests / 0 failures / 0 errors. RED: 21 tests / **12 failures** / 0 errors |
| 8 | `cat docs-v2/engineering/evidence/crj01-active-discovery/MANIFEST.sha256` | 7 pinned artefacts + the manifest's own digest file; **unchanged by this trace** |

**Nothing was written except this file.** No file in `matrix-core/`, in `docs-v2/` outside this
report, or in `scripts/` was created, modified or deleted; no git write, no commit, no push was
performed; no lamp fixture was touched.

---

## 10. One-paragraph summary

The smallest existing **non-document** family that supports an informative probe and untouched
post-revision work is the **micro-world** — `io.matrix.cognitive.microworld` with the
`LampEnvironment`: **one** world, **four** assignments, **sixteen** candidate rules, **one**
served route (`POST /v1/cognitive/observe`), **two** production probe call sites (the served one
behind `ActiveDiscovery.decide`, and the unserved learning runner that consults no authority),
**five** durable probe tables, and **one** independent four-row oracle. Its probe **computes**
its gain (`HypothesisSpace.informationGain`), names the hypotheses on both sides, and — measured
on the production classes — eliminates exactly half the survivors (4 → 2); after **three**
observations exactly **one** assignment is untouched and the revised model answers it as a
**named disagreement** (denominator **1**). The corpus family is excluded by the task's own
definition and fails (a) by the assignment's counterexample; the active-discovery probe route is
a **contract** with no world of its own; the logic package is a decision procedure with nothing
to observe and no model to revise; the learning adapter and the causal mechanisms are not served.
The **minimal versioned gap** for a future WORLD-MODEL-REVISION wave is **one** new table,
`cognitive_world_model_revision`, in the **existing** `CognitiveStore`, keyed `(id, version)`
with the repository's own `"v" + n` convention, written on the **existing** `cognitive.probe`
counter, plus the single wiring change that makes `Prediction.basisVersion` carry that version
instead of the constant `"v1"` — and **no** parallel kernel, **no** parallel store, **no** new
simulator, **no** new infrastructure, and **no** change to any lamp fixture.
