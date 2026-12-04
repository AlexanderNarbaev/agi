package io.matrix.knowledge.standing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CRJ-01-EA.1 — the BINDINGS of an independent measurement, and the refusal of a measurement
 * that is bound to another assignment or to another revision.
 *
 * <p><b>Why these tests exist.</b> The host review of this milestone found that the standing
 * rule checked only the PRESENCE of a model revision on an attestation: a record that named
 * any nonempty revision at all was accepted, and an attestation measured against a different
 * assignment of the world was never compared with the assignment the occurrence observed. Both
 * are the same defect in different clothes — a binding that is carried but not checked — and
 * both are ways in which a measurement about something else could certify something here.</p>
 *
 * <p><b>The distinction the rule has to keep.</b> A measurement bound to the occurrence's own
 * revision is the ORIGINAL measurement. A measurement made later, under a revision that the
 * model produced while the world stood still, is a LATER but still VALID reuse: the world did
 * not change because the model did. A measurement bound to a revision the occurrence never had
 * is a measurement of something else. The rule must refuse the third without refusing the
 * second, and it must not invalidate the evidence the world has not changed underneath.</p>
 */
class OccurrenceStandingBindingTest {

    private static final String OCCURRENCE = "occ-evd-1";
    private static final String CASE = "case-1";
    private static final String WORKSPACE = "ws-1";

    /** The assignment the occurrence observed. */
    private static final String ASSIGNMENT = "power=1,switch=1";

    /** The revision in force when the occurrence was observed. */
    private static final String REVISION = "wm-lamp@v1";

    private static OccurrenceContext context() {
        return new OccurrenceContext(OCCURRENCE, CASE, WORKSPACE, "false", "env-1", "epoch-1",
                REVISION, "primary-channel", ASSIGNMENT, List.of());
    }

    /** A context whose model was revised while the world stood still. */
    private static OccurrenceContext contextAfterAModelOnlyRevision() {
        return new OccurrenceContext(OCCURRENCE, CASE, WORKSPACE, "false", "env-1", "epoch-1",
                REVISION, "primary-channel", ASSIGNMENT, List.of(REVISION + "-successor"));
    }

    private static EvidenceAttestation attestation(String revision) {
        return new EvidenceAttestation("att-1", WORKSPACE, OCCURRENCE, CASE, "witness-1",
                "witness-domain", "false", "env-1", "epoch-1", revision, "local", "req-1",
                AttestationOutcome.CONFIRMED, "2026-12-03T00:00:00Z", ASSIGNMENT);
    }

    @Test
    @DisplayName("AN UNRELATED REVISION does not certify: the measurement was made under a revision "
            + "this occurrence never had")
    void anUnrelatedRevisionDoesNotCertify() {
        StandingDecision decision = OccurrenceStandingPolicy.evaluate(
                attestation("wm-other@v9"), context(), Set.of("local"), Set.of());

        assertThat(decision.admissible()).isFalse();
        assertThat(decision.code()).isEqualTo("MISBOUND_REVISION");
    }

    @Test
    @DisplayName("A MEASUREMENT BOUND TO THE OCCURRENCE'S OWN REVISION is admitted")
    void theOwnRevisionIsAdmitted() {
        StandingDecision decision = OccurrenceStandingPolicy.evaluate(
                attestation(REVISION), context(), Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.ADMITTED);
        assertThat(decision.admissible()).isTrue();
    }

    @Test
    @DisplayName("A MISSING revision binding leaves the question open")
    void aMissingRevisionBindingLeavesTheQuestionOpen() {
        StandingDecision decision = OccurrenceStandingPolicy.evaluate(
                attestation(""), context(), Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.UNRESOLVED);
        assertThat(decision.code()).isEqualTo("MISSING_REVISION_BINDING");
        assertThat(decision.certifies()).isFalse();
    }

    @Test
    @DisplayName("A MEASUREMENT MADE AT ANOTHER ASSIGNMENT does not certify: the channel measured "
            + "a different corner of the world")
    void aMeasurementMadeAtAnotherAssignmentDoesNotCertify() {
        EvidenceAttestation elsewhere = new EvidenceAttestation("att-1", WORKSPACE, OCCURRENCE, CASE,
                "witness-1", "witness-domain", "false", "env-1", "epoch-1", REVISION, "local",
                "req-1", AttestationOutcome.CONFIRMED, "2026-12-03T00:00:00Z", "power=0,switch=1");

        StandingDecision decision = OccurrenceStandingPolicy.evaluate(elsewhere, context(),
                Set.of("local"), Set.of());

        assertThat(decision.admissible()).isFalse();
        assertThat(decision.code()).isEqualTo("MISBOUND_ASSIGNMENT");
    }

    @Test
    @DisplayName("A MEASUREMENT THAT DOES NOT NAME ITS ASSIGNMENT leaves the question open")
    void aMeasurementWithoutAnAssignmentLeavesTheQuestionOpen() {
        EvidenceAttestation unbound = new EvidenceAttestation("att-1", WORKSPACE, OCCURRENCE, CASE,
                "witness-1", "witness-domain", "false", "env-1", "epoch-1", REVISION, "local",
                "req-1", AttestationOutcome.CONFIRMED, "2026-12-03T00:00:00Z", "");

        StandingDecision decision = OccurrenceStandingPolicy.evaluate(unbound, context(),
                Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.UNRESOLVED);
        assertThat(decision.code()).isEqualTo("MISSING_ASSIGNMENT_BINDING");
        assertThat(decision.certifies()).isFalse();
    }

    @Test
    @DisplayName("A LATER MODEL-ONLY REVISION stays valid: the world did not change because the "
            + "model did")
    void aLaterModelOnlyRevisionStaysValid() {
        EvidenceAttestation later = new EvidenceAttestation("att-1", WORKSPACE, OCCURRENCE, CASE,
                "witness-1", "witness-domain", "false", "env-1", "epoch-1", REVISION + "-successor",
                "local", "req-1", AttestationOutcome.CONFIRMED, "2026-12-03T00:00:00Z", ASSIGNMENT);

        StandingDecision decision = OccurrenceStandingPolicy.evaluate(later,
                contextAfterAModelOnlyRevision(), Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.ADMITTED);
        assertThat(decision.admissible()).isTrue();
    }
}
