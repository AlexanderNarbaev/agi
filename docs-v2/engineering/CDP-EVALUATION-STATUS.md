# Can the evaluator verify the evidence it receives?

**2026-12-28 · COG-01 and COG-04 · DEV only.** The experiments use the
public domain A split and synthetic fixtures. The independent comparison in
[CRJ-01](CRJ-01-PROTOCOL.md) remains open. No sealed material was read.

## What changed

The earlier evaluator checked the number of cited IDs. On copies of the
public record we replaced one ID in each of 27 observations with a claimed
match. In one pass the substitute referred to another document containing
the same proposition. In another pass it belonged to a different workspace.
The old reader accepted **54 of 54** substitutions. The new reader accepts
**0 of 54**. This tests the reader. It does not imply that any published
observation was altered.

For each arm the reader now reconstructs the claim IDs from that workspace,
the document digest and the literal proposition. Repeated IDs earn credit
once. In the archive this bounds possible matches from above. Earlier rows
lack the served citation text and source, so those facts cannot be recovered
from the archive alone. A matching refutation label cannot stand in for
evidence from a required source.

New DEV drafts use `served-evidence-v1`. They retain the input to the
oracle, including cited claims and refuting sources. The reader checks those
against the counters and observed dispositions before computing summaries.
The round trip preserved all 36 rows. Changing just the citation text or
source withheld the comparison. Unknown formats and missing observations
on measured rows fail to load. The public split, evidence and oracle remain
unchanged. A self-consistent file alone cannot authenticate its producer.

## Offline review for the evaluator

The public manifest reader needs no private files. A separate test-classpath
command lets the evaluator cross-check an offline copy in an isolated
environment. Use only disposable synthetic fixtures in a developer checkout.
Keep private inputs, copies, logs and the SQLite database with the evaluator.
Run with the matrix-core test runtime classpath after `:matrix-core:testClasses`.

```sh
java -cp "$TEST_RUNTIME_CLASSPATH" io.matrix.crj.runner.Crj01PilotReview \
  "$INPUT" "$FRESH_SCRATCH"
```

Use an existing input directory and a new sibling directory on a POSIX
filesystem. The caller controls the parent and keeps input files stable.
The tool refuses an existing destination. It creates a private directory
with mode 0700 and leaves the workspace there for inspection.

| Input | Check |
|---|---|
| `manifest.json`, `receipt.json` | Validate the public record and local lamp cross-check before reading private cases. |
| `dataset.json` | Compare the entire file and the compact UTF-8 `cases` array followed by LF. Check version, seed and workspace. Include all five exclusion histories. |
| `corpus-manifest.json` | Check the file digest and each entry's name, format, language, attribution, licence, URLs, revision, access date, length and SHA-256. |
| Documents named by lowercase SHA-256 | Import these bytes in a fresh workspace. Check both the declared set and what the importer actually retained. Check each span against the bytes, claim, source and supporting evidence. |
| Remaining nine pins | Read `GENERATOR`, `ORACLE_A`, `ORACLE_B`, `HELD_OUT_VALIDATION_RULES`, `SCORER`, `METRIC_SCHEMA`, `SELECTION_RULES`, `PROTOCOL` and `NEGATIVE_CONTROLS` as opaque files. No supplied program runs. |

The [fixture builder](../../matrix-core/src/test/java/io/matrix/crj/runner/Crj01EvaluationReviewTest.java)
shows the record shapes. Each file has the document importer's size limit.
A clean fixture printed `INPUTS_CONSISTENT_ONLY`. Reusing scratch and
changing the scorer each failed in a separate process. The tests also
exercise training overlap, an omitted imported document, missing or foreign
support, malformed history and changes to all twelve pins.

## Evidence and remaining work

[Source and XML digests](evidence/cdp-native/evaluator.json) preserve five
initial failures. The corrected run passed 93 cases in 28 JUnit XML files
with no failures, errors or skips. Run in a disposable checkout with JDK 25.

```sh
./gradlew --no-parallel --max-workers=1 -PincludeIntegration :matrix-core:test --rerun-tasks \
  --tests 'io.matrix.crj.evidence.*' --tests 'io.matrix.crj.runner.*' \
  --tests 'io.matrix.crj.corpus.*' --tests 'io.matrix.crj.microworld.*' \
  --tests 'io.matrix.knowledge.CRJ01H2ServedTransferTest' \
  --tests 'io.matrix.knowledge.SourceRevisionSelectionTest'
python3 -B scripts/check_cdp_evidence.py
```

The evaluation owner still has to establish role isolation, third-corpus
provenance and licensing, coverage of prior exposures, the order of
publication and execution, and the link from reviewed code to executed
binaries. An independent two-domain run must measure transfer against both
baselines with the preregistered budgets. These controls establish no gain
from learning and grant no authority to publish or serve a new procedure.
