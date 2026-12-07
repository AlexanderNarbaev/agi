package io.matrix.cognitive;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisFormationGrammarDeclaration;
import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.knowledge.KnowledgeStore;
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
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the SERVED COLD START, run as a SEPARATE OPERATING-SYSTEM
 * PROCESS.
 *
 * <p><b>What this process is not allowed to do.</b> It receives no candidate list, no construction,
 * no policy, no grammar object and no oracle. The grammar, the scope and the prior come from the
 * server's own configuration — which may be absent entirely — and from the durable record; the
 * serving policy is rebuilt by the application's own lifecycle
 * ({@link HypothesisFormationServedLifecycle#boot}) and by nothing else. Its world REFUSES to be
 * probed: any probe attempt is counted and throws, so a process that exits 0 has proved that
 * scoring the untouched assignments asked the world nothing.</p>
 *
 * <p><b>What it reports, separately.</b> Probes, observations, model versions, regulatory state
 * and the prediction audit are counted before and after the scoring, so a reader can tell which of
 * them a prediction-only request touched.</p>
 *
 * <p>Arguments: {@code <database> <modelId> <out.json> <assignment;separated>}. The separator is a
 * semicolon because a canonical assignment key itself contains commas.</p>
 */
public final class HypothesisFormationServedColdStartMain {

    private HypothesisFormationServedColdStartMain() {
    }

    /** An environment that cannot be probed: the prediction-only path must not need it. */
    static final class SealedWorld implements MicroWorldEnvironment {

        private final Set<String> variables;
        private final String outcomeVariable;
        private final AtomicInteger attempts = new AtomicInteger();

        SealedWorld(Set<String> variables, String outcomeVariable) {
            this.variables = new LinkedHashSet<>(variables);
            this.outcomeVariable = outcomeVariable;
        }

        @Override
        public Observation probe(WorldInput input) {
            attempts.incrementAndGet();
            throw new IllegalStateException("the served cold-start process was asked to PROBE "
                    + input.key() + "; scoring an untouched assignment must be prediction-only");
        }

        @Override
        public Set<String> variables() {
            return variables;
        }

        @Override
        public String outcomeVariable() {
            return outcomeVariable;
        }

        @Override
        public String environmentId() {
            return io.matrix.cognitive.worldstate.MicroWorldStateAdapter.ENVIRONMENT_ID;
        }

        int probeAttempts() {
            return attempts.get();
        }
    }

    /**
     * The cold-start entry point.
     *
     * @param args the database, the model, the output file and the assignments to score
     * @throws Exception when the process cannot run; the parent fails the test on a non-zero exit
     */
    public static void main(String[] args) throws Exception {
        Path database = Path.of(args[0]);
        String modelId = args[1];
        // The model this deployment serves the cycle for is a CONFIGURATION fact of the process,
        // exactly as the enablement is; the grammar, the scope and the prior are not handed over.
        System.setProperty(HypothesisFormationServedLifecycle.MODEL_PROPERTY, modelId);
        Path out = Path.of(args[2]);
        List<String> assignments = List.of(args[3].split(";"));

        KnowledgeWorkbench workbench = KnowledgeWorkbench.at(database.toString());
        AtomicInteger counter = new AtomicInteger();
        CognitiveService service = new CognitiveService(
                () -> "token-served-" + counter.incrementAndGet(),
                () -> "2026-12-06T00:00:00Z");
        service.workbench(workbench);
        service.monotonicClock(() -> 0L);

        CognitiveStore store = service.store();
        KnowledgeStore knowledge = workbench.storeForValidation();
        String workspace = CognitiveKernel.WORKSPACE_ID;

        // The instrument's VOCABULARY is read from the durable grammar declaration, so this
        // process holds no grammar object of its own.
        HypothesisFormationGrammarDeclaration.Reading grammar =
                HypothesisFormationGrammarDeclaration.recover(store, workspace, modelId);
        DeclaredGrammar declared = grammar.grammar();
        SealedWorld world = new SealedWorld(declared == null ? Set.<String>of() : new LinkedHashSet<>(declared.variables()),
                declared == null ? "beacon" : declared.outcomeVariable());
        service.environment(world);
        service.probeIssuer((store1, episodeId, now, experiment, assignment, stateRevision) -> {
            throw new IllegalStateException("the served cold-start process must not issue a probe");
        });

        // THE ORDINARY BOOT: the application's own lifecycle, with no policy assembled here.
        HypothesisFormationServedLifecycle.Report report =
                HypothesisFormationServedLifecycle.boot(service, workbench);

        Map<String, Integer> before = counts(store, knowledge, workspace, modelId);
        CognitiveResource resource = new CognitiveResource();
        resource.service = service;
        List<Map<String, Object>> scored = new ArrayList<>();
        for (String assignment : assignments) {
            jakarta.ws.rs.core.Response response =
                    resource.observe(new CognitiveResource.ObserveRequest(assignment));
            Prediction last = null;
            for (Prediction prediction : store.predictions(workspace)) {
                if (("lamp@" + assignment).equals(prediction.subject())) {
                    last = prediction;
                }
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("assignment", assignment);
            entry.put("served_status", response.getStatus());
            entry.put("prediction", last == null ? "none" : last.predictedValue());
            entry.put("basis_version", last == null ? "none" : last.basisVersion());
            scored.add(entry);
        }
        Map<String, Integer> after = counts(store, knowledge, workspace, modelId);

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("boot_code", report.code());
        document.put("boot_reason", report.reason());
        document.put("grammar_code", report.grammarCode());
        document.put("scope_code", report.scopeCode());
        document.put("prior_code", report.priorCode());
        document.put("policy_source", report.policySource());
        document.put("rebuilt_candidate_ids", report.rebuiltIds());
        document.put("cycle_code", report.cycleCode());
        document.put("cycle_reason", report.cycleReason());
        document.put("commitment_id", report.commitmentId());
        document.put("successor_version", report.successorVersion());
        document.put("active_version", store.activeWorldModelRevision(workspace, modelId) == null
                ? "none" : store.activeWorldModelRevision(workspace, modelId).version());
        document.put("active_family", store.activeWorldModelRevision(workspace, modelId) == null
                ? "none" : store.activeWorldModelRevision(workspace, modelId).familyId());
        document.put("probe_attempts", world.probeAttempts());
        document.put("probes_before", before.get("probe_executions"));
        document.put("probes_after", after.get("probe_executions"));
        document.put("probe_proposals_before", before.get("probe_proposals"));
        document.put("probe_proposals_after", after.get("probe_proposals"));
        document.put("observations_before", before.get("occurrences"));
        document.put("observations_after", after.get("occurrences"));
        document.put("cases_before", before.get("cases"));
        document.put("cases_after", after.get("cases"));
        document.put("revisions_before", before.get("revisions"));
        document.put("revisions_after", after.get("revisions"));
        document.put("ledger_before", before.get("ledger"));
        document.put("ledger_after", after.get("ledger"));
        document.put("regulatory_before", before.get("regulatory"));
        document.put("regulatory_after", after.get("regulatory"));
        document.put("predictions_before", before.get("predictions"));
        document.put("predictions_after", after.get("predictions"));
        document.put("scored", scored);
        Files.writeString(out, new ObjectMapper().writerWithDefaultPrettyPrinter()
                .writeValueAsString(document));

        service.shutdown();
        workbench.close();
    }

    private static Map<String, Integer> counts(CognitiveStore store, KnowledgeStore knowledge,
                                               String workspace, String modelId) {
        Map<String, Integer> out = new LinkedHashMap<>();
        out.put("probe_proposals", store.probeProposals(workspace).size());
        out.put("probe_executions", store.probeExecutions(workspace).size());
        out.put("occurrences", knowledge.occurrences(workspace).size());
        out.put("cases", knowledge.cases(workspace).size());
        out.put("revisions", store.worldModelRevisions(workspace).size());
        out.put("ledger", store.worldAdaptationEvents(workspace, modelId).size());
        out.put("regulatory", store.regulatoryEvents(workspace).size());
        out.put("predictions", store.predictions(workspace).size());
        return out;
    }
}
