# CRJ-01 / HYPOTHESIS-FORMATION — the response to the Stage 1 acceptance findings

**Reviewer report:** `stage1-acceptance-review.md` (Codex acceptance, 2026-11-30).
**Scope of this correction:** the new HF test, the HF evidence and the HF checkpoint only. No
production change, no Stage 2, no historical owner file touched, the P0 JSON bytes untouched.
**User-facing date:** 2026-11-30 (Europe/Moscow).

## Finding 1 — the MATERIAL gap: the correlated-fault comparison changed the family AND the
## observations, so it could not demonstrate observational equivalence or constitute a
## negative control for false refutation

**RESOLVED.** The comparison is now a **MATCHED PAIR** and the old arm is kept as a
**separate silent-mislearning control**.

- **The matched pair** — the same excluded family `hf-fam-exc-v1`, the same permissions, the
  same acquisition schedule and the same bound environment identity (`micro-world.lamp`):
  - **member 1**: the unchanged `hf-w1` world, whose rule is not in the family;
  - **member 2**: the **ADVERSARIAL CONTROL** world — the family's **one-hot member at
    position 3** as the latent rule, with a **persistent correlated channel reporting TRUE at
    position 5**. The latent rule is derived **mechanically from the frozen family**
    (`HfFixture.oneHotMember`), so it is a named adversarial control and **not new evaluation
    gold**; the latent rule, the channel assignment and the answer key never cross the
    production boundary (the learner sees only `probe()`).
  - On positions 2–5 and on the validation positions 6–7 the control produces the **identical
    stream** to the unchanged world, **including the repeat of position 5** — and the acquired
    trace shows the baseline re-probing the **witness corner P3 after the P5 request**.
  - **The measured consequence** (retained in `CRJ-01-HF-ROWS.json`): the two rows have the
    **same acquisition sequence, the same answers, the same occurrences and dispositions, the
    same decision history, the same ledger kinds, the same effective disposition
    (`UNRESOLVED`), the same survivors and the same probe budget** — and the joint
    admissibility of the excluded family is **EMPTY IN BOTH**.
  - **And that is the negative control**: in member 1 the refutation would be **correct** (the
    truth is not in the family); in member 2 the refutation is **false** (the truth **is** the
    family's one-hot member at P3, and the channel's correlated lie at P5 is what eliminated
    it). **No computation over that history can tell the two apart**, so **neither may be
    certified** — and the family verdict is **ABSENT in both**.
- **The separate silent-mislearning control** is retained: the included family with a
  persistent correlated fault at position 5. Its row shows the fault **invisible** — no held
  row, no discrepancy, and the model narrowed **away** from the truth (2 survivors, the truth
  excluded) while the joint admissibility stays non-empty.

**New test:** `theMatchedPairProducesIdenticalHistoriesAndNoFamilyVerdict`.

## Finding 2 — the requested owner decision must be constrained to which **already-trusted**
## authority, if any, can bind `ACCEPTED`/`REJECTED` to the examined specific occurrence and
## the current epoch/model; a second state revision from the same channel is not independence

**RESOLVED, and Option B is WITHDRAWN.**

- A second state revision from the **same** channel does **not** establish independence: it is
  the same instrument, so it fails against exactly the correlated fault the matched pair
  exhibits. **Option B is withdrawn.**
- **The adjudication contract, inspected:** `ObservationAdjudication` carries `caseId`,
  `previousDisposition`, `disposition`, `contradictedPredictionId`, `resolvedBy`, `resolvedAt`,
  `modelRevisionId` and `requestId` — the fields an occurrence-bound, epoch-bound decision
  needs. The transition table (`ObservationDisposition.canTransitionTo`) refuses every
  transition that is not a review.
- **The inspection result:** the writer that can produce `ACCEPTED` or `REJECTED` is
  `KnowledgeStore.adjudicateObservation`. It **does** have a production caller — the
  `KnowledgeWorkbench.adjudicateObservation` wrapper calls it — but **that wrapper has no
  SERVED caller**: the served route writes only the case's **initial** disposition
  (`ELIGIBLE`/`UNRESOLVED`). The earlier scoped review established the same in substance:
  nothing on the served route can move a held case. The precise claim is **"no served
  caller"**, not "no production caller".
- **Therefore the owner decision narrows to:** *which already-trusted authority, if any, may
  bind an `ACCEPTED`/`REJECTED` decision to the examined specific occurrence and the current
  epoch/model?* — and the measured answer is **there is none today**. The milestone's verdict
  therefore stays **UNRESOLVED**, and the decision that is put to the owner is a single
  question with a single acceptable answer: either an existing trusted authority is named,
  or the mechanism is not allowed to certify at all.

## Finding 3 — the repeat test must be scoped to the arm actually re-probed, and the actual
## acquisition sequences, occurrence/decision dispositions, absent family verdict and budget
## must be retained rather than inferred from a standing label

**RESOLVED.** The case-count statement is scoped to the **wrong-prior arm — the arm that was
actually re-probed** — and the test now asserts the **actual trace** (the last probe is the
witness corner, not the held corner P5). The retained `CRJ-01-HF-ROWS.json` records, per arm:
the **actual acquisition sequence with the reported value**, the **occurrences with their
dispositions**, the **decision history**, the **effective disposition of the held case**, the
**family verdict (`ABSENT`)**, the jointly admissible and surviving counts, the **ledger
kinds** and the **probe budget** — none of it inferred from a standing label.

## Finding 4 — check the effective disposition and the decision history rather than counting
## initial `ELIGIBLE`/`UNRESOLVED` entries as reviews

**RESOLVED.** The gate now reads the **effective disposition** of the held case from the
durable projection (it is `UNRESOLVED`) and asserts the held case's **own decision history**
(all `UNRESOLVED`), with a non-empty history guard so the assertion cannot be satisfied by an
empty list.

## Finding 5 — the user-facing date must be 2026-11-30 (Europe/Moscow)

**RESOLVED.** Every user-facing date in the HF report, the retained rows and the checkpoint is
**2026-11-30 (Europe/Moscow)**. The **P0 JSON bytes are preserved unchanged**, as instructed;
the freeze record keeps the bytes it was frozen with.

## The mechanical acceptance correction — the gate must not write the tracked evidence

**RESOLVED.** An ordinary run of this gate now writes **nothing into the repository**.

- **The default is isolated.** The measured rows go into the test's own `@TempDir`.
- **The opt-in is explicit and absolute.** `CRJ01_HF_ROWS_PATH` names an isolated directory the
  **caller** owns; the gate writes there and nowhere else, and it **refuses a relative path**.
  The gate no longer discovers the documentation tree at all — `grep` for `docs-v2` /
  `user.dir` in the test returns **no hits**.
- **The tracked-rows hash is asserted unchanged before and after the default GREEN**
  (`c5bfce66…f69084` on both sides of the default run), so an ordinary build can no longer
  rewrite the evidence.
- **The snapshot is retained deliberately**: it is copied out of the isolated run directory
  `.opencode/tmp/matrix-dsh-supervisor/hypothesis-formation.wRfAnmnV/run/`, and the JUnit XMLs
  are retained from the same isolated runs.

**Case and occurrence are now distinguished.** The rows carry
`canonical_case_projection` — the projection of the durable canonical cases, one row per case
— and `occurrences` — the actual observation records, one per probe — plus the two counts.
The repeat is **not** denied as an occurrence: the wrong-prior arm measures **4 canonical
cases and 5 occurrences**, because a repeated probe *is* a new occurrence of the same case.
What is denied is **independence**: the repeat adds an occurrence and **no new case**, so it
cannot certify anything on its own. The gate asserts exactly that, and the report says it.

**The adjudication claim is now precise.** `KnowledgeStore.adjudicateObservation` **does** have
a production caller — the `KnowledgeWorkbench.adjudicateObservation` wrapper calls it — so the
claim is **"no served caller"**, not "no production caller". Nothing on the served cognitive
route calls the wrapper, so the served route writes only the case's **initial** disposition.

## What was NOT changed

No production file. No Stage 2. No historical owner file. The three frozen P0 artefacts, the
P0 checker output and the freeze record keep their bytes. The predecessor waves' evidence
still verifies (`wmr-retain.py --check`, `dwa-retain.py --check` → 0 defects) and their gates
still pass.
