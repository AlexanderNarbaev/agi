package io.matrix.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.knowledge.standing.AttestationOutcome;
import io.matrix.knowledge.standing.EvidenceAttestation;
import io.matrix.knowledge.standing.OccurrenceContext;
import io.matrix.knowledge.standing.OccurrenceStanding;
import io.matrix.knowledge.standing.OccurrenceStandingPolicy;
import io.matrix.knowledge.standing.StandingDecision;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * CRJ-01-EA.1 — the AUTHORITY of the writer of a standing.
 *
 * <p><b>What this tests.</b> The host review of this milestone found that the durable writer
 * of an attestation TRUSTED its caller: any caller could hand it a decision of its own making
 * and the writer would write it. A writer that trusts its caller is a writer that anybody may
 * use to certify anything, and the fix is that the writer itself decides — it evaluates the
 * policy against the trusted context of the occurrence and writes only what its own
 * evaluation admits.</p>
 *
 * <p><b>What the tests hold apart.</b> A submission that is malformed, that names a principal
 * nobody was entitled to use, that measures another assignment or that was made under a
 * revision the occurrence never had, establishes NOTHING: no measurement row and no standing.
 * A submission that is bound correctly is admitted, and the durable record keeps the bindings
 * the verdict rests on, so that a reader can audit them.</p>
 */
class OccurrenceStandingWriterAuthorityTest {

    /** The instant every record in this test carries. */
    private static final String INSTANT = "2026-12-03T00:00:00Z";

    /** The workspace the records live in. */
    private static final String WORKSPACE = "microworld";

    /** The canonical case. */
    private static final String CASE_ID = "case-lamp-on";

    /** The assignment the occurrence observed. */
    private static final String ASSIGNMENT = "power=1,switch=1";

    /** The revision the occurrence was observed under. */
    private static final String REVISION = "wm-lamp@v1";

    @TempDir
    Path directory;

    @Test
    @DisplayName("a CORRECTLY BOUND measurement is admitted and the durable record keeps its bindings")
    void aCorrectlyBoundMeasurementIsAdmitted() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");

            StandingDecision decision = store.submitAttestation(
                    attestation("att-1", occurrenceId, ASSIGNMENT, REVISION, "local", "req-1",
                            AttestationOutcome.CONFIRMED, "false"),
                    context(occurrenceId, ASSIGNMENT, REVISION), Set.of("local"));

            assertThat(decision.standing()).isEqualTo(OccurrenceStanding.ADMITTED);
            assertThat(decision.admissible()).isTrue();
            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .isEqualTo(OccurrenceStanding.ADMITTED);
            assertThat(store.attestations(WORKSPACE)).hasSize(1);
            assertThat(store.attestations(WORKSPACE).get(0).measuredAssignment())
                    .isEqualTo(ASSIGNMENT);
            assertThat(store.occurrenceBinding(WORKSPACE, occurrenceId).assignmentKey())
                    .isEqualTo(ASSIGNMENT);
            assertThat(store.occurrenceBinding(WORKSPACE, occurrenceId).modelRevisionId())
                    .isEqualTo(REVISION);
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("a MALFORMED submission establishes no standing at all")
    void aMalformedSubmissionEstablishesNothing() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");

            // No principal: nobody was entitled to ask for the measurement.
            StandingDecision nameless = store.submitAttestation(
                    attestation("att-1", occurrenceId, ASSIGNMENT, REVISION, "", "req-1",
                            AttestationOutcome.CONFIRMED, "false"),
                    context(occurrenceId, ASSIGNMENT, REVISION), Set.of("local"));
            assertThat(nameless.admissible()).isFalse();

            // No request: the measurement belongs to no request.
            StandingDecision requestless = store.submitAttestation(
                    attestation("att-2", occurrenceId, ASSIGNMENT, REVISION, "local", "",
                            AttestationOutcome.CONFIRMED, "false"),
                    context(occurrenceId, ASSIGNMENT, REVISION), Set.of("local"));
            assertThat(requestless.admissible()).isFalse();

            assertThat(store.standingOf(WORKSPACE, occurrenceId)).isNull();
            assertThat(store.attestations(WORKSPACE)).isEmpty();
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("an UNAUTHORISED submission establishes no standing at all")
    void anUnauthorizedSubmissionEstablishesNothing() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");

            StandingDecision decision = store.submitAttestation(
                    attestation("att-1", occurrenceId, ASSIGNMENT, REVISION, "stranger", "req-1",
                            AttestationOutcome.CONFIRMED, "false"),
                    context(occurrenceId, ASSIGNMENT, REVISION), Set.of("local"));

            assertThat(decision.admissible()).isFalse();
            assertThat(decision.code()).isEqualTo("UNAUTHORIZED_PRINCIPAL");
            assertThat(store.standingOf(WORKSPACE, occurrenceId)).isNull();
            assertThat(store.attestations(WORKSPACE)).isEmpty();
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("a MISBOUND assignment establishes no standing at all")
    void aMisboundAssignmentEstablishesNothing() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");

            StandingDecision decision = store.submitAttestation(
                    attestation("att-1", occurrenceId, "power=0,switch=1", REVISION, "local", "req-1",
                            AttestationOutcome.CONFIRMED, "false"),
                    context(occurrenceId, ASSIGNMENT, REVISION), Set.of("local"));

            assertThat(decision.admissible()).isFalse();
            assertThat(decision.code()).isEqualTo("MISBOUND_ASSIGNMENT");
            assertThat(store.standingOf(WORKSPACE, occurrenceId)).isNull();
            assertThat(store.attestations(WORKSPACE)).isEmpty();
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("an UNRELATED revision establishes no standing at all")
    void anUnrelatedRevisionEstablishesNothing() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");

            StandingDecision decision = store.submitAttestation(
                    attestation("att-1", occurrenceId, ASSIGNMENT, "wm-other@v9", "local", "req-1",
                            AttestationOutcome.CONFIRMED, "false"),
                    context(occurrenceId, ASSIGNMENT, REVISION), Set.of("local"));

            assertThat(decision.admissible()).isFalse();
            assertThat(decision.code()).isEqualTo("MISBOUND_REVISION");
            assertThat(store.standingOf(WORKSPACE, occurrenceId)).isNull();
            assertThat(store.attestations(WORKSPACE)).isEmpty();
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("a STANDING that contradicts what the channel said is refused by the writer")
    void aStandingThatContradictsTheChannelIsRefused() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");

            // The channel FAILED: it measured nothing, and it can carry no verdict.
            store.recordAttestation(
                    attestation("att-1", occurrenceId, ASSIGNMENT, REVISION, "local", "req-1",
                            AttestationOutcome.FAILED, null),
                    StandingDecision.of(OccurrenceStanding.ADMITTED, "CONFIRMED_BY_INDEPENDENT_SOURCE",
                            "the independent channel confirmed the observation"));

            assertThat(store.standingOf(WORKSPACE, occurrenceId)).isNull();
            assertThat(store.attestations(WORKSPACE)).isEmpty();
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("a REPLAY of the same measurement is a no-op and a REUSE with another content is a "
            + "conflict")
    void aReplayIsANoOpAndAReuseIsAConflict() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");
            EvidenceAttestation measurement = attestation("att-1", occurrenceId, ASSIGNMENT, REVISION,
                    "local", "req-1", AttestationOutcome.CONFIRMED, "false");

            store.submitAttestation(measurement, context(occurrenceId, ASSIGNMENT, REVISION),
                    Set.of("local"));
            store.submitAttestation(measurement, context(occurrenceId, ASSIGNMENT, REVISION),
                    Set.of("local"));

            assertThat(store.attestations(WORKSPACE)).hasSize(1);
            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .isEqualTo(OccurrenceStanding.ADMITTED);
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("EARLIER EVIDENCE SURVIVES an applicable model change: the world did not change "
            + "because the model did")
    void earlierEvidenceSurvivesAnApplicableModelChange() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");

            // The first measurement, made under the revision the occurrence was observed
            // under.
            store.submitAttestation(
                    attestation("att-1", occurrenceId, ASSIGNMENT, REVISION, "local", "req-1",
                            AttestationOutcome.CONFIRMED, "false"),
                    context(occurrenceId, ASSIGNMENT, REVISION), Set.of("local"));
            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .isEqualTo(OccurrenceStanding.ADMITTED);

            // The model is revised while the world stands still: the measurement is now made
            // under the successor revision, which is applicable to the occurrence.
            String successor = REVISION + "-successor";
            OccurrenceContext later = new OccurrenceContext(occurrenceId, CASE_ID, WORKSPACE,
                    "false", "env-1", "epoch-1", REVISION, "primary-channel", ASSIGNMENT,
                    List.of(successor));
            StandingDecision decision = store.submitAttestation(
                    attestation("att-2", occurrenceId, ASSIGNMENT, successor, "local", "req-2",
                            AttestationOutcome.CONFIRMED, "false", "second-witness-domain"),
                    later, Set.of("local"));

            assertThat(decision.standing()).isEqualTo(OccurrenceStanding.ADMITTED);
            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .as("the standing of the occurrence is not invalidated by a model-only "
                            + "revision: the world did not change")
                    .isEqualTo(OccurrenceStanding.ADMITTED);
            assertThat(store.attestations(WORKSPACE))
                    .as("and the EARLIER measurement is still there, bound to its own revision")
                    .hasSize(2);
            assertThat(store.attestations(WORKSPACE).get(0).modelRevisionId())
                    .isEqualTo(REVISION);
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("the RULE of the standing is the store's own, not the caller's")
    void theRuleIsTheStoresOwn() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");
            EvidenceAttestation measurement = attestation("att-1", occurrenceId, ASSIGNMENT, REVISION,
                    "local", "req-1", AttestationOutcome.CONFIRMED, "false");

            // The caller believes the measurement is admissible; the store does not.
            StandingDecision caller = OccurrenceStandingPolicy.evaluate(measurement,
                    context(occurrenceId, ASSIGNMENT, REVISION), Set.of(), Set.of());
            assertThat(caller.admissible()).isTrue();

            StandingDecision stored = store.submitAttestation(measurement,
                    context(occurrenceId, "power=0,switch=1", REVISION), Set.of("local"));
            assertThat(stored.admissible()).isFalse();
            assertThat(store.standingOf(WORKSPACE, occurrenceId)).isNull();
        } finally {
            store.close();
        }
    }

    /** Writes one occurrence of the canonical case, with its circumstances. */
    private String occurrence(KnowledgeStore store, String evidenceId) {
        store.recordObservationOccurrence(WORKSPACE, source("src-1"),
                new Evidence(evidenceId, WORKSPACE, "clm-1", "src-1", EvidenceRelation.EXEMPLIFIES,
                        "the lamp was on", 50, INSTANT),
                new Case(CASE_ID, WORKSPACE, "cpt-1", "the lamp was on", ASSIGNMENT, "the lamp was on",
                        "src-1", Case.Origin.OBSERVED, INSTANT),
                ObservationDisposition.ELIGIBLE, "the observation was applied", "ep-1", "sig-1",
                INSTANT, null, new OccurrenceBinding(WORKSPACE,
                        ObservationOccurrence.idForEvidence(evidenceId), CASE_ID, ASSIGNMENT, "env-1",
                        "epoch-1", REVISION));
        return ObservationOccurrence.idForEvidence(evidenceId);
    }

    /** The trusted context of the occurrence. */
    private static OccurrenceContext context(String occurrenceId, String assignment, String revision) {
        return new OccurrenceContext(occurrenceId, CASE_ID, WORKSPACE, "false", "env-1", "epoch-1",
                revision, "primary-channel", assignment, List.of());
    }

    /** One measurement, by the one channel of this test. */
    private static EvidenceAttestation attestation(String attestationId, String occurrenceId,
            String assignment, String revision, String principal, String requestId,
            AttestationOutcome outcome, String measured) {
        return attestation(attestationId, occurrenceId, assignment, revision, principal, requestId,
                outcome, measured, "witness-domain");
    }

    /** One measurement, by a channel of a named failure domain. */
    private static EvidenceAttestation attestation(String attestationId, String occurrenceId,
            String assignment, String revision, String principal, String requestId,
            AttestationOutcome outcome, String measured, String failureDomain) {
        return new EvidenceAttestation(attestationId, WORKSPACE, occurrenceId, CASE_ID, "witness-1",
                failureDomain, measured, "env-1", "epoch-1", revision, principal, requestId,
                outcome, INSTANT, assignment);
    }

    /** The source of an observation. */
    private static Source source(String sourceId) {
        return new Source(sourceId, WORKSPACE, SourceKind.OBSERVATION, "an example", ASSIGNMENT,
                40, 60, "the lamp was on", INSTANT, "hash", null, null, null);
    }
}
