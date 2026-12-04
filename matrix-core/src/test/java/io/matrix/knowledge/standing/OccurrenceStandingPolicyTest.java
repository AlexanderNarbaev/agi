package io.matrix.knowledge.standing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CRJ-01-EA.1 — the rule that decides what standing an independent measurement gives an
 * occurrence.
 *
 * <p>Every test here is one of the failure modes the CRJ-01-EA findings named. They are the
 * RED evidence of the wave: each of them is a way in which a system that mistakes the FORM
 * of evidence for its substance would certify something it has not earned.</p>
 */
class OccurrenceStandingPolicyTest {

    private static final String OCCURRENCE = "occ-evd-1";
    private static final String CASE = "case-1";
    private static final String WORKSPACE = "ws-1";

    /** The assignment the occurrence observed. */
    private static final String ASSIGNMENT = "power=1,switch=1";

    private static OccurrenceContext context() {
        return new OccurrenceContext(OCCURRENCE, CASE, WORKSPACE, "false", "env-1", "epoch-1",
                "rev-1", "primary-channel", ASSIGNMENT, List.of());
    }

    /** A context whose model was revised while the world stood still. */
    private static OccurrenceContext contextAfterAModelOnlyRevision() {
        return new OccurrenceContext(OCCURRENCE, CASE, WORKSPACE, "false", "env-1", "epoch-1",
                "rev-1", "primary-channel", ASSIGNMENT, List.of("rev-2"));
    }

    private static EvidenceAttestation attestation(AttestationOutcome outcome, String measured,
            String failureDomain) {
        return new EvidenceAttestation("att-1", WORKSPACE, OCCURRENCE, CASE, "witness-1",
                failureDomain, measured, "env-1", "epoch-1", "rev-1", "local", "req-1",
                outcome, "2026-12-03T00:00:00Z", ASSIGNMENT);
    }

    @Test
    @DisplayName("a measurement in another failure domain that agrees ADMIT the occurrence")
    void agreeingMeasurementAdmits() {
        StandingDecision decision = OccurrenceStandingPolicy.evaluate(
                attestation(AttestationOutcome.CONFIRMED, "false", "witness-domain"),
                context(), Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.ADMITTED);
        assertThat(decision.admissible()).isTrue();
        assertThat(decision.certifies()).isTrue();
    }

    @Test
    @DisplayName("a measurement in another failure domain that disagrees REJECTS the occurrence")
    void disagreeingMeasurementRejects() {
        StandingDecision decision = OccurrenceStandingPolicy.evaluate(
                attestation(AttestationOutcome.CONTRADICTED, "true", "witness-domain"),
                context(), Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.REJECTED);
        assertThat(decision.admissible()).isTrue();
        assertThat(decision.certifies()).isFalse();
    }

    @Test
    @DisplayName("REPETITION IS NOT INDEPENDENCE: a channel whose domain is already counted adds nothing")
    void repetitionIsNotIndependence() {
        StandingDecision decision = OccurrenceStandingPolicy.evaluate(
                attestation(AttestationOutcome.CONFIRMED, "false", "witness-domain"),
                context(), Set.of("local"), Set.of("witness-domain"));

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.UNRESOLVED);
        assertThat(decision.code()).isEqualTo("REPEATED_FAILURE_DOMAIN");
    }

    @Test
    @DisplayName("DISTINCT IDENTITIES WITH A SHARED FAILURE DOMAIN are not independent")
    void sharedFailureDomainIsNotIndependent() {
        StandingDecision decision = OccurrenceStandingPolicy.evaluate(
                attestation(AttestationOutcome.CONFIRMED, "false", "primary-channel"),
                context(), Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.UNRESOLVED);
        assertThat(decision.code()).isEqualTo("SHARED_FAILURE_DOMAIN");
    }

    @Test
    @DisplayName("WITNESS FAILURE leaves the question open")
    void witnessFailureLeavesTheQuestionOpen() {
        StandingDecision decision = OccurrenceStandingPolicy.evaluate(
                attestation(AttestationOutcome.FAILED, null, "witness-domain"),
                context(), Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.UNRESOLVED);
        assertThat(decision.code()).isEqualTo("WITNESS_FAILED");
        assertThat(decision.certifies()).isFalse();
    }

    @Test
    @DisplayName("WITNESS AMBIGUITY leaves the question open")
    void witnessAmbiguityLeavesTheQuestionOpen() {
        StandingDecision decision = OccurrenceStandingPolicy.evaluate(
                attestation(AttestationOutcome.AMBIGUOUS, null, "witness-domain"),
                context(), Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.UNRESOLVED);
        assertThat(decision.code()).isEqualTo("WITNESS_AMBIGUOUS");
    }

    @Test
    @DisplayName("A MISBOUND attestation is refused and carries no standing")
    void misboundAttestationIsRefused() {
        EvidenceAttestation other = new EvidenceAttestation("att-1", WORKSPACE, "occ-evd-OTHER", CASE,
                "witness-1", "witness-domain", "false", "env-1", "epoch-1", "rev-1", "local", "req-1",
                AttestationOutcome.CONFIRMED, "2026-12-03T00:00:00Z", ASSIGNMENT);

        StandingDecision decision = OccurrenceStandingPolicy.evaluate(other, context(),
                Set.of("local"), Set.of());

        assertThat(decision.admissible()).isFalse();
        assertThat(decision.code()).isEqualTo("MISBOUND_OCCURRENCE");
    }

    @Test
    @DisplayName("AN UNAUTHORIZED principal is refused and carries no standing")
    void unauthorizedPrincipalIsRefused() {
        StandingDecision decision = OccurrenceStandingPolicy.evaluate(
                attestation(AttestationOutcome.CONFIRMED, "false", "witness-domain"),
                context(), Set.of("local"), Set.of());

        assertThat(decision.admissible()).isTrue();

        EvidenceAttestation stranger = new EvidenceAttestation("att-1", WORKSPACE, OCCURRENCE, CASE,
                "witness-1", "witness-domain", "false", "env-1", "epoch-1", "rev-1", "stranger",
                "req-1", AttestationOutcome.CONFIRMED, "2026-12-03T00:00:00Z", ASSIGNMENT);
        StandingDecision refused = OccurrenceStandingPolicy.evaluate(stranger, context(),
                Set.of("local"), Set.of());

        assertThat(refused.admissible()).isFalse();
        assertThat(refused.code()).isEqualTo("UNAUTHORIZED_PRINCIPAL");
    }

    @Test
    @DisplayName("A STALE epoch leaves the question open")
    void staleEpochLeavesTheQuestionOpen() {
        EvidenceAttestation stale = new EvidenceAttestation("att-1", WORKSPACE, OCCURRENCE, CASE,
                "witness-1", "witness-domain", "false", "env-1", "epoch-0", "rev-1", "local",
                "req-1", AttestationOutcome.CONFIRMED, "2026-12-03T00:00:00Z", ASSIGNMENT);

        StandingDecision decision = OccurrenceStandingPolicy.evaluate(stale, context(),
                Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.UNRESOLVED);
        assertThat(decision.code()).isEqualTo("STALE_EPOCH");
    }

    @Test
    @DisplayName("ANOTHER ENVIRONMENT leaves the question open")
    void anotherEnvironmentLeavesTheQuestionOpen() {
        EvidenceAttestation elsewhere = new EvidenceAttestation("att-1", WORKSPACE, OCCURRENCE, CASE,
                "witness-1", "witness-domain", "false", "env-2", "epoch-1", "rev-1", "local",
                "req-1", AttestationOutcome.CONFIRMED, "2026-12-03T00:00:00Z", ASSIGNMENT);

        StandingDecision decision = OccurrenceStandingPolicy.evaluate(elsewhere, context(),
                Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.UNRESOLVED);
        assertThat(decision.code()).isEqualTo("INAPPLICABLE_ENVIRONMENT");
    }

    @Test
    @DisplayName("A LATER MODEL-ONLY REVISION does not invalidate evidence about an unchanged world")
    void aLaterModelOnlyRevisionDoesNotInvalidateEvidence() {
        EvidenceAttestation later = new EvidenceAttestation("att-1", WORKSPACE, OCCURRENCE, CASE,
                "witness-1", "witness-domain", "false", "env-1", "epoch-1", "rev-2", "local",
                "req-1", AttestationOutcome.CONFIRMED, "2026-12-03T00:00:00Z", ASSIGNMENT);

        StandingDecision decision = OccurrenceStandingPolicy.evaluate(later,
                contextAfterAModelOnlyRevision(), Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.ADMITTED);
        assertThat(decision.admissible()).isTrue();
    }

    @Test
    @DisplayName("AN UNRELATED MODEL REVISION does not certify: the measurement was made under a "
            + "revision this occurrence never had")
    void anUnrelatedModelRevisionDoesNotCertify() {
        EvidenceAttestation unrelated = new EvidenceAttestation("att-1", WORKSPACE, OCCURRENCE, CASE,
                "witness-1", "witness-domain", "false", "env-1", "epoch-1", "rev-9", "local",
                "req-1", AttestationOutcome.CONFIRMED, "2026-12-03T00:00:00Z", ASSIGNMENT);

        StandingDecision decision = OccurrenceStandingPolicy.evaluate(unrelated,
                contextAfterAModelOnlyRevision(), Set.of("local"), Set.of());

        assertThat(decision.admissible()).isFalse();
        assertThat(decision.code()).isEqualTo("MISBOUND_REVISION");
    }

    @Test
    @DisplayName("AN UNDECLARED primary failure domain leaves the question open")
    void undeclaredPrimaryDomainLeavesTheQuestionOpen() {
        OccurrenceContext undeclared = new OccurrenceContext(OCCURRENCE, CASE, WORKSPACE, "false",
                "env-1", "epoch-1", "rev-1", null, ASSIGNMENT, List.of());

        StandingDecision decision = OccurrenceStandingPolicy.evaluate(
                attestation(AttestationOutcome.CONFIRMED, "false", "witness-domain"),
                undeclared, Set.of("local"), Set.of());

        assertThat(decision.standing()).isEqualTo(OccurrenceStanding.UNRESOLVED);
        assertThat(decision.code()).isEqualTo("UNDECLARED_PRIMARY_DOMAIN");
    }
}
