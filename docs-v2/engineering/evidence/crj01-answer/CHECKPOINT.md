# CRJ-01 / ANSWER-NECESSITY — the durable checkpoint

**Baseline:** `56324f1982eaebfe9c143fb4d7790e217059550a` · **Date:** 2026-11-29
**Wave:** CRJ-01 / ANSWER-NECESSITY — the structured answer-dependency rule, the corrected oracle,
and the same prerequisite semantics on a second family.
**Milestone report:** `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY.md` ·
**Pre-registration:** `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY-PREREGISTRATION.md`

## Where the work stands — the milestone is COMPLETE

| part | state |
|---|---|
| the **pre-registration** (H1–H5, the falsifiers, the measures, the two oracles) | **WRITTEN**, and **amended** (§12, five dated amendments, each declared) |
| the **case contract** (the oracle contract handed to the authors) | **WRITTEN**, amended for the fourth round |
| the **corpus contract** | **WRITTEN**, amended with the declaration rule |
| the **corpus** (two domains, four documents each, plus the structure) | **WRITTEN** by two independent authors, and **repaired once** by them |
| the **cases** | **NINE independent assignments**, 38 cases, all eleven conditions covered, slices disjoint |
| the **production change** | **BUILT** — `AnswerDependencyDerivation`, `EntailmentPrerequisiteDerivation`, `ScopeCriterion.ANSWER_DEPENDENCY`, the workbench's rule-selected derivation |
| the **unit test** | **GREEN** — `AnswerDependencyDerivationTest`, 4 tests, 0 failures |
| the **served test** | **GREEN** — `AnswerNecessityServedTest`, 8 tests, 0 failures, the journey included |
| the **RED reproduction** | **RED** under `CRJ01_ANSWER_RED=true`, **GREEN** without it; both retained |
| the **measurement harness** | `io.matrix.crj.answer.{Crj01AnswerCases,Crj01AnswerGrid,Crj01AnswerSummary}` |
| the **gate** | **GREEN** — **7732 checks, 0 failures** |
| the **independent adversarial review** | **DONE** — ten material findings, **four resolved in the tree**, the rest disclosed in the report §8.7 |
| the **report** | **WRITTEN** — `docs-v2/engineering/CRJ-01-ANSWER-NECESSITY.md` |

## The finding, in one paragraph

The **retrieval ablation is materially over-strict** (FNR **0.5625** against the incumbent's
**0.1875**). The **structured candidate is REFUTED by its own pre-registered falsifier** (H2): its
false-admission rate is **worse** than the ablation's, its false-rejection rate is **better**, and
the exact McNemar (**74/256 = 0.2890625**) establishes neither; it also agrees with the incumbent
on **every** cell (**0 discordant pairs**, p **UNDEFINED**). The cause is coverage, and it is
retained as a fact: the corpus's recorded structure names **nine** sentences of **thirty-two**, the
candidate **decided 9 of 144** cells per oracle and **returned the incumbent's verdict in the other
135**, and it fires on **11 of 24** held-out cases. The same prerequisite semantics **do** carry to
the exact-entailment family (**six of six** semantics, no second kernel). The **served default is
unchanged**.

## What changed since the previous checkpoint

1. **The pairing counted every pair twice** — fixed (`pair()` now walks the left rule's rows only).
2. **The candidate's derivation was rewritten twice and is now the pre-registered one** (the
   closure of `A` under the valid rules); the premise-side variant was **discarded**.
3. **The journey was rebuilt to what §11 actually requires** — an inadequate task whose refusal
   **names the missing premise**, found by asking the rules. It walks `AN-RSG-B3-3` with the
   candidate rule.
4. **The confined held-out round was re-authored in two-case batches** after four attempts ran out
   of context; the briefs name a closed pool of quotable sentences, and that is **disclosed**.
5. **The gate was extended** to close the hole the reviewer demonstrated: the assembled case set's
   digest is recorded and checked, every row is cross-checked against its case, and every author
   file on disk must be recorded in the provenance.
6. **The summary now carries the cost medians with their denominators**, its `totals` are ordered,
   and the **scope rows** are retained.

## The commands

```bash
export JAVA_HOME=$HOME/jdk25 GRADLE_USER_HOME=$PWD/.gradle/dsh-home

python3 scripts/answer-corpus-check.py rsg
python3 scripts/answer-corpus-check.py aqc
python3 scripts/answer-case-check.py docs-v2/engineering/evidence/crj01-answer/case-authors/B*.json
python3 scripts/answer-cases.py
flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --offline --rerun \
  --tests "io.matrix.knowledge.AnswerNecessityServedTest" \
  --tests "io.matrix.knowledge.AnswerDependencyDerivationTest"
CRJ01_ANSWER_RED=true flock /tmp/gradle-matrix.lock ./gradlew :matrix-core:test --offline --rerun \
  --tests "io.matrix.knowledge.AnswerNecessityRedReproduction"
python3 scripts/answer-retain.py
python3 scripts/answer-gate.py
```

`--rerun` is mandatory: the case set and the corpus are not declared test inputs. `GIT_CONFIG_COUNT`
must be unset for any git command.

## Known, disclosed, not repaired

- the **retained files' bytes are not reproducible** (wall-clock timings, a time-dependent
  fingerprint); the numbers are, and the report cites the numbers;
- in the `SUPERSEDED` condition the **oracle reads a projected snapshot and the arms read the
  archive** (two cells changed their label under the corrected oracle);
- the **candidate cannot name a *retracted* prerequisite** — the rule that rested on it is no longer
  valid, so the candidate cannot decide and returns the incumbent's verdict, which admits;
- a **package-wide parallel run** shows three prior-milestone suites failing with a missing-file
  error (shared writers under `docs-v2/engineering/`); they pass in their own batches.
