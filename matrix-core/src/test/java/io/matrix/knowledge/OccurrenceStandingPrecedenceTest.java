package io.matrix.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.knowledge.standing.AttestationOutcome;
import io.matrix.knowledge.standing.EvidenceAttestation;
import io.matrix.knowledge.standing.OccurrenceContext;
import io.matrix.knowledge.standing.OccurrenceStanding;
import io.matrix.knowledge.standing.StandingDecision;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * CRJ-01-EA.1 — the PRECEDENCE of the standing: what a later measurement may and may not do to
 * a standing that is already there.
 *
 * <p><b>The defect this tests.</b> The projection of the attestations was overwritten in place:
 * whatever the policy decided about the LAST measurement became the standing of the occurrence.
 * The policy decides UNRESOLVED for a measurement that failed, that was ambiguous, that was
 * bound to another epoch, that shares a failure domain or that repeats one — so an inconclusive
 * submission silently ERASED a standing that an independent channel had already established. And
 * when two decisive measurements disagreed, the LAST one won: the standing depended on the
 * order in which the measurements arrived, and a refutation could be overwritten by a
 * confirmation and a confirmation by a refutation.</p>
 *
 * <p><b>What the rule is now.</b> A measurement that settles nothing never moves a standing that
 * is already settled. Two decisive measurements that disagree leave the occurrence UNRESOLVED —
 * an explicit conflict, not a last writer — and the order in which they arrive does not matter.
 * The measurement history keeps every admissible measurement, so the conflict is auditable.</p>
 *
 * <p><b>What the tests hold apart.</b> The submission path is the ordinary one
 * ({@code submitAttestation}), the legacy writer is exercised as well, and every assertion is
 * made against the DURABLE state, so that the decision the store returns and the standing the
 * store holds cannot disagree.</p>
 */
class OccurrenceStandingPrecedenceTest {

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
    @DisplayName("a measurement that settles NOTHING does not erase an ADMITTED standing")
    void anInconclusiveMeasurementDoesNotEraseAnAdmittedStanding() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");

            StandingDecision admitted = store.submitAttestation(
                    attestation("att-1", occurrenceId, AttestationOutcome.CONFIRMED, "false",
                            "domain-a"), context(occurrenceId), Set.of("local"));
            assertThat(admitted.standing()).isEqualTo(OccurrenceStanding.ADMITTED);

            // The channel could not measure. There is no evidence either way, and a standing
            // that rests on evidence is not moved by the ABSENCE of evidence.
            StandingDecision failed = store.submitAttestation(
                    attestation("att-2", occurrenceId, AttestationOutcome.FAILED, null, "domain-b"),
                    context(occurrenceId), Set.of("local"));

            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .as("the standing that rests on an independent confirmation stands")
                    .isEqualTo(OccurrenceStanding.ADMITTED);
            assertThat(failed.standing())
                    .as("the decision the store returns is the EFFECTIVE standing")
                    .isEqualTo(OccurrenceStanding.ADMITTED);
            assertThat(failed.code())
                    .as("and it says that the standing was KEPT, not that it was established")
                    .isEqualTo("STANDING_KEPT_OVER_INCONCLUSIVE_EVIDENCE");
            assertThat(store.attestations(WORKSPACE))
                    .as("the inconclusive measurement is still an audit row")
                    .hasSize(2);
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("a measurement that settles NOTHING does not erase a REJECTED standing either")
    void anInconclusiveMeasurementDoesNotEraseARejectedStanding() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");

            store.submitAttestation(
                    attestation("att-1", occurrenceId, AttestationOutcome.CONTRADICTED, "true",
                            "domain-a"), context(occurrenceId), Set.of("local"));
            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .isEqualTo(OccurrenceStanding.REJECTED);

            store.submitAttestation(
                    attestation("att-2", occurrenceId, AttestationOutcome.AMBIGUOUS, null,
                            "domain-b"), context(occurrenceId), Set.of("local"));

            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .as("the refutation stands: the absence of evidence is not a contradiction")
                    .isEqualTo(OccurrenceStanding.REJECTED);
            assertThat(store.attestations(WORKSPACE)).hasSize(2);
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("CONFLICTING decisive measurements leave the occurrence UNRESOLVED, in EITHER order")
    void conflictingDecisiveMeasurementsLeaveTheOccurrenceUnresolved() {
        KnowledgeStore first = new KnowledgeStore(directory.resolve("first.sqlite"));
        try {
            String occurrenceId = occurrence(first, "evd-1");
            first.submitAttestation(
                    attestation("att-1", occurrenceId, AttestationOutcome.CONFIRMED, "false",
                            "domain-a"), context(occurrenceId), Set.of("local"));

            StandingDecision conflict = first.submitAttestation(
                    attestation("att-2", occurrenceId, AttestationOutcome.CONTRADICTED, "true",
                            "domain-b"), context(occurrenceId), Set.of("local"));

            assertThat(conflict.standing())
                    .as("the last writer does not win: the two measurements disagree")
                    .isEqualTo(OccurrenceStanding.UNRESOLVED);
            assertThat(conflict.code()).isEqualTo("CONFLICTING_DECISIVE_EVIDENCE");
            assertThat(first.standingOf(WORKSPACE, occurrenceId))
                    .isEqualTo(OccurrenceStanding.UNRESOLVED);
        } finally {
            first.close();
        }

        // The OTHER order must give the same answer: the standing may not depend on which
        // measurement happened to arrive first.
        KnowledgeStore second = new KnowledgeStore(directory.resolve("second.sqlite"));
        try {
            String occurrenceId = occurrence(second, "evd-1");
            second.submitAttestation(
                    attestation("att-1", occurrenceId, AttestationOutcome.CONTRADICTED, "true",
                            "domain-a"), context(occurrenceId), Set.of("local"));

            StandingDecision conflict = second.submitAttestation(
                    attestation("att-2", occurrenceId, AttestationOutcome.CONFIRMED, "false",
                            "domain-b"), context(occurrenceId), Set.of("local"));

            assertThat(conflict.standing()).isEqualTo(OccurrenceStanding.UNRESOLVED);
            assertThat(conflict.code()).isEqualTo("CONFLICTING_DECISIVE_EVIDENCE");
            assertThat(second.standingOf(WORKSPACE, occurrenceId))
                    .isEqualTo(OccurrenceStanding.UNRESOLVED);
        } finally {
            second.close();
        }
    }

    @Test
    @DisplayName("a CONFLICT is durable, and a third measurement does not settle it")
    void aConflictIsDurableAndAThirdMeasurementDoesNotSettleIt() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");
            store.submitAttestation(
                    attestation("att-1", occurrenceId, AttestationOutcome.CONFIRMED, "false",
                            "domain-a"), context(occurrenceId), Set.of("local"));
            store.submitAttestation(
                    attestation("att-2", occurrenceId, AttestationOutcome.CONTRADICTED, "true",
                            "domain-b"), context(occurrenceId), Set.of("local"));

            // A third INDEPENDENT measurement, in a third failure domain, agreeing with the
            // first one. It is evidence, and it is kept — but it does not resolve a conflict
            // between two decisive measurements: no rule of this milestone says that two
            // measurements outweigh one, and inventing one here would be inventing a rule.
            StandingDecision third = store.submitAttestation(
                    attestation("att-3", occurrenceId, AttestationOutcome.CONFIRMED, "false",
                            "domain-c"), context(occurrenceId), Set.of("local"));

            assertThat(third.standing()).isEqualTo(OccurrenceStanding.UNRESOLVED);
            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .isEqualTo(OccurrenceStanding.UNRESOLVED);
            assertThat(store.attestations(WORKSPACE))
                    .as("every measurement is kept, so that the conflict can be audited")
                    .hasSize(3);
        } finally {
            store.close();
        }

        KnowledgeStore restarted = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            assertThat(restarted.standingOf(WORKSPACE, ObservationOccurrence.idForEvidence("evd-1")))
                    .as("the conflict survives a restart")
                    .isEqualTo(OccurrenceStanding.UNRESOLVED);
        } finally {
            restarted.close();
        }
    }

    @Test
    @DisplayName("a REPLAY of the same measurement changes nothing")
    void aReplayChangesNothing() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");
            EvidenceAttestation measurement = attestation("att-1", occurrenceId,
                    AttestationOutcome.CONFIRMED, "false", "domain-a");

            store.submitAttestation(measurement, context(occurrenceId), Set.of("local"));
            StandingDecision replay = store.submitAttestation(measurement, context(occurrenceId),
                    Set.of("local"));

            assertThat(store.attestations(WORKSPACE)).hasSize(1);
            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .isEqualTo(OccurrenceStanding.ADMITTED);
            assertThat(replay.standing())
                    .as("the decision a replay returns is the standing that stands")
                    .isEqualTo(OccurrenceStanding.ADMITTED);
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("an INDEPENDENT second confirmation keeps the occurrence ADMITTED")
    void anIndependentSecondConfirmationKeepsTheOccurrenceAdmitted() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");

            StandingDecision first = store.submitAttestation(
                    attestation("att-1", occurrenceId, AttestationOutcome.CONFIRMED, "false",
                            "domain-a"), context(occurrenceId), Set.of("local"));
            StandingDecision second = store.submitAttestation(
                    attestation("att-2", occurrenceId, AttestationOutcome.CONFIRMED, "false",
                            "domain-b"), context(occurrenceId), Set.of("local"));

            assertThat(first.standing()).isEqualTo(OccurrenceStanding.ADMITTED);
            assertThat(second.standing()).isEqualTo(OccurrenceStanding.ADMITTED);
            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .isEqualTo(OccurrenceStanding.ADMITTED);
            assertThat(store.attestations(WORKSPACE))
                    .as("both measurements are kept")
                    .hasSize(2);
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("the LEGACY writer obeys the same precedence")
    void theLegacyWriterObeysTheSamePrecedence() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            String occurrenceId = occurrence(store, "evd-1");

            store.recordAttestation(
                    attestation("att-1", occurrenceId, AttestationOutcome.CONFIRMED, "false",
                            "domain-a"),
                    StandingDecision.of(OccurrenceStanding.ADMITTED, "CONFIRMED_BY_INDEPENDENT_SOURCE",
                            "the independent channel measured the same value"));
            store.recordAttestation(
                    attestation("att-2", occurrenceId, AttestationOutcome.FAILED, null, "domain-b"),
                    StandingDecision.of(OccurrenceStanding.UNRESOLVED, "WITNESS_FAILED",
                            "the channel could not measure"));

            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .as("the legacy writer may not move a decisive standing either")
                    .isEqualTo(OccurrenceStanding.ADMITTED);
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
    private static OccurrenceContext context(String occurrenceId) {
        return new OccurrenceContext(occurrenceId, CASE_ID, WORKSPACE, "false", "env-1", "epoch-1",
                REVISION, "primary-channel", ASSIGNMENT, List.of());
    }

    /** One measurement, by a channel of a named failure domain. */
    private static EvidenceAttestation attestation(String attestationId, String occurrenceId,
            AttestationOutcome outcome, String measured, String failureDomain) {
        return new EvidenceAttestation(attestationId, WORKSPACE, occurrenceId, CASE_ID, "witness-1",
                failureDomain, measured, "env-1", "epoch-1", REVISION, "local", "req-1", outcome,
                INSTANT, ASSIGNMENT);
    }

    /** The source of an observation. */
    private static Source source(String sourceId) {
        return new Source(sourceId, WORKSPACE, SourceKind.OBSERVATION, "an example", ASSIGNMENT,
                40, 60, "the lamp was on", INSTANT, "hash", null, null, null);
    }
}
