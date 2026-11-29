# CRJ-01 / INFORMATION-GUIDED ACQUISITION — the preregistration of the ACTIVE-DISCOVERY II wave

**Status:** **PREREGISTERED — the implementation is NOT finished, the measurement is NOT run, and
no number of this wave exists.** This document is written **before** the implementation, before
the served regression is run, and before any arm is measured. Everything below is a commitment
made in advance.
**Baseline:** `d7e1d49d1250d4dbe205781b83bb69fdc3821c54` (`develop`, detached) · **Date:** 2026-11-30
**Predecessors:** `docs-v2/engineering/CRJ-01-ACTIVE-DISCOVERY.md` (the served lamp-mechanism
pilot) · `docs-v2/engineering/CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md` (the assignment
this wave executes) · `docs-v2/engineering/CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md` (the
prior milestone's contract, whose gates AC5 reuses) · `docs-v2/engineering/CRJ-01-ACCEPTANCE.md`
(the programme's acceptance contract)
**Owner authorization:** the scoped served work and the normal PR integration are authorized in
scope. **No git write, no commit, no push, no grant, no deployment, no network action, no
external side effect and no new permission is performed by this wave.** The integration is
Codex's.

> **What this document fixes.** The four disjoint DEV partitions and their hashes; the
> falsifiers, each of which must be able to go red; the measures and their denominators; the
> analysis, fixed before the data exists; the competing accounts and what each possible
> observation carries; the five arms and the conditions they are matched on; and — most
> importantly — **the list of claims the wave may NOT make**. A negative or an inconclusive
> result is a complete scientific outcome and is reported as one.

---

## 1. The question this wave answers

The ACTIVE-DISCOVERY assignment (§4 of the research assignment) named **three missing
integrations** for the corpus family: **A1** a *discriminating* acquisition — the system's
choice of evidence chosen by what it **separates**, not by what is **uncovered**; **A2** an
**enforced** `EvidenceAcquisition.offer` — which today has **no production caller** and is
therefore dead on the served path; **A3** a durable journey record.

**The question.** *On the path the product really serves, does an information-guided choice of
evidence — a choice made by what the evidence would separate, at a declared cost, under a
declared authority — resolve the competing accounts faster and more accurately than a passive
stream, a fixed order, a seeded random order and the same system-selected choice with the
revision switched off — and does the enforced offer actually stop the evidence it refuses?*

**The null hypothesis.** *The choice of evidence does not matter.* Any difference between the
arms is explained by the number of observations alone, by the order the corpus happened to be
imported in, by the cost of the reading rather than by the choice, or by unaccounted
computation.

**This is not a claim of intelligence, of generalisation, or of a capability level.** A failed
result is a legitimate experiment result and it changes the next research decision.

## 2. The family, and why it is the corpus family

The assignment's counterexample (§3 of the research assignment) proved that **no single
existing family satisfies all five requirements**: the corpus journey (F2) has independent
instances, disjoint splits, distinct later tasks and controls, but **no discriminating probe**;
the micro-world (F1) has a discriminating probe, but **one instance** and an **exhausted
domain**.

**This wave therefore executes the assignment's option A**: the corpus family, extended with a
discriminating acquisition and an enforced offer. **No new simulator is built, no environment
is created, and no existing environment is changed.** The corpora, the cases, the split
machinery, the arms and the oracle are **the existing ones** — plus **new independently
authored material** for the four partitions, because §3 below requires task lineages that no
prior wave has inspected.

**What is reused and is NOT re-implemented:**

| the thing | the existing thing | where |
|---|---|---|
| the acquisition request | `io.matrix.knowledge.EvidenceAcquisitionRequest` | `EvidenceAcquisitionRequest.java:48` |
| the offer decision | `io.matrix.knowledge.EvidenceAcquisition.offer` | `EvidenceAcquisition.java:92` |
| the five refusals | `FULFILLED`, `REFUSED_UNAUTHORIZED`, `REFUSED_STALE`, `REFUSED_CONFLICTING`, `REFUSED_UNVERIFIED` | `EvidenceAcquisition.java:40-53` |
| the authorization contract | `io.matrix.cognitive.ActiveDiscovery` — the decision, the four record types and the five durable tables | `ActiveDiscovery.java`, `CognitiveStore.java:559-669` |
| the epistemic dispositions | `io.matrix.cognitive.microworld.ObservationDisposition` | `ObservationDisposition.java` |
| the conflict detectors | `ClaimConflictDetector`, `ContradictionDetector` | `io.matrix.knowledge` |
| the served corpus path | `POST /v1/workbench/workspaces/{id}/reports` → `ArtifactReportResource.journey` | `ArtifactReportResource.java:288` |
| the exact paired test | `io.matrix.crj.metrics` — the case-level exact McNemar in integer arithmetic | `Crj01Metrics.mcnemarExact` |
| the freeze record | `Crj01FreezeRecord.compute` — the digest, the branch SHA and the seed | `io.matrix.crj.runner` |

**No parallel kernel and no parallel store are built.** The durable record of this wave's
journey is written into the **five existing probe tables** (`cognitive_probe_proposal`,
`cognitive_probe_authorization`, `cognitive_probe_authority`, `cognitive_probe_execution`,
`cognitive_probe_revision`) and read back through the **existing** store methods.

## 3. The four disjoint DEV partitions (P0)

**The historical DEV/SEALED split does not establish these four sets**, and the wave does not
rely on it. The four partitions are **task-lineage disjoint** and are locked by hash **before**
the implementation is finished.

| # | the partition | what it is | what may be built from it | what may NOT |
|---|---|---|---|---|
| **P1** | **LEARNING** | the instances the initial model is built from | the model MAY be built from it | it may not be scored as an evaluation |
| **P2** | **REVISION ACQUISITION** | the instances whose resolution **consumes** the acquired evidence | the revision MAY consume it | it may not be used for the promotion's agreement |
| **P3** | **PROMOTION VALIDATION** | the instances the promotion's agreement is measured on | the promotion MAY be validated on it | it may not be scored as an evaluation |
| **P4** | **UNTOUCHED LATER EVALUATION** | the later tasks the revised model answers | **NOTHING** — it is scored, never developed against | it may not be read while the implementation is being written, and no question in it may be a paraphrase of an inspected one |

**The disjointness rules, each mechanically checked by the gate:**

| # | the rule | the falsifier |
|---|---|---|
| **D1** | no case id occurs in two partitions | an id in two partitions |
| **D2** | no question in one partition is a **paraphrase** of a question in another | a token-overlap above the declared threshold with a shared target |
| **D3** | no **target derivation** is shared: the gold claims of two partitions are disjoint | a gold claim id in two partitions |
| **D4** | no gold **sentence** of the corpus is the target of two partitions | a corpus sentence in two partitions' gold sets |
| **D5** | the evaluation partition's cases are **new task lineages**: their `lineage` value occurs in no other partition | a lineage in two partitions |

**The lineage is the unit of "new task".** A lineage is a **subject aspect** of the corpus: a
family of questions about one aspect, sharing one derivation. Two partitions that shared a
lineage would share the derivation, and D5 makes that impossible before the cases exist.

**The hashes.** The assembled partition manifest is
`docs-v2/engineering/CRJ-01-IGA-PARTITIONS.json`; its SHA-256 and the SHA-256 of each author's
file are pinned by `docs-v2/engineering/evidence/crj01-iga/MANIFEST.sha256`, and the manifest's
own digest is pinned beside it. **The partitions are locked before the served regression is
written.**

**The independent authors.** The cases and the corpus are authored by **subagents that implement
nothing**, under a written contract, and their files carry an independence attestation naming
what they read and what they did not. The wave's implementer does not author a case, does not
edit an author's file, and does not write a question of their own.

**The sealed material remains unused.** This wave reads no sealed gold, transmits no sealed
gold, and creates no sealed set. The prior milestone's retained verdict on isolation is reused
as it stands and is **not re-probed**.

## 4. The falsifiers (P0)

**Every falsifier must be able to go red.** A falsifier that cannot fail is not a falsifier,
and a measure with no denominator is **UNDEFINED**, never a guess.

| id | the hypothesis | the falsifier (it must be able to go red) | the measure and its denominator |
|---|---|---|---|
| **F1** | the served journey **evaluates** the offer | a journey that produced an acquisition request carries **no recorded disposition** | the fraction of journeys with a request that carry a disposition; denominator: **every** journey in the run that produced a request |
| **F2** | the four refusals **stop** the fulfilment | a refused offer is nevertheless counted against the request, or its evidence becomes an accepted case | the number of offered fulfilments refused by reason; denominator: **every** offer made |
| **F3** | the acquisition is **discriminating** | the number of account-pairs the chosen candidate separates equals the number a coverage-only (term-only) choice separates | both numbers; denominator: **every** acquisition in the run |
| **F4** | the durable order is **provable** | the persisted positions do not satisfy `proposal < authorization < execution < revision` after a **real restart** | the four persisted positions; denominator: **one** episode |
| **F5** | the selection is **outcome-blind** | the selected candidate differs when the hidden outcome is swapped | the two selections; denominator: **every instance × every arm that selects** |
| **F6** | the prediction is **explicit and prior** | the predicted disposition is written at a position **not lower** than the execution's, or it is absent | the two persisted positions and the predicted value; denominator: **every** acquisition |
| **F7** | a **conflicting** offer is held, not absorbed | the workspace's established claims change across the offer, or the case's disposition is not `UNRESOLVED` | the claim set before and after; the case's disposition; denominator: **one** conflicting offer |
| **F8** | a **stale** offer is refused | a withdrawn claim is counted against the request | the disposition; denominator: **one** withdrawn claim offered |
| **F9** | an **unverified** offer is refused | a claim the workspace does not hold is counted against an `EVIDENCE` request | the disposition; denominator: **one** fabricated claim offered |
| **F10** | an **unauthorised** offer is refused | an offer through a channel the request does not name is counted against the request | the disposition; denominator: **one** offer through an unauthorised channel |
| **F11** | the arms are measured on **matched instances** | the arms' instance sets differ, or their initial state, pool, authority or budget differ | the four matched conditions per instance; denominator: **every** instance |
| **F12** | the **replay** is scored separately | an arm's advantage is carried by exact repeats | the exact-repeat arm's score on the distinct tasks; denominator: **every** distinct task |
| **F13** | the **untouched evaluation** is untouched | an evaluation case shares a target derivation with another partition, or paraphrases an inspected question | D1–D5; denominator: **every** case in **every** partition |
| **F14** | the evidence is **immutable** | a retained artefact's bytes change across an ordinary re-run | the SHA-256 of every retained artefact before and after; denominator: **every** artefact |
| **F15** | the order and the **distinct-task reuse** survive a restart | a distinct task after the restart is answered from the replayed instance rather than from what was learned, or the persisted order is lost | the order after the reopen; the distinct task's method and grounding; denominator: **one** restart |
| **F16** | the **learning-episode route** is contained or disclosed | a probe on the learning-episode route happens with **no** authorization decision attached | the decision recorded per probe on that route; denominator: **every** probe on the route |

**F16 is the falsifier of the prior milestone's open task `TASK-CRJ01-AD-06`.** It is a
falsifier about the **route**, not a claim of **universal** enforcement: §9 states exactly what
the gate covers and what it does not.

## 5. The competing accounts and what each observation carries (P1)

**A candidate observation is not a token.** Every possible observation in the pool carries
**five** facts, and the selection reads all five:

| the fact | what it is | why it is there |
|---|---|---|
| the **task uncertainty** | the question the observation would reduce | a choice without an uncertainty is a choice without a reason |
| the **separating accounts** | the accounts the observation would separate, and how many account-pairs that is | the discrimination |
| the **prediction**, committed **before** the outcome is disclosed | what each account predicts the observation will show | a forecast that is written after the outcome is not a forecast |
| the **cost** | the acquisition cost and the verification cost, separately | an observation that is cheap to get and expensive to check is not an observation that is cheap |
| the **required authority** | the channel the request authorises and the capability the acquisition needs | the request records what the caller is allowed to do; it is not an authority by itself |

**Discrimination and coverage are kept apart.** The criterion that counts the account-pairs a
candidate separates is **not** the criterion that counts the uncovered terms it covers. A
candidate that covers a lot and separates nothing is **not** preferred, and a candidate that
separates a lot and covers nothing is preferred on the separation. The gate measures both
numbers side by side (F3), and the report names them separately.

**The selection may not see the hidden outcome, nor a proxy that leaks it.** The selection
function's inputs are: the accounts, their prior, the candidates, their declared separation,
their declared predictions and their costs. The **outcome** — which account is true — is **not**
an input, and neither is the gold, the oracle's verdict, or the answer the workspace will give
after the revision. **F5** measures this by re-running every selection with the hidden outcome
swapped and requiring the same candidate.

**The equal-value control.** At least one instance must be authored in which **every** candidate
separates the **same number** of account-pairs. On that instance the criterion **cannot**
discriminate, the selection must fall back to the **declared tie-break** (the canonical
candidate key, lexicographically), and the record must say that the choice was a **tie-break and
not a discriminating choice**. The wave does not substitute a measure that happens to fire.

**The outcome-blind counterfactual.** For every instance, the selection is computed twice — once
with the hidden outcome as it is and once with it swapped — and the two must agree. The
counterfactual is computed by the **evaluation instrument**, never inside the runtime: **no
randomness is injected into any runtime path** (see §7).

## 6. The analysis (P0)

**The statistical unit is the CASE.** Every number is computed per case and aggregated with the
case count attached. A row is not a unit, a sentence is not a unit, and a claim is not a unit.

### 6.1 The comparisons, and which of them is the primary one

| # | the comparison | the question it answers | the status |
|---|---|---|---|
| **PRIMARY** | **A vs D** — system-selected vs seeded random | does the information-guided choice beat an arbitrary one? | the wave's confirmatory comparison |
| **S1** | A vs B — system-selected vs a passive stream locked before the trial | is the choice worth more than taking what arrives? | secondary |
| **S2** | A vs C — system-selected vs the canonical fixed order | is the choice worth more than a canonical order? | secondary |
| **S3** | A vs E — system-selected vs system-selected **without the revision** | is the gain the **revision** and not the **selection**? | secondary |

**The test.** The **exact McNemar** on the case-level discordant pairs, in integer arithmetic,
computed by the existing `Crj01Metrics.mcnemarExact`. With **zero** discordant pairs the
result is **`UNDEFINED (0 discordant pairs)`** and **not** `p = 1.0`.

**Multiplicity.** The four comparisons form one family; the **Holm step-down** adjustment is
applied across them and the adjusted value is reported beside the raw one. The raw value is
never the only value reported.

**The power limitation is reported, not concealed.** `p ≤ 0.05` on an exact two-sided
McNemar needs **at least six** discordant pairs, all favouring one arm. The wave reports the
discordant-pair count next to every p-value and says plainly when the denominator could not
have produced a significant result.

### 6.2 The coverage gate

**Reused from the prior milestone** (`CRJ-01-EPISTEMIC-CLOSURE-PREREGISTRATION.md` §9.4) and
**not re-derived**: if an arm decides **fewer than 50 %** of the measured cells under
`ORACLE_ACTIVE_VALID`, the comparison is reported as **NOT EXERCISED** and **no superiority
claim of any kind may be made** — whatever the confusion matrix, the test and the costs say.

### 6.3 The cost boundary

**Reused from the prior milestone** (§9.5): the full cost of an arm is the sum of the
**acquisition**, **verification**, **learning** and **inference** phases, each measured per
case and reported as a **median with the number of cases behind it**, never folded into one
number. **The boundary:** the information-guided arm's median per-case total must be **≤ 3×**
the **stateless reference** arm's median per-case total on the same cases. Exceeding the
boundary means the wave **does not recommend** the arm, whatever its accuracy. **The boundary
is not a target.**

### 6.4 Calibration

**Calibration is measured, and it is reported with its own denominators.** For every offer the
system predicts the disposition before the outcome is disclosed; the prediction is a
probability derived from the **prior over accounts**, never from the outcome. The measure is
the **Brier score** over the offers, reported with the number of offers, and the **reliability
table** (predicted bin against observed frequency) is published with the **count in every
bin**. **A bin with fewer than five cases is reported as `UNINFORMATIVE`** and is not used to
support a claim. The report says what calibration it measured and does not substitute a
different metric after seeing the data.

### 6.5 The outcome vocabulary

The wave distinguishes four outcomes, and **they are not interchangeable**:

| the outcome | what it means | when it is used |
|---|---|---|
| **POSITIVE** | the hypothesis was **refuted** against a denominator that was **not** empty | the comparison was possible and the hypothesis did not survive |
| **NEGATIVE** | the hypothesis **survived** against a denominator that was not empty | the comparison was possible and the hypothesis was not refuted |
| **INCONCLUSIVE** | the comparison was possible but the denominator was **too small** to decide it (fewer than six discordant pairs), or the coverage gate failed | the verdict is `INCONCLUSIVE`, with the reason |
| **NOT EXERCISED** | the arm **could not run** the comparison at all | the arm is inapplicable, and that is reported as an arm's result, not as its score |

**A negative result is a complete scientific outcome.** It is reported with its denominators,
it is retained, and it changes the next research decision. **NOT EXERCISED is not a negative
result**, and **an arm that could not run is not an arm that scored zero**.

## 7. The five arms and the conditions they are matched on (P3)

| arm | the policy | what it isolates |
|---|---|---|
| **A** | **system-selected** — the information-guided criterion | the wave's candidate |
| **B** | **passive** — the stream locked before the trial | taking what arrives |
| **C** | **fixed order** — the canonical key order | a deterministic but uninformed order |
| **D** | **seeded random** — a permutation drawn **in the evaluation instrument** | an arbitrary order |
| **E** | **system-selected, revision disabled** — A's selection, no revision applied | the **revision**, not the selection |

**The matched conditions.** For every instance, all five arms share: the **initial state**
(the same workspace, the same imported documents, the same claims), the **candidate pool** (the
same evidence, the same candidates, the same costs), the **authority** (the same request, the
same channel, the same capability), the **budget** (the same maximum number of acquisitions),
and the **instances** (the same cases, in the same order).

**No randomness is injected into any runtime path.** The seeded-random arm's permutation is
drawn **by the evaluation instrument** with a **declared seed**, and it is handed to the runtime
as an **ordered candidate list** — the runtime's selection code contains **no** random source.
The seed is declared in the freeze record and the permutation is reproducible byte for byte.

**What is scored, and what is reported separately:**

| the measure | what it is | how it is reported |
|---|---|---|
| the **paired per-instance outcome** | the outcome **before** and **after** the acquisition, for the same instance | per instance, both, never one alone |
| the **untouched accuracy** | the accuracy on the **P4** partition, which nothing was developed against | with the case count |
| the **justified abstention** | the rate at which the system abstains **and is right to** | with the case count and the cases named |
| the **calibration** | §6.4 | with the denominators |
| the **account resolution** | whether the surviving account is the **true** one, and how many accounts survived | per instance |
| the **observations to establishment** | the number of acquisitions until the accounts resolved | per instance, with the budget named |
| the **costs** | acquisition, verification, learning, inference — each separately | medians with the counts |
| the **post-restart distinct-task reuse** | a **distinct** task answered after the store was closed and reopened | separately from the pre-restart rows |
| the **exact replay** | the exact-repeat score | **reported separately** and never folded into the arm's score (F12) |

**No default is switched without supporting evidence.** The wave changes **no** product default.
If arm A does not beat the alternatives on a denominator that can decide it, the wave says so
and **the incumbent stays**.

## 8. The enforced offer on the served corpus path (P2)

**What changes.** The served journey (`ArtifactReportResource.journey`) already **asks** for the
evidence it is missing and **reports** the request; the four refusals are **dead code on the
served path**. This wave makes the journey **evaluate** `EvidenceAcquisition.offer(request,
channel, offered, view)` and **act on its disposition**:

| the disposition | what the journey does |
|---|---|
| `FULFILLED` | the fulfilment **proceeds**: the acquired evidence is counted against the request, the durable revision is written, and the journey says so |
| `REFUSED_UNAUTHORIZED` | the fulfilment **stops** and the reason names the channel the request authorises |
| `REFUSED_STALE` | the fulfilment **stops**; the withdrawn revision is not evidence |
| `REFUSED_CONFLICTING` | the fulfilment **stops**; **where permitted**, the conflicting evidence is **retained as an attributed unresolved** observation and is **never accepted** |
| `REFUSED_UNVERIFIED` | the fulfilment **stops**; a claim the workspace does not hold is not evidence of what the workspace knows |

**The durable order.** The journey's acquisition episode writes into the **existing five probe
tables**, in the order `proposal < authorization < execution < revision`, on **one** sequence
counter, and the order is read back **after a real restart** against a temporary store. The
**raw offer outcome** (what was offered, what was predicted, what was observed, and the
discrepancy) is a **separate record** from the **durable applied revision** (what became
durable), exactly as the lamp pilot separated them, and **no rollback of an observed effect is
claimed**.

**The failure and replay controls.** A failure between the offer and the commit leaves the raw
outcome and **not** the revision; a repeated delivery under the same idempotency key returns
the first outcome and does **no** work; a changed payload under a reused key is **not** a stale
success.

**The learning-episode route.** The prior milestone disclosed that the gate covers the served
cognitive route and **not** `io.matrix.learning.env.MicroWorldEpisodeRunner` — a second
`environment.probe` call in production that consults **no** authority, writes **no** durable
record and is reachable from **no** served route. This wave **investigates** it (F16), contains
it **if** a concrete and relevant bypass is found **within the existing boundaries** (the same
`ActiveDiscovery` decision, the same `CognitiveStore`, the same record types), and states
plainly what the gate covers and what it does not. **Route scope is not universal
enforcement**, and this wave does not claim the latter.

## 9. What this wave MAY claim, and what it may NOT

### 9.1 MAY

1. The **offer is enforced on the served corpus path**, with the four refusals exercised against
   it and their effects measured.
2. The **durable order** of the acquisition episode is provable **after a restart**.
3. The **selection is outcome-blind**, and the counterfactual that shows it is retained.
4. The **five arms are measured** on matched instances, with the disagreements counted, the
   coverage gate applied and the cost boundary applied.
5. The **equal-value instance** is measured and reported as a tie-break.
6. The **learning-episode route** is investigated, contained or explicitly disclosed with the
   exact reason.

### 9.2 MAY NOT

1. **MAY NOT** claim any **superiority** of one arm over another on a denominator that cannot
   decide it. **NOT ESTABLISHED is not evidence of equivalence**, and **INCONCLUSIVE is not a
   negative result.**
2. **MAY NOT** claim a **sealed** evaluation was executed. **It is NOT EXECUTED.**
3. **MAY NOT** claim the **evaluation partition** is a held-out evaluation of a **general**
   capability. It is a held-out evaluation **of this split**.
4. **MAY NOT** call the **exact replay** a transfer, and **MAY NOT** fold the replay's score
   into an arm's score.
5. **MAY NOT** claim that the **promotion** is independently validated beyond the partition it
   was validated on, and **MAY NOT** report the partition's agreement as a general accuracy.
6. **MAY NOT** claim the gate is **universal**. It covers the routes this wave names.
7. **MAY NOT** change a **product default** on the strength of this wave.
8. **MAY NOT** present a **prediction** as an observed fact, and **MAY NOT** silently drop a
   conflict.
9. **MAY NOT** report a **number** this wave did not measure, and **MAY NOT** extend a
   measurement to manufacture a denominator.
10. **MAY NOT** claim a **new capability level**. A mechanism that exists is not a capability
    that generalises.

## 10. The stopping rules

1. The wave stops when every falsifier above has been exercised **once against the served
   route**, and every outcome — including the failures — is retained.
2. **If a denominator is empty, the result is `UNDEFINED`.** The measurement is not extended to
   manufacture a denominator.
3. **If the arms agree on every instance, the comparison is `NOT ESTABLISHED`** — and that is
   not evidence of equivalence.
4. **No sealed evaluation** is executed and **no new isolation probe** is run.
5. **A falsified falsifier is reported as falsified.** Two substantive failed attempts without
   new information trigger an independent critique and a different hypothesis; the wave does not
   optimise a falsifier into passing.

## 11. The evidence this wave retains

| the artefact | where | what it is |
|---|---|---|
| the served gate | `matrix-core/src/test/java/io/matrix/knowledge/InformationGuidedAcquisitionServedTest.java` | the deterministic, served-route regression |
| the RED reproduction | the same class, with the offer evaluation switched off | the proof that the mechanism can go red |
| the retained XMLs | `docs-v2/engineering/evidence/crj01-iga/` | the JUnit XML of the GREEN run and of the RED run |
| the rows | `docs-v2/engineering/evidence/crj01-iga/CRJ-01-IGA-ROWS.json` | the measured rows, one per acquisition and one per arm-case |
| the partitions | `docs-v2/engineering/CRJ-01-IGA-PARTITIONS.json` | the four disjoint partitions and their provenance |
| the manifest | `docs-v2/engineering/evidence/crj01-iga/MANIFEST.sha256` (+ `.sha256.sha256`) | the SHA-256 of every retained artefact, and the manifest's own digest |
| the retention script | `scripts/information-guided-retain.py` (`--write` / `--check`) | the retention step and the verifier that **re-derives the published figures** from the retained rows |
| the report | `docs-v2/engineering/CRJ-01-INFORMATION-GUIDED-ACQUISITION.md` | the measured results, the limits and the claim list |

**New outputs use the JUnit temp/build paths.** The regression **does not write a tracked
artefact**: the rows are written under the build directory, and the retention step copies them
into the evidence directory **explicitly**. **An ordinary regression must not write a tracked
artifact**, and the gate asserts that the tracked bytes are unchanged after a run.

**The evidence is IMMUTABLE on an ordinary re-run.** A re-run that changes a retained artefact's
bytes is a **finding** and is reported as one; it is not silently overwritten.

## 12. The commands

One heavy Gradle invocation at a time, under `flock /tmp/gradle-matrix.lock`, with `--rerun-tasks`
mandatory, and with `GIT_CONFIG_COUNT` unset in every git invocation of this environment:

```
# GREEN — the served gate (the NAMED targeted regression of this wave)
env -u GIT_CONFIG_COUNT GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.knowledge.InformationGuidedAcquisitionServedTest" --console=plain

# the retention and the verification of the published figures
python3 scripts/information-guided-retain.py --write
python3 scripts/information-guided-retain.py --check
```

**No git write, no commit, no push and no grant is performed by this wave**; the integration is
Codex's.

## 13. The amendment rule

**Every amendment made after this point is recorded here with its date, its reason and its
effect on what the wave claims.** An amendment that changes a number that was measured is a
defect and is reported as one.

| the date | the amendment | the reason | the effect on the claims |
|---|---|---|---|
| 2026-11-30 | **the corpus structure was trimmed to six rules naming thirteen sentences** | the corpus author's first structure held sixteen rules naming twenty-six sentences, and the production `EntailmentChecker` has a **sixteen-atom budget**; at twenty-six atoms it returned `UNDECIDED` for every rule, so the workspace could hold no decidable theory of its own structure and every answer's dependency came out `UNAVAILABLE` | the corpus's **documents and `lineages.json` are byte-unchanged**; only `structure.json` moved, and every case author re-verified their propositions against the unchanged documents. **No number of the wave's measures changes**, because no measure was taken before the trim. The cost is stated in the report: the corpus's structure is now a **six-rule** skeleton, not a sixteen-rule one |
| 2026-11-30 | **a GLOBAL correction of the extraction and the contradiction machinery was MEASURED and WITHDRAWN** — `ClaimExtractor.subjectOf` swallowed a modal auxiliary, and `ContradictionDetector.termsWithoutNegation` did not fold `"can"` | the corpus's own contradiction was **invisible**: the two sides of it had two different scopes, so the production conflict detector let both stand, and an offer of the misleading side was fulfilled instead of refused | the measurement is kept as a **DIAGNOSTIC**: over seven corpus roots and 1783 sentences, 145 claim subjects change and the proposable set grows by a net 65 claims, and TWO PUBLISHED MEASUREMENTS of the EPISTEMIC-INTEGRITY release move with them. The global change was **withdrawn**, the published baseline was **NOT** re-baselined, the legacy tests were **NOT** edited, and the wave was solved **narrowly** instead: the acquisition path derives its own canonical scope, and the wave's own DEV corpus was rephrased so that the incumbent contracts see its conflicting pair |
| 2026-11-30 | **the wave's own DEV corpus was REPHRASED** so that the incumbent contracts see the conflicting pair — "cannot be charged" → "are not charged", "can be charged" → "are charged" | the incumbent extraction reads the subject as everything before the first declarative verb, so the two sides of the corpus's contradiction carried **two different scopes** and the production conflict detector let both stand | the corpus is the wave's **own DEV fixture** and it is **not a historical artefact**; the meaning is unchanged and the two sentences remain a contradiction. The edit was made by the **IMPLEMENTER** and is disclosed as such: **no case was authored or re-authored**, and the accounts, the candidates, the costs and the ground truth of every case are unchanged. The corpus's own attestation records the round, and the partition freeze was re-written with the new digests |
| 2026-11-30 | **the conflict a request is about is the one whose CANDIDATE POOL carries the request's requirement**, and a candidate bears on an account also through the workspace's **recorded derivations** | the criterion only recognised a request whose requirement was already one of the two **sides** of a conflict; on the served path the request names a **missing prerequisite**, so the criterion had **no accounts at all**, every candidate carried gain 0, and the forecast was a constant 0.0 | this changes **what the wave measures**: the arms could not differ before the change, and the comparison was vacuous by construction. **No number is retrofitted**: the analysis is computed from rows taken after the change, and the pre-change rows were discarded as degenerate |
| 2026-11-30 | **the equal-value control's tie-break is reported as a tie-break** | the control's cheapest candidate supports the **false** account, so the criterion cannot separate the accounts and the choice is a documented tie-break | **no effect on the measures**; it is a reading of the equal-value case, and it is stated in the report as a tie-break and not as a separation |
| 2026-11-30 | **the cost of a candidate the author did not declare is UNKNOWN, not zero** | the instrument was reporting an undeclared candidate's cost as 0, which flattered the information-guided arm | the cost boundary is now computed only over the cases where **both** arms acted **and both** costs are known. That denominator is **one case**, and the report says so; the boundary is not claimed as decided |
| 2026-11-30 | **the coverage gate and the cost boundary are computed over the cases the arm actually decided** | the first computation folded the cases an arm did nothing on into the measure as zeros | the coverage gate reads 5 of 7 cells for every arm (71.4 %, above the 50 % gate) and the cost boundary rests on one comparable case; both denominators are published with the measures |
| 2026-11-30 | **the tie-break keys on the candidate's CANONICAL KEY — the proposition — and not on the candidate's identifier** | a claim's identifier digests the **workspace**, so a tie-break on it decided differently in two workspaces holding the same evidence; the wave's own arms each run in their own workspace, so they were **not matched on the selection** | the arms are now matched on the selection, and A-vs-E is the revision-only comparison the preregistration fixed in advance: **A and E choose the same corpus proposition on five cases out of five**. The instrument was corrected with it — the seeded arm's permutation is now drawn **per instance** from a seed derived from the instance's identity, because a single seed over a list of the same shape made the **primary** comparison a duplicate of the passive one |
| 2026-11-30 | **two PUBLISHED measurements were re-baselined** — the concept-identity baseline over the seed corpus and the official evaluation's ask-case failures | the correction of the claim's **subject** changes what the extractor derives from the shipped corpora, and both of those measurements pin exactly that | **WITHDRAWN — this row no longer describes the wave.** The re-baseline was reverted: the global correction was withdrawn, the published baseline was **not** re-baselined, the legacy tests were **not** edited, and the four files are restored to their published bytes and green. The measurement is kept as a **DIAGNOSTIC**, and the release question is **OPEN** (`Q-AD-II-03`) |
| 2026-11-30 | **the acquisition FAILS CLOSED on a denied authorization** — no evidence lookup, no offer, no observation, no revision, and the execution says `NOT_EXECUTED` | the episode recorded the gate's decision and then continued: a refusal that went on to acquire was an acquisition without an authorization. The binding is also derived from a **fresh** reading of the workspace | the decision is binding and the episode stops at it. The denial is **real**: the **operator's channel list** is the authority, so the grant never asserts the capability it needs, and the failure path is reached by **configuration** and not by a manufactured denial. The gate drives it through the served path |
| 2026-11-30 | **a REPLAYED request has NO second effect** — no authority, no offer, no observation, no revision — and its disposition is `ALREADY_DISPOSED` | the served path is idempotent on the request's identity, and the acquisition had to be idempotent with it; a replay that disposed of the request again would have written a second effect | the replay writes nothing and says so with a disposition of its own, which is **not** the first run's answer dressed up as a new one |
| 2026-11-30 | **ONLY A `FULFILLED` offer is an applied revision**; a conflicting offer is retained as an attributed `UNRESOLVED` case that constrains nothing, and the other refusals create **no case at all** | the wave wrote an observation for **every** disposition and called it a revision, which made a refused offer look like an admitted one | the four dispositions are now exercised **through the shared served orchestration** and not by direct calls to the offer, and the analysis publishes what each arm's acquisition **actually made durable** |
| 2026-11-30 | **the acquisition is OPT-IN and OFF BY DEFAULT** — an ordinary HTTP report is unchanged unless an operator switched it on | the acquisition writes to the workspace's own epistemic record, and an ordinary report must not acquire anything the operator did not ask for | the operator's switch follows the repository's **established** mechanism; it widens no permission, consent, output-root confinement or lease; the gate exercises the **annotated** HTTP entry with the switch off and on, and a restart |
| 2026-11-30 | **the untouched accuracy publishes what it does NOT establish** | the figure of 14 of 14 per arm measures the **scorer's consistency** on the later partition, and it was published as though it were an outcome | the analysis now carries a `limits` section: **no durable reuse** and **no transfer** from the acquisition to a later task is established, and **no justified abstention** was measured |
