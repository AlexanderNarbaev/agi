package io.matrix.cognitive.distributed;

import io.matrix.cognitive.DispatchIntent;
import io.matrix.cognitive.RemoteReportAssessor;
import io.matrix.contract.Provenance;
import io.matrix.contract.bridge.BridgeCapability;
import io.matrix.contract.bridge.BridgeEnvelope;
import io.matrix.contract.bridge.BridgePayload;
import io.matrix.contract.bridge.BridgeProtocol;
import io.matrix.contract.bridge.CognitiveTaskReport;
import io.matrix.contract.bridge.CognitiveTaskRequest;
import io.matrix.contract.bridge.CognitiveTaskResponse;
import io.matrix.contract.bridge.TaskEnvelopeInspection;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Offline Chain A study. Each call uses a fixed dispatch snapshot and the grants
 * in force at review. It cannot send a request, write a verdict or authorize an action.
 * No peer inbox is consulted. A local alternative is restricted to fresh selection
 * of read-only work, since a silent peer may have committed an effect.
 */
public final class DispatchContinuityStudy {
    private DispatchContinuityStudy() {
    }

    public enum OutageMode {
        ABSTAIN, BOUNDED_RETRY, LOCAL_READ_ONLY
    }

    public enum Step {
        KEEP_CLOSED, REVIEW_RECORDED_ANSWER, ABSTAIN, RETRY_SAME_REQUEST, RESELECT_LOCAL_READ_ONLY,
        AWAIT_RESULT, INVALID_MESSAGE, WRONG_SCOPE, REVOKED, EXPIRED, NO_RESULT,
        UNBOUND_PROPOSITION, REVIEW_RELATION, ASSESSED
    }

    /**
     * The request and expected proposition come from the original local task.
     * Silence counts deliveries without an answer, including the most recent outage.
     */
    public record Snapshot(CognitiveTaskRequest request, DispatchIntent.State state,
                           String expectedProposition, int silentDeliveries, long elapsedMillis) {
        public Snapshot {
            Objects.requireNonNull(request);
            Objects.requireNonNull(state);
            if (silentDeliveries < 0 || elapsedMillis < 0) {
                throw new IllegalArgumentException("negative attempt count or elapsed time");
            }
        }
    }

    public record Review(Step step, Optional<RemoteReportAssessor.Verdict> verdict) {
        private static Review stop(Step step) {
            return new Review(step, Optional.empty());
        }
    }

    /** Uses CD-047's distinction between polls and deliveries that produced no answer. */
    public static Step outage(Snapshot snapshot, OutageMode mode, DispatchPolicy policy,
                              boolean delegationStillPermitted, boolean localReadAvailable) {
        Objects.requireNonNull(mode);
        Objects.requireNonNull(policy);
        if (snapshot.state().terminal()) {
            return Step.KEEP_CLOSED;
        }
        if (snapshot.state() == DispatchIntent.State.COMPLETED) {
            return Step.REVIEW_RECORDED_ANSWER;
        }
        CognitiveTaskRequest request = snapshot.request();
        if (snapshot.elapsedMillis() >= request.deadlineMillis()) {
            return Step.EXPIRED;
        }
        if (!inScope(request) || request.inputBytes() > policy.maxPayloadBytes()) {
            return Step.WRONG_SCOPE;
        }
        return switch (mode) {
            case ABSTAIN -> Step.ABSTAIN;
            case LOCAL_READ_ONLY -> localReadAvailable ? Step.RESELECT_LOCAL_READ_ONLY : Step.ABSTAIN;
            case BOUNDED_RETRY -> {
                if (!delegationStillPermitted) {
                    yield Step.REVOKED;
                }
                yield snapshot.silentDeliveries() > 0 && snapshot.silentDeliveries() <= policy.maxRetries()
                        ? Step.RETRY_SAME_REQUEST : Step.ABSTAIN;
            }
        };
    }

    /** Evaluate a signed reply pair against local evidence. Peer confidence has no vote. */
    public static Review review(Snapshot snapshot, TaskEnvelopeInspection policy,
                                BridgeEnvelope responseMessage, BridgeEnvelope reportMessage,
                                RemoteReportAssessor.LocalEvidence evidence) {
        if (snapshot.state().terminal()) {
            return Review.stop(Step.KEEP_CLOSED);
        }
        if (snapshot.state() == DispatchIntent.State.COMPLETED) {
            return Review.stop(Step.REVIEW_RECORDED_ANSWER);
        }
        if (policy == null || !policy.granted(BridgeCapability.INFERENCE_RESPONSE)) {
            return Review.stop(Step.REVOKED);
        }
        CognitiveTaskRequest request = snapshot.request();
        if (!inScope(request)) {
            return Review.stop(Step.WRONG_SCOPE);
        }
        if (snapshot.elapsedMillis() >= request.deadlineMillis()) {
            return Review.stop(Step.EXPIRED);
        }
        BridgePayload responsePayload = policy.read(responseMessage, request.requestId(),
                BridgeCapability.INFERENCE_RESPONSE).orElse(null);
        if (responsePayload == null || responsePayload.taskResponse() == null) {
            return Review.stop(Step.INVALID_MESSAGE);
        }
        CognitiveTaskResponse answer = responsePayload.taskResponse();
        if (!answer.answers(request) || !answer.responderId().equals(responseMessage.senderId())
                || !request.requiredCapability().equals(answer.capabilityId())
                || !request.capabilityVersion().equals(answer.capabilityVersion())
                || !request.requestId().equals(answer.correlation().idempotencyKey())
                || !attributed(answer.provenance())
                || !answer.provenance().origin().equals(responsePayload.provenance().origin())) {
            return Review.stop(Step.WRONG_SCOPE);
        }
        // A progress response can carry a synthetic correlation. It never admits evidence.
        if (answer.status() == CognitiveTaskResponse.Status.IN_PROGRESS) {
            return Review.stop(Step.AWAIT_RESULT);
        }
        if (answer.status() != CognitiveTaskResponse.Status.COMPLETED
                || answer.result() == null || answer.result().isBlank() || reportMessage == null) {
            return Review.stop(Step.NO_RESULT);
        }
        if (!answer.correlation().equals(request.correlation())) {
            return Review.stop(Step.WRONG_SCOPE);
        }
        BridgePayload reportPayload = policy.read(reportMessage, request.requestId(),
                BridgeCapability.INFERENCE_RESPONSE).orElse(null);
        if (reportPayload == null || reportPayload.taskReport() == null) {
            return Review.stop(Step.INVALID_MESSAGE);
        }
        return assessReport(snapshot, responsePayload, reportPayload, evidence);
    }

    private static Review assessReport(Snapshot snapshot, BridgePayload responsePayload,
                                       BridgePayload reportPayload, RemoteReportAssessor.LocalEvidence evidence) {
        CognitiveTaskRequest request = snapshot.request();
        CognitiveTaskResponse answer = responsePayload.taskResponse();
        CognitiveTaskReport report = reportPayload.taskReport();
        if (report.protocolVersion() != request.protocolVersion() || !request.taskId().equals(report.taskId())
                || !request.requestId().equals(report.requestId())
                || !answer.responderId().equals(report.responderId())
                || !request.requiredCapability().equals(report.capabilityId())
                || !request.capabilityVersion().equals(report.capabilityVersion())
                || !attributed(report.provenance()) || answer.at() == null || answer.at().isBlank()
                || !answer.at().equals(report.at())
                || !answer.provenance().origin().equals(report.provenance().origin())
                || !report.provenance().origin().equals(reportPayload.provenance().origin())) {
            return Review.stop(Step.WRONG_SCOPE);
        }
        // W53 can supply a task id as the subject. It does not identify a proposition.
        if (report.subjectProposition().equals(request.taskId())
                || !report.subjectProposition().equals(snapshot.expectedProposition())) {
            return Review.stop(Step.UNBOUND_PROPOSITION);
        }
        if (report.relation() != CognitiveTaskReport.Relation.SUPPORTS) {
            return Review.stop(Step.REVIEW_RELATION);
        }
        // The assessor sees report.derivedFrom(). Do not let a narrower list hide a return.
        var lineage = new HashSet<>(report.derivedFrom());
        if (lineage.stream().anyMatch(id -> id == null || id.isBlank())
                || !lineage.containsAll(answer.provenance().derivedFrom())
                || !lineage.containsAll(report.provenance().derivedFrom())
                || !lineage.containsAll(responsePayload.provenance().derivedFrom())
                || !lineage.containsAll(reportPayload.provenance().derivedFrom())) {
            return Review.stop(Step.WRONG_SCOPE);
        }
        // Restrict this study to literal affirmative answers. The report cannot
        // lend its proposition to an unrelated result signed for the same task.
        if (!report.subjectProposition().equals(answer.result())) {
            return Review.stop(Step.UNBOUND_PROPOSITION);
        }
        String supplied = request.context().get(CognitiveCoordinator.SUPPLIED_KEY);
        List<String> records = supplied == null || supplied.isEmpty() ? List.of() : List.of(supplied.split(",", -1));
        if (records.stream().anyMatch(id -> id.isBlank() || !id.strip().equals(id))) {
            return Review.stop(Step.WRONG_SCOPE);
        }
        var verdict = new RemoteReportAssessor(evidence).assess(request, answer, report, records);
        return new Review(Step.ASSESSED, Optional.of(verdict));
    }

    private static boolean inScope(CognitiveTaskRequest request) {
        return request.protocolVersion() == BridgeProtocol.VERSION
                && CoordinatorRemoteExecutor.COGNITIVE_INFERENCE.equals(request.requiredCapability())
                && "v1".equals(request.capabilityVersion())
                && "cognitive-task-response/v1".equals(request.outputContract())
                && request.payloadHash() != null && !request.payloadHash().isBlank()
                && request.requestId().equals(request.correlation().idempotencyKey())
                && request.withinPayloadLimit() && attributed(request.provenance());
    }

    private static boolean attributed(Provenance source) {
        return source != null && source.origin() != null && !source.origin().isBlank()
                && source.recordedAt() != null && !source.recordedAt().isBlank();
    }
}
