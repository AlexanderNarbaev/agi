package io.matrix.crj.runner;

import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.algorithms.Procedure;
import io.matrix.cognitive.report.LearnedClaim;
import io.matrix.cognitive.report.ReportClaimLearner;
import io.matrix.cognitive.report.ReportJourneyMethod;
import io.matrix.cognitive.report.ReportJourneyTrace;
import io.matrix.cognitive.report.ReportProcedureLearner;
import io.matrix.cognitive.report.ReportProcedureMethod;
import io.matrix.knowledge.AbstractionLevel;
import io.matrix.knowledge.ArtifactReportResource;
import io.matrix.knowledge.KnowledgeWorkbench;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** DEV intervention. Only Crj01ArmRunner's fresh scratch database is eligible.
 * Observations are real effects on synthetic requests. No production admission. */
final class Crj01ObservedLearning {
    enum Mode { LEGACY_DEBUG, PROCEDURE_ONLY, PROCEDURE_AND_CLAIMS }
    private static final String WORKSPACE = "crj01-arm-c";
    private static final String AT = "2026-11-21T00:00:00Z";
    private static final AbstractionLevel LEVEL = AbstractionLevel.INTRODUCTORY;

    record Result(Mode mode, List<String> episodes, Procedure procedure, List<LearnedClaim> claims,
                  String refusal) {
        Result {
            episodes = List.copyOf(episodes);
            claims = List.copyOf(claims);
        }

        String methodAfterRestart(CognitiveStore store) {
            if (refusal != null || procedure == null || !procedure.active() || !procedure.validated()
                    || !store.procedures(WORKSPACE).contains(procedure)
                    || (mode == Mode.PROCEDURE_AND_CLAIMS && claims.isEmpty())
                    || !Set.copyOf(store.learnedClaims(WORKSPACE)).equals(Set.copyOf(claims))) {
                return null;
            }
            return new ReportProcedureMethod(procedure).capability().id();
        }
    }

    private Crj01ObservedLearning() {}

    static void checkPartitions(List<String> observations, List<String> validation,
                                Crj01ArmRunner.Split evaluation) {
        if (observations.isEmpty() || validation.size() < Math.max(ReportProcedureLearner.MINIMUM_CASES,
                ReportClaimLearner.MINIMUM_CASES)) throw new IllegalArgumentException("insufficient DEV split");
        Set<String> questions = new HashSet<>();
        for (var row : evaluation.cases()) questions.add(key(row.question()));
        for (var group : List.of(observations, validation)) {
            for (String question : group) {
                if (!questions.add(key(question))) throw new IllegalArgumentException("reused DEV question");
            }
        }
    }

    private static String key(String question) {
        String normalized = Normalizer.normalize(question, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
        if (normalized.isBlank()) throw new IllegalArgumentException("empty question");
        return normalized;
    }

    static Result prepare(Mode mode, KnowledgeWorkbench bench, CognitiveStore store,
                          ArtifactReportResource route, List<String> observed, List<String> validation,
                          Crj01ArmRunner.Split evaluation) {
        if (mode == null || mode == Mode.LEGACY_DEBUG || !store.episodes(WORKSPACE).isEmpty()
                || !store.procedures(WORKSPACE).isEmpty() || !store.learnedClaims(WORKSPACE).isEmpty()) {
            throw new IllegalArgumentException("expected a fresh DEV learning arm");
        }
        checkPartitions(observed, validation, evaluation);
        Set<String> excluded = new HashSet<>();
        for (var row : evaluation.cases()) {
            excluded.add(row.id());
            excluded.add(row.idempotencyKey());
        }
        List<String> episodes = new ArrayList<>();
        for (String question : observed) {
            String key = "dev-observed-" + episodes.size();
            if (excluded.contains(key)) throw new IllegalArgumentException("reserved action");
            var request = new ArtifactReportResource.ReportRequest(question, null, true, key, LEVEL.name());
            var outcome = route.journey(WORKSPACE, request, ReportJourneyMethod.REFERENCE_ID).outcome();
            if (!outcome.effectVerified() || !"WRITTEN".equals(outcome.disposition())
                    || !"ANSWERED".equals(outcome.epistemicDisposition())
                    || !ReportJourneyMethod.REFERENCE_ID.equals(outcome.methodId())
                    || !outcome.sha256().equals(outcome.bytesSha256())) {
                return new Result(mode, episodes, null, List.of(), "NO_VERIFIED_REFERENCE_EFFECT");
            }
            String episode = ReportJourneyTrace.episodeId(outcome.taskId());
            var kept = ReportJourneyTrace.retained(store, episode);
            if (kept == null || kept.historical() || !question.equals(kept.question())
                    || !outcome.sha256().equals(kept.sha256()) || !LEVEL.name().equals(kept.level())
                    || excluded.contains(episode) || episodes.contains(episode)) {
                return new Result(mode, episodes, null, List.of(), "UNBOUND_RETENTION");
            }
            episodes.add(episode);
        }
        var traces = ReportProcedureLearner.observationsFrom(store, episodes);
        var evidence = ReportClaimLearner.observationsFrom(store, episodes);
        if (traces.size() != observed.size() || evidence.size() != observed.size()
                || traces.stream().anyMatch(t -> t.claimIds().isEmpty() || t.sourceIds().isEmpty())) {
            return new Result(mode, episodes, null, List.of(), "MISSING_TRACE_EVIDENCE");
        }
        List<ReportProcedureLearner.Case> cases = new ArrayList<>();
        for (String question : validation) {
            cases.add(new ReportProcedureLearner.Case("dev-validation-" + cases.size(), question, LEVEL));
        }
        var method = new ReportProcedureLearner(bench, store).learn(WORKSPACE, traces, cases, excluded, AT);
        if (!method.promoted()) return new Result(mode, episodes, null, List.of(), method.reason());
        if (mode == Mode.PROCEDURE_ONLY) return new Result(mode, episodes, method.procedure(), List.of(), null);
        var checks = cases.stream().map(c -> new ReportClaimLearner.Case(c.caseId(), c.question(),
                c.level())).toList();
        var claims = new ReportClaimLearner(bench, store).learn(WORKSPACE, evidence, checks, excluded, AT);
        return new Result(mode, episodes, method.procedure(), claims.claims(),
                claims.promoted() ? null : claims.reason());
    }
}
