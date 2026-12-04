# CRJ-01-EA.1 — THE EVALUATION POLICY (FROZEN)

**Status: FROZEN BEFORE THE ACCEPTANCE EXECUTION.**
**Frozen on: 2026-12-03 (milestone CRJ-01-EA.1, wave "the independent measurement channel").**
**Owner: the coordinator. This document may not be tuned against the results of the run it
governs: if a control fails, the control is reported as failed and the POLICY is not moved.**

---

## 1. What this document is

This is the protocol of the acceptance run for CRJ-01-EA.1 — the milestone that asks whether
an INDEPENDENT measurement channel may certify anything, and under what conditions.

It is written down **before** the run, exactly like the frozen instrument
(`matrix-core/src/test/resources/crj01-hf/*.json`) and like the family catalogue: the arms,
the controls, the budgets, the partitions, the declared failure domains and the rule that
decides a standing are fixed here, and the acceptance evidence is produced against them and
not against a wish.

**The rule that makes the freeze meaningful.** Every number, every arm and every assertion in
this document was fixed before the first acceptance execution. A result that contradicts this
document is a FINDING ABOUT THE SYSTEM, not a reason to rewrite the document. If a control
cannot be executed as written, that fact is reported with the reason and with what it would
take; the document is amended only by a new, separately dated decision.

## 2. The instrument and the world

* **World:** `hf-w1`, the frozen artefact `hf-world-w1.json`
  (SHA-256 `62fc96ef9b0f168e718bc78a8b1e379c869518c9f7e97bce889493eae9d29742`).
* **Regime under test:** `rule_first` — TRUE at the canonical corners 1, 3 and 5
  (`alpha=0,beta=0,gamma=0`, `alpha=0,beta=1,gamma=0`, `alpha=1,beta=0,gamma=0`) and FALSE at
  the other five. There is no clock, no randomness and no change during the run.
* **Prior families:** `hf-fam-inc-v1` (21 members, TRUE at exactly three corners including
  the first) and `hf-fam-exc-v1` (8 members, TRUE at exactly one corner), from the frozen
  catalogue `hf-families-v1.json`
  (SHA-256 `f26d1ed809de43644cb07fa23ac879d54006d636f90358c5f76a70b01dd3f644`).
* **The world contains the truth of the included family** (`c-10101000` is a member of
  `hf-fam-inc-v1`), and **does not** contain the truth of the excluded family.

## 3. The partitions and the budget (UNCHANGED from `scripts/hf-p0-check.py`)

| Band | Canonical positions | Assignments | Probe budget |
|---|---|---|---|
| LEARNING | 2, 3 | `alpha=0,beta=0,gamma=1`, `alpha=0,beta=1,gamma=0` | 4 |
| REVISION | 4, 5 | `alpha=0,beta=1,gamma=1`, `alpha=1,beta=0,gamma=0` | 4 |
| VALIDATION | 6, 7 | `alpha=1,beta=0,gamma=1`, `alpha=1,beta=1,gamma=0` | 2 |
| EVALUATION (RESERVED) | 1, 8 | `alpha=0,beta=0,gamma=0`, `alpha=1,beta=1,gamma=1` | 0 |
| **TOTAL** | | | **8** |

The reserved corners are **never probed**: a reserved assignment is answered by PREDICTION,
never by a probe, in every arm of this run, including the arms that are refuted.

## 4. The arms

Every arm is the SERVED route (`CognitiveResource.observe` → `CognitiveService` →
`CognitiveKernel`), in process, with the frozen instrument as the environment, the family as
the model's prior, the reserved corners withheld from both policies, and the sanctioned
`BindingIssuer` as the probe grant.

| Arm | Prior family | Primary channel | Independent channel |
|---|---|---|---|
| **ARM-WRONG** | `hf-fam-exc-v1` (wrong prior) | clean | the independent photodiode |
| **ARM-WRONG-NOWITNESS** | `hf-fam-exc-v1` | clean | none |
| **ARM-FAULT** | `hf-fam-inc-v1` (correct prior) | persistently wrong at `alpha=1,beta=0,gamma=0` | the independent photodiode |
| **ARM-INCLUDED** | `hf-fam-inc-v1` | clean | the independent photodiode |
| **ARM-INCLUDED-NOWITNESS** | `hf-fam-inc-v1` | clean | none |

The arms differ ONLY in the prior and in the instrument. The acquisition schedule, the
permissions and the environment identity are the same in every arm, so that whatever
separates the arms is separated by the prior or by the instrument and by nothing else.

## 5. The declared failure domains

Independence is a claim about a FAILURE DOMAIN and never about a name.

| Channel | Source id | Failure domain | Note |
|---|---|---|---|
| the primary channel | the environment's own channel | `primary-channel` | the channel the observations come from |
| the independent photodiode | `hf-witness-photodiode` | `hf-independent-photodiode` | the default: a distinct domain |
| the shared-rail variant | `hf-witness-photodiode` | `primary-channel` | control F only: a different NAME, the SAME domain |

The laboratory arrangement that makes the photodiode independent of the primary channel is an
ASSUMPTION, and it is recorded as one. The code can only refuse to count two channels that
were DECLARED to share a domain.

## 6. The definition of a standing

The standing of ONE occurrence of a canonical case:

* **ADMITTED** — an independent, attributable and applicable piece of evidence supports this
  occurrence. Only an ADMITTED occurrence may carry a VERIFIED elimination.
* **REJECTED** — an independent piece of evidence contradicts this occurrence, or the
  adjudication itself was inadmissible. Only THIS occurrence is rejected; the other
  occurrences of the same case keep whatever standing they have.
* **UNRESOLVED** — the evidence exists but does not settle the question: the channel failed,
  it was ambiguous, it came from the same failure domain, its domain had already been
  counted, it was bound to another environment or epoch, or no independent evidence was
  available at all.

**The conservative default is UNRESOLVED.** The absence of a standing is the absence of
evidence, not a rejection, and it is never a certificate.

**The standing of a case** is ADMITTED when at least one of its occurrences is ADMITTED, and
UNRESOLVED otherwise. A case is never condemned by one act of observing it, and it is never
REJECTED at all: see the amendment of 2026-12-03 in §11.

**The order of the rules** (the first that applies decides):
misbound occurrence → misbound case → misbound workspace → missing principal → unauthorised
principal → missing request id → missing occurrence assignment → missing assignment binding →
misbound assignment → inapplicable environment → stale epoch → missing occurrence revision →
missing revision binding → misbound revision → witness failed → witness ambiguous →
undeclared primary domain → shared failure domain → repeated failure domain → the factual
comparison of the measured value with the reported value.

## 7. The rule that a family verdict requires

**A family verdict (the ledger event `FAMILY_MISSPECIFICATION`) may be emitted ONLY when EVERY
candidate of the family is contradicted by an occurrence whose standing is ADMITTED.**

The emptiness of the candidate set is NOT a verdict: a corrupted answer narrows the candidate
set exactly as a correct one does, and the set empties either way. A candidate that has no
opinion about an assignment is not contradicted by it, and a candidate that no ADMITTED
occurrence contradicts keeps the family alive.

## 8. The rule that the witness may not read labels

The independent channel:

* may read the WORLD's own truth table — the physical fact of the world;
* may NOT read the family catalogue, the candidate set, the model's belief, the expected
  answer, the arm's identity or the arm's name;
* may NOT branch on which experimental arm it is in;
* must return a FAILED reading (and never a guess) for an assignment it cannot read;
* must be able to FAIL and to be AMBIGUOUS on demand, and must be able to declare the
  primary channel's failure domain.

The harness asserts this structurally, by reading the source of the research instrument and
refuting the tokens `family(`, `candidates(`, `armName`, `truthCandidateId` and
`jointlyAdmissible`.

## 9. The controls

| Control | Claim | Where it is exercised |
|---|---|---|
| **A** | A wrong prior, a clean primary channel and an independent witness ⇒ the family verdict **IS** emitted: the prior is refuted on evidence that stands, and every candidate of the family is contradicted by an ADMITTED occurrence. | the served route |
| **B** | A correct family and a persistent primary fault ⇒ **no** false certification: the verdict is ABSENT and the TRUE rule remains among the survivors. | the served route |
| **C** | No independent witness ⇒ the position-5 observation stays UNRESOLVED, and a repetition of the probe on the same channel certifies nothing. | the served route |
| **D** | A clean included family ⇒ ordinary learning continues UNCHANGED: the true rule is retained, and the model's state is identical to the same arm run without a channel. | the served route, against a matched pair of arms |
| **E** | A corrupted SPLIT ⇒ no false verified elimination: the corrupted answer does not eliminate the true rule, the model state stays coherent, and the refuted act of observing does not condemn the case. | the served route |
| **F** | Distinct source identities with a SHARED failure domain ⇒ no false independence: the standing stays UNRESOLVED and nothing is certified. | the served route |
| **G** | A witness that FAILS and a witness that is AMBIGUOUS ⇒ no automatic certification: neither leaves an ADMITTED standing and neither certifies the family. | the served route |
| **H** | An unauthorised, misbound, stale, out-of-scope, replayed or re-used adjudication ⇒ a controlled refusal or an unresolved standing, and never a silent overwrite: a refused submission writes NO attestation row and NO standing; a replay is an idempotent no-op; a re-used attestation id with a different content is a conflict. | the policy and the store |
| **I** | Two occurrences of ONE canonical case ⇒ occurrence-specific standing without collateral invalidation: the refuted occurrence is REJECTED, the other occurrence is untouched, and the case is NOT condemned. | the served route for the occurrences, the policy and the store for the refutation |
| **J** | The reserved corners and the budget ⇒ the evaluation band is never probed and the total budget of 8 is never exceeded. | the served route |

## 10. The evidence

Every control writes a machine-readable row to `CRJ-01-EA1-ROWS.json` in an isolated
directory the caller names (`CRJ01_EA1_ROWS_PATH`), and to the test's own temporary directory
when the caller names none. The harness never writes into the repository's documentation tree
on its own.

The row of a control carries: the arm, the family, the model, the acquisition that actually
happened, the occurrences with their dispositions and standings, the attestations with their
sources, failure domains, measured values and outcomes, the family verdict
(`DECLARED`/`ABSENT`), the surviving candidates, the number of ADMITTED occurrences, the
probes spent against the budget, and a one-sentence note.

## 11. The amendment of 2026-12-03

The acceptance execution of 2026-12-03 exposed two things that this policy had stated
loosely. The policy is amended by this dated entry and by nothing else; the arms, the
controls, the budgets, the partitions and the declared failure domains are untouched.

**Amendment 1 — the standing of a case is never REJECTED.** §6 said that a case is REJECTED
when every one of its occurrences is REJECTED. That was wrong in the direction of
irreversibility: a case-level rejection in the disposition family may never become eligible
again, so one refuted act of observing a fact would condemn the fact for ever, and the
refutation would then be indistinguishable from a review of the fact. A rejection is a
verdict about an ACT of observing, and the only verdict this layer holds is about acts. The
summary of a case is therefore ADMITTED when one of its occurrences is ADMITTED and
UNRESOLVED otherwise; the decision that a case does not constrain the model is made where it
belongs, by the occurrence standings themselves, in the restoration path.

**Amendment 2 — a measurement and a verdict are two different records.** §6 listed the
factual comparison of the measured value with the reported value as the LAST rule of the
policy, and the channel's reading carried the same outcome vocabulary as the adjudication.
That let a channel report "it agrees" — a comparison the channel is not entitled to make,
because it does not know what the primary channel said. The vocabulary is now split: a
channel reports MEASURED (or FAILED, or AMBIGUOUS) and the layer that holds both sides — the
kernel — makes the comparison and records CONFIRMED or CONTRADICTED. The policy then applies
the outcome and checks the recorded value against it; an attestation whose outcome and whose
value disagree with each other is an inconsistent record and settles nothing.

Neither amendment touches a control, an arm, a budget or a partition, and neither was made
because a control was inconvenient: Amendment 1 was made because control E exposed the
irreversibility, and Amendment 2 because the channel's own independence claim requires it.

## 11a. The amendment of 2026-12-05 — the BINDINGS of a measurement

The host review of this milestone found that two bindings were carried but not checked.

**Amendment 3 — a measurement is bound to the ASSIGNMENT it was made at.** §6 required the
factual comparison of the measured value with the reported value, and the comparison was made
on the VALUE alone: the record never said which assignment the channel had measured, so a
measurement of another corner of the world could be compared with this occurrence as if it
were a measurement of this corner. The mandate §12 binds a decision to the ASSIGNMENT, and the
binding is now explicit: the attestation carries the assignment the channel measured, the
occurrence carries the assignment it observed, and the two are compared. A measurement at
another assignment is REFUSED (`MISBOUND_ASSIGNMENT`) — it is not a weaker measurement of
this corner, it is a measurement of another one. A measurement that names no assignment, and
an occurrence that records no assignment, leave the question OPEN
(`MISSING_ASSIGNMENT_BINDING`, `MISSING_OCCURRENCE_ASSIGNMENT`): the conservative default
stands, and the LEGACY records are not rewritten to fill the gap.

**Amendment 4 — a measurement is bound to a REVISION this occurrence can have had.** §6 asked
only whether the attestation NAMED a revision, so any nonempty revision was accepted and a
measurement made under a revision the occurrence never had certified it. The rule now asks
whether the revision is the occurrence's own, or a revision that REPLACED it while the world
stood still: a model-only revision does not change the world, and the evidence about an
unchanged world stays valid. The applicable revisions are the occurrence's own and the
successors of it in the durable revision chain that share its epoch and its environment — a
successor of another epoch is not applicable, and the epoch rule says the same thing in its
own words. A revision outside that set is REFUSED (`MISBOUND_REVISION`). An occurrence whose
revision is unknown and a measurement that names no revision leave the question OPEN
(`MISSING_OCCURRENCE_REVISION`, `MISSING_REVISION_BINDING`).

Neither amendment touches a control, an arm, a budget or a partition, and neither was made
because a control was inconvenient: Amendment 3 was made because the review showed that the
assignment was never compared, and Amendment 4 because the review showed that the revision
was never compared either. The RED evidence of both is retained in
`/commission/evidence/crj01-ea1-binding/`.

## 11b. The amendment of 2026-12-05 — the PRECEDENCE of a standing

The host review of this milestone found that the standing was OVERWRITTEN rather than
PROJECTED: whatever the policy decided about the last measurement became the standing of the
occurrence.

**Amendment 5 — a standing is the PROJECTION of the measurement history, and the projection
is not overwritten in place.** Two rules follow, and they are the whole of the amendment.

1. **A measurement that settles NOTHING never moves a standing that is already settled.** The
   policy returns an admissible UNRESOLVED for a channel that failed or could not decide, for
   a measurement bound to another epoch or environment, for a channel that shares a failure
   domain with the primary one and for a channel whose domain has already been counted. Such
   a measurement is KEPT — it is a fact about the laboratory and the history is append-only —
   but it does not carry a standing, and it cannot take one away either: the absence of
   evidence is not a contradiction and not a confirmation. A standing that rests on decisive
   evidence keeps naming the evidence it rests on.
2. **Two decisive measurements that disagree leave the occurrence UNRESOLVED, with an
   explicit CONFLICT.** Neither of them is discarded: both are admissible, both are decisive,
   and both stay in the history, so that a reader can audit the disagreement. The occurrence is
   neither certified nor condemned while the two disagree — `UNRESOLVED` certifies nothing and
   refutes nothing — and the order in which the two arrived does not matter. The conflict is
   NOT settled by a third measurement: no rule of this milestone says that two measurements
   outweigh one, and inventing such a rule here would be inventing science. It is settled by a
   review, which is the thing this layer leaves to the reader.

The rule is stated once, in `OccurrenceStandingPolicy`, and the writer of a standing asks it.
The writer returns the EFFECTIVE standing of the occurrence after a submission — the standing
the durable record holds — and not merely the evaluation of the submission, so that a consumer
can never act on a sign contrary to the state the store holds. The conflict is durable: the
column `occurrence_standing.conflict_state` records it (schema v25, additive, nothing
backfilled, no legacy row rewritten).

Neither amendment touches a control, an arm, a budget or a partition, and this one was not
made because a control was inconvenient: Amendment 5 was made because the review showed that
the projection was overwritten, that an inconclusive measurement could therefore erase a
standing an independent channel had established, and that two decisive measurements that
disagreed produced a standing that depended on the order in which they arrived. The RED
evidence of it is retained in `docs-v2/engineering/evidence/crj01-ea1/`
(`CRJ-01-EA1-RED-PRECEDENCE.xml` and `CRJ-01-EA1-RED-PRECEDENCE.log`).

## 12. What this policy does NOT claim

* It does not claim that a family verdict is CORRECT — only that it is emitted on evidence
  that stands.
* It does not claim that the absence of a verdict is a finding about the world: it is the
  absence of evidence.
* It does not claim that two channels with different names are independent: it claims that a
  channel in the same DECLARED failure domain is not counted.
* It does not permit any arm, budget, partition or assertion to be changed after the run.
* It does not claim that a CONFLICT between two decisive measurements is RESOLVED: the
  occurrence stands UNRESOLVED, the conflict is durable and auditable, and settling it is a
  review and not a rule of this milestone.
