# Stage 2 control 2 measurement timing

The frozen persistent environmental change control retains its FAIL grade. A replay against develop at `befe5d51` matched the historical acquisition, occurrence standings, family verdict and probe count. At the only post-trigger assignment that separated the two regimes, the primary instrument reported true.

The diagnostic compares two witness configurations on the same seven-probe trace. The first witness copies the initial truth table, measures false at the separating occurrence and leaves it REJECTED. The second reads the current regime of the synthetic world, measures true and leaves it ADMITTED. Both measurements are linked to the occurrence by the persisted attestation. The second configuration isolates measurement timing under the laboratory assumptions. Its access to the synthetic world does not establish production independence or successful regime detection.

Run the diagnostic from the repository root:

```bash
flock /tmp/gradle-matrix.lock ./gradlew --offline --no-daemon --max-workers=1 :matrix-core:test --rerun --tests '*HypothesisFormationStage2ControlsTest.diagnosticControl2WitnessTracksTheOccurrenceOrContradictsIt' --console=plain
```

The retained JUnit XML records one test, zero failures, zero errors and zero skips. The diagnostic altered neither the original fixture nor its expectations. No full regression, sealed evaluation or benchmark was run.
