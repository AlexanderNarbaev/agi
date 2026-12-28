package io.matrix.cognitive.distributed;

import io.matrix.cognitive.DispatchIntent.State;
import io.matrix.cognitive.RemoteReportAssessor.Disposition;
import io.matrix.cognitive.RemoteReportAssessor.LocalEvidence;
import io.matrix.cognitive.distributed.DispatchContinuityStudy.OutageMode;
import io.matrix.cognitive.distributed.DispatchContinuityStudy.Review;
import io.matrix.cognitive.distributed.DispatchContinuityStudy.Snapshot;
import io.matrix.cognitive.distributed.DispatchContinuityStudy.Step;
import io.matrix.contract.Correlation;
import io.matrix.contract.Provenance;
import io.matrix.contract.bridge.BridgeCapability;
import io.matrix.contract.bridge.BridgeEnvelope;
import io.matrix.contract.bridge.BridgePayload;
import io.matrix.contract.bridge.BridgePayloadCodec;
import io.matrix.contract.bridge.BridgeProtocol;
import io.matrix.contract.bridge.CognitiveTaskReport;
import io.matrix.contract.bridge.CognitiveTaskReport.Relation;
import io.matrix.contract.bridge.CognitiveTaskRequest;
import io.matrix.contract.bridge.CognitiveTaskResponse;
import io.matrix.contract.bridge.CognitiveTaskResponse.Status;
import io.matrix.contract.bridge.HmacBridgeSigner;
import io.matrix.contract.bridge.TaskEnvelopeInspection;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.matrix.cognitive.distributed.DispatchContinuityStudy.outage;
import static io.matrix.cognitive.distributed.DispatchContinuityStudy.review;
import static org.junit.jupiter.api.Assertions.*;

class DispatchContinuityStudyTest {
    private static final String AT = "2026-12-27T10:00:00Z";
    private static final String PEER = "chain-b-brain-runtime";
    private static final String PROPOSITION = "The lamp is lit";
    private static final Provenance SOURCE = Provenance.of("chain-b", AT);
    private static final HmacBridgeSigner SIGNER = new HmacBridgeSigner("synthetic study key");
    private static final TaskEnvelopeInspection RIGHTS = new TaskEnvelopeInspection(
            PEER, SIGNER, Set.of(BridgeCapability.INFERENCE_RESPONSE), 4096);
    private static final DispatchPolicy LIMITS = new DispatchPolicy(128, 1, 2, 10, 20);
    private static final CognitiveTaskRequest TASK = new CognitiveTaskRequest(
            BridgeProtocol.VERSION, "task", "req", new Correlation("corr", "parent", "ep", "req"),
            "parent", "chain-a-epistemic-core", CoordinatorRemoteExecutor.COGNITIVE_INFERENCE, "v1",
            CognitiveTaskRequest.Kind.COGNITIVE_INFERENCE, "Is the lamp lit?",
            Map.of(CognitiveCoordinator.SUPPLIED_KEY, "sent-1,sent-2"), List.of(),
            "cognitive-task-response/v1", 10, 20, 128, 1, Provenance.of("chain-a", AT), "hash-req", null);
    private static final Snapshot IN_FLIGHT = new Snapshot(TASK, State.DISPATCHED, PROPOSITION, 1, 2);
    private static final BridgeEnvelope ANSWER = answer(Status.COMPLETED, TASK.payloadHash());
    private static final BridgeEnvelope REPORT = report(TASK.taskId(), PROPOSITION, Relation.SUPPORTS,
            List.of(), SOURCE);

    @Test
    void outageOnlySuggestsAReadOnlyAlternativeWhenOneExists() {
        assertEquals(Step.ABSTAIN, outage(IN_FLIGHT, OutageMode.ABSTAIN, LIMITS, true, true));
        assertEquals(Step.ABSTAIN, outage(IN_FLIGHT, OutageMode.LOCAL_READ_ONLY, LIMITS, true, false));
        assertEquals(Step.RESELECT_LOCAL_READ_ONLY,
                outage(IN_FLIGHT, OutageMode.LOCAL_READ_ONLY, LIMITS, false, true));
        assertEquals(Step.REVOKED, outage(IN_FLIGHT, OutageMode.BOUNDED_RETRY, LIMITS, false, true));
        assertEquals(Step.RETRY_SAME_REQUEST, outage(IN_FLIGHT, OutageMode.BOUNDED_RETRY, LIMITS, true, false));
        var spent = new Snapshot(TASK, State.DISPATCHED, PROPOSITION, LIMITS.maxRetries() + 1, 1);
        assertEquals(Step.ABSTAIN, outage(spent, OutageMode.BOUNDED_RETRY, LIMITS, true, false));
        assertThrows(IllegalArgumentException.class,
                () -> new Snapshot(TASK, State.DISPATCHED, PROPOSITION, -1, 0));
    }

    @Test
    void neitherSilenceNorALateReplyReopensTheDecision() {
        for (State state : State.values()) {
            if (state.terminal() || state == State.COMPLETED) {
                Snapshot snapshot = new Snapshot(TASK, state, PROPOSITION, 1, 2);
                Step expected = state.terminal() ? Step.KEEP_CLOSED : Step.REVIEW_RECORDED_ANSWER;
                assertEquals(expected, outage(snapshot, OutageMode.BOUNDED_RETRY, LIMITS, true, true));
                assertEquals(expected, review(snapshot, RIGHTS, ANSWER, REPORT, evidence(1, 0)).step());
            }
        }
        Snapshot late = new Snapshot(TASK, State.DISPATCHED, PROPOSITION, 1, TASK.deadlineMillis());
        assertEquals(Step.EXPIRED, outage(late, OutageMode.LOCAL_READ_ONLY, LIMITS, true, true));
        assertEquals(Step.EXPIRED, review(late, RIGHTS, ANSWER, REPORT, evidence(1, 0)).step());
    }

    @Test
    void runningAndMissingReportsAreNotEvidence() {
        var pending = answer(Status.IN_PROGRESS, TASK.payloadHash());
        assertEquals(Step.AWAIT_RESULT, review(IN_FLIGHT, RIGHTS, pending, null, LocalEvidence.NONE).step());
        assertEquals(Step.NO_RESULT, review(IN_FLIGHT, RIGHTS, ANSWER, null, LocalEvidence.NONE).step());
        var refused = answer(Status.REFUSED, TASK.payloadHash());
        assertEquals(Step.NO_RESULT, review(IN_FLIGHT, RIGHTS, refused, REPORT, evidence(1, 0)).step());
    }

    @Test
    void eachSignedEnvelopeNeedsStandingAndIdentity() {
        var revoked = new TaskEnvelopeInspection(PEER, SIGNER, Set.of(BridgeCapability.CANDIDATE), 4096);
        assertEquals(Step.REVOKED, review(IN_FLIGHT, revoked, ANSWER, REPORT, evidence(1, 0)).step());
        assertEquals(Step.INVALID_MESSAGE,
                review(IN_FLIGHT, RIGHTS, ANSWER.withSignature("00"), REPORT, LocalEvidence.NONE).step());
        assertEquals(Step.INVALID_MESSAGE,
                review(IN_FLIGHT, RIGHTS, ANSWER, REPORT.withSignature("00"), LocalEvidence.NONE).step());
        assertEquals(Step.INVALID_MESSAGE, review(IN_FLIGHT, RIGHTS, ANSWER, ANSWER, LocalEvidence.NONE).step());
        assertEquals(Step.WRONG_SCOPE, review(IN_FLIGHT, RIGHTS, answer(Status.COMPLETED, "other"),
                REPORT, LocalEvidence.NONE).step());
        var otherTask = report("other", PROPOSITION, Relation.SUPPORTS, List.of(), SOURCE);
        assertEquals(Step.WRONG_SCOPE, review(IN_FLIGHT, RIGHTS, ANSWER, otherTask, evidence(1, 0)).step());
    }

    @Test
    void theExistingTaskIdSubjectAndContraryReportsCannotBeReadAsSupport() {
        for (String subject : List.of(TASK.taskId(), "another proposition")) {
            BridgeEnvelope message = report(TASK.taskId(), subject, Relation.SUPPORTS, List.of(), SOURCE);
            assertEquals(Step.UNBOUND_PROPOSITION,
                    review(IN_FLIGHT, RIGHTS, ANSWER, message, evidence(2, 0)).step());
        }
        var unrelated = new Snapshot(TASK, State.DISPATCHED, "another proposition", 1, 2);
        var otherSubject = report(TASK.taskId(), unrelated.expectedProposition(),
                Relation.SUPPORTS, List.of(), SOURCE);
        assertEquals(Step.UNBOUND_PROPOSITION,
                review(unrelated, RIGHTS, ANSWER, otherSubject, evidence(2, 0)).step());
        for (Relation relation : List.of(Relation.CONTRADICTS, Relation.INDEPENDENT)) {
            BridgeEnvelope message = report(TASK.taskId(), PROPOSITION, relation, List.of(), SOURCE);
            assertEquals(Step.REVIEW_RELATION, review(IN_FLIGHT, RIGHTS, ANSWER, message, evidence(2, 0)).step());
        }
    }

    @Test
    void localEvidenceSettlesThePropositionAndLineageSurvives() {
        Review alone = review(IN_FLIGHT, RIGHTS, ANSWER, REPORT, LocalEvidence.NONE);
        assertEquals(Step.ASSESSED, alone.step());
        assertEquals(Disposition.UNRESOLVED, alone.verdict().orElseThrow().disposition());
        assertEquals(Disposition.SUPPORTED, review(IN_FLIGHT, RIGHTS, ANSWER, REPORT, evidence(1, 0))
                .verdict().orElseThrow().disposition());
        assertEquals(Disposition.REJECTED, review(IN_FLIGHT, RIGHTS, ANSWER, REPORT, evidence(1, 1))
                .verdict().orElseThrow().disposition());
        var returnPath = report(TASK.taskId(), PROPOSITION, Relation.SUPPORTS, List.of("sent-2"), SOURCE);
        var verdict = review(IN_FLIGHT, RIGHTS, ANSWER, returnPath, evidence(1, 0)).verdict().orElseThrow();
        assertEquals(Disposition.QUALIFIED, verdict.disposition());
        assertEquals(List.of("sent-2"), verdict.returning());
        var origin = new Provenance(null, "chain-b", null, null, List.of("sent-1"), AT);
        var hidden = report(TASK.taskId(), PROPOSITION, Relation.SUPPORTS, List.of(), origin);
        assertEquals(Step.WRONG_SCOPE, review(IN_FLIGHT, RIGHTS, ANSWER, hidden, evidence(1, 0)).step());
    }

    private static LocalEvidence evidence(int support, int contradiction) {
        return new LocalEvidence() {
            @Override
            public int supporting(String proposition) {
                assertEquals(PROPOSITION, proposition);
                return support;
            }

            @Override
            public int contradicting(String proposition) {
                assertEquals(PROPOSITION, proposition);
                return contradiction;
            }
        };
    }

    private static BridgeEnvelope answer(Status status, String hash) {
        CognitiveTaskResponse response = new CognitiveTaskResponse(TASK.taskId(), TASK.requestId(),
                TASK.correlation(), hash, PEER, TASK.requiredCapability(), TASK.capabilityVersion(), status,
                status == Status.COMPLETED ? PROPOSITION : null, 1.0, CognitiveTaskResponse.ConfidenceBasis.DECLARED,
                List.of(), null, null, List.of(), List.of(), List.of(), List.of(), SOURCE, "fixture",
                1L, "trace", status == Status.COMPLETED ? null : "no completion", AT);
        return signed(BridgePayload.ofTaskResponse(response, SOURCE));
    }

    private static BridgeEnvelope report(String taskId, String subject, Relation relation,
                                         List<String> lineage, Provenance provenance) {
        CognitiveTaskReport report = new CognitiveTaskReport(BridgeProtocol.VERSION, taskId,
                TASK.requestId(), subject, null, relation, 1.0, CognitiveTaskReport.ConfidenceBasis.DECLARED,
                lineage, PEER, TASK.requiredCapability(), "v1", List.of(), provenance, AT);
        return signed(BridgePayload.ofTaskReport(report, SOURCE));
    }

    private static BridgeEnvelope signed(BridgePayload body) {
        var message = new BridgeEnvelope(BridgeProtocol.NAME, BridgeProtocol.VERSION, TASK.requestId(),
                AT, PEER, BridgeCapability.INFERENCE_RESPONSE, new BridgePayloadCodec().encode(body), null);
        return message.withSignature(message.sign(SIGNER));
    }
}
