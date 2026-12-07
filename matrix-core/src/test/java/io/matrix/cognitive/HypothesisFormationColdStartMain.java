package io.matrix.cognitive;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisFormationColdStart;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.knowledge.KnowledgeWorkbench;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 (follow-up) — the COLD-START READER, run as a SEPARATE
 * OPERATING-SYSTEM PROCESS.
 *
 * <p><b>Why a process and not a rebuilt object.</b> The Stage 2 component run restarted an arm by
 * closing a service and opening another one over the same database file, in the same JVM, with the
 * successor space still in the harness's memory. That is a new kernel instance; it is not a
 * process restart, and it cannot show that a reader which never held the construction can serve
 * the successor. This class is launched with {@link ProcessBuilder} by
 * {@code HypothesisFormationChainATest}, in its own JVM, with the durable database file and the
 * FROZEN DECLARED GRAMMAR as its only inputs.</p>
 *
 * <p><b>What it is forbidden to do.</b> It receives no candidate list, no construction, no
 * evaluator answer and no oracle. Its environment REFUSES to be probed: any probe attempt throws,
 * so a process that exits 0 has proved that scoring the untouched assignments asked the world
 * nothing. It writes no version and no ledger row, and it reports the counts before and after so
 * that the parent can check it.</p>
 *
 * <p>Arguments: {@code <database> <modelId> <out.json> <reserved;separated>
 * <assignment;separated>}. The separator is a semicolon because a canonical assignment key
 * itself contains commas.</p>
 */
public final class HypothesisFormationColdStartMain {

    private HypothesisFormationColdStartMain() {
    }

    /** An environment that cannot be probed: the prediction-only path must not need it. */
    static final class SealedWorld implements io.matrix.crj.hf.HfFixture.Instrument {

        private final io.matrix.crj.hf.HfFixture.World spec;
        private final AtomicInteger attempts = new AtomicInteger();

        SealedWorld(io.matrix.crj.hf.HfFixture.World spec) {
            this.spec = spec;
        }

        @Override
        public Observation probe(WorldInput input) {
            attempts.incrementAndGet();
            throw new IllegalStateException("the cold-start reader was asked to PROBE "
                    + input.key() + "; scoring an untouched assignment must be prediction-only");
        }

        @Override
        public List<Map.Entry<String, Boolean>> probeLog() {
            return List.of();
        }

        @Override
        public int probeCount() {
            return attempts.get();
        }

        @Override
        public Set<String> variables() {
            return new LinkedHashSet<>(spec.variables());
        }

        @Override
        public String outcomeVariable() {
            return spec.outcomeVariable();
        }

        @Override
        public String environmentId() {
            return io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID;
        }
    }

    /**
     * The cold-start entry point.
     *
     * @param args the database, the model, the output file, the reserved assignments and the
     *             assignments to score
     * @throws Exception when the reader cannot run; the parent fails the test on a non-zero exit
     */
    public static void main(String[] args) throws Exception {
        Path database = Path.of(args[0]);
        String modelId = args[1];
        Path out = Path.of(args[2]);
        Set<String> reserved = new LinkedHashSet<>(List.of(args[3].split(";")));
        List<String> assignments = List.of(args[4].split(";"));

        io.matrix.crj.hf.HfFixture.World spec = io.matrix.crj.hf.HfFixture.world();
        DeclaredGrammar grammar = new DeclaredGrammar(spec.variables(), spec.outcomeVariable(),
                2, 3, "g-");

        KnowledgeWorkbench workbench = KnowledgeWorkbench.at(database.toString());
        AtomicInteger counter = new AtomicInteger();
        CognitiveService service = new CognitiveService(
                () -> "token-cold-" + counter.incrementAndGet(),
                () -> "2026-12-06T00:00:00Z");
        service.workbench(workbench);
        SealedWorld world = new SealedWorld(spec);
        service.environment(world);
        service.monotonicClock(() -> 0L);

        // THE COLD START: the durable active revision and the frozen declared grammar, nothing
        // else. No candidate list is handed in and no construction is held.
        CognitiveStore store = service.store();
        HypothesisFormationColdStart.Reading reading = HypothesisFormationColdStart.read(store,
                CognitiveKernel.WORKSPACE_ID, modelId, grammar);
        if (!reading.found()) {
            Files.writeString(out, new ObjectMapper().writeValueAsString(Map.of(
                    "found", false, "code", reading.code(), "reason", reading.reason())));
            service.shutdown();
            workbench.close();
            System.exit(3);
            return;
        }
        WorldModelRevision revision = reading.revision();
        String assumptions = "the successor was rebuilt from the durable revision and the declared "
                + "grammar alone; no candidate list was handed to this process";
        String scope = "the declared domain of " + grammar.variables();
        service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, revision.familyId(),
                revision.familyVersion(), reading.space(), assumptions, scope, reserved));
        service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, revision.familyId(),
                revision.familyVersion(), reading.space(), assumptions, scope, reserved, false,
                WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));
        service.probeIssuer((store1, episodeId, now, experiment, assignment, stateRevision) -> {
            throw new IllegalStateException("the cold-start reader must not issue a probe");
        });

        CognitiveResource resource = new CognitiveResource();
        resource.service = service;

        int revisionsBefore = store.worldModelRevisions(CognitiveKernel.WORKSPACE_ID).size();
        int eventsBefore = store.worldAdaptationEvents(CognitiveKernel.WORKSPACE_ID, modelId)
                .size();
        int predictionsBefore = store.predictions(CognitiveKernel.WORKSPACE_ID).size();

        List<Map<String, Object>> scored = new ArrayList<>();
        for (String assignment : assignments) {
            jakarta.ws.rs.core.Response response =
                    resource.observe(new CognitiveResource.ObserveRequest(assignment));
            Prediction last = null;
            for (Prediction prediction : store.predictions(CognitiveKernel.WORKSPACE_ID)) {
                if (("lamp@" + assignment).equals(prediction.subject())) {
                    last = prediction;
                }
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("assignment", assignment);
            entry.put("served_status", response.getStatus());
            entry.put("served_entity", String.valueOf(response.getEntity()));
            entry.put("prediction", last == null ? "none" : last.predictedValue());
            entry.put("basis_version", last == null ? "none" : last.basisVersion());
            scored.add(entry);
        }

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("found", true);
        document.put("code", reading.code());
        document.put("reason", reading.reason());
        document.put("active_version", revision.version());
        document.put("active_family", revision.familyId());
        document.put("active_family_version", revision.familyVersion());
        document.put("active_state", revision.state());
        document.put("rebuilt_candidate_ids", reading.space().candidates().stream()
                .map(io.matrix.cognitive.microworld.RuleHypothesis::id).toList());
        document.put("probe_attempts", world.probeCount());
        document.put("revisions_before", revisionsBefore);
        document.put("revisions_after",
                store.worldModelRevisions(CognitiveKernel.WORKSPACE_ID).size());
        document.put("events_before", eventsBefore);
        document.put("events_after",
                store.worldAdaptationEvents(CognitiveKernel.WORKSPACE_ID, modelId).size());
        document.put("predictions_before", predictionsBefore);
        document.put("predictions_after",
                store.predictions(CognitiveKernel.WORKSPACE_ID).size());
        document.put("scored", scored);
        Files.writeString(out, new ObjectMapper().writerWithDefaultPrettyPrinter()
                .writeValueAsString(document));

        service.shutdown();
        workbench.close();
    }
}
