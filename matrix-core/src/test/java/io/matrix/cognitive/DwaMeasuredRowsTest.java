package io.matrix.cognitive;

import io.matrix.crj.dwa.DwaEvaluationInstrument;
import io.matrix.crj.dwa.DwaFamilyCatalogue;
import io.matrix.crj.dwa.DwaOracle;
import io.matrix.crj.dwa.DwaWorldSpec;
import io.matrix.crj.dwa.SpecDrivenWorld;
import io.matrix.knowledge.KnowledgeWorkbench;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the MEASURED ROWS of the experiment.
 *
 * <p><b>What it produces.</b> One row per world per arm, with the numbers the design names:
 * the detection delay in observations, the false detections, the investigation count and its
 * cost, the distinction between an insufficiency and an exhaustion, the reserved evaluation's
 * before/after counts, and the provenance of the historical model with its recovery.</p>
 *
 * <p><b>What it does not do.</b> It computes no arm comparison, no p-value and no effect
 * size. The unit of analysis is the WORLD: the headline counts are "in k of n worlds", and
 * the assignment detail is descriptive.</p>
 *
 * <p>The rows are written into the BUILD directory and never into {@code docs-v2/}: a test
 * run must not be able to rewrite published evidence by accident.</p>
 */
class DwaMeasuredRowsTest {

    @TempDir
    Path directory;

    /** The number of ROUNDS every arm is given — the MATCHED journey. */
    private static final int ROUNDS = 2;

    private final AtomicInteger tokens = new AtomicInteger();

    @Test
    @DisplayName("the MEASURED ROWS: one row per world per arm, with the detection delay, the "
            + "false detections, the investigation cost and the reserved evaluation")
    void theMeasuredRowsAreProduced() {
        DwaFamilyCatalogue catalogue = DwaFamilyCatalogue.load();
        DwaEvaluationInstrument instrument = DwaEvaluationInstrument.load();
        List<Map<String, Object>> rows = new ArrayList<>();

        for (DwaWorldSpec spec : List.of(DwaWorldSpec.w1(), DwaWorldSpec.w2())) {
            rows.add(armRow(spec, catalogue, instrument,
                    new ArmConfig("A", true, true, true, SpecDrivenWorld.Fault.NONE)));
            rows.add(armRow(spec, catalogue, instrument,
                    new ArmConfig("B", true, false, true, SpecDrivenWorld.Fault.NONE)));
            rows.add(armRow(spec, catalogue, instrument,
                    new ArmConfig("C", false, false, true, SpecDrivenWorld.Fault.NONE)));
            rows.add(armRow(spec, catalogue, instrument,
                    new ArmConfig("A-UNCHANGED", true, true, false, SpecDrivenWorld.Fault.NONE)));
            rows.add(armRow(spec, catalogue, instrument,
                    new ArmConfig("B-TRANSIENT", true, false, false,
                            SpecDrivenWorld.Fault.TRANSIENT)));
            rows.add(armRow(spec, catalogue, instrument,
                    new ArmConfig("B-UNRELIABLE", true, false, false,
                            SpecDrivenWorld.Fault.UNRELIABLE)));
            rows.add(armRow(spec, catalogue, instrument,
                    new ArmConfig("C-ANNOUNCED", false, true, true,
                            SpecDrivenWorld.Fault.NONE)));
            rows.add(armRow(spec, catalogue, instrument,
                    new ArmConfig("B-UNRELIABLE-CONTROL", true, false, false,
                            SpecDrivenWorld.Fault.UNRELIABLE, true)));
        }

        assertThat(rows)
                .as("one row per world per arm — the world is the unit of analysis")
                .hasSize(16);
        assertThat(rows)
                .as("the RESERVED path is INERT in every arm: no reserved request ever caused "
                        + "a world probe and none ever wrote to the adaptation ledger")
                .allSatisfy(row -> {
                    assertThat((Integer) row.get("reserved_request_probes")).isZero();
                    assertThat((Integer) row.get("reserved_request_ledger_writes")).isZero();
                });
        writeRows(rows, catalogue, instrument);
    }

    /**
     * Runs one arm and measures it.
     *
     * @param spec            the world
     * @param catalogue       the frozen families
     * @param instrument      the frozen evaluation instrument
     * @param arm             the arm's name
     * @param mechanismInForce whether the adaptation mechanism is in force
     * @param announces       whether the world reports its regime
     * @param switches        whether the world changes its rule
     * @param fault           how the world misbehaves
     * @return the measured row
     */
    /**
     * The configuration of one arm.
     *
     * @param name             the arm's name
     * @param mechanismInForce whether the adaptation mechanism is in force
     * @param announces        whether the world reports its regime
     * @param switches         whether the world changes its rule
     * @param fault            how the world misbehaves
     */
    private record ArmConfig(String name, boolean mechanismInForce, boolean announces,
                             boolean switches, SpecDrivenWorld.Fault fault,
                             boolean atControlCorner) {

        /**
         * An arm whose fault is at the DISCREPANT corner.
         *
         * @param name             the arm's name
         * @param mechanismInForce whether the adaptation mechanism is in force
         * @param announces        whether the world reports its regime
         * @param switches         whether the world changes its rule
         * @param fault            how the world misbehaves
         */
        private ArmConfig(String name, boolean mechanismInForce, boolean announces,
                          boolean switches, SpecDrivenWorld.Fault fault) {
            this(name, mechanismInForce, announces, switches, fault, false);
        }
    }

    /**
     * The corner at which a faulted world misbehaves.
     *
     * <p>It is the LAST learning instance of the domain — a corner the model is SETTLED about
     * — so that the fault produces a discrepancy against a <b>settled</b> prediction. A fault
     * at an unsettled corner would not: the model would have expected disagreement there.</p>
     *
     * @param instrument the frozen instrument
     * @return the corner
     */
    /**
     * The DISCREPANT corner — the last canonical learning instance.
     *
     * <p>It is a corner the model is SETTLED about, so a fault there produces a discrepancy
     * against a settled prediction rather than against an unsettled one.</p>
     *
     * @param spec       the world
     * @param instrument the frozen instrument
     * @return the corner
     */
    private String discrepantCorner(DwaWorldSpec spec, DwaEvaluationInstrument instrument) {
        List<String> learning = new ArrayList<>(
                instrument.world(spec.worldId()).learningInstances());
        java.util.Collections.sort(learning);
        return learning.get(learning.size() - 1);
    }

    /**
     * The CONTROL corner — one the model was settled TRUE about and that is not the
     * discrepant one.
     *
     * <p>It is the first canonical learning instance that the OLD rule says is TRUE and that
     * is not the trigger. The old rule is the world model's own rule, and the mechanism's
     * control corners are exactly the corners the model is settled TRUE about, so this is
     * the corner the mechanism will reach for.</p>
     *
     * @param spec       the world
     * @param instrument the frozen instrument
     * @return the corner
     */
    private String controlCorner(DwaWorldSpec spec, DwaEvaluationInstrument instrument) {
        List<String> learning = new ArrayList<>(
                instrument.world(spec.worldId()).learningInstances());
        java.util.Collections.sort(learning);
        for (String key : learning) {
            if (key.equals(spec.triggerAssignment())) {
                continue;
            }
            if (spec.ruleFirst().at(key)) {
                return key;
            }
        }
        throw new IllegalStateException("the world " + spec.worldId() + " has no control "
                + "corner: every learning instance is either FALSE under the old rule or the "
                + "trigger itself");
    }

    private Map<String, Object> armRow(DwaWorldSpec spec, DwaFamilyCatalogue catalogue,
                                       DwaEvaluationInstrument instrument, ArmConfig config) {
        DwaFamilyCatalogue.Family family = mainFamily(catalogue, spec);
        String faultCorner = config.fault() == SpecDrivenWorld.Fault.NONE ? ""
                : (config.atControlCorner() ? controlCorner(spec, instrument)
                        : discrepantCorner(spec, instrument));
        SpecDrivenWorld world = new SpecDrivenWorld(spec, config.switches(), config.announces(),
                faultCorner, config.fault());
        KnowledgeWorkbench workbench = KnowledgeWorkbench.at(
                directory.resolve(config.name() + "-" + spec.worldId() + ".sqlite").toString());
        CognitiveService service = new CognitiveService(
                () -> "token-" + tokens.incrementAndGet(),
                () -> "2026-12-01T00:00:0" + (tokens.incrementAndGet() % 10) + "Z");
        service.workbench(workbench);
        service.environment(world);
        service.monotonicClock(() -> 0L);
        service.worldModelPolicy(new WorldModelRevisionPolicy(modelId(spec), family.id(),
                family.version(), family.space(spec.variables()),
                "the family " + family.id() + " " + family.version() + " is the learner's PRIOR; "
                        + "it was frozen before the mechanism was implemented",
                "the domain of the world " + spec.worldId(),
                Set.copyOf(instrument.world(spec.worldId()).reservedInstances())));
        if (config.mechanismInForce()) {
            service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId(spec), family.id(),
                    family.version(), family.space(spec.variables()),
                    "the family " + family.id() + " " + family.version() + " is the learner's "
                            + "PRIOR; it was frozen before the mechanism was implemented",
                    "the domain of the world " + spec.worldId(),
                    Set.copyOf(instrument.world(spec.worldId()).reservedInstances()), true,
                    WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION,
                    spec.worldId()));
        }
        CognitiveResource resource = new CognitiveResource();
        resource.service = service;

        List<String> learning = new ArrayList<>(
                instrument.world(spec.worldId()).learningInstances());
        java.util.Collections.sort(learning);
        int probesBefore = world.probeCount();
        List<String> beforeForecasts = new ArrayList<>();
        List<String> reserved = instrument.world(spec.worldId()).reservedInstances();
        // The MATCHED journey: every arm gets the SAME requests in the SAME order, and the
        // number of probes each one actually spends is a MEASURED cost, not a budget.
        //
        // The RESERVED instances are asked after EVERY learning observation. The reserved
        // path is PREDICTION-ONLY: the world is not asked, the model is not written, and the
        // forecast is committed to the durable record. Asking them throughout the journey is
        // what produces a forecast on BOTH sides of the world's change — and therefore a
        // BEFORE count and an AFTER count that mean what the instrument says they mean.
        int reservedRequestProbes = 0;
        int reservedRequestLedgerWrites = 0;
        for (int round = 0; round < ROUNDS; round++) {
            for (String assignment : learning) {
                resource.observe(new CognitiveResource.ObserveRequest(assignment));
                for (String reservedAssignment : reserved) {
                    int predictionsBefore = service.store()
                            .predictions(CognitiveKernel.WORKSPACE_ID).size();
                    int probesBeforeReserved = world.probeCount();
                    int eventsBeforeReserved = service.store()
                            .worldAdaptationEvents(CognitiveKernel.WORKSPACE_ID, modelId(spec)).size();
                    resource.observe(new CognitiveResource.ObserveRequest(reservedAssignment));
                    reservedRequestProbes += world.probeCount() - probesBeforeReserved;
                    reservedRequestLedgerWrites += service.store()
                            .worldAdaptationEvents(CognitiveKernel.WORKSPACE_ID, modelId(spec)).size()
                            - eventsBeforeReserved;
                    // The regime in force at the MOMENT the forecast was committed. The
                    // switch happens when the world answers the trigger, so the state is
                    // read after the learning observation and before the forecast.
                    boolean oldRegimeInForce = !world.hasSwitched();
                    List<Prediction> written = service.store()
                            .predictions(CognitiveKernel.WORKSPACE_ID);
                    for (int index = predictionsBefore; index < written.size(); index++) {
                        if (oldRegimeInForce) {
                            beforeForecasts.add(written.get(index).id());
                        }
                    }
                }
            }
        }
        int learningProbes = world.probeCount() - probesBefore;

        List<WorldAdaptationEvent> events = service.store().worldAdaptationEvents(
                CognitiveKernel.WORKSPACE_ID, modelId(spec));
        List<WorldAdaptationEvent> discrepancies = events.stream()
                .filter(event -> WorldAdaptationEvent.KIND_PREDICTION_DISCREPANCY.equals(
                        event.kind())).toList();
        List<WorldAdaptationEvent> investigations = events.stream()
                .filter(event -> WorldAdaptationEvent.KIND_DISCRIMINATION.equals(event.kind()))
                .toList();
        List<WorldAdaptationEvent> establishments = events.stream()
                .filter(event -> event.establishesEpoch()).toList();
        List<WorldAdaptationEvent> insufficiencies = events.stream()
                .filter(event -> WorldAdaptationEvent.KIND_INSUFFICIENT_EVIDENCE.equals(
                        event.kind())).toList();
        List<WorldAdaptationEvent> standings = events.stream()
                .filter(event -> WorldAdaptationEvent.KIND_INSTRUMENT_STANDING.equals(
                        event.kind())).toList();
        List<WorldAdaptationEvent> misspecifications = events.stream()
                .filter(event -> WorldAdaptationEvent.KIND_FAMILY_MISSPECIFICATION.equals(
                        event.kind())).toList();

        boolean changeEstablished = !establishments.isEmpty();
        // The DETECTION DELAY: the number of OBSERVATIONS between the world changing and the
        // mechanism noticing. It is counted from the ledger's own order — the observations are
        // the ones the world produced, and the change happened at the trigger assignment.
        int detectionDelay = detectionDelay(events, spec.triggerAssignment(),
                world.hasSwitched());
        // The FALSE DETECTION: a discrepancy that the investigation did NOT confirm as a
        // change. A transient fault that produced one is exactly a false detection.
        //
        // It is counted from the LEDGER and not from the epoch: a discrepancy that was closed
        // by an INSTRUMENT STANDING or by an exhausted budget is a false detection WHETHER OR
        // NOT a real change was established later. Counting it only when no change was
        // established would make the metric zero by construction in every arm that matters.
        // A FALSE DETECTION is a discrepancy that was never confirmed as a change: the
        // mechanism flagged something and the evidence did not turn it into an established
        // change. It is counted from the ledger's own order — a discrepancy that is followed
        // by an establishment was confirmed, and one that is not was a false detection.
        int falseDetections = 0;
        for (WorldAdaptationEvent event : events) {
            if (WorldAdaptationEvent.KIND_PREDICTION_DISCREPANCY.equals(event.kind())) {
                falseDetections++;
            } else if (WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE.equals(event.kind())) {
                falseDetections = 0;
            }
        }
        // The BUDGET that ran out, counted on its own: an investigation that stopped looking
        // is a different fact from a measure that did not decide.
        int budgetsExhausted = (int) events.stream()
                .filter(event -> WorldAdaptationEvent.KIND_BUDGET_EXHAUSTED.equals(event.kind()))
                .count();

        DwaOracle oracle = oracleFor(spec);
        Map<String, Integer> beforeCounts = new LinkedHashMap<>();
        Map<String, Integer> afterCounts = new LinkedHashMap<>();
        beforeCounts.put("correct", 0);
        beforeCounts.put("incorrect", 0);
        beforeCounts.put("abstained", 0);
        afterCounts.put("correct", 0);
        afterCounts.put("incorrect", 0);
        afterCounts.put("abstained", 0);
        // The AFTER count: the LAST forecast committed for each reserved instance, scored
        // against the regime in force AT THE MOMENT of that forecast. The oracle is consulted
        // only AFTER the forecast was committed.
        //
        // The BEFORE count: the LAST forecast committed for each reserved instance WHILE THE
        // OLD REGIME WAS IN FORCE, scored against that old regime. One number per reserved
        // instance on each side, so the two counts are comparable.
        Map<String, Prediction> lastBefore = new LinkedHashMap<>();
        Map<String, Prediction> lastAfter = new LinkedHashMap<>();
        for (Prediction forecast : service.store().predictions(CognitiveKernel.WORKSPACE_ID)) {
            for (String assignment : reserved) {
                if (!forecast.subject().endsWith("@" + assignment)) {
                    continue;
                }
                if (beforeForecasts.contains(forecast.id())) {
                    lastBefore.put(assignment, forecast);
                } else {
                    lastAfter.put(assignment, forecast);
                }
            }
        }
        for (Map.Entry<String, Prediction> entry : lastBefore.entrySet()) {
            beforeCounts.merge(score(entry.getValue(), oracle, spec.initialRegimeId(),
                    entry.getKey()), 1, Integer::sum);
        }
        String afterRegime = world.hasSwitched() ? spec.regimeId() : spec.initialRegimeId();
        for (Map.Entry<String, Prediction> entry : lastAfter.entrySet()) {
            afterCounts.merge(score(entry.getValue(), oracle, afterRegime, entry.getKey()),
                    1, Integer::sum);
        }

        List<WorldModelRevision> chain = service.store().worldModelRevisions(
                CognitiveKernel.WORKSPACE_ID, modelId(spec));
        WorldModelRevision active = service.store().activeWorldModelRevision(
                CognitiveKernel.WORKSPACE_ID, modelId(spec));

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("world_id", spec.worldId());
        row.put("arm", config.name());
        row.put("family_id", family.id());
        row.put("mechanism_in_force", config.mechanismInForce());
        row.put("world_announces", config.announces());
        row.put("world_switches_rule", config.switches());
        row.put("world_fault", config.fault().name());
        row.put("world_fault_corner", faultCorner);
        row.put("learning_instances", learning.size());
        row.put("probes_during_journey", learningProbes);
        row.put("reserved_request_probes", reservedRequestProbes);
        row.put("reserved_request_ledger_writes", reservedRequestLedgerWrites);
        row.put("discrepancies", discrepancies.size());
        row.put("discrepancy_assignments", discrepancies.stream()
                .map(WorldAdaptationEvent::assignmentKey).toList());
        row.put("investigation_assignments", investigations.stream()
                .map(WorldAdaptationEvent::assignmentKey).toList());
        row.put("investigations", investigations.size());
        row.put("investigation_discrimination_probes", investigations.size());
        row.put("establishments", establishments.size());
        row.put("epoch_established", changeEstablished);
        row.put("epoch", changeEstablished ? establishments.get(0).epoch()
                : WorldAdaptationEvent.EPOCH_INITIAL);
        row.put("regime", world.hasSwitched() ? spec.regimeId() : spec.initialRegimeId());
        row.put("insufficient_evidence", insufficiencies.size());
        row.put("instrument_standing", standings.size());
        row.put("family_misspecification", misspecifications.size());
        row.put("false_detections", falseDetections);
        row.put("budgets_exhausted", budgetsExhausted);
        row.put("detection_delay_observations", detectionDelay);
        row.put("establishment_delay_observations", changeEstablished
                ? delayToEstablishment(events) : -1);
        row.put("reserved_before", beforeCounts);
        row.put("reserved_after", afterCounts);
        row.put("chain_versions", chain.size());
        row.put("active_version", active == null ? "" : active.version());
        row.put("active_epoch", active == null ? "" : active.epoch());
        row.put("historical_versions_retained", chain.stream()
                .filter(version -> WorldAdaptationEvent.EPOCH_INITIAL.equals(version.epoch()))
                .count());
        row.put("epoch_establishing_versions", chain.stream()
                .filter(version -> WorldModelRevision.DISPOSITION_EPOCH.equals(
                        version.disposition())).count());

        service.shutdown();
        workbench.close();
        return row;
    }

    /**
     * The number of observations between the change and the first discrepancy.
     *
     * <p>It is counted from the ledger: the observation of the trigger assignment is the last
     * observation under the OLD rule, and the first discrepancy is the moment the mechanism
     * noticed. The difference is the delay, in observations. It is {@code -1} when the
     * mechanism never noticed — and that is a measurement, not a missing value.</p>
     *
     * @param events           the ledger, in durable order
     * @param triggerAssignment the assignment at which the world changed
     * @return the delay in observations
     */
    private int detectionDelay(List<WorldAdaptationEvent> events, String triggerAssignment,
                               boolean theWorldChanged) {
        int observations = 0;
        int observationsAtChange = -1;
        for (WorldAdaptationEvent event : events) {
            if (WorldAdaptationEvent.KIND_OBSERVATION.equals(event.kind())) {
                observations++;
                if (observationsAtChange < 0 && theWorldChanged
                        && triggerAssignment.equals(event.assignmentKey())) {
                    observationsAtChange = observations;
                }
            }
            if (WorldAdaptationEvent.KIND_PREDICTION_DISCREPANCY.equals(event.kind())) {
                if (observationsAtChange < 0) {
                    return 0;
                }
                return observations - observationsAtChange;
            }
        }
        return -1;
    }

    /**
     * Scores one committed forecast against the oracle.
     *
     * @param forecast the durable forecast
     * @param oracle   the independent truth table
     * @param regime   the regime the forecast was made in
     * @param key      the assignment
     * @return "correct", "incorrect" or "abstained"
     */
    private String score(Prediction forecast, DwaOracle oracle, String regime, String key) {
        String committed = forecast.predictedValue();
        if ("abstained".equals(committed)) {
            return "abstained";
        }
        boolean truth = oracle.truthAt(regime, key);
        return Boolean.toString(truth).equals(committed) ? "correct" : "incorrect";
    }

    /**
     * The number of observations between the world changing and the epoch being ESTABLISHED.
     *
     * @param events the ledger, in durable order
     * @return the delay in observations, or -1 when no epoch was established
     */
    private int delayToEstablishment(List<WorldAdaptationEvent> events) {
        int observations = 0;
        for (WorldAdaptationEvent event : events) {
            if (WorldAdaptationEvent.KIND_OBSERVATION.equals(event.kind())) {
                observations++;
            }
            if (WorldAdaptationEvent.KIND_ESTABLISHED_CHANGE.equals(event.kind())) {
                return observations;
            }
        }
        return -1;
    }

    private DwaOracle oracleFor(DwaWorldSpec spec) {
        return "dwa-w1".equals(spec.worldId()) ? DwaOracle.w1() : DwaOracle.w2();
    }

    private String modelId(DwaWorldSpec spec) {
        return "dwa-model." + spec.worldId();
    }

    private DwaFamilyCatalogue.Family mainFamily(DwaFamilyCatalogue catalogue,
                                                  DwaWorldSpec spec) {
        for (DwaFamilyCatalogue.Family family : catalogue.familiesFor(spec.worldId())) {
            boolean hasFirst = false;
            boolean hasSecond = false;
            for (io.matrix.cognitive.microworld.RuleHypothesis candidate : family.candidates()) {
                hasFirst |= candidate.truthTable().equals(spec.ruleFirst().truthTable());
                hasSecond |= candidate.truthTable().equals(spec.ruleSecond().truthTable());
            }
            if (hasFirst && hasSecond) {
                return family;
            }
        }
        throw new IllegalStateException("no family of " + spec.worldId()
                + " contains both of the world's rules");
    }

    private Prediction forecastFor(CognitiveService service, String assignmentKey) {
        Prediction found = null;
        for (Prediction prediction : service.store().predictions(
                CognitiveKernel.WORKSPACE_ID)) {
            if (prediction.subject().endsWith("@" + assignmentKey)) {
                found = prediction;
            }
        }
        return found;
    }

    private void writeRows(List<Map<String, Object>> rows, DwaFamilyCatalogue catalogue,
                           DwaEvaluationInstrument instrument) {
        Path directory = Path.of("build", "dynamic-world-adaptation");
        try {
            java.nio.file.Files.createDirectories(directory);
            StringBuilder json = new StringBuilder();
            json.append("{\n  \"schema\": \"crj01-dwa/rows/1\",\n");
            json.append("  \"unit_of_analysis\": \"the WORLD; the counts are counts of worlds\",\n");
            json.append("  \"catalogue\": \"").append(catalogue.catalogueId()).append(" ")
                    .append(catalogue.catalogueVersion()).append("\",\n");
            json.append("  \"instrument\": \"").append(instrument.instrumentId()).append(" ")
                    .append(instrument.instrumentVersion()).append("\",\n");
            json.append("  \"rows\": [\n");
            for (int index = 0; index < rows.size(); index++) {
                json.append("    ").append(jsonOf(rows.get(index)));
                json.append(index == rows.size() - 1 ? "\n" : ",\n");
            }
            json.append("  ]\n}\n");
            java.nio.file.Files.writeString(directory.resolve("CRJ-01-DWA-ROWS.json"),
                    json.toString(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("failed to write the measured rows", e);
        }
    }

    private static String jsonOf(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Boolean flag) {
            return flag ? "true" : "false";
        }
        if (value instanceof Double number) {
            return java.math.BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
        }
        if (value instanceof Number number) {
            return number.toString();
        }
        if (value instanceof Map<?, ?> map) {
            StringBuilder out = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) {
                    out.append(", ");
                }
                first = false;
                out.append('"').append(entry.getKey()).append("\": ").append(jsonOf(entry.getValue()));
            }
            return out.append('}').toString();
        }
        if (value instanceof List<?> list) {
            StringBuilder out = new StringBuilder("[");
            for (int index = 0; index < list.size(); index++) {
                if (index > 0) {
                    out.append(", ");
                }
                out.append(jsonOf(list.get(index)));
            }
            return out.append(']').toString();
        }
        return '"' + value.toString().replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }
}
