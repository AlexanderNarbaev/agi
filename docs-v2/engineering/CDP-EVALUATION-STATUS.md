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

## First request after restart

**COG-02 and COG-04 · public H2 only · 28 December 2026.** Each of the
[42 observations](evidence/cdp-native/isolated-h2.json) used a fresh SQLite
database and output directory. The workspace label, corpus, two recorded
episodes and five validation questions were constant. The learner could use
both episodes only in the last two rows. The test excluded the seven probes
from promotion and reopened both stores before the probe. Only the primed
control requested its own answer earlier. The order rotated by question.

| Method | New H2-A08–12 | Outside H2-A13–14 | Verified files | Median elapsed ms | Median thread CPU ms |
|---|---:|---:|---:|---:|---:|
| Reference | 5/5 | 2/2 | 7 | 6.011 | 6.014 |
| Replay on first request | 0/5 | 0/2 | 0 | 1.591 | 1.594 |
| Replay after a reference write | 5/5 | 2/2 | 7 | 1.517 | 1.520 |
| Planner with no episodes admitted | 5/5 | 2/2 | 7 | 5.974 | 5.976 |
| Forced procedure | 5/5 | 0/2 | 5 | 7.884 | 7.887 |
| Planner with both admitted | 5/5 | 2/2 | 7 | 8.183 | 8.186 |

The new cases include three direct questions and two premise checks.
H2-A11 rejects a refuted premise. H2-A12 marks the background assumption
unsupported and answers the independent question. Each 0 above represents
a recorded refusal (HTTP 422). The planner used the learned method on the
five new cases and the reference on both outside cases. Its files matched
those of the selected method byte for byte. The failed first assertion
incorrectly required a write from the forced method outside its scope.
The corrected test requires the refusal and keeps it in the denominator.

The test re-read 33 files, including seven replays, and checked 87 citation
occurrences against current claims, their status, sources and supporting
links. It also checked the question, disposition and relevant gold or
refusal in the report. In the six ordinary answers, 68 of 83 plain paragraphs
did not equal any proposition cited in that report. This is a literal coverage
diagnostic. It cannot tell whether an unmatched paragraph is false or a
valid paraphrase. The [architecture review](CDP-ARCHITECTURE-REVIEW.md#first-request-after-restart)
gives an example. This does not change the oracle or the historical H2 result.

Each median covers seven calls, including refusals, timed around the Java
journey only. Thread CPU includes reading the elapsed clock. Import, training,
restart, priming and the extra file checks were outside the timed region.
The route received the same DEV estimates as the arm runner (30,000 ms each
for elapsed and CPU time, zero for the memory and search fields). These are
advisory. This single run cannot establish a speed advantage or an end-to-end
cost bound. The process used Linux x86-64, Ryzen 9 9955HX, Temurin 25.0.5.1,
four active processors and one Gradle worker.

Run the command above with the additional filter
`--tests 'io.matrix.knowledge.CRJ01H2IsolatedTransferTest'` on the same
Gradle invocation. All 94 cases in 29 JUnit XML files passed. The
[fixture](../../matrix-core/src/test/java/io/matrix/knowledge/CRJ01H2IsolatedTransferTest.java)
retains the synthetic Markdown files beside `CRJ-01-H2-ISOLATED.json` in a
new directory under `matrix-core/build/crj01/dev/`. The independent
two-domain study remains open.

## Can the reader locate a cited sentence?

**Public H2 · 28 December 2026.** All 59 imported claims had a supporting
excerpt and a unique literal match in their own file. Following the stored
location gave a different result. **22 ranges ended one code point beyond
the extracted text.** The other 37 identified a larger passage containing
the sentence. None identified just the sentence.

| Document | Claims | Within a larger passage | End past the text |
|---|---:|---:|---:|
| Magnetic anomalies | 18 | 13 | 5 |
| Spreading rate | 18 | 12 | 6 |
| Deep trenches | 11 | 6 | 5 |
| Hydrothermal vents | 12 | 6 | 6 |

The [reimport test](../../matrix-core/src/test/java/io/matrix/crj/evidence/CRJ01H2ClaimLocationsTest.java)
checked the four public file digests, used the same workspace name in a
separate SQLite database and reopened it. Every reading survived reopening.
The [record](evidence/cdp-native/h2-locations.json) associates each claim
with a source, its stored interval and the unique interval found by reading
the normalized text. The latter is a diagnostic. It never replaces a stored
value. A missing phrase or multiple occurrences yield no unique interval.

We joined these records to the [42 requests](#first-request-after-restart)
by claim ID, source ID, proposition and standing. The 87 citations referred
to 17 distinct claims. Four claims accounted for **23 references** with
an out-of-bounds interval. The ordinary planner had **5 such references
among 19**. Two occurred in H2-A11 and one each in H2-A12, A13 and A14.
These counts concern stored locations in a separate reimport. The Markdown
lists claims and source names. It does not expose these numerical offsets.

### How to reproduce the check

Run the same Gradle command as for the first request after restart. The
evidence filter includes the new test. It writes `CRJ-01-H2-LOCATIONS.json`
in a separate DEV directory. On the recorded run all 106 tests in 31 JUnit
XML files passed. The reimport draft matched a separate direct JUnit run
byte for byte. The 42 readings matched the previous run after excluding
timing. All 33 Markdown files matched byte for byte.

Run `python3 -B scripts/check_cdp_evidence.py` to check the compact record
against the public files. The verifier reconstructs the workspace IDs and
reads each sentence at the recorded literal interval. With retained local
artifacts it also checks the XML, the original and repeated drafts and the
reimport. The earlier scores and the criteria of CRJ-01 stay unchanged.

### Why the units matter

The pilot's `startByte` addresses the original UTF-8 file. The stored
[character contract](../../matrix-core/src/main/java/io/matrix/contract/Provenance.java)
counts Unicode code points after text extraction with an exclusive end.
For example, after normalizing a heading with a tower emoji, blank lines
and CRLF, the [Unicode control](../../matrix-core/src/test/java/io/matrix/crj/evidence/ClaimLocationReviewTest.java)
puts its sentence at [5, 10). Counting UTF-16 units instead gives [6, 12).
These four public documents alone cannot distinguish those conventions.

The [extractor](../../matrix-core/src/main/java/io/matrix/knowledge/acquisition/TextDocumentExtractor.java)
counts an extra newline after the final line. It also counts Java string
units. The [claim extractor](../../matrix-core/src/main/java/io/matrix/knowledge/acquisition/ClaimExtractor.java)
passes the enclosing segment to each sentence. Correcting future coordinates,
interpreting old records and verifying the source for each paragraph remain
separate tasks. The open [audit question](../governance/OPEN-QUESTIONS.md#q-w50-02--the-import-stores-the-source-text-as-the-source-excerpt-and-the-audit-trace-of-an-imported-claim-does-not-carry-the-byte-offset-of-the-quoted-span)
also asks whether to retain original byte positions.
