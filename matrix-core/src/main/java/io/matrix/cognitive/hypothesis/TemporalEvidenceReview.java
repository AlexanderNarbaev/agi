package io.matrix.cognitive.hypothesis;

import io.matrix.cognitive.CognitiveStore;
import io.matrix.cognitive.MicroWorldCodec;
import io.matrix.cognitive.WorldAdaptationEvent;
import io.matrix.cognitive.WorldModelRevision;
import io.matrix.cognitive.microworld.WorldInput;
import io.matrix.knowledge.Case;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.standing.ModelRevisionBinding;
import io.matrix.knowledge.standing.ModelRevisionLineage;
import io.matrix.knowledge.standing.OccurrenceApplicability;
import io.matrix.knowledge.standing.OccurrenceStanding;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Read-only Stage 2 follow-up over a quiescent research snapshot. The output is
 * an investigation proposal. It issues no permission, consumes no probe and
 * never changes a standing, activation or epoch.
 */
public final class TemporalEvidenceReview {
    private TemporalEvidenceReview() {}

    public enum Mode { PASSIVE, RECHECK_CONTRAST, RECHECK_COVERAGE }
    public enum Status { INCOMPLETE, CONTAMINATED, NO_CONTRAST, UNRESOLVED, CONTRAST }

    public record Contrast(String assignment, String earlierOccurrence, String laterOccurrence) {}
    public record Review(Status status, List<Contrast> contrasts, List<String> unresolved,
                         String suggestedAssignment, String reason) {
        public Review {
            contrasts = List.copyOf(contrasts);
            unresolved = List.copyOf(unresolved);
        }
    }

    record Sample(long sequence, String occurrence, String key, boolean value,
                  OccurrenceStanding standing) {}

    public static Review read(CognitiveStore store, KnowledgeStore knowledge, String workspace,
                              String model, Mode mode) {
        Objects.requireNonNull(mode);
        WorldModelRevision current = store.activeWorldModelRevision(workspace, model);
        if (current == null || current.environmentId() == null || current.environmentId().isBlank()) {
            return incomplete("NO_CURRENT_MODEL");
        }
        var scope = HypothesisFormationServedScope.recover(store, workspace, model);
        if (!scope.present()) return incomplete(scope.code());
        var declaration = HypothesisFormationGrammarDeclaration.recover(store, workspace, model);
        if (!declaration.present()) return incomplete(declaration.code());
        Set<String> keys = Set.copyOf(declaration.grammar().canonicalKeys());
        if (!keys.containsAll(scope.reserved()) || !keys.containsAll(scope.held())
                || !java.util.Collections.disjoint(scope.reserved(), scope.held())
                || new HashSet<>(scope.held()).size() != scope.held().size()) {
            return incomplete("INVALID_PARTITION");
        }
        var revisions = store.worldModelRevisions(workspace).stream().map(r ->
                new ModelRevisionBinding(r.id(), r.version(), r.parentVersion(),
                        r.epoch(), r.environmentId())).toList();
        String active = current.id() + "@" + current.version();
        Map<String, Case> cases = new HashMap<>();
        for (Case c : knowledge.cases(workspace)) cases.put(c.id(), c);
        Map<String, WorldAdaptationEvent> rows = new HashMap<>();
        for (var event : store.worldAdaptationEvents(workspace, model)) {
            if (!WorldAdaptationEvent.KIND_OBSERVATION.equals(event.kind())) continue;
            if (event.assignmentKey() == null) return incomplete("MISSING_ASSIGNMENT");
            if (scope.reserved().contains(event.assignmentKey())) return contaminated();
            if (!current.epoch().equals(event.epoch())
                    || !current.environmentId().equals(event.environmentId())) continue;
            if (!keys.contains(event.assignmentKey())
                    || event.observationId() == null || event.observationId().isBlank()
                    || rows.putIfAbsent(event.observationId(), event) != null) {
                return incomplete("AMBIGUOUS_EVENT");
            }
        }
        var executions = store.probeExecutions(workspace);
        for (var execution : executions) {
            if (!execution.executed() || !current.environmentId().equals(execution.environmentId())) continue;
            if (execution.assignmentKey() == null) return incomplete("MISSING_ASSIGNMENT");
            if (scope.reserved().contains(execution.assignmentKey())) return contaminated();
        }
        Set<String> matched = new HashSet<>();
        List<Sample> samples = new ArrayList<>();
        Set<String> variables = Set.copyOf(declaration.grammar().variables());
        for (var occurrence : knowledge.occurrences(workspace)) {
            var binding = knowledge.occurrenceBinding(workspace, occurrence.id());
            if (binding == null) continue;
            var applicable = ModelRevisionLineage.continuousSuccessors(
                    binding.modelRevisionId(), revisions);
            if (!OccurrenceApplicability.judge(binding, current.environmentId(),
                    current.epoch(), active, applicable).certifies()) continue;
            Case c = cases.get(occurrence.caseId());
            if (c == null || !occurrence.caseId().equals(binding.caseId())
                    || !occurrence.id().equals(binding.occurrenceId())
                    || !workspace.equals(binding.workspaceId())) return incomplete("MISBOUND_CASE");
            WorldInput input;
            try {
                input = MicroWorldCodec.parseAssignment(c.conditions(), variables);
            } catch (IllegalArgumentException | IndexOutOfBoundsException malformed) {
                return incomplete("INVALID_ASSIGNMENT");
            }
            if (!MicroWorldCodec.describe(input).equals(c.conditions())) {
                return incomplete("NONCANONICAL_ASSIGNMENT");
            }
            if (scope.reserved().contains(input.key())) return contaminated();
            var row = HypothesisValidationRequirement.resolveAct(executions, rows, occurrence, input);
            if (row == null || !matched.add(row.id()) || !c.id().equals(row.caseId())
                    || !keys.contains(input.key()) || !input.key().equals(row.assignmentKey())
                    || !input.key().equals(binding.assignmentKey())) return incomplete("MISBOUND_ACT");
            String postWriteKey = model + "@" + row.modelVersion();
            if (row.modelVersion() == null || row.modelVersion().isBlank()
                    || !applicable.contains(postWriteKey)
                    || !ModelRevisionLineage.continuousSuccessors(postWriteKey, revisions)
                            .contains(active)) return incomplete("MISBOUND_EVENT_REVISION");
            boolean on = MicroWorldCodec.describeOutcome(true).equals(c.outcome());
            if (!MicroWorldCodec.describeOutcome(on).equals(c.outcome())
                    || !Boolean.toString(on).equals(row.observedValue())
                    || !MicroWorldCodec.caseIdFor(input, on).equals(c.id())) {
                return incomplete("MISBOUND_OUTCOME");
            }
            // Use the ledger sequence. Wall time and the lexical order of occurrence IDs
            // cannot determine which of two observations came first.
            samples.add(new Sample(row.sequence(), occurrence.id(), input.key(), on,
                    knowledge.standingOf(workspace, occurrence.id())));
        }
        if (matched.size() != rows.size()) return incomplete("UNRESOLVED_EVENT_LINK");
        int remaining = HypothesisConfirmation.budgetRemaining(store, knowledge,
                workspace, scope.probeBudget());
        return summarize(samples, scope.reserved(), Set.copyOf(scope.held()), remaining, mode);
    }

    static Review summarize(List<Sample> samples, Set<String> reserved, Set<String> held,
                            int remaining, Mode mode) {
        Map<String, Sample> last = new TreeMap<>();
        List<Contrast> changed = new ArrayList<>();
        List<String> unresolved = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        Set<Long> sequences = new HashSet<>();
        Set<String> questionable = new TreeSet<>();
        for (Sample sample : samples.stream().sorted(Comparator.comparingLong(Sample::sequence)).toList()) {
            if (reserved.contains(sample.key())) return contaminated();
            if (!ids.add(sample.occurrence()) || !sequences.add(sample.sequence())) {
                return incomplete("AMBIGUOUS_SEQUENCE_OR_ACT");
            }
            if (sample.standing() != OccurrenceStanding.ADMITTED) {
                // A disagreement with an instrument may reflect its timing. It
                // never becomes a constraint on the current model here.
                unresolved.add(sample.occurrence());
                questionable.add(sample.key());
                continue;
            }
            Sample previous = last.put(sample.key(), sample);
            if (previous != null && previous.value() != sample.value()) {
                changed.add(new Contrast(sample.key(), previous.occurrence(), sample.occurrence()));
                questionable.add(sample.key());
            }
        }
        if (samples.isEmpty()) return incomplete("NO_OBSERVATIONS");
        Status status = !changed.isEmpty() ? Status.CONTRAST
                : !unresolved.isEmpty() ? Status.UNRESOLVED : Status.NO_CONTRAST;
        String suggestion = null;
        if (mode != Mode.PASSIVE && remaining > 0) {
            questionable.removeAll(held);
            if (!questionable.isEmpty()) suggestion = questionable.iterator().next();
            else if (mode == Mode.RECHECK_COVERAGE) {
                suggestion = last.values().stream().filter(s -> !held.contains(s.key()))
                        .min(Comparator.comparingLong(Sample::sequence)).map(Sample::key).orElse(null);
            }
        }
        String reason = mode == Mode.PASSIVE ? "PASSIVE" : remaining <= 0 ? "BUDGET_EXHAUSTED"
                : suggestion == null ? "NO_ELIGIBLE_RECHECK" : "REQUIRES_FRESH_AUTHORIZATION";
        return new Review(status, changed, unresolved, suggestion, reason);
    }

    private static Review incomplete(String code) {
        return new Review(Status.INCOMPLETE, List.of(), List.of(), null, code);
    }

    private static Review contaminated() {
        return new Review(Status.CONTAMINATED, List.of(), List.of(), null, "RESERVED_OBSERVED");
    }
}
