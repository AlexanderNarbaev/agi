# CRJ-01 / HYPOTHESIS-FORMATION — the independent scoped review and the resolution of every finding

**Reviewer:** a read-only, scoped adversarial subagent (`hf-review`). It did **not** run the
suite (one heavy Gradle JVM at a time) and re-implemented the production acquisition and
conflict-gate logic statically over the frozen artefacts instead.
**Scope:** `HypothesisFormationServedTest.java`, `HfFixture.java`, `scripts/hf-p0-check.py`,
`FREEZE-RECORD.json`. **Artefact hashes:** unchanged during the review except the test file,
which was re-read after the RED method was added — every citation below refers to the
560-line version, sha256 `45e2ece57bcda598082ba39ebf1fa59db5e6317efa7dd1e2d7235fbb5199a169`.

## The verdicts

| claim | verdict |
|---|---|
| C1 the gate exercises the served route | **SUPPORTED** (three wording qualifications) |
| C2 the three arms share one authorised observation history | **SUPPORTED** (two differences must be named) |
| C3 a repetition is not a second piece of evidence | **SUPPORTED — and it is a PRODUCTION property**, not a test artefact: the case id is `digest(conditions + outcome)`, the case is written with `INSERT OR REPLACE`, and the occurrence is written separately from the disposition |
| C4 the served route has no adjudication for a held contradiction | **PARTLY SUPPORTED** — the served route *does* write the case's INITIAL adjudication row (`UNRESOLVED`) and *does* adjudicate the contradiction in the adaptation ledger; what it never does is **RESOLVE** it |
| C5 no simulator flag, world label or fixture knowledge adjudicates | **SUPPORTED** (one phrase corrected): the fault flag is a method of the FIXTURE, not of `MicroWorldEnvironment`; no production source downcasts the environment, and the announcement path is dead in this configuration (`trustsAnnouncements=false`) |
| C6 the P0 gate is independent and the frozen data is untouched | **SUPPORTED** — the script imports only the standard library, reads only the three frozen JSONs, and the three SHA-256 values were recomputed and match |
| C7 the assertions are discriminating | **two assertions have no discriminating power** and one discriminates only `ACCEPTED` |

## The findings and their resolution

| # | severity | finding | resolution |
|---|---|---|---|
| F1 | MAJOR | "no adjudication for a held contradiction" is **false as written**: the served route writes the case's INITIAL row (`UNRESOLVED`) and adjudicates in the adaptation ledger | **RESOLVED.** The claim, the class javadoc and the display name now read *"the served route never **RESOLVES** a held contradiction"*, and the test asserts that the held case **has** a durable row whose disposition is `UNRESOLVED` |
| F2 | MAJOR | the `allSatisfy` guard is **vacuous on an empty history** | **RESOLVED.** The test now asserts the adjudication history `isNotEmpty()` before the guard, and asserts the held case's own rows are all `UNRESOLVED` |
| F3 | MAJOR | the headline fact (no jointly admissible candidate) is computed **by the harness**, not by the served route | **RESOLVED.** The assertion text and the method javadoc now say so explicitly, and name the P0 script as the independent implementation of the same rule |
| F4 | MINOR | the arms differ in **three** things, not two (the model's identity string differs) | **RESOLVED.** The class javadoc names all three and says the identity string is a record key and a label, never a decision input |
| F5 | MINOR | the fault arm in the repetition test was **dead code** | **RESOLVED.** It is deleted; the repetition test now drives the wrong-prior arm only |
| F6 | MINOR | the fault arm's ledger was never asserted | **RESOLVED.** The adjudication test now asserts that the correlated fault raises **no** `PREDICTION_DISCREPANCY` |
| F7 | MINOR | the investigation re-asks the **witness corner P3**, not the held P5 | **RESOLVED.** The comment now says so, and the conclusion is unchanged (same conditions + same answer ⇒ the same case) |
| F8 | MINOR | the javadoc overstated the HTTP route and "no new environment" | **RESOLVED.** It now says the JAX-RS method is exercised in process, the transport is not, and the environment *is* the frozen instrument |
| F9 | MINOR | the issuer always authorises, so the gate's refusal paths are not covered | **RESOLVED.** The class javadoc says so and points at the predecessor wave's gate for the refusals |
| F10 | MINOR | the freeze record claimed an executable test asserts the information-flow separation; **no such test exists** | **RESOLVED.** The record now states the separation is verified **by inspection** of the production sources (`grep` for `crj01-hf` / `hf-w1` / `hf-fam-` / `HfFixture` under `src/main/java` returns no hits) |
| F11 | MINOR | `--quiet` was documented and never used | **RESOLVED.** The flag is honoured |
| F12 | MINOR | an unused import | **RESOLVED.** Removed |

## What the review did NOT find

It found **no** production path that can move a held case to `ACCEPTED` or `REJECTED`: the
only writer reachable from the served route writes the case's INITIAL disposition
(`ELIGIBLE`/`UNRESOLVED`), and the writer `adjudicateObservation` — which the
`KnowledgeWorkbench` wrapper does call — has **no served caller**. It also
found **no** production source that references the frozen artefacts. The review's bottom line:
C1, C2, C3, C5 and C6 survive the attack; C4 survives only in its corrected wording.
