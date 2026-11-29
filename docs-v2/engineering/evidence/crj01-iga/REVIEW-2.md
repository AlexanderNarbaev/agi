# CRJ-01 / INFORMATION-GUIDED ACQUISITION (ACTIVE-DISCOVERY II) — REVIEW 2

**Reviewer:** independent adversarial reviewer (read-only; implemented nothing, fixed nothing)
**Date:** 2026-11-30 · **Round:** 2 (re-review of the corrected state)
**Subject:** the wave's diff, its preregistration and its amendments, its gate, its instrument,
its retention/analysis script, its report and its retained evidence

---

## VERDICT: **ACCEPT WITH CORRECTIONS**

**The six REVIEW-1 MATERIAL findings are genuinely fixed.** The crash is gone and the gate is
green; the outcome-blindness check now has power; the blast radius is measured and disclosed
honestly; the javadocs agree with the code; the degenerate forecast's cause was found (a real
production defect, not a labelling problem) and fixed; and the retention step exists, pins every
artefact and re-derives every published figure (`--check` → exit 0). The wave's **headline
verdict is conservative and survives this review**: the comparison is INCONCLUSIVE/UNDEFINED, no
superiority claim is made, no equivalence is claimed, and the negative result is reported as
negative.

**But four things are still wrong, and three of them are in the report the reader reads.**

1. The report states that arm E **"chose exactly what A chose"** and that it **"isolates the
   revision"**. The wave's own retained rows say the opposite: **A and E chose different
   candidates on 4 of the 5 exercised instances.** The mechanism is a workspace-dependent
   tie-break, and it means the arms are **not** matched on the selection.
2. The report's **central finding** (§5.1) — "the discriminating evidence (the lithium-plating
   sentence) is exactly the candidate that supports one and refutes the other" — is **contradicted
   by the wave's own rows**: the runtime gave that sentence a forecast of **1.0**, i.e. it
   supports *both* accounts and carries **zero** bits of gain. The two winners of the comparison
   won with a candidate the criterion rated as separating **nothing**.
3. The **primary comparison (A vs D) is a duplicate of A vs B**: the passive arm and the
   seeded-random arm chose the **same proposition on all 7 instances**. The report does not say
   so, and §4.1 presents them as two independent comparisons with the same numbers.
4. The instrument's **success criterion and cost are inherited from a multi-sentence authored
   set** while the runtime acquired a single claim — so the scoring relation and the selecting
   relation are not the same relation.

Findings 1–3 make the wave's **explanatory** narrative wrong. They do not make its **headline**
wrong; if anything they make it safer (the comparison is weaker than reported, and the verdict
was already "NOT ESTABLISHED"). Nothing here requires a new mechanism, a new corpus or a new
partition. What it requires is: a workspace-independent tie-break key, a re-measurement, and a
report that says what the rows say.

### Pinned snapshot

| file | md5 | last modified |
|---|---|---|
| `matrix-core/src/main/java/io/matrix/knowledge/InformationGuidedAcquisition.java` | `50391b1da47def793b4c68557b60ea22` | 05:04 |
| `matrix-core/src/main/java/io/matrix/knowledge/AcquisitionEpisode.java` | `adaa7b4cd52b571cfe968d2808901507` | 05:04 |
| `matrix-core/src/main/java/io/matrix/knowledge/ArtifactReportResource.java` | `24a64a17bd936e33e7cbf9a3f40966b4` | 05:05 |
| `matrix-core/src/main/java/io/matrix/knowledge/acquisition/ClaimExtractor.java` | `1ee864de634f828f6e55d4a5c45f6554` | 05:04 |
| `matrix-core/src/test/java/io/matrix/knowledge/InformationGuidedAcquisitionServedTest.java` | `3643490f6aea8aae66483c87361c1d0d` | 05:24 |
| `matrix-core/src/test/java/io/matrix/knowledge/InformationGuidedAcquisitionArmsTest.java` | `7e728d33a5f78e4f4200b1eba96cb3cc` | 05:18 |
| `scripts/information-guided-retain.py` | — | 05:21 |

---

## Findings

| id | severity | file:line | what is wrong | what must change |
|---|---|---|---|---|
| **R2-M1** | MATERIAL | report `CRJ-01-INFORMATION-GUIDED-ACQUISITION.md:114`, `:116-120`; rows `CRJ-01-IGA-ROWS.json`; `InformationGuidedAcquisition.java:420-424`, `:688`; `DocumentImporter.java:482-485`; `InformationGuidedAcquisitionArmsTest.java:475` | **The report's arm-E control statement is false, and the arms are confounded.** The report says arm E "chose exactly what A chose" and "isolates the revision". The retained rows show A and E chose **different** propositions on **4 of the 5** exercised instances (REVISION-1: A "can be charged" / E "cannot be charged"; -2: the reverse; -3 and -5: A "can" / E "cannot"). Mechanism: the tie-break is "the lexicographically smallest **candidate identifier**" (`InformationGuidedAcquisition.java:420-424`), the candidate id is `"candidate-" + claim.id()` (`:688`), the claim id is `Ids.digest(workspaceId + "\|" + contentHash + "\|" + proposition)` (`DocumentImporter.java:482-485`), and the instrument gives **every arm its own workspace** (`InformationGuidedAcquisitionArmsTest.java:475`). The tie-break therefore decides differently in every arm. | Make the tie-break key **independent of the workspace** (order by a content-derived canonical key — the proposition or the claim's content hash — not by the workspace-derived claim id), then **re-measure**. Until then the report must say that A and E chose differently on 4 of 5 instances and that A vs E is **not** a revision-only comparison. |
| **R2-M2** | MATERIAL | rows `CRJ-01-IGA-ROWS.json`; report `:96-99`, `:110-113`, `:38-40`; `InformationGuidedAcquisitionArmsTest.java:322-337` | **Arms B and D are behaviourally identical: the primary comparison is a duplicate.** B and D chose the **same proposition on all 7 instances** (same disposition, same cost, same forecast). The report's §4.1 lists "PRIMARY — A vs D" and "S1 — A vs B" as two comparisons with identical numbers and never says they are the same comparison; §4.2 lists B and D as two arms with identical outcome distributions; §5.1 treats them as independent ("chose the true side twice each"). On this material the wave has **three** behaviours, not five. The cause is that one fixed seed produces one fixed permutation per list shape, and the passive stream's first pool-holding element is the same element. | Draw the seed **per instance** (`SEED + instance index`) so the seeded arm is a genuine per-instance random order, and publish in the analysis an explicit `bEqualsD` / distinct-choice count so the degeneracy is visible rather than hidden. Re-measure. |
| **R2-M3** | MATERIAL | report `:183-200`, `:294-297`; rows (forecast 1.0 for every B/D choice); `InformationGuidedAcquisition.java:668-686` | **The report's central finding is contradicted by the wave's own rows.** §5.1 says the lithium-plating sentence "is exactly the candidate that **supports one and refutes the other**". In the runtime's own derivation the plating claim has a **different concept** from the accounts' claim, so `ContradictionDetector.compare` returns null and the candidate **supports both** accounts. The rows confirm it: on every instance where B and D chose it, `predictedProbability = 1.0` — the whole prior mass — so its outcome distribution is one-point and its expected gain is **0 bits**. It separates **nothing** in the criterion that actually ran. The maximum-gain candidates were the two literal sides of the can/cannot contradiction (gain 1 bit each), and A and E picked **different sides** from each other by the identifier tie-break. The general statement in §5.1 (equal priors ⇒ supporting and refuting candidates tie) is true, but it is **not** the explanation of what happened, and §8's prescription ("give the criterion a direction") treats a problem the wave did not diagnose. The real defect is that the candidate–account relation is **vocabulary-derived**, so the mechanism sentence that would settle the contest gets gain 0. | Rewrite §5.1 to state what the rows show: the runtime's relation gives the mechanism sentence **gain 0** and the two contradiction sides **gain 1 each**, and the identifier tie-break chose between the sides. Name the real next-wave defect (the relation must be mechanism-aware; the tie-break key must not be workspace-derived). Publish the chosen candidate's gain and supports/refutes in the rows so the claim is checkable. |
| **R2-M4** | MATERIAL | `InformationGuidedAcquisitionArmsTest.java:419-447`, `:259-260`; `scripts/information-guided-retain.py:184-194` | **The success criterion and the cost are inherited from a multi-sentence authored set; the scoring relation is not the selecting relation.** `authoredCandidate` returns the first authored candidate whose sentence list **contains** the chosen proposition and then uses that candidate's `supports`, `refutes` and costs **wholesale**. Several authored candidates carry **two** sentences (e.g. `CAND-3A` = the plating sentence **and** "The cells of the installation cannot be charged…"). The runtime's candidate is **one claim**. On IGA-REVISION-3 the two relations **disagree**: the runtime gave the plating claim forecast 1.0 (supports both); the author's `CAND-3A` says supports ACC-2 / refutes ACC-1. So the two arms that "won" won with a single claim credited with a two-claim set's relation and cost. `success_of` is also permissive: a candidate that supports **both** accounts (the author's `CAND-1C` supports ACC-1 **and** ACC-2) counts as "bears on the true account" — the opposite of "separates". | Score the acquired **claim** against the **runtime's** supports/refutes (publish them in the row), or require the matched authored candidate to be single-sentence; and make the success criterion require a candidate that **separates** (supports exactly one account and refutes the other), not one that touches both. |
| **R2-M5** | MATERIAL | report `:74`; `InformationGuidedAcquisitionServedTest.java` `theFourRefusalsStopTheFulfilment` | **The report claims a model effect the gate does not test.** Report §3 row 2: "the four refusals stop the fulfilment, **and each leaves the workspace's own model in the disposition the refusal names** | **ESTABLISHED** | the four-refusals test". That test is **unchanged from REVIEW-1**: it calls `EvidenceAcquisition.offer` **directly** and asserts only the returned disposition string. It never runs an episode, never records an observation and never inspects the workspace. Its own display name still claims the model effect. | Either downgrade report row 2 to what is tested ("each of the four refusals is exercised against the production offer and stops the fulfilment"), or extend the test to run each refusal through `AcquisitionEpisode.run` and assert the durable case's disposition and that the workspace's claim set is unchanged across the offer. |
| **R2-M6** | MATERIAL | `scripts/information-guided-retain.py:308-329`, `:388-402`; `InformationGuidedAcquisitionArmsTest.java:259-260`, `:544-550` | **Two published figures are computed in a way that flatters.** (a) `acquisitionMedian`, `verificationMedian` and `totalPerCaseMedian` are computed over **all** rows, including the rows whose cost is **UNKNOWN** — and the instrument writes **0** for an undeclared candidate. The published `costs.A.totalPerCaseMedian` is therefore **0.0** over `[0,0,2,0,0,0,0]`, four of those zeros being "unknown", not "free". The **boundary** itself is computed correctly (over known comparable cases only) and the report's §4.4 table uses the comparable medians — but the analysis JSON publishes the 0.0 median beside them. (b) the analysis publishes `"accuracy": correct/answered` where the instrument increments `correct` and `answered` **together** — the ratio is 1.0 by construction for every arm and cannot distinguish anything. The report §4.6 wisely publishes only the counts. | Exclude unknown-cost rows from every published cost median (the unknown count is already published separately), and drop the `accuracy` ratio or make the instrument score correctness independently of "answered". |
| **R2-m1** | MINOR | `InformationGuidedAcquisitionArmsTest.java:196-209`, `:275-277`; `ArtifactReportResource.java:746-747` | **The "matched conditions" assertions are still constants compared with constants, and two of them are computed from a constant field.** Channel and capability are hard-coded at `:275-276`; the budget is the constant `BUDGET_ACQUISITIONS = 1`; and the row's `acquisitions` column is `outcome == null ? 0 : 1` (`:277`), while `acquisitionOutcome()` returns only the **first** outcome (`ArtifactReportResource.java:746-747`). The real number of acquisition episodes per journey is never measured, so the **budget** matched condition and the **coverage gate** (5/7 for every arm) are both derived from a constant, and the **candidate pool** — a preregistration §7 matched condition and falsifier F11 — is still not asserted at all. | Read the channel, capability, cost and acquisition count from the runtime's `ActiveDiscovery` records and the episode's outcome list; assert the candidate pool (the candidate ids) is identical across the arms of an instance. |
| **R2-m2** | MINOR | `InformationGuidedAcquisitionServedTest.java:192` | **F6 (the prediction is explicit and prior) is still not exercised** (REVIEW-1 m-3, unfixed). The gate asserts only `executions.get(0).predictedLamp()).isNotBlank()`; the proposal's copy of the prediction is never compared with the execution's, and the **discrepancy is never asserted anywhere in the wave** — although the report's §4.5 rests on the forecast being wrong 21 times out of 25. | Assert `proposals.get(0).probedPredictionValue().equals(executions.get(0).predictedLamp())` and `proposals.get(0).sequence() < executions.get(0).sequence()`, and assert a non-blank discrepancy on the acquisitions where the prediction and the outcome disagree. |
| **R2-m3** | MINOR | `InformationGuidedAcquisitionServedTest.java` `theSelectionIsOutcomeBlind`; `InformationGuidedAcquisition.java:521-577` | **The new equivariance check has a blind spot.** Relabelling the accounts preserves their **priors**, so a selection that keyed on the **prior** — the most natural place for a truth proxy, since `accountOf` derives the prior from the workspace's corroboration counts — would **not** move. The check therefore proves "does not key on the *identifier*", not "does not key on the outcome". (The negative control is now genuine: `leakySelection` is a production-shaped function over the same records that reads the account id, and it is asserted to move under the same relabelling. That part is fixed.) | Say what the check covers, and lean on the structural guarantee (no record carries a truth field; the prior is computed from the workspace's own claims) for the rest — or add a prior-swapping counterfactual to the check. |
| **R2-m4** | MINOR | `scripts/iga-partitions.py:263-264`, `:193-202`; `CRJ-01-IGA-PARTITIONS.json:52` | **Both REVIEW-1 items in the freeze script are unfixed.** The duplicate `"D1"` key is still there (the second silently wins and the first description is dead), and the published D4 text ("no gold sentence of the corpus is the **target** of two partitions") still does not describe the implementation, which checks shared **gold sets** (D3 already covers targets). The freeze itself verifies (`--check` → exit 0), so this is wording, not a wrong freeze. | Remove the duplicate key; make the published D4 text describe what is implemented. |
| **R2-m5** | MINOR | `InformationGuidedAcquisition.java:717-731`; corpus `structure.json` | **`derivesTo` is not an outcome leak into the gain, but it IS a truth-correlated input to the pool, and nothing says so.** It reads the workspace's recorded derivations and asks whether a derivation's **conclusion** is an account's claim and the candidate is a **premise**. It reads **no** derivation status, so it cannot read "this rule was validated"; and it does not touch supports/refutes, so it cannot enter the gain. But the corpus's structure makes the **true** contested sentence the **conclusion** of the rule, so the derivation graph is truth-correlated — and `derivesTo` is what puts the plating sentence into the pool at all. Answering the lead's question directly: **no**, it does not give the criterion a way to see the outcome; but it does give it a truth-correlated *pool*, and the class javadoc and the report should say so plainly rather than claim the pool is outcome-neutral. | Add one sentence to the javadoc and to the report: the pool is derived from the workspace's claims **and** its recorded derivations, and the derivation graph is authored from the corpus's own logical structure, which makes it truth-correlated; the criterion's *gain* reads no outcome. |
| **R2-m6** | MINOR | `InformationGuidedAcquisition.java:598-629` | **Which uncertainty is reduced is chosen by enumeration order, not by the criterion.** `relevantConflict` returns the **first** conflict (in the detector's order) whose candidate pool carries the request's requirement. The detector's order is deterministic but arbitrary. Answering the lead's question directly: **yes**, "the conflict the request's requirement BEARS ON" is the right reading — the request names a missing prerequisite, not a side of the contest, and the old reading made the criterion degenerate — but the *choice among* several bearing conflicts is not made by the criterion and is not disclosed. | Say so in the javadoc and the report: one uncertainty is selected per request, by the detector's order; the criterion then chooses the evidence within it. |
| **R2-m7** | MINOR | `InformationGuidedAcquisitionServedTest.java:114`, `:523-526`; `InformationGuidedAcquisitionArmsTest.java:133`, `:212-213`; `scripts/information-guided-retain.py:505` | **Both test classes write the SAME rows path** (`build/information-guided/CRJ-01-IGA-ROWS.json`) and the retention step copies whichever file is there. The retained artefact is therefore **order-dependent**, and nothing asserts which class produced it. (The retained rows are the arms' 35 rows, so the arms class ran last in the retention run — but that is luck, not a guarantee.) | Give the two classes distinct output paths, and have the retention step assert the shape it expects (35 rows with an `arm` field). |
| **R2-m8** | MINOR | report `:80`; rows (IGA-REVISION-7 = NO_OUTCOME for every arm) | **The report cites `IGA-REVISION-7` as the equal-value control, but nothing was measured on it** — it is one of the two NOT-EXERCISED cases (no outcome under any arm). The equal-value control is exercised only by the hand-built unit test, which still asserts neither *which* tie-break key was used nor that a genuinely separating set reports `discriminating == true`. | Cite the unit test as the evidence and say the two not-exercised cases produced no acquisition; assert the tie-break key in the unit test. |
| **R2-m9** | MINOR | `scripts/information-guided-retain.py:20`, `:68-69`; report `:155-159` | **The calibration pools five arms into one Brier score over 25 offers**, while the preregistration's unit is the **CASE** (§6). The 25 offers are 5 repetitions of 5 distinct cases, so the reliability bin `[0.9,1.0)` with n=13 is declared **INFORMATIVE** (≥5) on a case-level denominator of at most 5. The report publishes "25 offers" and "13 offers — INFORMATIVE" without the case-level count. | Publish the case-level denominator beside the offer count, and mark the bins whose case-level count is below five as UNINFORMATIVE. |
| **R2-n1** | NIT | `InformationGuidedAcquisition.java:98` | The class javadoc still says "The **three** orderings therefore live here, once"; the enum now has **five** policies. | Say five. |
| **R2-n2** | NIT | `ArtifactReportResource.java:842` | The served path still reads the wall clock (`java.time.Instant.now()`) against `AcquisitionEpisode`'s "supplied, never read from a clock" javadoc (REVIEW-1 m-8, unfixed). It is a record timestamp only, so it is not a decision-path violation. | Inject the instant from the route's existing seam, or note the exception. |
| **R2-n3** | NIT | `docs-v2/engineering/evidence/crj01-iga/WORLD-MODEL-REVISION-GAP.md`; `scripts/information-guided-retain.py:476` | A **separate wave's** trace (WORLD-MODEL-REVISION) is pinned in this wave's evidence manifest, under a file name that gives no hint of its scope. It says of itself "TRACE ONLY — nothing was implemented", which is honest, but its presence in the IGA manifest is unexplained. | Either drop it from the IGA manifest or rename it so the scope is visible. |

---

## The MATERIAL findings: minimal correction and executable check

### R2-M1 — the workspace-dependent tie-break confounds every arm

**Minimal correction.** Two candidate fixes; the first is the right one.

1. **Make the tie-break key workspace-independent.** `InformationGuidedAcquisition.select` orders
   the tied candidates by `candidateId()` (`:420-424`), and `Candidate.candidateId` is
   `"candidate-" + claim.id()` (`:688`). Introduce a **canonical, content-derived key** on the
   `Candidate` — the proposition, or the claim's content hash — and break ties on that. The
   change is inside `InformationGuidedAcquisition` only; no store, no schema, no new table.
2. (Alternative, weaker) Keep the id tie-break but give every arm the **same workspace id** —
   impossible, because the arms must not share a workspace.

**Executable check that would prove it.**
```java
// in InformationGuidedAcquisitionArmsTest, after the arms run:
for (Instance instance : instances) {
    Row a = rowFor(rows, instance, "A");
    Row e = rowFor(rows, instance, "E");
    assertThat(e.proposition())
        .as("arm E selects EXACTLY as arm A does — it differs only in the revision")
        .isEqualTo(a.proposition());
}
```
plus a unit check that the tie-break key does not contain the workspace id:
```java
assertThat(new Candidate("candidate-x", ..., "The cells of the installation cannot be charged …", ...))
        .isNotNull();   // and: the ordering key equals the proposition, not the id
```
and a **mutation** check: change the tie-break to order by `candidateId()` and the assertion
above must go **RED**; change it to order by the content key and it must go **GREEN**. A check
that cannot go red proves nothing — the same standard the wave applied to its own equivariance
check, and it should apply it here.

### R2-M2 — arms B and D are one arm

**Minimal correction.** Draw the permutation **per instance**:
```java
List<String> permutation = new ArrayList<>(stream);
Collections.shuffle(permutation, new Random(SEED + instanceIndex));
```
(the seed stays declared and reproducible), and publish in the analysis an explicit
`distinctChoices` per arm plus a `bEqualsD` boolean, so the degeneracy is visible.

**Executable check that would prove it.**
```python
# in scripts/information-guided-retain.py --check / the analysis
b = {r["proposition"] for r in rows if r["arm"] == "B"}
d = {r["proposition"] for r in rows if r["arm"] == "D"}
assert b != d, "the passive and the seeded arms chose the same evidence"
```
If the instrument cannot make them differ, the analysis must say **"the seeded arm was not
distinguishable from the passive arm on this material"** and the primary comparison must be
reported as a duplicate of S1, not as an independent primary result.

### R2-M3 — the central finding must be restated

**Minimal correction.** Rewrite report §5.1 and §8 item 1 to what the rows show, and publish the
evidence. Add to each row the chosen candidate's runtime `expectedInformationGain` and its
`supportsAccountIds`/`refutesAccountIds` (the `AcquisitionEpisode.Outcome` already has the
rationale, the gain and the account ids; the `Execution` record carries the prediction and the
account ids).

The corrected statement is roughly:

> The criterion's candidate–account relation is derived from **vocabulary**, so the sentence that
> settles the contest *by mechanism* (the lithium-plating claim) bears on **both** accounts and
> carries **zero** bits of gain, while the two literal sides of the contradiction carry the
> **maximum** gain (1 bit) each. The criterion therefore selects one of the two sides, and
> because the two are tied, the tie-break decides — and the tie-break was an identifier that
> depends on the workspace name. The next wave must (i) make the relation mechanism-aware, so
> the settling evidence can carry gain, and (ii) make the tie-break key content-derived.

**Executable check that would prove it.**
```python
rows = json.load(open("docs-v2/engineering/evidence/crj01-iga/CRJ-01-IGA-ROWS.json"))["rows"]
plating = [r for r in rows if r["proposition"].startswith("Lithium plating")]
assert plating, "no row chose the plating sentence"
for r in plating:
    assert r["predictedProbability"] == 1.0, r
# 1.0 == the whole prior mass == the candidate supports BOTH accounts == gain 0
```
and the report must not describe that candidate as "supports one and refutes the other".

### R2-M4 — score the claim, not the set

**Minimal correction.** In `authoredCandidate` (`:419-447`), either require the authored
candidate to be **single-sentence** (the ones that are not are not the same candidate as the
runtime's), or keep the mapping but score the success and the cost from the **runtime's**
supports/refutes rather than the author's, and publish both in the row.

**Executable check that would prove it.**
```python
for r in rows:
    if r["supportsTrueAccount"]:
        # the candidate must SEPARATE, not merely touch the true account
        assert len(r["supportsAccountIds"]) == 1 and len(r["refutesAccountIds"]) == 1, r
```

### R2-M5 — test the model effect the report claims

**Minimal correction.** Extend `theFourRefusalsStopTheFulfilment` to run each refusal through
`AcquisitionEpisode.run` and assert (i) the returned disposition, (ii) the durable case's
disposition, and (iii) that the workspace's claim set is byte-identical before and after.

**Executable check that would prove it.**
```java
KnowledgeSnapshot before = fixture.snapshot();
AcquisitionEpisode.Outcome outcome = AcquisitionEpisode.run(bench, fixture.store,
        fixture.snapshot(), request, "episode-refused", RECORDED_AT,
        InformationGuidedAcquisition.Policy.SYSTEM_SELECTED);
assertThat(outcome.disposition()).isEqualTo(EvidenceAcquisition.REFUSED_CONFLICTING);
assertThat(outcome.caseDisposition()).isEqualTo(ObservationDisposition.UNRESOLVED.name());
assertThat(fixture.snapshot().claims()).hasSameSizeAs(before.claims());
```
and the report's §3 row 2 must cite **that** test, not the direct calls.

### R2-M6 — do not publish an unknown cost as zero

**Minimal correction.** In `costs()` (`:300-333`), compute `acquisitionMedian`,
`verificationMedian` and `totalPerCaseMedian` over the rows with `costKnown == true` only, and
keep publishing `unknownCostCases` beside them. Drop the `accuracy` ratio from `untouched()`
(`:388-402`) or rename it, since its numerator and denominator are the same field.

**Executable check that would prove it.**
```python
costs = analysis["costs"]
for arm, block in costs.items():
    known = [r["totalCost"] for r in rows if r["arm"] == arm and r["costKnown"]]
    assert block["totalPerCaseMedian"] == median(known), (arm, block)
```

---

## Checked and found SOUND

1. **The served route evaluates the offer, and the answer reaches the response.**
   `ArtifactReportResource.run → acquireEvidence:721 → AcquisitionEpisode.run → EvidenceAcquisition.offer(request, request.channel(), offered, view)` (`AcquisitionEpisode.java:294`); the note travels `methodNotes → limitations` and the episode's `Outcome` is now returned to the caller (`ArtifactReportResource.java:746-747`). The immutable-`List.of()` defect of REVIEW-1 M-1 is **gone**: the `journey` overloads pass their own `new ArrayList<>()` collectors and `run` carries `candidateOrder` and `acquisitionNotes` as distinct parameters. **Sound.**
2. **The gate is green.** `InformationGuidedAcquisitionServedTest` 7 tests / 0 failures;
   `InformationGuidedAcquisitionArmsTest` 1 test / 0 failures; the retained XMLs under
   `…/crj01-iga/junit/` say the same (timestamps 17:24:59Z and 17:25:19Z). **Sound.**
3. **The four durable records are written in the order proposal < authorization < execution <
   revision and the order survives a restart.** Each takes its own `store.nextSequence(ActiveDiscovery.SEQUENCE)` before its write (`AcquisitionEpisode.java:237, 282, 302, 336`); the counter is committed in its own transaction and lives in `cognitive_sequence` (`CognitiveStore.java:923-970`). The gate asserts the four inequalities and re-reads them from a reopened store. **Sound.**
4. **The prediction is committed before the outcome.** The `Proposal` is written at
   `AcquisitionEpisode.java:238-246` carrying the prediction in both prediction slots; the offer
   is evaluated at `:294`; the discrepancy is computed at `:296-300` and stored on the
   `Execution`. **Sound in the code** — though the gate still does not assert it (R2-m2).
5. **A conflicting acquisition is held and never becomes ACCEPTED or ELIGIBLE.**
   `dispositionOf` returns `ELIGIBLE` only for `FULFILLED` and `UNRESOLVED` otherwise
   (`AcquisitionEpisode.java:460-464`); `ObservationDisposition.canBeInitialDisposition` accepts
   exactly those two; `KnowledgeWorkbench.recordObservation` passes the disposition through in
   one transaction. **Sound.**
6. **The outcome-blindness check now has power.** The relabelling (equivariance) check is
   non-vacuous: the deliberately leaky selector is a **production-shaped** function over the
   same `Account`/`Candidate` records that reads the account identifier, and the same check is
   applied to it and asserted to **move**. The old stub is gone. The blind spot is the prior
   (R2-m3). **Sound within its stated scope.**
7. **The blast radius is now measured, disclosed and honest.**
   `ClaimExtractor.java:60-72` carries the corrected figures (7 corpus roots, 1783 sentences,
   1302 with a subject, **145** subjects changed, 67 claims gained, 2 lost, net **+65**) and
   says in the class's own words that the earlier "two sentences / 0 changes" claim **was
   wrong** and that the independent review showed it. The report §5.2 reproduces the figures,
   states that **145 claims change their scope and their concept**, and warns that "any retained
   artefact that pins a claim count or a concept identifier over these corpora is now stale".
   This is exactly the correction REVIEW-1 asked for. **Sound.**
8. **The four DEV partitions are disjoint and frozen by hash.**
   `python3 scripts/iga-partitions.py --check` → exit 0; every corpus digest, every author file's
   digest, the freeze's own digest and the D1–D5 verdict re-derive from the bytes on disk; case
   ids are unique across partitions (6/7/5/6). **Sound** (the D1/D4 wording defects are R2-m4).
9. **No sealed split, no sealed gold read.** The freeze's status line says the SEALED split is
   NOT EXECUTED; the instrument reads the four DEV partitions; the **EVALUATION** partition is
   read only to **score** the untouched accuracy after the implementation was written, which is
   what P4 permits ("it is scored, never developed against"). **Sound.**
10. **The exact McNemar is exact and the direction is right.** `mcnemar_exact`
    (`scripts/information-guided-retain.py:92-139`) sums the integer binomial tail with
    `fractions.Fraction`; with 0 wins / 2 losses it gives `p = 1/2`; with 0 discordant pairs it
    returns `UNDEFINED` and **not** `p = 1.0`. The `POSITIVE`/`NEGATIVE` direction is correct:
    `POSITIVE` means the wave's hypothesis (A beats the alternative) was **refuted**. The
    **Holm** step-down (`:142-157`) is applied across the comparisons that have a p-value, and
    the adjusted value is published beside the raw one. **Sound.**
11. **A comparison in which one arm could not run the case is not counted as a win for the arm
    that could** (`compare`, `:236-241`): the case is dropped and counted `notExercised`. The
    denominators are honest — A vs D is 0/2 with 3 ties and **2 not exercised**, and the report
    prints all four numbers. **Sound.**
12. **The equal-value control is reported as a tie-break, not a separation.**
    `select` sets `discriminating = bestCount == 1 && best > 0.0` and names the tie-break key;
    the served note says "the choice was a documented tie-break and not a separating one". The
    unit test exercises it (R2-m8 covers the citation). **Sound.**
13. **The learning-episode bypass is measured and disclosed without claiming universal
    enforcement.** `MicroWorldEpisodeRunner` declares no `CognitiveStore` field and the gate
    shows the world was probed anyway. **Sound.**
14. **No runtime randomness.** `InformationGuidedAcquisition` contains no random source; the
    seeded arm's permutation is drawn by the instrument with the declared seed `20261130` and
    handed over as an ordered list of candidate identifiers. **Sound.**
15. **The retention step re-derives every published figure.**
    `python3 scripts/information-guided-retain.py --check` → exit 0: the analysis is recomputed
    from the retained rows and compared byte-wise with the retained analysis, and every pinned
    digest matches. This is the machinery REVIEW-1 m-6 asked for and it works. **Sound.**
16. **The preregistration's amendment table is honest.** Six amendments, each with a reason and
    an effect, including one that says the instrument "was reporting an undeclared candidate's
    cost as 0, **which flattered the information-guided arm**" — the wave disclosing its own
    flattering measurement against its own interest. **Sound.**
17. **No parallel kernel, no parallel store, no git write, no tracked path written by the tests.**
    The rows go to `build/`; the partition and evaluation files are only read.

---

## The lead's questions, answered plainly

**"Is 'the conflict the request's requirement BEARS ON' the right reading?"** — **Yes.** The
request names a *missing prerequisite*, which is normally not one of the two sides of the
contest; the old reading recognised only a request whose requirement was already a side, so on
the served path the criterion had **no accounts at all**, every candidate carried gain 0 and the
forecast was a constant 0.0. That was a real production defect and the fix is right. The
residual is that *which* conflict is chosen among several that bear the requirement is made by
the detector's order, not by the criterion (R2-m6).

**"Does `derivesTo` introduce a way for the criterion to see something it must not?"** — **No,
not the outcome.** It reads the workspace's recorded derivations and asks only whether a
derivation's *conclusion* is an account's claim and the candidate is a *premise*. It reads no
derivation **status**, so it cannot read "this rule was validated"; and it does not touch
supports/refutes, so it cannot enter the gain. But it **is** a truth-correlated input to the
*candidate pool* — the corpus's structure makes the true contested sentence the conclusion of
the rule — and that is not stated anywhere (R2-m5).

**"Are the arms really matched?"** — **No.** Every arm gets its own workspace (good — the
isolation is real), but the workspace id enters the **claim id**, the claim id enters the
**candidate id**, and the candidate id is the criterion's **tie-break key**. The arms are
therefore matched on the initial state, the authority and the budget, and **not** on the
selection (R2-M1). The candidate pool is not asserted at all and the budget is a constant
(R2-m1).

**"Does `untouchedAccuracy()` measure the untouched partition honestly?"** — **It measures it,
but it cannot fail.** `correct` and `answered` are incremented **together**
(`InformationGuidedAcquisitionArmsTest.java:544-550`), so the "accuracy" ratio is 1.0 by
construction; what is really measured is "how many untouched questions were answered with
sufficient evidence", which came out 4 of 6 for every arm — **the acquisition changed nothing**.
The report §4.6 publishes the counts and does not publish the ratio; the analysis JSON does
(R2-M6).

**"Is `success_of` (fulfilled AND bears on the true account) the right criterion?"** — **It is
permissive and it is scored with the wrong relation.** A candidate that supports **both**
accounts counts as "bearing on the true account" — the opposite of separating — and the
"bears on" relation is the **author's**, applied to a multi-sentence authored set, while the
runtime chose using **its own** relation for a single claim (R2-M4). A criterion that
distinguishes "separates" from "touches" would be the right one.

**"Is any of the analysis computed in a way that flatters the result?"** — **Two things, and
neither flatters arm A's *score*.** (a) The published cost medians count an **unknown** cost as
**zero**, which makes arm A look free (R2-M6); the *boundary* itself is computed correctly and
its one-case denominator is disclosed. (b) The calibration pools five arms into one Brier score
over 25 offers while the unit of the study is the **case**, which inflates the apparent bin
sample (R2-m9). Nothing in the McNemar, the Holm step-down, the coverage gate or the
not-exercised handling flatters anything; those are computed correctly and the verdicts are
conservative.

**"Are any of the four verdicts wrong, or too generous?"** — **The four verdicts are arithmetically
correct and, taken at face value, generous in one direction: they UNDERSTATE how weak the
comparison is.**
- *A vs D INCONCLUSIVE (2 discordant pairs)* — correct arithmetic, but the second arm is a
  duplicate of B (R2-M2), so this is one comparison reported twice.
- *A vs B INCONCLUSIVE (2)* — correct, and the same two pairs.
- *A vs C UNDEFINED (0)* — correct; the two arms tie on the success criterion on all 5 exercised
  cases. (They do **not** choose the same candidates — A and C differ on 3 of 5 — so the tie is
  in the outcome, not in the choice.)
- *A vs E UNDEFINED (0)* — correct as a count, but it is UNDEFINED for the wrong reason: A and E
  did **not** select the same evidence (R2-M1), so the comparison was never a revision-only one.
- *coverage EXERCISED 5/7 = 71.4 % for every arm* — arithmetically correct, but the gate is
  computed from the constant `acquisitions` column and is therefore the **same** number for every
  arm by construction (R2-m1).
- *cost boundary WITHIN, on one comparable case* — arithmetically correct (A 2, B 4, limit 12),
  and the one-case denominator is **disclosed** in the report and in the analysis. This is
  honest.
- *Brier 12/25 = 0.48, reliability 4/13 at forecast 1.0* — arithmetically correct and
  correctly reported as **badly calibrated**; only the denominators need the case-level count
  (R2-m9).
- *untouched accuracy 28/28 for every arm* — arithmetically correct; the ratio is vacuous by
  construction but the report publishes only the counts.
- **The one verdict that is TOO GENEROUS is not a number but a claim:** the report presents A vs D
  as the primary comparison and B vs D as independent evidence. They are the same comparison.

**"Does the report claim more than the evidence supports?"** — **Yes, in three places, and one
of them is the report's central finding.** (i) §4.2/§5.1 on arm E — false (R2-M1);
(ii) §5.1's characterisation of the lithium-plating sentence as the discriminating candidate —
false for the runtime's derivation (R2-M3); (iii) the presentation of A vs D as an independent
primary comparison — false (R2-M2). Everything else in the report is either correct or
conservative: the INCONCLUSIVE/UNDEFINED verdicts, the negative-leaning framing, the
"NOT ESTABLISHED ≠ evidence of equivalence" discipline, the disclosed cost denominator, the
disclosed bad calibration, the disclosed blast radius, the disclosed learning-episode bypass, the
"no product default changed" statement, and the "the sealed evaluation is NOT EXECUTED"
statement are all sound and all in the wave's own disfavour.

---

## Commands run, and their outcomes

| command | outcome |
|---|---|
| `env -u GIT_CONFIG_COUNT git -C <repo> status --short` | 26 modified tracked files (22 of them pre-existing CRJ-01 evidence JSON churn, not this wave), 17 untracked — including the two new production classes, the two test classes, `scripts/iga-partitions.py`, `scripts/information-guided-retain.py`, the report and the evidence directory. **I modified no tracked file.** |
| `python3 scripts/iga-partitions.py --check` | **exit 0** — "the freeze re-derives; every digest matches; the disjointness verdict matches"; cases 6/7/5/6 |
| `python3 scripts/information-guided-retain.py --check` | **exit 0** — "the analysis re-derives from the retained rows; every pinned digest matches"; A vs D INCONCLUSIVE, A vs B INCONCLUSIVE, A vs C UNDEFINED, A vs E UNDEFINED |
| `./gradlew :matrix-core:test --rerun-tasks --tests "…InformationGuidedAcquisitionServedTest" --tests "…InformationGuidedAcquisitionArmsTest"` | **BUILD SUCCESSFUL** — served 7/0, arms 1/0 |
| `python3` over the retained rows (35 rows, 5 arms × 7 instances) | A vs E chose **different** propositions on **4 of the 5** exercised instances; B and D chose the **same** proposition on **7 of 7**; `predictedProbability` = 1.0 for all **4** rows that chose the plating sentence; `supportsTrueAccount` = true **12**/25 exercised rows, false **13**/25; every one of the 35 rows carries `untouchedCorrect`/`untouchedAnswered` = 4/4 |
| `python3` replication of `java.util.Random` + `Collections.shuffle` with seed 20261130 over the authored candidate orders | the same seed yields the same permutation for every instance's list shape — one fixed order, not seven independent ones (R2-m2) |
| `grep` of `AcquisitionEpisode.Outcome` / `ActiveDiscovery.Execution` | the forecast is the prior mass of the accounts the candidate **supports** — a forecast of 1.0 means the candidate supports **every** account, hence a **one-point** outcome distribution and **gain 0** (R2-M3) |
| `grep` of the authored partitions | several authored candidates carry **two** sentences (`CAND-3A`, `CAND-7C`, …) while the runtime's candidate is one claim (R2-M4) |
| `grep` of `DocumentImporter.claimId` | `"clm-" + Ids.digest(workspaceId + "\|" + contentHash + "\|" + proposition)` — the workspace id is inside the claim id, hence inside the candidate id, hence inside the tie-break key (R2-M1) |
| reading `CRJ-01-INFORMATION-GUIDED-ACQUISITION.md` (325 lines) | present as of 05:22; §4.2, §5.1, §4.4–4.6, §6 and §8 checked against the rows; the report exists (the lead asked me to say so if absent) |
| reading `CRJ-01-INFORMATION-GUIDED-ACQUISITION-PREREGISTRATION.md` §13 | six amendments, each with a reason and an effect, one of them disclosing a measurement that flattered the wave's own arm |

## Limitations of this review

* The wave moved during this review too (the served test was edited at 05:24 and the retention
  script at 05:21). The hashes above pin what was read; a later tree needs a spot re-check of
  the cited lines.
* I did **not** re-run the prior waves' gates, so the downstream effect of the blast radius
  (145 subjects, +65 claims) on the frozen CRJ-01 answer/reach/adaptive/h2 evidence is taken
  from the wave's own disclosure, not re-measured end to end. The wave's §5.2 says those
  artefacts "are now stale" — that statement is correct and should be propagated to the
  registers.
* I did not attempt to reproduce the wave's blast-radius figure with my own probe in this round;
  I checked that the numbers in the javadoc, the report and the amendment table **agree with
  each other** (1783 / 1302 / 145 / 67 / 2 / +65) and that the disclosure names the mechanism
  (the subject is the scope and the concept id). The figure itself is the wave's own
  measurement; it is now disclosed rather than hidden, which is the correction REVIEW-1 asked
  for.
* No sealed material was read; no tracked file was edited; no git write was performed. The only
  write was this report; the round-1 scratch under `matrix-core/build/tmpprobe/` was removed by
  the Gradle build that ran during this review, and nothing of mine remains on disk.
