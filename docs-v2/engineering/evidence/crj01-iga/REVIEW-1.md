# CRJ-01 / INFORMATION-GUIDED ACQUISITION (ACTIVE-DISCOVERY II) — REVIEW 1

**Reviewer:** independent adversarial reviewer (read-only; implemented nothing, fixed nothing)
**Date:** 2026-11-30
**Subject:** the wave's diff, its preregistration, its gate and its retained evidence

---

## VERDICT: **REJECT**

The wave as it stands cannot be accepted, for two independent reasons.

1. **The served path is RED.** At the pinned snapshot the gate fails 2 of 7, and the failure is
   an `UnsupportedOperationException` thrown inside the served route
   (`ArtifactReportResource.acquireEvidence:835`) on **every** journey that produces an
   acquisition request — i.e. on exactly the path this wave exists to enable. The wave's
   headline claim ("the offer really runs on the served route and its answer really reaches
   the response") is false at this snapshot.
2. **Two of the wave's stated facts are contradicted by measurement.**
   The outcome-blindness counterfactual in the gate is **vacuous** (the "swapped world" is a
   literal copy of the original), and the blast-radius claim in `ClaimExtractor` ("430 sentences
   … TWO sentences") and in the wave's own checkpoint ("**0 changes**") is **false**: my own
   recomputation finds **90** sentences whose subject changed and **14** sentences that GAIN a
   claim in the shipped corpora.

The preregistration declares the wave unfinished ("the implementation is NOT finished, the
measurement is NOT run, and no number of this wave exists"), so an unfinished wave is expected.
But an unfinished wave may not state measured numbers that are wrong, and may not ship a gate
whose assertions are weaker than its display names claim. Those are the findings below.

### Pinned snapshot

The diff was **not stable during this review**. The following hashes are the tree this report
describes; the wave moved at least five times while it was being read.

| file | md5 | last modified |
|---|---|---|
| `matrix-core/src/test/java/io/matrix/knowledge/InformationGuidedAcquisitionServedTest.java` | `485effcd90caea6d56e637fe3a766ab2` | 05:04:05 |
| `matrix-core/src/main/java/io/matrix/knowledge/InformationGuidedAcquisition.java` | `68096068d7591cb101b928e16ece26cf` | 05:04:40 |
| `matrix-core/src/main/java/io/matrix/knowledge/AcquisitionEpisode.java` | `48c3ccbbadb8ba442fd686df7a44214e` | 05:04:47 |
| `matrix-core/src/main/java/io/matrix/knowledge/ArtifactReportResource.java` | `513c56de338af3349b96d7384690ecbc` | ~05:05 |

---

## Findings

| id | severity | file:line | what is wrong | what must change |
|---|---|---|---|---|
| **M-1** | MATERIAL | `ArtifactReportResource.java:835` (via `:339`, `:352-372`, `:514`) | **The served route throws.** The 6-arg `run(..., Policy, List<String> acquisitionNotes)` overload receives the caller's `candidateOrder` **as** its `acquisitionNotes`, and the 7-arg overload then hands `List.of()` to `acquireEvidence` as the notes collector. `List.of()` is immutable → `notes.add(...)` throws `UnsupportedOperationException`. The HTTP route `report()` reaches the same overload. **Repaired by the implementer at ~05:11 — see the Addendum.** | Give the overloads distinct signatures (or a small holder record) and pass `new ArrayList<>()` as the notes collector on **every** path; never `List.of()` where a collector is written to. |
| **M-2** | MATERIAL | test `InformationGuidedAcquisitionServedTest.java:332-340`, `:342`, `:1124-1129` | **The outcome-blindness counterfactual is vacuous.** `swapped` is a byte-identical copy of `accounts` (same ids, priors, propositions, claim ids). "The world flips" does not happen; `select()` is a pure function of its inputs, so `afterSwap == choice` holds for *any* implementation, including a fully outcome-leaking one. The "negative control" `leakySelection` is a test-local stub; no production code is compared with it, so **nothing is detected**. The display name "a deliberately outcome-leaking selector IS detected" is false. The production derivation (`conflictsOf` / `candidatesOf` / `accountOf`) is never exercised for outcome-blindness at all. | Swap the hidden outcome in the **authored** instance (`PARTITION-REVISION.json` → `accounts[].accountId` / `outcome`, currently `ACC-1`/`ACC-2`), re-run the **production** derivation, and assert the production selection does not move while a real leaky selector over the same records **does**. |
| **M-3** | MATERIAL | `ClaimExtractor.java:337-341`; `.opencode/matrix-dsh-checkpoint.md:66`; effect at `DocumentImporter.java:262-270` | **The blast radius is misreported.** The comment claims "430 sentences with a subject … TWO sentences"; the checkpoint claims "**0 changes** over the 430 sentences with a subject in the seed corpus, the research pool, the CRJ-01 fixtures and the new `ess` corpus". My read-only recomputation over the same corpora: **1765** sentences, **1289** with a subject, **90** whose subject changed — **26** seed corpus, **56** research pool, **6** CRJ-01 fixtures, **2** `ess`; **14** sentences GAIN a claim (they had no subject before), **0** lost; **76** change concept id **and** scope. Because `DocumentImporter` derives the concept id and the claim's scope from `proposal.subject()`, and `ClaimConflictDetector` compares accounts by scope (`ClaimConflictDetector.java:519-525`), the change alters the claim set, the concept set and the scope of the shipped corpora — exactly what the wave says it does not do. The CRJ-01 answer/reach/adaptive/h2 fixtures, whose retained evidence is hash-frozen, are no longer reproducible from the current tree. | Replace the number with the measured one and retain the measurement as a re-runnable artefact with its command, or narrow the change to the corpus under measurement. A number this wave did not measure is forbidden by the preregistration (§9.2.9). |
| **M-4** | MATERIAL | `AcquisitionEpisode.java:53`; `ArtifactReportResource.java:~800`; code at `AcquisitionEpisode.java:460-464` | **Two javadocs contradict the code.** Both say the other refusals record the evidence as **rejected**; `dispositionOf` returns **UNRESOLVED** for every non-fulfilled offer, and `AcquisitionEpisode.java:407-412` says so in the helper's own javadoc. A reader of the class javadoc would expect a `REJECTED` case and would read the durable record wrongly. | Change both sentences to "held as an unresolved observation". |
| **M-5** | MATERIAL | `matrix-core/build/information-guided/CRJ-01-IGA-ROWS.json`; produced by test `:646-699` | **The wave's own measurement is degenerate and mislabelled.** All **21** rows carry `predictedProbability: 0.0` and `predictedDisposition: "NOT_FULFILLED"`, while the offer answered FULFILLED on all 21 → the prediction is wrong on **100 %** of acquisitions and the forecast is a **constant**, carrying no information. The forecast is derived only from `candidate.supportsAccountIds()` (`InformationGuidedAcquisition.java:476`), which the production candidate construction leaves empty for a requirement candidate (`AcquisitionEpisode.requirementCandidates`) and whenever the request has no relevant conflict. The row's `disposition` column holds `String.valueOf(execution.observedLamp())` (test `:666`) — a **boolean** `"true"`, not one of the five dispositions; the offer's disposition appears nowhere in the rows. `observations` (test `:695`) is `revisions.size()`, the **cumulative** count of revisions in the workspace (1,2,3,…,15), not "the observations to establishment" its javadoc claims. | Record the offer's disposition **name** in the row; make the forecast non-degenerate or declare the calibration measure UNINFORMATIVE with the count in the bin; make `observations` per-instance. |
| **M-6** | MATERIAL | the diff itself; `matrix-core/build/test-results/test/TEST-io.matrix.knowledge.InformationGuidedAcquisitionServedTest.xml` | **The wave is not at a reviewable state and its retained evidence belongs to no pinned source.** The gate file changed at 05:01:02, ~05:03 and 05:04:05; `InformationGuidedAcquisition.java` at 05:04:40; `AcquisitionEpisode.java` at 05:04:47; `ArtifactReportResource.java` at ~05:05 — all during this review. The retained XML at 04:58:06 reported 0 failures and the one at 05:06:48 reports **2**; neither corresponds to the tree as pinned above. | Present a pinned commit/tree hash and retain the XML produced **by that tree**; the wave's own §12 command must be the one that produced the retained evidence. |
| **m-1** | MINOR | test `:400-409`, `:687-688` | **The "matched conditions" assertions are vacuous.** `authorities` is built from `row.channel()+"/"+row.capability()`, and **both are hard-coded constants** in `measure()` → the set always has exactly one element and the assertion can never fail. `budgets` is built from the **authored** candidate's costs, not from the runtime's budget, and is `0` for every row whose proposition matches no authored candidate → the assertion can pass with all-zero budgets. Neither the candidate pool nor the initial state (two of the four conditions of preregistration §7 / falsifier F11) is checked at all. | Read the channel, capability and costs from the runtime's `ActiveDiscovery.Execution`/`Proposal` records, and assert that the candidate pool (the candidate ids) is identical across the arms of an instance. |
| **m-2** | MINOR | test `:211-278` (display name at `:212-213`) | **The "four refusals" test does not test what its display name claims.** The display name says "each one leaves the workspace's own model in the disposition the refusal names"; the test calls `EvidenceAcquisition.offer` **directly** and asserts only the returned disposition string — no workspace, no observation, no case is inspected. Separately, REFUSED_UNAUTHORIZED-by-channel is **unreachable on the served path**: `AcquisitionEpisode` calls `offer(request, request.channel(), …)`, so the channel is by construction inside `request.allowedActions()` (`EvidenceAcquisition.java:99`); the served path can only reach REFUSED_UNAUTHORIZED through the "carries none of the requirements" branch (`:243-248`). | Run each refusal through `AcquisitionEpisode.run` and assert the durable case's disposition and that the workspace's claim set is unchanged across the offer (falsifier F7's own measure). |
| **m-3** | MINOR | test `:174-177` | **F6 (the prediction is explicit and prior) is not exercised.** Preregistration §4 F6's falsifier is "the predicted disposition is written at a position **not lower** than the execution's, or it is absent". The gate only asserts `executions.get(0).predictedLamp()).isNotBlank()`. The proposal's copy of the prediction is never compared with the execution's, and the **discrepancy is never asserted anywhere in the wave**. A regression that computed the prediction *after* the offer would still pass. | Assert `proposals.get(0).probedPredictionValue().equals(executions.get(0).predictedLamp())` and `proposals.get(0).sequence() < executions.get(0).sequence()`, and assert a non-blank discrepancy on the acquisition whose prediction and outcome disagree. |
| **m-4** | MINOR | `ArtifactReportResource.java:514` (episode before the write), `:980-1000` (`replayedResponse`) | **A replay re-runs the episode and drops its answer.** The episode runs before the write, so a repeated delivery under the same idempotency key re-runs it; the proposal id is `"prp-"+episodeId+"-"+requestId` and the episode id is derived from the action identity, so the second run re-uses the id with a different `sequence` and `recordedAt` → `CognitiveStore.recordProbeProposal` throws `CognitiveConflictException` (`CognitiveStore.java:2622-2632`) **after** `nextSequence` has consumed a number. And `replayedResponse` builds `limitations` from the previous response only and never adds `methodNotes`, so on a replay the offer's answer does not reach the response. Preregistration §8: "a repeated delivery under the same idempotency key returns the first outcome and does **no** work". | Short-circuit the acquisition when the journey is a replay (or make the episode's records content-idempotent), and carry the acquisition note into the replayed response. |
| **m-5** | MINOR | `scripts/iga-partitions.py:263-264`, `:193-202`; `CRJ-01-IGA-PARTITIONS.json:52` | **The freeze script has a dead duplicate key and D4's text does not match its implementation.** `:263-264` defines `"D1"` twice; the first description is dead. The published D4 text is "no gold **sentence** of the corpus is the **target** of two partitions", but the implementation checks the shared **gold sets** (`propositions(case)`), and the script's own docstring (`:132`) says "gold sets" — D3 already covers targets. The freeze itself re-derives correctly; this is a wording/consistency defect in a published rule. | Remove the duplicate key; make the published D4 text describe what is implemented. |
| **m-6** | MINOR | `scripts/iga-partitions.py:204-216`; preregistration §3 D5 | **D5 is checked by a proxy that is not the rule that was fixed.** D5 reads "the evaluation partition's cases are new task lineages: their `lineage` value occurs in no other partition", but **no authored case carries a `lineage` key** (all four partitions: `lineage` absent on every case). The script derives the lineage from `lineages.json` groups attached to the *gold sentences* — a different and arguably stronger rule, but not the pre-registered one. | State the implemented rule in the freeze and the preregistration, or add the `lineage` field to the cases and check it. |
| **m-7** | MINOR | `ContradictionDetector.java:115-139` vs `ClaimExtractor.java` `MODAL_AUXILIARIES` | **The two halves of the same fix disagree.** `MODAL_AUXILIARIES` holds ten modals; `termsWithoutNegation` folds exactly one (`"can"`). The comment states the rule in general terms ("the modal is therefore folded away on BOTH sides") while the code folds one word, so a "could / could not" pair now **shares** a subject (same concept, same scope) but is still not a contradiction, while a "can / cannot" pair is. The folding itself creates no false contradiction — but the stated rule and the implemented rule differ. | Fold every modal in `MODAL_AUXILIARIES` on both sides, or narrow the comment to `"can"`. |
| **m-8** | MINOR | `ArtifactReportResource.acquireEvidence` (`String now = java.time.Instant.now().toString();`) vs `AcquisitionEpisode.java:134` | **The served path reads the wall clock** while the episode's javadoc says the instant is "supplied, never read from a clock". The value is a record timestamp only (not a decision input), so this is not an `AGENTS.md` decision-path violation — but the served path is not deterministic in its recorded timestamps and the gate's fixed `RECORDED_AT` never exercises the production value. | Inject the instant from the route's existing clock seam, or state that the clock is read for the record only. |
| **n-1** | NIT | `AcquisitionEpisode.java:460-464` | `dispositionOf` lives in a **new** file; it is not a fix to shipped code. Counting it among "the production fixes" overstates the number of shipped behaviours the wave changed — the three that matter are the two in `ClaimExtractor` and the one in `ContradictionDetector`, and their blast radius is M-3. | Re-word the wave's own summary. |
| **n-2** | NIT | preregistration §11 vs `docs-v2/engineering/evidence/crj01-iga/` | **None of the wave's own evidence is retained yet.** The evidence directory holds only `MANIFEST.sha256` and the four author files; there is no retained XML (GREEN or RED), no `CRJ-01-IGA-ROWS.json`, no `scripts/information-guided-retain.py`, no `CRJ-01-INFORMATION-GUIDED-ACQUISITION.md`, and no `MANIFEST.sha256.sha256`. This is *consistent* with the preregistration's own status line ("the implementation is NOT finished") — but the wave's code comments and gate display names already assert results and numbers, which is exactly what §9.2.9 forbids. | Retain the artefacts §11 names before any of the wave's numbers is quoted anywhere. |

---

## The MATERIAL findings: minimal correction and executable check

### M-1 — the served route throws

**Minimal correction.** Remove the ambiguity between the `candidateOrder` and `acquisitionNotes`
parameters. Either give `run`/`journey` a single parameter object, or give the two six-argument
overloads different types (e.g. `List<String> candidateOrder` vs a dedicated
`AcquisitionNotes` collector type). Every path that hands a collector to `acquireEvidence`
must hand a **mutable** one (`new ArrayList<>()`), never `List.of()`.

**Executable check that would prove it.**
```bash
env -u GIT_CONFIG_COUNT GRADLE_USER_HOME=$PWD/.gradle/dsh-home \
  flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --rerun-tasks \
  --tests "io.matrix.knowledge.InformationGuidedAcquisitionServedTest" --console=plain
python3 - <<'PY'
import xml.etree.ElementTree as ET
r = ET.parse('matrix-core/build/test-results/test/TEST-io.matrix.knowledge.InformationGuidedAcquisitionServedTest.xml').getroot()
assert r.get('failures') == '0' and r.get('errors') == '0' and r.get('tests') == '7', r.attrib
print("GATE GREEN:", r.attrib)
PY
```
plus a served-route assertion in the gate itself that the note reaches the body:
`assertThat(body(result.response()).limitations().toString()).contains("the offer answered");`
must be reached on a path that ends in a **201**, and the same journey under the same
idempotency key must return the same body without throwing (see m-4).

### M-2 — the outcome-blindness counterfactual is vacuous

**Minimal correction.** Build the counterfactual from the **authored instrument**, not from a
copy of the input:
* take the case's `outcome` (`"ACC-1"` / `"ACC-2"`) from `PARTITION-REVISION.json`;
* construct the `Account`s and `Candidates` twice — once with the outcome as authored, once
  with the supporting/refuting account ids swapped — and assert the **production**
  `InformationGuidedAcquisition.select` returns the same `candidateId`;
* replace the stub `leakySelection` with a selector written against the **same production
  records** that reads the outcome (e.g. "the candidate that supports the account named by the
  outcome") and assert that **it** moves when the outcome is swapped.

**Executable check that would prove it.** A mutation check: make
`InformationGuidedAcquisition.select` prefer the candidate that supports the account whose id
contains the truth (or give `Account` a `truth` field and have `select` read it). The gate
must go **RED** on that mutation and **GREEN** on the unmodified code. A counterfactual that
cannot go red is not a counterfactual.

### M-3 — the blast radius is misreported

**Minimal correction.** Replace "430 sentences … TWO sentences" in `ClaimExtractor.java:337-341`
with the measured figure, and keep the measurement as a re-runnable artefact (the probe and
its command). If the wave prefers a narrower blast radius, narrow the change: restrict the
modal break to the corpus under measurement, or gate it so the shipped corpora are untouched.

**Executable check that would prove it.** The probe I used (read-only, writes nothing outside
`matrix-core/build/tmpprobe/`) re-derives the figure from the production
`ClaimExtractor.subjectOf` and a faithful re-implementation of the previous one:

```bash
cd /home/alexandr-narbaev/Projects/matrix-worktrees/dsh-writer
CP=matrix-core/build/classes/java/main
javac -nowarn -cp "$CP" -d matrix-core/build/tmpprobe matrix-core/build/tmpprobe/Blast2.java
java -cp "$CP:matrix-core/build/tmpprobe" Blast2 \
  matrix-core/src/main/resources/corpus matrix-core/src/main/resources/research-pool \
  matrix-core/src/test/resources/crj01-answer matrix-core/src/test/resources/crj01-reach \
  matrix-core/src/test/resources/crj01-adaptive matrix-core/src/test/resources/crj01-h2 \
  matrix-core/src/test/resources/crj01-iga
```
Measured on this tree: `sentences total = 1765`, `sentences WITH A SUBJECT = 1289`,
`CLAIM SET GAINED = 14`, `CLAIM SET LOST = 0`, `CONCEPT/SCOPE CHANGED = 76`
(90 subjects changed in all). The wave's retained figure must equal this, or the change must
be narrowed until it does.

### M-4 — the javadocs contradict the code

**Minimal correction.** In `AcquisitionEpisode.java:53` and in the `acquireEvidence` javadoc,
replace "record it as **rejected**" with "held as an **unresolved** observation"; the reason
string stays the discriminator, exactly as `dispositionOf`'s own javadoc already says.

**Executable check that would prove it.**
```bash
grep -n "record it as <b>rejected\|record the evidence as rejected" \
  matrix-core/src/main/java/io/matrix/knowledge/AcquisitionEpisode.java \
  matrix-core/src/main/java/io/matrix/knowledge/ArtifactReportResource.java
# must print nothing
```

### M-5 — the measurement is degenerate and mislabelled

**Minimal correction.** (i) put the offer's **disposition name** into the row (it is in
`AcquisitionEpisode.Outcome.disposition()` and in the `Execution` record); (ii) make
`observations` per-instance (the revisions written by *that* episode) or rename it to what it
is — the cumulative count of the workspace's revisions; (iii) if the forecast stays a constant
0.0, report the calibration measure as **UNINFORMATIVE** with the count in the bin, as
preregistration §6.4 requires — or make the forecast non-degenerate by giving the
requirement candidate the accounts it actually bears on.

**Executable check that would prove it.**
```bash
python3 - <<'PY'
import json, collections
rows = json.load(open('matrix-core/build/information-guided/CRJ-01-IGA-ROWS.json'))['rows']
allowed = {"FULFILLED","REFUSED_UNAUTHORIZED","REFUSED_STALE","REFUSED_CONFLICTING","REFUSED_UNVERIFIED"}
assert all(r['disposition'] in allowed for r in rows), collections.Counter(r['disposition'] for r in rows)
print("rows:", len(rows), "| dispositions:", collections.Counter(r['disposition'] for r in rows))
print("forecasts:", collections.Counter((r['predictedProbability'], r['predictedDisposition']) for r in rows))
PY
```
The first assertion must pass (it does not today: the column holds `"true"`/`"false"`), and the
forecast line must show more than one distinct value — or the report must say UNINFORMATIVE.

### M-6 — the wave is not at a reviewable state

**Minimal correction.** Freeze the tree (commit or record a tree hash), re-run the §12 command
on **that** tree, and retain that run's XML under
`docs-v2/engineering/evidence/crj01-iga/` as §11 requires. Re-issue this review against the
pinned tree.

**Executable check that would prove it.**
```bash
env -u GIT_CONFIG_COUNT git -C <repo> rev-parse HEAD^{tree}   # or: git write-tree
sha256sum matrix-core/build/test-results/test/TEST-io.matrix.knowledge.InformationGuidedAcquisitionServedTest.xml
```
and the XML retained in the evidence directory must have the same digest as the XML the pinned
tree produces.

---

## Checked and found SOUND

Each of these was checked and is **correct as it stands**; the reader should not re-open them.

1. **The offer is genuinely evaluated on the served route (structure).**
   `ArtifactReportResource.run:514 → acquireEvidence:820-843 → AcquisitionEpisode.run →
   EvidenceAcquisition.offer(request, request.channel(), offered, view)`
   (`AcquisitionEpisode.java:252`). The offer's answer travels
   `methodNotes → limitations` (`:524`, `:932`) into the response body. *(Defect M-1 blocks
   this at the pinned snapshot; the structure is right.)*
2. **The four durable records are written in the order proposal < authorization < execution <
   revision, and the order survives a restart.** Each record takes its own
   `store.nextSequence(ActiveDiscovery.SEQUENCE)` **before** its write
   (`AcquisitionEpisode.java:195, 240, 260, 285`); `CognitiveStore.nextSequence` commits the
   counter in its own transaction and the counter lives in the `cognitive_sequence` table
   (`CognitiveStore.java:923-970`), so it is durable across a restart. The gate asserts the
   four inequalities and re-reads all four lists from a **reopened** store
   (test `:182-208`). **Sound.**
3. **The prediction is committed before the outcome is known (code).** The `Proposal` is
   written at `AcquisitionEpisode.java:196-204` carrying `predicted` in **both** prediction
   slots (`probedPredictionValue` and `requestedPredictionValue`), and the offer is evaluated
   afterwards at `:252`; the discrepancy is computed at `:254-258` and stored on the
   `Execution` at `:266`. **Sound in the code** — but the gate does not assert it (m-3).
4. **A conflicting acquisition is HELD as UNRESOLVED and never becomes ACCEPTED or ELIGIBLE.**
   `dispositionOf` returns `ELIGIBLE` only for `FULFILLED` and `UNRESOLVED` otherwise
   (`AcquisitionEpisode.java:460-464`); `ObservationDisposition.canBeInitialDisposition`
   accepts exactly `ELIGIBLE` and `UNRESOLVED`; `KnowledgeWorkbench.recordObservation` passes
   the disposition through to `store().recordObservationOccurrence(...)` in the same
   transaction (`KnowledgeWorkbench.java:1679-1702`). `REJECTED` and `ACCEPTED` are
   unreachable from the episode. **Sound** (except the stale prose, M-4).
5. **The selection cannot see the hidden outcome *structurally*.**
   `InformationGuidedAcquisition.select` reads nothing but `accounts` and `candidates`;
   `Account` and `Candidate` carry no truth field, and the production account ids are derived
   from claim ids (`account-N-<claimId>`, `InformationGuidedAcquisition.java:477-481`).
   There is **no** random source and **no** clock in `InformationGuidedAcquisition` or
   `AcquisitionEpisode`. The guarantee the class claims ("no field of either record in which
   the truth could be carried") is true of the types. *(The gate's proof of it is vacuous —
   M-2.)*
6. **The four DEV partitions are disjoint and frozen by hash.**
   `python3 scripts/iga-partitions.py --check` exits 0: every corpus digest, every author
   file's digest, the freeze's own digest and the D1-D5 verdict re-derive from the bytes on
   disk; `MANIFEST.sha256` matches every listed file. Case ids are unique across partitions
   (6 LEARNING / 7 REVISION / 5 VALIDATION / 6 EVALUATION), D1-D5 report zero violations.
   **Sound.**
7. **There is no sealed split and no sealed gold read.** The freeze's status line says the
   SEALED split is NOT EXECUTED; the gate reads only the four DEV author files and the `ess`
   corpus; the **EVALUATION** partition is **not** read by the test (`authored()` reads
   REVISION, `authoredCases(VALIDATION_PARTITION)` reads VALIDATION) — so P4 is genuinely
   untouched by the implementation. **Sound.**
8. **The equal-value control is reported as a TIE-BREAK, not as a separation.** With equal
   priors both candidates carry 1.0 bit, `bestCount = 2`, `discriminating = false`,
   `tieBreak = CANONICAL_CANDIDATE_KEY`, and the rationale says "tie-break"
   (`InformationGuidedAcquisition.java:352-391`); the served note then says "the choice was a
   documented tie-break and not a separating one" (`ArtifactReportResource.java:840-843`).
   **Sound at the unit level.** (The gate never asserts the converse — that a genuinely
   separating set reports `discriminating == true` — and never asserts *which* tie-break key
   was used; a MINOR gap, not a false claim.)
9. **The learning-episode bypass is real and is disclosed without claiming universal
   enforcement.** `MicroWorldEpisodeRunner` declares no `CognitiveStore` field (its fields are
   `environment, episodeId, seed, stepLimit, probePolicy, timestamps`) and the gate shows the
   world was probed anyway. This matches preregistration §8 and §9.2.6 ("MAY NOT claim the
   gate is universal"). **Sound** — with the caveat that the measure is a reflection scan of
   declared fields rather than F16's own "the decision recorded per probe", which is a proxy
   and not the declared measure.
10. **The gate writes nothing into a tracked path.** Its only write is
    `Path.of("build","information-guided","CRJ-01-IGA-ROWS.json")`, relative to the module
    directory → `matrix-core/build/…`. The partition files are only **read**
    (`RepositoryPaths.root().resolve(path).toFile()`). `scripts/iga-partitions.py` writes only
    under `docs-v2/engineering/` and the evidence directory, and `--check` writes nothing.
    **Sound.** (The assertion that guards this, `assertThat(BUILD_ROWS.toString())
    .doesNotContain("docs-v2")` at test `:415`, compares a compile-time constant with a literal
    and can never fail — the *fact* is sound, the *guard* is vacuous.)
11. **No parallel kernel, no parallel store, no git write, no sealed read in the wave.**
    The wave writes into the five existing probe tables through the existing `CognitiveStore`;
    `CognitiveKernel.PROBE_SEQUENCE` was re-pointed to `ActiveDiscovery.SEQUENCE` — the *same*
    counter, as preregistration §2 requires. **Sound.**
12. **The corpus is a new, independent synthetic domain** under
    `matrix-core/src/test/resources/crj01-iga/ess/`, hash-pinned in the freeze, and the
    authored case files carry an independence attestation. **Sound.**
13. **`EvidenceAcquisition.offer` was previously dead on the served path** — confirmed: before
    this diff, `ArtifactReportResource` only *reported* the acquisition request
    (`fallbackNotes`) and never called `offer`. The wave genuinely creates the first production
    caller. **Sound.**

---

## Commands run, and their outcomes

| command | outcome |
|---|---|
| `env -u GIT_CONFIG_COUNT git -C <repo> status --short` | 22 modified, 15 untracked (incl. the three new production classes, the gate, the four partition files, the freeze, the preregistration, `scripts/iga-partitions.py`) |
| `env -u GIT_CONFIG_COUNT git -C <repo> diff --stat` | 8 271 insertions / 7 956 deletions over 22 tracked files — of which the CRJ-01 **evidence JSON churn** (7 000+ lines) is re-formatting of previously retained files, not new measurement |
| `env -u GIT_CONFIG_COUNT git -C <repo> log --oneline -15` | HEAD `d7e1d49d`, the preregistration's declared baseline — **no commit of this wave exists** |
| `python3 scripts/iga-partitions.py --check` | **exit 0** — "the freeze re-derives; every digest matches; the disjointness verdict matches"; cases 6/7/5/6 |
| `cat matrix-core/build/test-results/test/TEST-io.matrix.knowledge.InformationGuidedAcquisitionServedTest.xml` (04:58 run) | `tests=7 failures=0 errors=0` — for a source tree that no longer exists |
| `… --tests InformationGuidedAcquisitionServedTest` (run at ~05:06) | **BUILD FAILED — 2 of 7 failed**, `java.lang.UnsupportedOperationException` at `ArtifactReportResource.acquireEvidence(ArtifactReportResource.java:835)` (M-1) |
| `javac -cp matrix-core/build/classes/java/main -d matrix-core/build/tmpprobe …` + `java … Blast2 …` (7 corpus roots) | `sentences total 1765 · WITH A SUBJECT 1289 · CLAIM SET GAINED 14 · LOST 0 · CONCEPT/SCOPE CHANGED 76` (M-3) |
| `python3 -c "json.load(open('…/CRJ-01-IGA-ROWS.json'))"` | **PARSE FAILURE** on the 05:04 artefact (`"channel": "learning.scope_revision, "capability"` — unterminated string); the source was patched at 05:04:05 and the file was not regenerated. **The gate never parses its own artefact.** |
| `python3` scan of the rows artefact | 21 rows, `predictedDisposition` = NOT_FULFILLED ×21, `predictedProbability` = 0.0 ×21, `disposition` = "true" ×21, `observations` = 1…15 cumulative (M-5) |
| `grep` for `lineage` in the four partition files | absent on every case (m-6) |
| `grep` for `MicroWorldEpisodeRunner` fields | `environment, episodeId, seed, stepLimit, probePolicy, timestamps` — no store (finding 9) |

## ADDENDUM — the state at 05:11-05:13, after the report was first written

The implementer kept working while this report was being written. The facts below were
re-measured against the live tree at **05:11-05:13** and are what the verdict rests on.

| finding | state at 05:12 | evidence |
|---|---|---|
| **M-1** (served route throws) | **REPAIRED.** `journey(...)` now passes `new ArrayList<>()` as the notes collector and `run` carries **distinct** `candidateOrder` and `acquisitionNotes` parameters (`ArtifactReportResource.java:340-343`, `:410-415`), so the immutable-`List.of()` ambiguity is gone. | `grep -n "acquisitionNotes" ArtifactReportResource.java` → the 8-arg `run` has separate parameters; `journey` passes `new ArrayList<>()` |
| **M-2** (vacuous counterfactual) | **STILL OPEN.** `swapped` is still a literal copy of `accounts`; `leakySelection` is still a test-local stub. | `sed -n '/THE COUNTERFACTUAL/,/isEqualTo(choice.candidateId())/p'` on the live gate file |
| **M-3** (blast radius misreported) | **STILL OPEN.** The javadoc still says "430 sentences with a subject — is TWO". | `ClaimExtractor.java:339` |
| **M-4** (javadoc contradicts the code) | **STILL OPEN.** "the other refusals record it as **rejected**". | `AcquisitionEpisode.java:53` |
| **M-5, M-6, m-1 … m-8** | **STILL OPEN** — none of them was addressed in this window. | — |
| the gate | **STILL RED.** The 05:11 run failed **1 of 7** (`the FOUR refusals stop the fulfilment…`, `org.opentest4j.AssertionFailedError`), and the failed run **deleted** the JUnit XML: `matrix-core/build/test-results/test/TEST-io.matrix.knowledge.InformationGuidedAcquisitionServedTest.xml` no longer exists. A new test file `matrix-core/src/test/java/io/matrix/knowledge/InformationGuidedAcquisitionArmsTest.java` appeared in the same window. | the 05:11 Gradle output; `ls` of the results directory |
| the diff | moved again: gate `8b02c145e25c5a00034c681772239ac5`, `ArtifactReportResource.java` `931c22af610373d8af7460f5bba42313`. | `md5sum` |

**The verdict is unchanged: REJECT.** M-1's repair removes the crash but not the reason for
the verdict: the gate still does not prove what it claims to prove (M-2, m-1, m-2, m-3), the
wave still states a measured number that measurement contradicts (M-3), the prose still
contradicts the code (M-4), the wave's own measurement is degenerate and mislabelled (M-5),
and the tree is still red with a moving diff and no retained evidence (M-6). M-2 and M-3 are
the two that must not survive into the next revision: they are the difference between a gate
and a display name.

---

## Limitations of this review


* The diff moved under the reviewer. The findings are pinned to the hashes in *Pinned
  snapshot*; a later tree must be re-reviewed (M-6).
* The review did **not** re-run the prior waves' gates, so the *downstream* effect of M-3 on
  the frozen CRJ-01 answer/reach/adaptive/h2 evidence is inferred from the claim-set and
  concept-set delta, not measured end to end. It is the direct consequence of the subject
  being the scope, which the reviewer verified in
  `DocumentImporter.java:262-270` and `ClaimConflictDetector.java:519-525`.
* No sealed material was read; no tracked file was edited; no git write was performed; the
  only writes were `matrix-core/build/tmpprobe/*` and this report.
