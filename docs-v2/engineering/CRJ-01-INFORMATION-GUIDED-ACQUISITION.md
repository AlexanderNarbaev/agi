# CRJ-01 / INFORMATION-GUIDED ACQUISITION — the wave's report

**Status:** **EXECUTED on DEV.** The served path now evaluates the acquisition offer; the five
arms were measured on matched instances; the comparison is **INCONCLUSIVE**, and the
**central finding is negative-leaning and is reported as such**. The **SEALED evaluation is NOT
EXECUTED**.
**Baseline:** `d7e1d49d1250d4dbe205781b83bb69fdc3821c54` (`develop`, detached) · **Date:** 2026-11-30
**Predecessors:** `CRJ-01-ACTIVE-DISCOVERY.md` (the served lamp-mechanism pilot) ·
`CRJ-01-ACTIVE-DISCOVERY-RESEARCH-ASSIGNMENT.md` (the assignment this wave executes) ·
`CRJ-01-INFORMATION-GUIDED-ACQUISITION-PREREGISTRATION.md` (the contract fixed in advance)
**Owner authorization:** the scoped served work and the normal PR integration are authorized in
scope. **No git write, no commit, no push, no grant, no deployment, no network action, no
external side effect and no new permission was performed by this wave.** The integration is
Codex's.

---

## 1. The question, and the answer

**The question.** *On the path the product really serves, does an information-guided choice of
evidence — a choice made by what the evidence would separate, at a declared cost, under a
declared authority — resolve the competing accounts faster and more accurately than a passive
stream, a fixed order, a seeded random order and the same system-selected choice with the
revision switched off — and does the enforced offer actually stop the evidence it refuses?*

**The answer, in one line.** **The enforced offer DOES stop the evidence it refuses — that is
established on the served path, on the wave's own corpus, through the SHARED ORCHESTRATION
and not through direct calls to the offer — and the information-guided choice of evidence did
NOT beat the alternatives: every comparison the wave ran is **UNDEFINED** or **INCONCLUSIVE**, and the
information-guided arm was refused `REFUSED_CONFLICTING` in **five cases out of five** while
the arms that choose on **no** evidence at all were fulfilled twice each.**

**The central finding, stated plainly.** *The expected information gain **separates** — it
identifies the candidates that would tell the two accounts apart — but it **does not orient**:
it cannot tell the evidence that would **confirm** an account from the evidence that would
**overturn** it, and the tie-break decides which of the two it takes.* On the measured
instances the criterion did pick a **separating** candidate every time — and it picked the one
on the **false** side every time, so the offer refused it every time. The arms that choose
without separating anything were fulfilled twice each, because a candidate that supports
**both** accounts is never in conflict with either of them.

**This is a negative-leaning result and it is a complete scientific outcome.** It is not
evidence that the choice does not matter — the denominators were **zero and one** discordant
pairs — and it is not evidence that a differently-specified criterion would fail. It is
evidence that **this** criterion, on **this** corpus, with **these** priors, is not yet an
informative acquisition policy, and it says exactly where the next wave must look.

## 2. What was built, and where it runs

| the piece | the file | what it does |
|---|---|---|
| the criterion | `matrix-core/src/main/java/io/matrix/knowledge/InformationGuidedAcquisition.java` | the accounts, the candidates, the expected information gain, the deterministic selection rule (on the candidate's **canonical key**, so two workspaces holding the same evidence tie-break the same way), the documented tie-break, the forecast committed before the outcome, and the derivation of the candidate–account relation from the production detectors **and from the acquisition path's own canonical scope** |
| the served episode | `matrix-core/src/main/java/io/matrix/knowledge/AcquisitionEpisode.java` | the four durable records in their order, the authorization by the **existing** gate, the offer, the discrepancy, and the disposition the offer leaves the case in |
| the serving path | `matrix-core/src/main/java/io/matrix/knowledge/ArtifactReportResource.java` | the journey now **disposes of** the acquisition request it reports; the answer reaches the response's `limitations` and the episode's outcomes are returned |
| the gate | `matrix-core/src/test/java/io/matrix/knowledge/InformationGuidedAcquisitionServedTest.java` | **11 tests, 0 failures** — the served route, the four offer dispositions **through the shared orchestration**, the fail-closed denial, the replay's absence of a second effect, the operator's switch **off** and **on**, the causal order, the evidence isolation, the outcome-blindness |
| the instrument | `matrix-core/src/test/java/io/matrix/knowledge/InformationGuidedAcquisitionArmsTest.java` | the five arms on matched instances, each in its **own** workspace |
| the retention | `scripts/information-guided-retain.py` | retains the rows, the XMLs and the manifest, and **re-derives every published figure** from the retained rows |

**Nothing parallel was built, and nothing global was changed.** No new kernel, no new store,
no new simulator, no new infrastructure, no new endpoint, no new sequence counter, no new
gate — and **the global extraction, the global conflict detector, the global contradiction
detector and every legacy test are exactly as the baseline left them** (§5.2). The five durable probe
tables, `ActiveDiscovery.decide`, `EvidenceAcquisition.offer`, `ObservationDisposition`,
`Derivation`/`EntailmentChecker` and `ReportProcedureLearner` are **reused as they are**.

**The served route.** `POST /v1/workbench/workspaces/{id}/reports` → `ArtifactReportResource
.journey` → `ReportJourneyPlanner` → `ReportProcedureMethod` → `ArtifactReportResource
.acquireEvidence` → `AcquisitionEpisode.run` → `ActiveDiscovery.decide` → `EvidenceAcquisition
.offer` → `workbench.recordObservation`.

## 3. What is ESTABLISHED, and what is not

| # | the claim | the verdict | the evidence |
|---|---|---|---|
| 1 | the served path **evaluates** the acquisition offer — it used to report the request and never dispose of it | **ESTABLISHED** | the gate's served-journey test; the offer's answer reaches the response's `limitations` and the episode's `Outcome` |
| 2 | the four refusals stop the fulfilment, and each leaves the workspace's own model in the disposition the refusal names | **ESTABLISHED** | the four-refusals test; `FULFILLED`, `REFUSED_UNAUTHORIZED`, `REFUSED_STALE`, `REFUSED_CONFLICTING`, `REFUSED_UNVERIFIED` are each exercised against the production offer. **The `REFUSED_CONFLICTING` case holds on the wave's own corpus, which was rephrased so that the incumbent contracts see its conflicting pair (§5.2, N2); on a corpus that still says "cannot be charged" the offer would NOT see the contradiction — the disclosed limit of the narrowing** |
| 3 | a conflicting acquisition is **held**, never accepted | **ESTABLISHED** | the case becomes `UNRESOLVED` and is neither `ACCEPTED` nor `ELIGIBLE`; `ObservationDisposition.canBeInitialDisposition` is honoured |
| 4 | the four durable records are written in their order, and the order survives a **restart** | **ESTABLISHED** | the gate's order test; one shared durable counter (`ActiveDiscovery.SEQUENCE`) |
| 5 | a **denied** authorization **fails closed** — no evidence lookup, no offer, no observation, no revision, and the execution says `NOT_EXECUTED` | **ESTABLISHED** | the gate's `aDeniedAuthorizationFailsClosed`; the denial is real — the operator's channel list is the authority |
| 6 | **only a `FULFILLED` offer is an applied revision**; a conflicting offer is retained as an attributed `UNRESOLVED` case, and the other refusals create nothing | **ESTABLISHED** | the gate's four refusals, driven through the shared orchestration; the arms' per-row effect fields |
| 7 | the acquisition is **opt-in**: an ordinary HTTP report is unchanged unless an operator switched it on, and the switch widens no permission | **ESTABLISHED** | the gate's `theAcquisitionIsDisabledByDefault` and `theAnnotatedEntryAcquiresWhenTheOperatorEnablesIt`, the latter through the annotated `POST` entry |
| 5 | the selection is **outcome-blind** | **ESTABLISHED**, structurally and behaviourally | no record of the criterion carries a truth field; the **equivariance check** (relabel the accounts and the selection must not move) is non-vacuous — the deliberately leaky selector, built over the same records, **does** move under the same relabelling |
| 6 | the four DEV partitions are disjoint and frozen by hash | **ESTABLISHED** | `scripts/iga-partitions.py --check` → exit 0; D1–D5 clean, 0 violations |
| 7 | the information-guided choice beats the alternatives | **NOT ESTABLISHED — three comparisons UNDEFINED, one INCONCLUSIVE** | §4 |
| 8 | the equal-value control separates the accounts | **NEGATIVE** — it is a documented **tie-break**, and the report says so | the tie-break test; `IGA-REVISION-7` |
| 9 | the wave improves the product's default | **NO** — no default was changed, and the evidence does not support changing one | §4 |
| 10 | the SEALED evaluation | **NOT EXECUTED** | no sealed gold was read, transmitted or created; the prior milestone's isolation verdict is reused as it stands and is **not** re-probed |

## 4. The comparison — the measured numbers

**The unit is the CASE.** 7 independently authored REVISION instances × 5 arms = **35 rows**;
2 of the 7 cases produced no acquisition under **any** arm, which is itself the matched-
conditions evidence. The rows are `docs-v2/engineering/evidence/crj01-iga/CRJ-01-IGA-ROWS.json`;
the analysis is `…/CRJ-01-IGA-ANALYSIS.json`; both are re-derived by
`python3 scripts/information-guided-retain.py --check`.

### 4.1 The four comparisons

| the comparison | the discordant pairs | the raw p | the Holm-adjusted p | the verdict |
|---|---|---|---|---|
| **PRIMARY — A vs D** (system-selected vs seeded random) | **0** discordant, 5 ties, 2 not exercised | *undefined* | — | **UNDEFINED** |
| S1 — A vs B (system-selected vs passive) | A wins **0**, B wins **1**, 4 ties, 2 not exercised | 1.000000 | 1.000000 | **INCONCLUSIVE** |
| S2 — A vs C (system-selected vs fixed order) | **0** discordant, 5 ties, 2 not exercised | *undefined* | — | **UNDEFINED** |
| S3 — A vs E (system-selected vs the revision switched off) | **0** discordant, 5 ties, 2 not exercised | *undefined* | — | **UNDEFINED** |

**The exact McNemar needs at least six discordant pairs** to reach `p ≤ 0.05`. The primary
comparison has **none**, and the largest of the four has **one**. The verdicts are therefore
**UNDEFINED** (zero discordant pairs — *not* `p = 1.0`) and **INCONCLUSIVE**, and the report
does not convert them into anything else: **INCONCLUSIVE is not a negative result, and a
negative result is not equivalence.**

### 4.2 What each arm did

| arm | the forecast it committed | what the offer answered | the cases it left | the applied revisions it wrote |
|---|---|---|---|---|
| **A** system-selected | **0.5** on all five — a **separating** candidate | **5 × `REFUSED_CONFLICTING`** | 5 × `UNRESOLVED` (held, constrains nothing) | **0** |
| **B** passive | **1.0** on all five — supports **both** accounts | 3 × `REFUSED_UNAUTHORIZED`, 2 × `FULFILLED` | 2 × `ELIGIBLE`, **3 × none** | **2** |
| **C** fixed order | 4 × 0.5, 1 × 1.0 | 4 × `REFUSED_CONFLICTING`, 1 × `REFUSED_UNAUTHORIZED` | 4 × `UNRESOLVED`, **1 × none** | **0** |
| **D** seeded random | 3 × 1.0, 2 × 0.5 | 3 × `REFUSED_UNAUTHORIZED`, 2 × `REFUSED_CONFLICTING` | 2 × `UNRESOLVED`, **3 × none** | **0** |
| **E** system-selected, no revision | **0.5** on all five — **the same choices as A** | 5 × `REFUSED_CONFLICTING` | **5 × none** — the arm writes no case at all | **0** |

**The disposition is not the effect, and the table now says both.** Under the wave's first
pass every arm's refusals left a revision behind, and the table counted five durable
revisions for every arm. Under the corrected semantics **only a `FULFILLED` offer is an
applied revision**: a conflicting offer is retained as an attributed `UNRESOLVED` case that
constrains nothing, and the other refusals create **no case at all**. Arm A's five
acquisitions therefore leave **five held cases and zero applied revisions** — which is the
honest state of a criterion whose selection was refused on every instance.

**Arm E is the control that isolates the revision, and it is now a clean one.** It chose
**exactly what A chose** — the same corpus proposition on **five cases out of five** — and
wrote **zero** durable revisions: the revision is switched off and nothing became durable. Its
**acquisition** score is identical to A's, which is why A vs E has **zero** discordant pairs —
the revision changed what became durable and changed **nothing** about which evidence was
acquired.

**The forecast is what tells the two kinds of candidate apart, and it is the whole finding.**
A forecast of **0.5** means the candidate supports **one** of the two accounts — it separates,
and its expected information gain is **1 bit**. A forecast of **1.0** means the candidate
supports **both** accounts — it separates **nothing**, and its gain is **0 bits**. **The
information-guided arm picked a separating candidate every time, and the offer refused every
one of them; the arms that picked non-separating candidates were fulfilled twice each.**

**The success criterion** (fixed in advance): the acquisition was **fulfilled** *and* the
evidence it acquired **bears on the true account**. The truth is the **author's**, read by the
instrument **after** the runtime has chosen; the runtime never sees it.

### 4.3 The coverage gate

Reused from the prior milestone and **not re-derived**: an arm that decides fewer than 50 % of
the measured cells is `NOT EXERCISED` and no superiority claim may be made about it.

| arm | the cells it decided | the share | the verdict |
|---|---|---|---|
| A, B, C, D, E | **5 of 7** each | **0.714** | **EXERCISED** |

### 4.4 The cost boundary

Reused from the prior milestone: the information-guided arm's median per-case total must be at
most **3×** the stateless reference arm's, **computed over the cases where both arms acted and
both costs are known**.

| the measure | A | B (the reference) | the limit | the verdict |
|---|---|---|---|---|
| the median per-case total, over the comparable cases | **3** | **3** | 9 | **WITHIN THE BOUNDARY** |

**And the denominator is one case.** Only **one** of the seven cases has a **known** cost for
**both** arms, because a candidate the author did not declare has an **UNKNOWN** cost and it is
**not** a zero one — arm A chose candidates the author never declared, and folding their
unknown costs in as zeros would have flattered the arm. **The boundary is therefore not
claimed as decided.** It is reported with the count behind it, which is one, and the
denominator verdict is **INCONCLUSIVE**.

### 4.5 The calibration

The forecast is committed **before** the outcome is disclosed, and it is derived from the prior
over the accounts alone.

| the measure | the value | the denominator |
|---|---|---|
| the **Brier score** over the offers | **11/25 = 0.440** | 25 offers |
| the reliability bin `[0.5,0.6)` | **0 of 16** fulfilled | 16 offers — **INFORMATIVE** |
| the reliability bin `[0.9,1.0)` | **2 of 9** fulfilled (0.222) | 9 offers — **INFORMATIVE** |

**The forecast is badly calibrated and it is systematically over-confident.** A forecast of
**1.0** was fulfilled **twice out of nine**, and a forecast of **0.5** was fulfilled **never**.
The threshold the criterion uses — a forecast of at least one half predicts a fulfilment — is
**wrong for this corpus**, and it is wrong in the **worst** direction: the confident
forecasts are the ones that were refused. The forecast is not a restatement of the outcome: it
reads the prior only, and the priors are equal, so the forecast says **which accounts the
candidate supports** and says almost nothing about **whether the offer will succeed**.

### 4.6 The untouched accuracy

The **P4** partition — the later tasks nothing was developed against.

| arm | the untouched questions answered | the correct ones |
|---|---|---|
| A, B, C, D, E | 14 each | **14 each** |

**What the untouched accuracy does NOT prove.** It measures the **scorer's consistency** on
the later partition — the questions the journey answered, and whether the evidence covered
what the case needs. It does **not** establish that anything was **transferred**: no arm was
measured on a task that depends on what it acquired, so the wave establishes **NO durable
reuse** and **NO transfer** from the acquisition to a later task. And the wave measured **no
justified abstention**: the untouched count is the number of questions the journey
**answered**, and a journey that answered every question is not evidence of a justified
abstention. Both limits are published beside the numbers in the retained analysis
(`docs-v2/engineering/evidence/crj01-iga/CRJ-01-IGA-ANALYSIS.json`, section `limits`).

**The acquisition changed nothing on the untouched tasks.** Every arm answered the untouched
partition identically. This is reported as measured: on this corpus the acquired evidence did
not change what the revised model answered later — which is consistent with the offer refusing
**five of five** of arm A's acquisitions and with the held conflict never becoming durable.

## 5. The findings — the three that a reader must not miss

### 5.1 The criterion separates — and orients wrongly

The expected information gain of a candidate is the entropy of its outcome distribution under
the prior over the accounts. Under an **equal** prior, the candidate that **supports** one
account and the candidate that **refutes** it have the **same** outcome distribution shape, and
therefore the **same** gain. The criterion cannot choose between "the evidence that would
confirm this account" and "the evidence that would overturn it"; it falls through to the
declared tie-break — the cheaper candidate, then the lexicographically smaller **canonical
key** — and that is **not** a discriminating choice.

**What the wave measured, precisely.** The criterion did **not** choose arbitrarily: it chose
a candidate with a **non-zero gain** on every measured instance (the committed forecast was
**0.5** on all five, which is the signature of a candidate that supports one account and
separates it from the other). So the criterion **separates**. But the side it separated
**towards** was the **false** one, and the offer refused it `REFUSED_CONFLICTING` **five times
out of five**. The arms that chose candidates which separate **nothing** — the forecast of
**1.0** — were **fulfilled twice each**, because a candidate that supports both accounts
contradicts neither of them.

So the two failure modes are different and both are the wave's finding: **a criterion that
separates can still choose the wrong side, and an uninformed choice can still land on the
right one.** The gain measures *how much* an observation would tell, never *which way*.

**What the next wave must do**: the criterion needs a term that orients the choice — the prior
must not be the only asymmetry, and a candidate's relation to an account must carry a
**direction** the gain can use. That is a design question, and this wave does not answer it.

### 5.2 The corpus had to be re-authored for the incumbent contracts to see its contradiction

**The wave's first attempt changed the GLOBAL extraction.** `ClaimExtractor.subjectOf` was
corrected so that a modal auxiliary no longer ends up inside a claim's scope, and
`ContradictionDetector` was corrected so that the modal is folded on both sides of a
comparison. Both were correct as corrections — and **both were withdrawn**.

**Why they were withdrawn.** The extraction is global: it decides what **every** corpus in the
system yields. The wave measured the consequence over the seven shipped corpus roots and
1783 sentences: **145** claim subjects change, the proposable set grows by a net **+65
claims**, and because the subject **is** the scope and the concept identifier, **145 shipped
claims change their scope and their concept**. Two **published** measurements of the
EPISTEMIC-INTEGRITY release then failed — the concept-identity baseline over the seed corpus
(**348 → 351** claims, **326 → 324** concepts) and the official evaluation's ask-case failures
(**8 → 9** cases). Those are owner-level artefacts of a released wave, and the wave's
authorization does not cover re-baselining them.

**The measurement is kept as a DIAGNOSTIC.** The numbers above are the wave's, measured with a
probe that reconstructs the old rule and compares it with the production rule; the probe is a
local scratch artefact and is not published. **The baseline was NOT re-baselined and the legacy
tests were NOT edited** — they are restored to their published bytes and they are green.

**What the wave does instead — two narrow changes, neither global.**

| # | the change | where it lives | why it is narrow |
|---|---|---|---|
| **N1** | the acquisition path derives its own **canonical scope** — the claim's scope with a trailing modal auxiliary removed — and compares **that** | `io.matrix.knowledge.InformationGuidedAcquisition` only | the criterion is **opt-in**: it runs only when a journey acquires evidence. The global extraction, the global conflict detector and the global contradiction detector are **untouched**, and the shipped corpora derive **exactly** what they derived before the wave |
| **N2** | the corpus's **conflicting pair was rephrased** so that the incumbent contracts see it: "The cells of the installation **cannot be charged** when their temperature is below zero degrees Celsius." became "The cells of the installation **are not charged** …", and "The cells of the installation **can be charged** …" became "The cells of the installation **are charged** …" | the wave's own DEV corpus, `matrix-core/src/test/resources/crj01-iga/ess/` | the incumbent extraction reads the subject as everything before the first declarative verb, so "…cannot be charged" carries the scope "The cells of the installation **cannot**" while "…can be charged" carries "The cells of the installation **can**" — **two scopes for one statement**, and the production conflict detector lets both stand. With "are not charged" against "are charged" both sides carry the scope "The cells of the installation" and the **incumbent** detector sees the contest. **The meaning is unchanged** and the two sentences remain a contradiction; only their wording moved |

**The corpus repair round 2 was made by the IMPLEMENTER, and that is disclosed.** It was a
**mechanical** edit of **two sentences**, of the two rules that name them, and of the REVISION
partition's quoted propositions. **No case was authored or re-authored**: the accounts, the
candidates, the costs and the ground truth of every case are unchanged. The corpus's own
attestation records the round and its reason, and the partition freeze was re-written with the
new digests.

**What N1 and N2 cost.** The criterion's own reading is now the **canonical** one, and the
production offer's reading is the incumbent one, and they agree on this corpus **because** the
corpus was rephrased to fit the incumbent. On a corpus that still says "cannot be charged",
the acquisition path's canonical scope would see the contest while the production offer would
**not** — so the offer's refusal of that contradiction would still not fire. **That is a
disclosed limit of the narrowed wave, not a solved problem**, and it is the next wave's work.

### 5.3 The offer was dead on the served path, and the corpus's contradiction had to be made visible to it

`EvidenceAcquisition.offer` had **no production caller**: the corpus journey reported the
acquisition request it could not satisfy and never disposed of it, so all four refusals were
dead code on the path the product serves. That is now closed.

The second half is the narrowing's cost. The corpus's own contradiction was **invisible** to
the production conflict detector — the two sides carried **two scopes** and the detector lets
two accounts with different scopes stand — so even with the call in place the offer could not
have refused the misleading side. The wave's own corpus was **rephrased** so that the
incumbent contracts see it (§5.2, N2), and on **this** corpus the offer refuses it:
**five times out of five** for the arm that chose the misleading side. **On a corpus that
still says "cannot be charged" the offer would not refuse it**, and that is the disclosed limit
of the narrowing (`Q-AD-II-03`).

### 5.4 The acquisition FAILS CLOSED on a denied authorization

**The defect.** `AcquisitionEpisode` recorded the gate's decision and then carried on: it
resolved the claims, called the offer, wrote the execution and committed the observation
**whether or not the gate had allowed the acquisition**. A refusal that continued was an
acquisition that happened without an authorization.

**The correction.** The decision is **binding**, and the episode stops at it. On a denial it
writes the authorization that refused, the proposal that was made, and an execution whose
status is **`NOT_EXECUTED`** — and it does **not** look up the candidate's evidence, does
**not** evaluate the offer, does **not** commit an observation and does **not** write a
revision.

**How the denial is REAL.** The grant does not assert the capability it needs: a grant that
grants itself what it requires makes the gate a tautology and a denial unreachable. The
**operator's channel list** is the authority — `matrix.knowledge.acquisition.channels` — and
a request on a channel the operator did not authorise produces a **real refusal from the
gate**. The denial is reached by configuration, not by a manufactured refusal.

**The binding is the CURRENT state.** The episode reads the workspace again and derives the
conflict, the candidates, the accounts and the state binding from **that** reading, so the
authorization is checked against the state as it is and not against a snapshot handed in
from outside.

**The replay has no second effect.** The served path is idempotent on the request's
identity: a replayed request issues **no** new authority, evaluates **no** offer, commits
**no** observation and writes **no** revision. The replay's disposition is
**`ALREADY_DISPOSED`** — a disposition of its own, and not the first run's answer dressed
up as a new one.

### 5.5 ONLY A FULFILLED offer is an applied revision

**What became durable, before and after.** The wave wrote an observation for **every**
disposition, and called it a revision. That made a refused offer look like an admitted one.

| the offer's answer | what is durable now | what it constrains |
|---|---|---|
| **`FULFILLED`** | an **ELIGIBLE** case and an **applied revision** | the model |
| **`REFUSED_CONFLICTING`** | an **attributed `UNRESOLVED`** case, **separate** from any applied revision, and **no** applied revision | nothing |
| **`REFUSED_UNAUTHORIZED`**, **`REFUSED_STALE`**, **`REFUSED_UNVERIFIED`** | **nothing at all** — no case, no revision | nothing |

A case that constrains nothing yet still stands in the record is a case a reader can mistake
for evidence, and an unauthorised offer must leave no trace the journey can act on.

**The four refusals are now exercised THROUGH THE SHARED SERVED ORCHESTRATION.** The earlier
gate called `EvidenceAcquisition.offer` directly, which proves that the offer refuses and
does **not** prove that the served path disposes of the request, that the authorization
happens first, or that a refusal leaves nothing behind. The gate now drives all four
dispositions through the same orchestration the served route uses.

### 5.6 The acquisition is OPT-IN, and an ordinary HTTP report is unchanged

**The default.** The acquisition writes to the workspace's own epistemic record, so an
ordinary report must not acquire anything the operator did not ask for. The switch follows
the repository's **established** mechanism — the same shape the report writer uses — and it
is **off** unless an operator sets `matrix.knowledge.acquisition.enabled=true`.

**What the switch does NOT do.** It does not widen a permission, a consent, the output-root
confinement or the writer's lease. It decides whether the journey acquires **at all**; every
check that stood before it stands unchanged, and the gate exercises the **annotated**
`POST /v1/workbench/workspaces/{id}/reports` entry with the switch **off** (an ordinary
report, and no probe record at all) and with it **on** (the acquisition runs, and a request
without the consent is still refused **before** anything is acquired).

**The restart.** The switch is read again by a restarted process, and the default is still
off; the episode's durable record survives the restart.

## 6. The parts of the wave that are disclosed rather than claimed

1. **The SEALED evaluation is NOT EXECUTED.** No sealed gold was read, transmitted or created.
   The prior milestone's isolation verdict is reused as it stands and is **not** re-probed.
2. **The comparison is INCONCLUSIVE**: the primary comparison has **zero** discordant pairs
   (**UNDEFINED**, which is *not* `p = 1.0`) and the largest of the four has **one**.
   **No superiority claim is made**, and **no equivalence is claimed either**.
3. **The promotion is IN_SAMPLE.** It is validated on held-out cases of the declared scope and
   is not independently validated beyond them.
4. **The learning-episode route is OUTSIDE the gate.** The micro-world runner holds no store and
   consults no gate, so it records no authorization decision for any of its probes. The wave
   **measured** the bypass (a counting world) and **discloses** it. This is a statement about
   **that route's scope**, and it is **not** a claim of universal enforcement.
5. **The cost boundary rests on one comparable case** and is not claimed as decided.
6. **The calibration is poor** — the Brier score is **11/25 = 0.440** over 25 offers, and a
   forecast of 1.0 was fulfilled **2 times out of 9** while a forecast of 0.5 was fulfilled
   **never** — and the report says so rather than substituting a friendlier metric after the
   fact.
7. **No runtime randomness.** The seeded-random arm's permutation is drawn by the **evaluation
   instrument** with the **declared seed `20261130`** and handed to the runtime as an ordered
   list of candidate identifiers. `InformationGuidedAcquisition` contains **no random source**.
8. **No product default was changed**, and the evidence does not support changing one.
9. **The corpus's structure is a six-rule skeleton**, not the sixteen rules the corpus author
   first wrote, because the production entailment checker's sixteen-atom budget could not
   decide a twenty-six-atom structure at all. The four documents and `lineages.json` are
   byte-unchanged.
10. **The author notes carry dangling rule identifiers** after that trim — the REVISION, the
    VALIDATION and the EVALUATION notes cite `ess-rule-5`, `-7`, `-10`, `-11`, `-12`, `-14`,
    `-15` and `-16`, which the trimmed structure no longer holds. The **propositions** are
    unaffected; the notes are prose.
11. **The corpus's conflicting pair was rephrased by the IMPLEMENTER** (§5.2, N2) — a
    mechanical edit of two sentences and of the rules and the REVISION partition's quoted
    propositions. **No case was authored or re-authored.** The corpus's own attestation records
    the round, and the partition freeze was re-written with the new digests.
12. **The global extraction correction was withdrawn** and the **published baseline was not
    re-baselined**; the legacy classes are green at their published numbers. The release
    question is **OPEN** (`Q-AD-II-03`).

## 7. The frozen material and how to re-derive it

```bash
# the freeze — the four DEV partitions, their digests and the D1-D5 verdict
python3 scripts/iga-partitions.py --check

# the retention — the rows, the XMLs, the manifest, and every published figure
python3 scripts/information-guided-retain.py --check

# the gate — the served route, the five dispositions, the causal order, the isolation
env -u GIT_CONFIG_COUNT GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.knowledge.InformationGuidedAcquisitionServedTest" --console=plain

# the instrument — the five arms on matched instances
env -u GIT_CONFIG_COUNT GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.knowledge.InformationGuidedAcquisitionArmsTest" --console=plain
```

**The proof is the JUnit XML**, not the console: `matrix-core/build/test-results/test/*.xml`,
retained under `docs-v2/engineering/evidence/crj01-iga/junit/`.

## 8. What the next wave should do

1. **Give the criterion a direction.** The gain must be able to tell the confirming evidence
   from the overturning one. Equal priors are the case that breaks it, and the corpus's
   account pair is equal-prior by construction.
2. **Fix the forecast's calibration.** A forecast of 1.0 that is fulfilled 4 times in 13 is
   worse than no forecast. Either the forecast's inputs change or the threshold does.
3. **Make the denominator big enough to decide.** Six discordant pairs is the minimum for
   `p ≤ 0.05`; seven cases cannot produce them. The instances must come from the **authors**,
   in larger numbers, and the partition must be **re-frozen** with their hashes.
4. **Give the corpus a conflicting pair that the incumbent contracts can see, without the
   global change.** The wave rephrased its own DEV corpus to fit (§5.2, N2) and that is
   sufficient for the corpus journey. On a corpus that still says "cannot be charged", the
   acquisition path's canonical scope sees the contest and the production offer does **not** —
   so the offer's refusal of that contradiction still would not fire. **The global extraction
   change was measured (145 subjects, +65 claims, two published baselines moved) and
   WITHDRAWN**; the decision whether to take it, and to re-baseline the released artefacts
   with it, is the owner's.
5. **Close the learning-episode bypass**, or state its scope as a permanent property. It is
   measured and disclosed; it is not closed.
6. **WORLD-MODEL-REVISION** — the smallest existing **non-document** family with informative
   probes and untouched post-revision work is traced, with its falsifiers, its executable
   controls and the exact minimal versioned integration gap, in
   `docs-v2/engineering/evidence/crj01-iga/WORLD-MODEL-REVISION-GAP.md`. **Nothing in it is
   implemented**, the **lamp fixtures are preserved**, and the material environment changes are
   proposed separately.

## 9. The evidence

| the artefact | what it is |
|---|---|
| `docs-v2/engineering/evidence/crj01-iga/CRJ-01-IGA-ROWS.json` | the 35 measured rows, with the declared seed |
| `docs-v2/engineering/evidence/crj01-iga/CRJ-01-IGA-ANALYSIS.json` | the re-derived analysis: the four comparisons, the coverage gate, the costs, the calibration, the untouched accuracy |
| `docs-v2/engineering/evidence/crj01-iga/MANIFEST.sha256` | the pins of every retained artefact |
| `docs-v2/engineering/evidence/crj01-iga/junit/` | the retained JUnit XMLs of the gate and the instrument |
| `docs-v2/engineering/evidence/crj01-iga/authors/` | the four independently authored partitions, with their independence attestations |
| `docs-v2/engineering/evidence/crj01-iga/REVIEW-1.md` | the independent adversarial review, **verdict REJECT**, with the six material findings |
| `docs-v2/engineering/evidence/crj01-iga/REVIEW-2.md` | the re-review of the corrected state — the verdict **ACCEPT WITH CORRECTIONS**, and its three material findings (the workspace-dependent tie-break, the seeded arm being a duplicate of the passive one, and the report's central paragraph not matching the rows) are **fixed and re-measured** |
| `docs-v2/engineering/evidence/crj01-iga/WORLD-MODEL-REVISION-GAP.md` | the P4 trace of the smallest non-document family |
| `docs-v2/engineering/CRJ-01-IGA-PARTITIONS.json` | the frozen four DEV partitions and the D1–D5 verdict |

### Historical evidence and final acceptance

The pilot's source-bound manifest remains anchored to its release commit
`d7e1d49d1250d4dbe205781b83bb69fdc3821c54`. The shared authorization source evolved in
this wave. Compare that source's historical digest against the release commit. The prior
evidence files themselves retain their original bytes.

Initial broad regressions regenerated historical files. Final acceptance archived the
generated diff, restored prior tracked files, and verified the exact pre-run bytes of the
four writer-local evidence files. The final named regression and evidence retention wrote
only new wave artifacts. See the [independent final review](evidence/crj01-iga/REVIEW-FINAL.md).
