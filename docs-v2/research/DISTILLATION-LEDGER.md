# Reading a MATRIX distillation record

**Status:** `RESEARCH` · 28 December 2026

A teacher can give several answers for the same input. Each answer has its
own Boolean table. The question for a reader is how often each table agrees
with its teacher on inputs it did not see during fitting.

## What a new measurement means

1. Project the input onto the bits the table can read. Collapse duplicate
   keys in capture order. Two conflicting labels for one key invalidate the
   run, including collisions caused by projection.
2. Keep the whole activation vector together. Use the first 70% of distinct
   keys for training, rounded down with at least one key. Hold out the rest
   for **every** coordinate. Strictly greater than the chosen threshold means
   true. A coordinate never trains on a key used to score another coordinate.
3. For output `i`, divide `evaluation.matches[i]` by `evaluation.unseenKeys`.
   A measured zero means every answer was wrong. A missing score means the
   run cannot establish agreement. The mean weights coordinates equally.

For example, if the expected vector on the one unseen key is `[1, 0]` and
the tables return `[0, 0]`, the scores are 0 and 1. The mean of 0.5 hides a
complete failure on the first output. The current table leaves every unseen
cell false. Compare it with always predicting false before attributing a
score to learning. See [EXP-009B](reports/EXP-009-report.md).

| Status | Meaning | Result |
|---|---|---|
| `MEASURED` | At least one training key and one separate evaluation key | Per-output counts. A measurement alone grants no new authority. |
| `INSUFFICIENT` | Only one distinct key | No score or registry entry |
| `CONFLICTING_LABELS` | One key has different thresholded labels | No score or registry entry |
| `NOT_EVALUATED` | Metadata or token ingestion without a teacher comparison | No score |

## Which path wrote the evidence?

- `DistillationPipeline` registers measured tables under identifiers ending
  in `/split-v2/<index>`. Existing identifiers remain intact. Provenance
  includes the coordinate, split sizes and matches. This in-memory registry
  and the on-disk ledger have different lifetimes.
- `TrueDistillationFactory` appends NDJSON. Its input projection uses the low
  20 bits of one word or of the Java array hash for multiword inputs. It
  records the ordered counts and a digest of the fitted structures. Capture
  count and distinct training keys can differ. The legacy field `inputBits`
  counts source **bytes** in this writer. `ModelToMatrix` records ingestion
  without a teacher comparison.
- Older three-field usage rows count towards runs, bytes and sample counts
  only. The summary reports `usage_only_runs`. They never enter either mean.
- Complete rows without `evaluation` keep their historical values. Only those rows
  contribute to `mean_eval_delta`. Only measured new rows contribute to
  `held_out_mean` and `held_out_runs`. Invalid rows remain on disk. The
  reader marks a partial summary and reports how many it skipped.
- The offline ONNX adapter accepts one output tensor with one row per input.
  A vector retains its coordinates. The activation sidecar selects the first
  layer tensor in each record. A failed real teacher does not select a
  synthetic replacement.

## Historical RECON-W5 example · 27 September 2026

The following run predates separate scores. Registry growth shows how many
artifacts were stored. It cannot establish a gain from combining teachers.

| Source   | Pattern | inputBits | samples | fidelity | durationMs | registry size |
|----------|---------|-----------|---------|----------|-------------|----------------|
| source-A | and     | 8         | 16      | 1.0000   | 17          | 1              |
| source-B | or      | 8         | 16      | 1.0000   | 0           | (after A+B) 2  |

The historical rows below keep the original field names and precision.

## Sample Entries (Run on 2026-09-27)

```
{"sourceId":"source-A","datasetOrPattern":"and","inputBits":8,"samplesUsed":16,"hdcPromoted":0,"birClausesSynthesized":1,"tsetlinLiterals":0,"fidelity":1.0000,"durationMs":17,"timestampMs":1790501351836,"artifactHash":"8b697655"}
{"sourceId":"source-B","datasetOrPattern":"or","inputBits":8,"samplesUsed":16,"hdcPromoted":0,"birClausesSynthesized":1,"tsetlinLiterals":0,"fidelity":1.0000,"durationMs":0,"timestampMs":1790501351837,"artifactHash":"b1420cf5"}
```

## Two teachers on a common panel

`SuperAdditivityStudy` uses five held-out keys with two required answers
per key (AND and OR). A missing task gets no credit. Each arm has ten
obligations. The first teacher alone answered 5 correctly, the second 0,
and the two together 5. The combined arm uses its own per-output counts.
The registry grew from one table to two with zero gain over the stronger
arm. These synthetic results measure coverage and agreement only.

## Open questions

A combined system still needs a comparison against each individual teacher
on the same unseen tasks. The experiment must report positive and negative
labels separately, account for projection collisions and test what happens
when the teachers disagree. No result here establishes generalization,
energy savings or permission to execute a learned action.
