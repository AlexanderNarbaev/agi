# TERMINAL — CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (final)

**This supersedes the earlier `TERMINAL.md` of the CRJ-01-EA.1 wave and the intermediate
`TERMINAL-hf-stage2.md` of this session, which was corrected after an independent review.**

**Outcome: Stage 2 of HYPOTHESIS-FORMATION is implemented, executed and independently reviewed. The
bounded construction, the separate validation, the atomic promotion and the post-restart
prediction-only evaluation are measured end to end; the ten pre-registered controls are executed and
graded 8 PASS / 1 FAIL / 1 NOT_EXECUTED. 66 tests over seven scopes, 0 failures, 0 errors, 1 skipped,
Gradle exit 0.** Nothing was pushed, nothing was merged, nothing was committed.

- Worktree `/commission/hf-stage2` · branch `codex/crj01-hf-stage2` · HEAD `2aece1f8`
  (merged `develop` `1585e85d` + the Stage 1 matched re-acceptance commit)
- 2026-12-05 · MiniMax-M4 · offline, one Gradle lock, two workers
- OpenJDK 25.0.5.1 (Temurin) · Gradle 9.6.0

## 1. What was run

```
cd /commission/hf-stage2
CRJ01_HF_STAGE2_ROWS_PATH=/commission/evidence/crj01-hf-stage2-final \
CRJ01_HF_STAGE2_CONTROLS_ROWS_PATH=/commission/evidence/crj01-hf-stage2-final \
CRJ01_HF_MATCHED_ROWS_PATH=/commission/evidence/crj01-hf-stage2-final \
flock /commission/gradle.lock ./gradlew --offline --max-workers=2 :matrix-core:test \
  --tests "io.matrix.cognitive.hypothesis.*" \
  --tests "io.matrix.cognitive.HypothesisFormationStage2Test" \
  --tests "io.matrix.cognitive.HypothesisFormationStage2ControlsTest" \
  --tests "io.matrix.cognitive.HypothesisFormationMatchedReacceptanceTest" \
  --tests "io.matrix.cognitive.HypothesisFormationServedTest" \
  --tests "io.matrix.cognitive.Crj01Ea1AcceptanceTest" --console=plain --rerun-tasks
```

| scope | tests | fail | err | skip |
|---|---|---|---|---|
| `BoundedHypothesisConstructorTest` | 13 | 0 | 0 | 0 |
| `HypothesisSuccessorActivationTest` | 7 | 0 | 0 | 0 |
| `HypothesisFormationStage2Test` | 7 | 0 | 0 | 0 |
| `HypothesisFormationStage2ControlsTest` | 10 | 0 | 0 | 0 |
| `HypothesisFormationMatchedReacceptanceTest` (untouched) | 7 | 0 | 0 | 0 |
| `HypothesisFormationServedTest` (untouched) | 8 | 0 | 0 | 1 (its own RED switch) |
| `Crj01Ea1AcceptanceTest` (untouched) | 14 | 0 | 0 | 0 |
| **total** | **66** | **0** | **0** | **1** |

Evidence manifest `/commission/evidence/crj01-hf-stage2-final/MANIFEST.sha256`: **14 of 14 OK**.
`git status --porcelain` shows **only untracked files**; `git diff --stat` is **empty** — no existing
tracked file was modified, and the Stage 1 matched controls are intact.

## 2. The measured result

Arms, under identical evidence (7 probes of a budget of 8; the fifth probe is mechanism-chosen and
reported) and untouched evaluation corners P1/P8, scored prediction-only after a restart:

| | A well-specified | B misspecified, no expansion | C + bounded construction | D + blind enumeration |
|---|---|---|---|---|
| verdict | ABSENT | DECLARED | DECLARED | DECLARED |
| forms | – | – | **120 composed**, 161 derivations | **861 examined**, no derivation record |
| candidates | 1 | 1 | 11 → 2 after validation | 11 → 2 after validation |
| promotion | – | – | ACTIVATED v4, parent v3, epoch e1, model id unchanged | identical |
| **P1** (truth `true`) | CORRECT | **INCORRECT** | **ABSTAINED** | **ABSTAINED** |
| **P8** (truth `false`) | CORRECT | CORRECT | CORRECT | CORRECT |

Controls: **8 PASS, 1 FAIL, 1 NOT_EXECUTED.**

* **FAIL — control 2 (persistent environmental change).** The regime change entered; no verdict was
  declared, the model stayed in epoch `e1`, it is **wrong at the observed corners P2 and P3**, and
  the reserved evaluation is regime-invariant, so its CORRECT/CORRECT scoring carries no
  information. A real misspecification went undetected.
* **NOT_EXECUTED — control 3 (transient erroneous observation).** No verdict, so nothing was
  promoted and the pre-registered property cannot fail. The corrupted act stands REJECTED; the
  evaluation is P1 INCORRECT / P8 CORRECT.
* **PASS — control 6 (a rule outside the generator's expressivity), after correcting the
  acquisition.** With the remaining authorised probe spent on the permitted corner that had been
  requested, served and never probed, the construction yields 3 candidates, none of them the truth,
  validation leaves **0** survivors and the mechanism returns
  `ABSTAINED_NO_SUPPORTED_CANDIDATE` — writing no successor. Probes 8 of 8.
* **PASS — control 5, genuinely under-determined** (a validation corner withheld): 5 survivors
  promoted, and the model abstained at **both** reserved corners.

## 3. The independent review, and what it changed

An independent adversarial review returned **not acceptable as evidence** with three blockers. All
three were corrected and re-measured:

1. arm D's column was arm C's numbers — arm D now promotes **its own** baseline candidates;
2. the "structural" diagnosis of control 6 was **refuted by the milestone's own rows** and was
   retracted; the control passes once the permitted evidence is actually taken;
3. the failing-control count was wrong and is now 8 / 1 / 1.

Further corrections, all re-measured: control 3's vacuous pass, control 5's duplication of control 1,
control 2's concealed false negative and missing epoch, control 4's world identity, the fifth probe,
`evidence_used = 5`, and a 10-of-8 budget overrun in the keyless companion row. Production
corrections: `Construction.triggered` semantics, a 30-variable domain bound, a replay guard that
compares truth tables rather than identifiers, and two javadoc claims that overstated the code.

## 4. What this does not prove

* No superiority and no generalisation: one synthetic world, authored for this programme; the
  instrument is DEV evidence and the run is not blind.
* The witness channel's independence is declared, not verified; in the control arms the witness reads
  the same table the world answers from, and in control 4 it is corrupted together with the channel.
* The separation of arms C and D is a separation of work and provenance, not of reach; of the three
  pre-registered comparison dimensions only the forms examined separates them.
* The successor's stored state is a faithful copy of the kernel's rule, not cross-checked against
  the kernel's own recomputation.

## 5. What was NOT done

* **No commit, no push, no merge, no production deploy.** The worktree's git directory
  (`/commission/repo/.git/worktrees/hf-stage2`) is not writable from this sandbox, so every change is
  **untracked** and committing is the host's step. The new files are bundled at
  `/commission/evidence/hf-stage2-patch/hf-stage2-new-files.tgz`
  (sha256 `fd0b82d003372979997b00f356100254a9ce9c4eb3441e5a053f39e9ea127fdd`).
* No full `matrix-core` suite (OD-041 not assumed); no other module; no ShellCheck or trufflehog (no
  network, no tool — the inherited global ShellCheck diagnostics are out of scope).
* No production change to any existing file, no frozen zone, no new production witness authority, no
  general synthesis framework. The new production package has **no production caller** — the
  promotion is reachable only from a test harness.

## 6. Unfulfilled gates

1. **Control 2 fails** — a persistent environmental change is not detected, and the reserved
   evaluation cannot see it. This is the milestone's most important negative result.
2. **Control 3 is not executed** — its property cannot fail as specified.
3. **The coverage-before-promotion rule is a harness policy, not a mechanism property.** The measured
   acquisition gap — a corner that is requested and served but never probed, with budget left
   unspent — is real and unfixed in production.
4. **The successor candidate set is not persisted as a catalogue.**
5. **The stored successor state is not cross-checked against the kernel's own computation.**
6. **No PR and no verified `develop` SHA** for this milestone.

## 7. Evidence

| what | where |
|---|---|
| the milestone account (corrected) | `/commission/evidence/TERMINAL-hf-stage2.md` |
| the pre-registration (frozen before execution) | `docs-v2/engineering/CRJ-01-HF-STAGE2-PREREGISTRATION.md` |
| the checkpoint | `docs-v2/engineering/CRJ-01-HF-STAGE2-CHECKPOINT.md` |
| the arms rows | `/commission/evidence/crj01-hf-stage2-final/CRJ-01-HF-STAGE2-ROWS.json` |
| the controls rows | `/commission/evidence/crj01-hf-stage2-final/CRJ-01-HF-STAGE2-CONTROLS-ROWS.json` |
| the pre-committed validation predictions | `/commission/evidence/crj01-hf-stage2-final/committed-hf-arm-{c,d}-*.json` |
| the JUnit XML of all seven scopes | `/commission/evidence/crj01-hf-stage2-final/TEST-*.xml` |
| the manifest (14 of 14 OK) | `/commission/evidence/crj01-hf-stage2-final/MANIFEST.sha256` |
| the new files, bundled for the host's commit | `/commission/evidence/hf-stage2-patch/hf-stage2-new-files.tgz` |

## 8. The next scientific decision

On the untouched evaluation the bounded construction avoided a wrong answer that the same prior
without expansion gave, and it abstains where its retained candidates disagree and where its bounds
cannot reach the truth. But a persistent change of the world is not detected at all, and that failure
is invisible to an evaluation whose reserved corners do not move. The question this hands to
CAUSAL-REASONING and CAULDRON is therefore not "can MATRIX construct a hypothesis?" — it can,
measurably, and it abstains when it should — but **what makes a change of the world visible to a
model whose evaluation corners did not move**.
