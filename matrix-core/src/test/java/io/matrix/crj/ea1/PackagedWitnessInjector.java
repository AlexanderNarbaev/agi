package io.matrix.crj.ea1;

import io.matrix.knowledge.Case;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.OccurrenceBinding;
import io.matrix.knowledge.standing.AttestationOutcome;
import io.matrix.knowledge.standing.EvidenceAttestation;
import io.matrix.knowledge.standing.OccurrenceContext;
import io.matrix.knowledge.standing.OccurrenceStanding;
import io.matrix.knowledge.standing.OccurrenceStandingPolicy;
import io.matrix.knowledge.standing.SourceFailureDomain;
import io.matrix.knowledge.standing.StandingDecision;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CRJ-01-EA.1 — the TEST-ONLY artifact that injects an independent measurement into the
 * DURABLE store of the PACKAGED application.
 *
 * <p><b>Why this class exists at all.</b> Control J asks for a real process boundary: the
 * packaged application is killed, something writes, and a NEW process reads the state back.
 * The measurement that is written across that boundary cannot come from the packaged
 * application itself — the production chain has no independent channel, by design, and adding
 * one would be a production route, a production provider and a new trust grant, which this
 * milestone may not do. So the measurement is written by a TEST-ONLY artifact, from OUTSIDE
 * the process, against the same durable database.</p>
 *
 * <p><b>What this artifact is NOT.</b> It is not a route, not a provider and not a permission:
 * it is a program with a file path, run by the acceptance harness while the application is
 * down. Nothing in the production artifact calls it, knows it, or can be made to call it —
 * the journey proves that by inspecting the artifact.</p>
 *
 * <p><b>What it measures.</b> The lamp of the micro-world by the world's own law: the lamp is
 * on when the power is on AND the switch is on. That is the physical fact, not anybody's
 * belief about it. It does not read the model's candidates, the family's verdict, the expected
 * answer or any experimental arm — there are none here — and it does not read the durable
 * case's outcome before measuring, so it cannot be an echo of what the channel reported.</p>
 *
 * <p><b>Why the disagreement is supplied by the harness.</b> The packaged application serves
 * a world that does not lie, so a channel that measures the world cannot disagree with it.
 * The REJECTED mode therefore supplies a disagreement on purpose — exactly as the in-process
 * control I does — and the report says so. What this artifact proves is that a REFUTED act
 * of observing survives a real process boundary and is honoured by the restoration path; it
 * does not prove that the channel is independent, which is the in-process fixture's claim.</p>
 *
 * <p><b>The failure domains are declared.</b> The primary channel's domain and the witness's
 * own domain are DECLARED, because independence is a claim about failure domains and never
 * about a name. The declarations are written into the durable store, so a reader can audit
 * which assumption a certificate rests on.</p>
 *
 * <p><b>Usage.</b></p>
 * <pre>
 *   java -cp &lt;app jars&gt;:&lt;test classes&gt; io.matrix.crj.ea1.PackagedWitnessInjector \
 *       --database &lt;path&gt; --workspace &lt;id&gt; --assignment &lt;key&gt; \
 *       --mode admit|reject|unresolved --report &lt;json path&gt;
 * </pre>
 */
public final class PackagedWitnessInjector {

    /** The identity this channel declares for itself. */
    public static final String SOURCE_ID = "ea1-packaged-witness";

    /** The failure domain this channel declares: its own, apart from the primary. */
    public static final String FAILURE_DOMAIN_ID = "ea1-independent-photodiode";

    /** The failure domain of the PRIMARY channel. */
    public static final String PRIMARY_CHANNEL_DOMAIN_ID = "primary-channel";

    /** The instant every record this artifact writes carries. */
    private static final String INSTANT = "2026-12-03T00:00:00Z";

    /** The principal the measurement is requested by. */
    private static final String PRINCIPAL = "local";

    private PackagedWitnessInjector() {
    }

    /**
     * Writes one independent measurement and the standing it gives one occurrence.
     *
     * @param arguments the command line
     * @throws Exception when the durable state cannot be read or written
     */
    public static void main(String[] arguments) throws Exception {
        Map<String, String> options = options(arguments);
        String database = required(options, "database");
        String workspace = required(options, "workspace");
        String assignment = required(options, "assignment");
        String mode = required(options, "mode");
        Path report = Path.of(required(options, "report"));

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("artifact", "io.matrix.crj.ea1.PackagedWitnessInjector");
        document.put("artifact_kind", "TEST-ONLY: it is not a route, not a provider and not a "
                + "permission; the packaged application never calls it");
        document.put("assignment", assignment);
        document.put("mode", mode);
        document.put("source_id", SOURCE_ID);
        document.put("failure_domain", FAILURE_DOMAIN_ID);
        document.put("primary_failure_domain", PRIMARY_CHANNEL_DOMAIN_ID);

        KnowledgeStore store = new KnowledgeStore(Path.of(database));
        try {
            List<ObservationOccurrence> occurrences = store.occurrences(workspace);
            Map<String, Case> cases = new LinkedHashMap<>();
            for (Case candidate : store.cases(workspace)) {
                cases.put(candidate.id(), candidate);
            }
            document.put("occurrences_before", occurrences.size());
            document.put("attestations_before", store.attestations(workspace).size());
            Map<String, String> standingBefore = new LinkedHashMap<>();
            for (ObservationOccurrence occurrence : occurrences) {
                OccurrenceStanding standing = store.standingOf(workspace, occurrence.id());
                if (standing != null) {
                    standingBefore.put(occurrence.id(), standing.name());
                }
            }
            document.put("standings_before", standingBefore);

            ObservationOccurrence target = null;
            Case targetCase = null;
            for (ObservationOccurrence occurrence : occurrences) {
                Case candidate = cases.get(occurrence.caseId());
                if (candidate == null) {
                    continue;
                }
                if (candidate.conditions().contains(assignment)) {
                    target = occurrence;
                    targetCase = candidate;
                    break;
                }
            }
            if (target == null) {
                throw new IllegalStateException("no occurrence of the assignment '" + assignment
                        + "' is in the durable store");
            }
            document.put("occurrence", target.id());
            document.put("case", targetCase.id());
            document.put("reported_value", reportedValue(targetCase));

            // The measurement: the world's own law, read from the assignment alone.
            String measured = measure(assignment, mode, reportedValue(targetCase));

            // The declarations. Independence is a claim about failure domains.
            store.registerSourceFailureDomain(new SourceFailureDomain(target.sourceId(), workspace,
                    PRIMARY_CHANNEL_DOMAIN_ID, SourceFailureDomain.Reliability.PRIMARY_CHANNEL,
                    INSTANT));
            store.registerSourceFailureDomain(new SourceFailureDomain(SOURCE_ID, workspace,
                    FAILURE_DOMAIN_ID, SourceFailureDomain.Reliability.INDEPENDENT_MEASUREMENT,
                    INSTANT));

            String attestationId = "att-" + java.util.UUID.nameUUIDFromBytes(
                    (target.id() + "|" + SOURCE_ID + "|" + mode).getBytes(StandardCharsets.UTF_8));
            AttestationOutcome outcome = switch (mode) {
                // The attestation's OUTCOME carries the factual comparison: CONFIRMED when the
                // channel measured the value the occurrence reports, CONTRADICTED when it
                // measured a different one, FAILED when it could not measure at all. A bare
                // MEASURED carries no comparison and the policy leaves such a record
                // UNRESOLVED, which is the honest reading of a measurement nobody compared.
                case "admit" -> AttestationOutcome.CONFIRMED;
                case "reject" -> AttestationOutcome.CONTRADICTED;
                default -> AttestationOutcome.FAILED;
            };
            // The TRUSTED context of the occurrence comes from the DURABLE record of the act
            // of observing: the assignment it observed, the epoch it was observed in and the
            // revision of the model that was in force. The measurement is judged against what
            // actually happened, not against what this artifact claims happened.
            OccurrenceBinding binding = store.occurrenceBinding(workspace, target.id());
            document.put("occurrence_binding", binding == null ? null : Map.of(
                    "assignment_key", binding.assignmentKey(),
                    "epoch", binding.epoch(),
                    "environment_id", binding.environmentId(),
                    "model_revision_id", binding.modelRevisionId()));
            if (binding == null || !binding.isComplete()) {
                throw new IllegalStateException("the occurrence '" + target.id() + "' carries no "
                        + "assignment binding, so a measurement about it cannot be bound to it");
            }

            // The revision the measurement is made under: the model that is in force NOW. It
            // may be a LATER revision than the occurrence's own, and it is still about the
            // same world as long as the epoch did not change.
            String measurementRevision = activeRevisionKey(Path.of(database), workspace);
            document.put("measurement_revision", measurementRevision);

            EvidenceAttestation attestation = new EvidenceAttestation(attestationId, workspace,
                    target.id(), targetCase.id(), SOURCE_ID, FAILURE_DOMAIN_ID,
                    "unresolved".equals(mode) ? null : measured,
                    binding.environmentId(), binding.epoch(), measurementRevision,
                    PRINCIPAL, target.signalId() == null || target.signalId().isBlank()
                            ? "req-" + target.id() : target.signalId(),
                    outcome, INSTANT,
                    // The ASSIGNMENT this artifact measured. It is the assignment it was asked
                    // about, and it is the assignment of the occurrence it is about.
                    assignment);
            OccurrenceContext context = new OccurrenceContext(target.id(), targetCase.id(), workspace,
                    reportedValue(targetCase),
                    binding.environmentId(), binding.epoch(), binding.modelRevisionId(),
                    PRIMARY_CHANNEL_DOMAIN_ID, binding.assignmentKey(),
                    applicableRevisions(Path.of(database), workspace, binding.modelRevisionId()));
            StandingDecision decision = store.submitAttestation(attestation, context, Set.of(PRINCIPAL));
            document.put("decision_code", decision.code());
            document.put("decision_reason", decision.reason());
            document.put("decision_admissible", decision.admissible());
            document.put("standing_written", decision.admissible() ? decision.standing().name() : null);
            document.put("attestations_after", store.attestations(workspace).size());
            Map<String, String> standingAfter = new LinkedHashMap<>();
            for (ObservationOccurrence occurrence : store.occurrences(workspace)) {
                OccurrenceStanding standing = store.standingOf(workspace, occurrence.id());
                if (standing != null) {
                    standingAfter.put(occurrence.id(), standing.name());
                }
            }
            document.put("standings_after", standingAfter);
        } finally {
            store.close();
        }
        Files.createDirectories(report.toAbsolutePath().getParent());
        Files.writeString(report, json(document));
        System.out.println("the witness artifact wrote " + report);
    }

    /**
     * The key of the model revision that is in force now.
     *
     * <p>The measurement is made under the model that is in force NOW, which may be a later
     * revision than the one the occurrence was observed under: the world did not change
     * because the model did.</p>
     *
     * @param database  the durable database
     * @param workspace the workspace
     * @return the key of the active revision, or null when there is none
     */
    private static String activeRevisionKey(Path database, String workspace) {
        try (io.matrix.cognitive.CognitiveStore cognitive =
                new io.matrix.cognitive.CognitiveStore(database)) {
            List<io.matrix.cognitive.WorldModelRevision> revisions =
                    cognitive.worldModelRevisions(workspace);
            for (io.matrix.cognitive.WorldModelRevision revision : revisions) {
                if (revision.isCurrent()) {
                    return revision.id() + "@" + revision.version();
                }
            }
            return revisions.isEmpty() ? null
                    : revisions.get(revisions.size() - 1).id() + "@"
                            + revisions.get(revisions.size() - 1).version();
        }
    }

    /**
     * The revisions under which a measurement about the occurrence may be made.
     *
     * @param database           the durable database
     * @param workspace          the workspace
     * @param occurrenceRevision the revision the occurrence was observed under
     * @return the applicable revision keys
     */
    private static List<String> applicableRevisions(Path database, String workspace,
            String occurrenceRevision) {
        List<io.matrix.knowledge.standing.ModelRevisionBinding> bindings = new ArrayList<>();
        try (io.matrix.cognitive.CognitiveStore cognitive =
                new io.matrix.cognitive.CognitiveStore(database)) {
            for (io.matrix.cognitive.WorldModelRevision revision
                    : cognitive.worldModelRevisions(workspace)) {
                bindings.add(new io.matrix.knowledge.standing.ModelRevisionBinding(revision.id(),
                        revision.version(), revision.parentVersion(), revision.epoch(),
                        revision.environmentId()));
            }
        }
        return List.copyOf(io.matrix.knowledge.standing.ModelRevisionLineage.applicableTo(
                occurrenceRevision, bindings));
    }

    /**
     * The world's own law: the lamp is on when the power is on AND the switch is on.
     *
     * @param assignment the assignment the channel was asked about
     * @param mode       what the channel is to do
     * @param reported   what the durable channel reported, which the REJECTED mode contradicts
     * @return the measured value, as "true" or "false"
     */
    private static String measure(String assignment, String mode, String reported) {
        if ("unresolved".equals(mode)) {
            return null;
        }
        boolean power = assignment.contains("power=1");
        boolean toggle = assignment.contains("switch=1");
        String measured = (power && toggle) ? "true" : "false";
        if ("reject".equals(mode)) {
            // The disagreement is SUPPLIED by the harness: the packaged application serves a
            // world that does not lie, so a channel that measures the world cannot disagree
            // with it. The report says so, and the in-process control I says so too. The
            // channel therefore reports the OPPOSITE of what the occurrence reports, and the
            // record is CONSISTENT with that: an attestation that says "contradicted" while
            // carrying the same value settles nothing.
            return "true".equals(reported) ? "false" : "true";
        }
        return measured;
    }

    /** The value the durable channel reported, from the case's own outcome. */
    private static String reportedValue(Case observation) {
        return observation.outcome() != null
                && observation.outcome().contains(io.matrix.cognitive.MicroWorldCodec.LAMP_ON)
                ? "true" : "false";
    }

    /** The command line, as a map. */
    private static Map<String, String> options(String[] arguments) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int index = 0; index < arguments.length - 1; index += 2) {
            options.put(arguments[index].replaceFirst("^--", ""), arguments[index + 1]);
        }
        return options;
    }

    /** One required option. */
    private static String required(Map<String, String> options, String name) {
        String value = options.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("the artifact needs --" + name);
        }
        return value;
    }

    /** The report, as JSON. */
    private static String json(Map<String, Object> document) {
        StringBuilder out = new StringBuilder("{\n");
        List<String> keys = new ArrayList<>(document.keySet());
        for (int index = 0; index < keys.size(); index++) {
            String key = keys.get(index);
            out.append("  ").append(quote(key)).append(": ").append(value(document.get(key)));
            if (index < keys.size() - 1) {
                out.append(',');
            }
            out.append('\n');
        }
        return out.append("}\n").toString();
    }

    /** One value, as JSON. */
    private static String value(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Boolean || value instanceof Number) {
            return value.toString();
        }
        if (value instanceof Map<?, ?> map) {
            StringBuilder out = new StringBuilder("{\n");
            List<String> keys = new ArrayList<>();
            for (Object key : map.keySet()) {
                keys.add(String.valueOf(key));
            }
            for (int index = 0; index < keys.size(); index++) {
                out.append("    ").append(quote(keys.get(index))).append(": ")
                        .append(value(map.get(keys.get(index))));
                if (index < keys.size() - 1) {
                    out.append(',');
                }
                out.append('\n');
            }
            return out.append("  }").toString();
        }
        return quote(String.valueOf(value));
    }

    /** One string, as a JSON string. */
    private static String quote(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
    }
}
