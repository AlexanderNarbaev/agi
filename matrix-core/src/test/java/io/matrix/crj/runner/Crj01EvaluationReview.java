package io.matrix.crj.runner;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.matrix.cognitive.algorithms.ComputeBudget;
import io.matrix.crj.microworld.LampTruthOracle;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Evaluator-side preflight for OD-081/083. Only the public manifest, the independently
 * re-derived pins and the reviewer's publication receipt enter this check. It cannot
 * establish physical isolation, grant access, publish a manifest or promote a solver.
 */
final class Crj01EvaluationReview {
    private Crj01EvaluationReview() {}

    enum Mode { DEV, SINGLE_OWNER_AI_ASSISTED }
    enum Status { DEV_ONLY, BLOCKED, VOID, RECORD_CONSISTENT }
    enum Role { IMPLEMENTER, CASE_AUTHOR, ORACLE_AUTHOR, FREEZING_REVIEWER }
    enum Exposure { ASSIGNED_MATERIAL_ONLY, PRIOR_EXPOSURE, UNKNOWN }
    enum Pin { DATASET, FULL_FILE, GENERATOR, ORACLE_A, ORACLE_B, THIRD_CORPUS_MANIFEST, HELD_OUT_VALIDATION_RULES,
               SCORER, METRIC_SCHEMA, SELECTION_RULES, PROTOCOL, NEGATIVE_CONTROLS }
    record Assignment(String session, String model, String task, String accessAttestation,
                      Exposure exposure, String contaminationRisk, String limitations) {}
    record Manifest(Mode mode, String datasetVersion, String branchSha, String solverSha,
                    Map<Pin, String> sha256, Map<Role, Assignment> roles,
                    String negativeControlAuthorSession, String generatorId, String generatorVersion,
                    String freezeDate, LampTruthOracle.Crosscheck publishedCheck, List<String> order,
                    Map<String, ComputeBudget> budgets, long generatorSeed, long bootstrapSeed,
                    List<Long> episodeSeeds, int minimumAdditionalCases, boolean evaluatorOnlyGold,
                    boolean solverBlind, boolean reviewerBlindToSolver, boolean builderChecksPassed) {}
    record Receipt(String publishedSha256, String reviewerSession, long publicationOrdinal,
                   long firstRunOrdinal, String datasetVersion, String branchSha, String solverSha,
                   Map<Pin, String> independentlyRecomputed) {}
    record Review(Status status, String reason) {}

    /** Review two public records off-line. The command neither starts arms nor reads cases. */
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("expected manifest and receipt");
        var receipt = mapper().readValue(Files.readAllBytes(Path.of(args[1])), Receipt.class);
        Review result = inspect(Files.readAllBytes(Path.of(args[0])), receipt,
                Crj01FreezeRecord.checkLamp(new io.matrix.cognitive.microworld.LampEnvironment()::probe));
        System.out.println(mapper().writeValueAsString(result));
        if (result.status() == Status.BLOCKED || result.status() == Status.VOID) {
            throw new IllegalStateException(result.reason());
        }
    }

    private static ObjectMapper mapper() {
        return new ObjectMapper()
                .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .disable(com.fasterxml.jackson.databind.MapperFeature.ALLOW_COERCION_OF_SCALARS);
    }

    static Review inspect(byte[] published, Receipt receipt, LampTruthOracle.Crosscheck instrument)
            throws java.io.IOException, NoSuchAlgorithmException {
        Manifest manifest = mapper().readValue(published, Manifest.class);
        if (manifest == null) return blocked("NO_MANIFEST");
        if (instrument == null || !instrument.agrees()) return invalid("INSTRUMENT_MISMATCH");
        if (manifest.mode() == Mode.DEV) return new Review(Status.DEV_ONLY, "INSPECTED_INPUTS");
        if (receipt == null) return blocked("NO_PUBLICATION_RECEIPT");
        if (!Crj01FreezeRecord.sha256(published).equals(receipt.publishedSha256())
                || !manifest.datasetVersion().equals(receipt.datasetVersion())
                || !manifest.branchSha().equals(receipt.branchSha())
                || !manifest.solverSha().equals(receipt.solverSha())
                || !manifest.sha256().equals(receipt.independentlyRecomputed())) {
            return invalid("CHANGED_FREEZE");
        }
        if (!instrument.equals(manifest.publishedCheck())) return invalid("CHANGED_INSTRUMENT_RECORD");
        try {
            java.time.LocalDate.parse(manifest.freezeDate());
        } catch (java.time.format.DateTimeParseException invalidDate) {
            return blocked("INVALID_FREEZE_DATE");
        }
        if (!named(manifest.generatorId()) || !manifest.generatorVersion().matches(
                "(0|[1-9][0-9]*)[.](0|[1-9][0-9]*)[.](0|[1-9][0-9]*)")) {
            return blocked("MISSING_GENERATOR_IDENTITY");
        }
        if (!named(manifest.datasetVersion()) || !manifest.branchSha().matches("[0-9a-f]{40}")
                || !manifest.solverSha().matches("[0-9a-f]{40}")
                || !manifest.sha256().keySet().equals(Set.of(Pin.values()))
                || manifest.sha256().values().stream()
                        .anyMatch(pin -> pin == null || !pin.matches("[0-9a-f]{64}"))) {
            return blocked("INCOMPLETE_PINS");
        }
        if (receipt.publicationOrdinal() < 1
                || receipt.firstRunOrdinal() <= receipt.publicationOrdinal()) {
            return invalid("UNCORRECTED_PUBLICATION_ORDER");
        }
        if (!manifest.roles().keySet().equals(Set.of(Role.values()))
                || !named(manifest.negativeControlAuthorSession())) return blocked("MISSING_ROLES");
        Set<String> sessions = new HashSet<>();
        for (Role role : Role.values()) {
            var person = manifest.roles().get(role);
            if (person == null || !named(person.session()) || !named(person.model())
                    || !named(person.task()) || !named(person.accessAttestation())
                    || !named(person.contaminationRisk()) || !named(person.limitations())) {
                return blocked("MISSING_ATTESTATION");
            }
            if (!sessions.add(normalize(person.session()))
                    || person.exposure() != Exposure.ASSIGNED_MATERIAL_ONLY) {
                return invalid("ROLE_OVERLAP_OR_EXPOSURE");
            }
        }
        String reviewer = manifest.roles().get(Role.FREEZING_REVIEWER).session();
        if (!reviewer.equals(receipt.reviewerSession())
                || normalize(reviewer).equals(normalize(manifest.negativeControlAuthorSession()))
                || !manifest.solverBlind() || !manifest.reviewerBlindToSolver()
                || !manifest.evaluatorOnlyGold() || !manifest.builderChecksPassed()) {
            return invalid("ISOLATION_OR_REVIEW_FAILED");
        }
        if (!manifest.order().equals(List.of("A", "B", "C"))
                || !manifest.budgets().keySet().equals(Set.of("A", "B", "C"))
                || manifest.budgets().values().stream().distinct().count() != 1
                || manifest.budgets().get("A") == null
                || manifest.budgets().get("A").maxWallClockMillis() < 1
                || manifest.budgets().get("A").maxWallClockMillis() == Long.MAX_VALUE
                || manifest.budgets().get("A").maxCpuMillis() < 1
                || manifest.budgets().get("A").maxCpuMillis() == Long.MAX_VALUE
                || manifest.minimumAdditionalCases() != 2
                || !manifest.episodeSeeds().equals(pilotSeeds())) {
            return invalid("UNMATCHED_PLAN_OR_THRESHOLD");
        }
        return new Review(Status.RECORD_CONSISTENT, "AI_ASSISTED_INTERNAL_REVIEW_ONLY");
    }

    static List<Long> pilotSeeds() {
        var seeds = Crj01DomainBRunner.PRECOMMITTED_SEEDS;
        return seeds.subList(Crj01DomainBRunner.DEV_EPISODES, seeds.size());
    }

    private static String normalize(String id) {
        return id.strip().toLowerCase(Locale.ROOT);
    }

    private static boolean named(String id) {
        return id != null && !id.isBlank() && !normalize(id).startsWith("unnamed")
                && !Set.of("unknown", "unverified", "tbd", "not_instrumented").contains(normalize(id));
    }

    private static Review invalid(String reason) { return new Review(Status.VOID, reason); }
    private static Review blocked(String reason) { return new Review(Status.BLOCKED, reason); }
}
