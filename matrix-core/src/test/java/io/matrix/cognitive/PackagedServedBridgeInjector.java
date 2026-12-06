package io.matrix.cognitive;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.cognitive.hypothesis.DeclaredGrammar;
import io.matrix.cognitive.hypothesis.HypothesisFormationGrammarDeclaration;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedPrior;
import io.matrix.cognitive.hypothesis.HypothesisFormationServedScope;
import io.matrix.cognitive.microworld.LampEnvironment;
import io.matrix.cognitive.microworld.MicroWorldEnvironment;
import io.matrix.cognitive.microworld.Observation;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.KnowledgeWorkbench;
import io.matrix.knowledge.standing.AttestationOutcome;
import io.matrix.knowledge.standing.OccurrenceWitness;
import io.matrix.knowledge.standing.WitnessReading;
import io.matrix.knowledge.standing.WitnessRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the TEST-ONLY injector of the PACKAGED PROCESS BRIDGE.
 *
 * <p><b>What it is.</b> The packaged application carries no independent measurement channel, so
 * no occurrence it observes can stand ADMITTED and no verdict can be established. This class runs
 * as a SEPARATE PROCESS while the application is DOWN and drives the application's own served
 * route over the same isolated database, with two things the packaged artifact deliberately does
 * not have: the measurement channel, and the serving policy rebuilt from the DURABLE declarations
 * the application's own lifecycle already wrote. It writes no declaration, no commitment and no
 * version: the preparation and the promotion are the packaged application's own work.</p>
 *
 * <p><b>What the channel is, and what it is not.</b> It measures the world's own answer through a
 * SECOND instance of the world's instrument, in a failure domain of its own, and it is handed the
 * assignment and nothing else — no expected value, no family, no arm. Because it shares the
 * world's implementation it can only CONFIRM and never contradict; the bridge needs confirmation
 * only, and that limit is stated rather than hidden. It is not in the packaged artifact and the
 * harness proves the artifact does not contain it.</p>
 *
 * <p>Arguments: {@code <database> <modelId> <out.json> <assignment;separated>}.</p>
 */
public final class PackagedServedBridgeInjector {

    /** The failure domain the channel declares: its own, apart from the primary channel's. */
    public static final String FAILURE_DOMAIN_ID = "bridge-independent-photodiode";

    /** The identity the channel declares for itself. */
    public static final String SOURCE_ID = "bridge-witness-photodiode";

    /** The failure domain of the PRIMARY channel. */
    public static final String PRIMARY_CHANNEL_DOMAIN_ID = "primary-channel";

    private PackagedServedBridgeInjector() {
    }

    /** A channel that measures the world's own answer and holds no label and no expectation. */
    static final class WorldChannel implements OccurrenceWitness {

        private final Map<String, Boolean> truth;

        WorldChannel(Map<String, Boolean> truth) {
            this.truth = Map.copyOf(new LinkedHashMap<>(truth));
        }

        @Override
        public Optional<WitnessReading> measure(WitnessRequest request) {
            if (request == null) {
                return Optional.of(WitnessReading.failed("", SOURCE_ID, FAILURE_DOMAIN_ID,
                        "no request: the channel measured nothing"));
            }
            Boolean value = truth.get(request.assignmentKey());
            if (value == null) {
                return Optional.of(WitnessReading.failed(request.assignmentKey(), SOURCE_ID,
                        FAILURE_DOMAIN_ID, "the channel does not measure "
                                + request.assignmentKey() + ": there is no evidence either way"));
            }
            return Optional.of(WitnessReading.measured(request.assignmentKey(),
                    Boolean.TRUE.equals(value) ? "true" : "false", SOURCE_ID, FAILURE_DOMAIN_ID,
                    "the channel measured " + request.assignmentKey() + " directly in the failure "
                            + "domain '" + FAILURE_DOMAIN_ID + "'"));
        }
    }

    /** Whether the durable record carries an observation at one assignment. */
    private static boolean observedAt(KnowledgeStore knowledge, String workspace,
                                      DeclaredGrammar grammar, String key) {
        Set<String> variables = Set.copyOf(grammar.variables());
        for (io.matrix.knowledge.Case recorded : knowledge.cases(workspace)) {
            try {
                if (MicroWorldCodec.parseAssignment(recorded.conditions(), variables).key()
                        .equals(key)) {
                    return true;
                }
            } catch (IllegalArgumentException e) {
                // not an observation of this domain
            }
        }
        return false;
    }

    /**
     * The injector's entry point.
     *
     * @param args the database, the model, the output file and the assignments to observe
     * @throws Exception when the injector cannot run
     */
    public static void main(String[] args) throws Exception {
        Path database = Path.of(args[0]);
        String modelId = args[1];
        Path out = Path.of(args[2]);
        List<String> assignments = List.of(args[3].split(";"));

        KnowledgeWorkbench workbench = KnowledgeWorkbench.at(database.toString());
        AtomicInteger counter = new AtomicInteger();
        // Every run of this process must open NEW episodes: the durable record refuses an episode
        // that already exists with different content, and a repeated token would make the second
        // run look like a replay of the first.
        String runTag = java.util.UUID.randomUUID().toString();
        CognitiveService service = new CognitiveService(
                () -> "token-bridge-" + runTag + "-" + counter.incrementAndGet(),
                () -> "2026-12-06T00:00:00Z");
        service.workbench(workbench);
        service.monotonicClock(() -> 0L);

        CognitiveStore store = service.store();
        KnowledgeStore knowledge = workbench.storeForValidation();
        String workspace = CognitiveKernel.WORKSPACE_ID;

        // The declarations are the APPLICATION's own durable rows; this process reads them and
        // writes none of them.
        HypothesisFormationGrammarDeclaration.Reading grammar =
                HypothesisFormationGrammarDeclaration.recover(store, workspace, modelId);
        HypothesisFormationServedScope.Reading scope = HypothesisFormationServedScope.recover(store,
                workspace, modelId);
        HypothesisFormationServedPrior.Reading prior = HypothesisFormationServedPrior.recover(store,
                workspace, modelId, grammar.grammar());
        if (!grammar.present() || !scope.present() || !prior.present()) {
            Files.writeString(out, new ObjectMapper().writeValueAsString(Map.of(
                    "injected", false,
                    "reason", "the durable declarations are not available: grammar="
                            + grammar.code() + " scope=" + scope.code() + " prior=" + prior.code())));
            service.shutdown();
            workbench.close();
            System.exit(3);
            return;
        }

        // The serving policy is rebuilt from the record exactly as the application's lifecycle
        // rebuilds it: the declared prior family and the declared reservation.
        String assumptions = "the family " + prior.familyId() + " is the declared prior of the "
                + "served model " + modelId + ", recovered from the durable record";
        String scopeWords = "the declared domain of " + grammar.grammar().variables();
        service.worldModelPolicy(new WorldModelRevisionPolicy(modelId, prior.familyId(),
                prior.familyVersion(), prior.space(), assumptions, scopeWords, scope.reserved()));
        service.worldAdaptationPolicy(new WorldAdaptationPolicy(modelId, prior.familyId(),
                prior.familyVersion(), prior.space(), assumptions, scopeWords, scope.reserved(),
                false, WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION));

        // The channel measures the world's own answer through a second instance of the world's
        // instrument; it is handed the assignment and nothing else.
        Map<String, Boolean> truth = new LinkedHashMap<>();
        MicroWorldEnvironment instrument = new LampEnvironment();
        DeclaredGrammar declared = grammar.grammar();
        for (String key : declared.canonicalKeys()) {
            Observation measured = instrument.probe(
                    MicroWorldCodec.parseAssignment(key, Set.copyOf(declared.variables())));
            truth.put(key, measured.lamp());
        }
        service.occurrenceWitness(new WorldChannel(truth), PRIMARY_CHANNEL_DOMAIN_ID,
                Set.of(io.matrix.api.AuthorizationFilter.LOCAL_PRINCIPAL));

        CognitiveResource resource = new CognitiveResource();
        resource.service = service;
        List<Map<String, Object>> observed = new ArrayList<>();
        for (String assignment : assignments) {
            // One request does not guarantee an observation at the assignment it names: the
            // kernel's own acquisition may spend the request's probe elsewhere. The request is
            // repeated, bounded, until the durable record carries the observation.
            for (int attempt = 0; attempt < 8; attempt++) {
                jakarta.ws.rs.core.Response response =
                        resource.observe(new CognitiveResource.ObserveRequest(assignment));
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("assignment", assignment);
                entry.put("attempt", attempt);
                entry.put("status", response.getStatus());
                entry.put("entity", String.valueOf(response.getEntity()));
                observed.add(entry);
                if (observedAt(knowledge, workspace, declared, assignment)) {
                    break;
                }
            }
        }

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("injected", true);
        document.put("grammar_code", grammar.code());
        document.put("scope_code", scope.code());
        document.put("prior_code", prior.code());
        document.put("world_truth", truth);
        document.put("observed", observed);
        document.put("occurrences", knowledge.occurrences(workspace).size());
        document.put("cases", knowledge.cases(workspace).size());
        document.put("revisions", store.worldModelRevisions(workspace, modelId).size());
        document.put("ledger", store.worldAdaptationEvents(workspace, modelId).size());
        document.put("probe_executions", store.probeExecutions(workspace).size());
        document.put("predictions", store.predictions(workspace).size());
        List<String> kinds = new ArrayList<>();
        for (WorldAdaptationEvent event : store.worldAdaptationEvents(workspace, modelId)) {
            kinds.add(event.kind());
        }
        document.put("ledger_kinds", kinds);
        Files.writeString(out, new ObjectMapper().writerWithDefaultPrettyPrinter()
                .writeValueAsString(document));

        service.shutdown();
        workbench.close();
    }
}
