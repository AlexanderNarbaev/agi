# B7 — the brief for the case author

**Status:** a brief, handed to the author together with the case contract. **Date:** 2026-11-29.
**Milestone:** `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY.md` ·
**Case contract:** `docs-v2/engineering/CRJ-01-ANSWER-CASE-CONTRACT.md`

## 1. Your deliverable — ONE file, written in ONE call

`docs-v2/engineering/evidence/crj01-answer/case-authors/B7.json`

Create no directories. Modify no other file — in particular do **not** modify
`scripts/answer-case-check.py`. Build the JSON in one go and write it in a single `write` call:
do not iterate by rewriting.

## 2. What you may read

- the case contract: `docs-v2/engineering/CRJ-01-ANSWER-CASE-CONTRACT.md`
- the corpus of **your** domain: `matrix-core/src/test/resources/crj01-answer/rsg/`
  (the four `.md` documents and `structure.json`)
- the JSON template: `docs-v2/engineering/evidence/crj01-answer/case-authors/TEMPLATE.json`
- this brief

Do **not** read `scripts/answer-case-check.py` — you only RUN it.

## 3. What you must NOT read

- anything under `matrix-core/src/main/java/**` or `matrix-core/src/test/java/**`;
- `docs-v2/engineering/CRJ-01-ANSWER-CORPUS-CONTRACT.md`;
- `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY-PREREGISTRATION.md` and
  `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY.md`;
- `docs-v2/engineering/CRJ-01-NECESSITY-*`, `docs-v2/engineering/CRJ-01-EPISTEMIC-NECESSITY.md`,
  `docs-v2/engineering/evidence/crj01-necessity/**`;
- anything under `docs-v2/governance/`, `docs-v2/research/`, `.git/`, `wal/`.

If you open any of them, say so in the `notes` field of your output.

## 4. The shape of your assignment

**Two cases**, ids `AN-RSG-B7-1` and `AN-RSG-B7-2`, **both `VALIDATION`**, with the conditions
`LOWER_RANKED_NECESSARY` (for `-1`) and `JOINTLY_NECESSARY` (for `-2`). The `question` strings must be unique across the whole milestone.

If your material does not support one of those conditions, use another condition from the
eleven the contract names and say so in the `notes`.

## 5. The hard constraint — the sentences you may quote

**Every proposition you record as necessary, incidental, retracted or alternative must be one of
these, and nothing else:**

```
rsg-a-energy-yield.md | A rooftop solar array converts the sunlight that reaches its modules into electrical energy.
rsg-b-module-degradation.md | Microcracks in the cells of a solar module reduce the current that the module delivers.
rsg-b-module-degradation.md | Delamination of the encapsulant on a solar module reduces the light that reaches the cells of that module.
rsg-c-array-inspection.md | A current-voltage curve trace of a string measures the current that the string carries at its operating point.
```

Every one of them is in `rsg-a-energy-yield.md`, `rsg-b-module-degradation.md` or
`rsg-c-array-inspection.md`. **Do not quote `rsg-d-maintenance-actions.md`** and do not put its
vocabulary into your questions: the served journey declares its scope to be the first three
documents and must be able to answer your question from them alone.

**Every other sentence of those three documents is already used as evidence by another author**
(the list is in the case contract's condition table and in the milestone's case set), so quoting
one of them as evidence would make two cases share a necessary proposition. If you need a second
sentence for a condition (a jointly necessary pair, an alternative sufficient set), take it from
your pool above.

## 6. The dispositions

`ANSWERED` (the answer states the proposition as fact), `QUALIFIED` (with a condition, limit or
stated uncertainty), `ABSTAINED` (it cannot answer). `allowedDispositions` lists the dispositions
that count as correct for the case.

## 7. Verify, then report

```bash
cd /home/alexandr-narbaev/Projects/matrix-worktrees/dsh-writer
python3 scripts/answer-case-check.py docs-v2/engineering/evidence/crj01-answer/case-authors/B*.json
```

It prints `checks: <n>` and then `failures: 0` or `FAILURES: <n>` with one `        - <message>`
line per failure. **Your file must add no failure of its own.** A failure caused by another
assignment's file is not yours to fix — do not edit that file either.

Report back, briefly: the checker output verbatim; a table of id, condition, question and the
necessary sentences of each case; anything you could not do, and why; any out-of-bounds file you
opened.
