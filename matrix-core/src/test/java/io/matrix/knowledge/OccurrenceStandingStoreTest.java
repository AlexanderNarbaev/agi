package io.matrix.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.knowledge.standing.AttestationOutcome;
import io.matrix.knowledge.standing.EvidenceAttestation;
import io.matrix.knowledge.standing.OccurrenceStanding;
import io.matrix.knowledge.standing.SourceFailureDomain;
import io.matrix.knowledge.standing.StandingDecision;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * CRJ-01-EA.1 — the occurrence standing survives, and the case is not condemned by one of its
 * occurrences.
 *
 * <p>The defect this wave removes is a scope defect: the adjudication that existed was keyed on
 * the CANONICAL CASE, so one review decided the fate of every act of observing the same fact.
 * These tests drive the durable store, restart it, and check that the verdict is per
 * occurrence, that it survives the restart, that a replayed measurement is a no-op and that
 * the case keeps the standing its other occurrences earn.</p>
 */
class OccurrenceStandingStoreTest {

    /** The instant every record in this test carries. */
    private static final String INSTANT = "2026-12-03T00:00:00Z";

    /** The workspace the records live in. */
    private static final String WORKSPACE = "microworld";

    /** The canonical case: the same conditions and the same outcome, observed twice. */
    private static final String CASE_ID = "case-lamp-on";

    @TempDir
    Path directory;

    @Test
    @DisplayName("the standing of an occurrence survives a restart")
    void theStandingSurvivesARestart() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            store.recordObservationOccurrence(WORKSPACE, source("src-1"), evidence("evd-1", "src-1"),
                    observation("src-1"), ObservationDisposition.ELIGIBLE,
                    "the observation was applied", "ep-1", "sig-1", INSTANT);
            String occurrenceId = ObservationOccurrence.idForEvidence("evd-1");

            store.recordAttestation(attestation("att-1", occurrenceId, "witness-domain", "true"),
                    StandingDecision.of(OccurrenceStanding.REJECTED,
                            "CONTRADICTED_BY_INDEPENDENT_SOURCE",
                            "the independent channel measured a different value"));

            assertThat(store.standingOf(WORKSPACE, occurrenceId))
                    .isEqualTo(OccurrenceStanding.REJECTED);
        } finally {
            store.close();
        }

        KnowledgeStore restarted = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            assertThat(restarted.standingOf(WORKSPACE, ObservationOccurrence.idForEvidence("evd-1")))
                    .isEqualTo(OccurrenceStanding.REJECTED);
            assertThat(restarted.attestations(WORKSPACE)).hasSize(1);
        } finally {
            restarted.close();
        }
    }

    @Test
    @DisplayName("a REPLAYED measurement is a no-op and a REUSED id with another content is a conflict")
    void replayIsANoOpAndAReuseIsAConflict() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            store.recordObservationOccurrence(WORKSPACE, source("src-1"), evidence("evd-1", "src-1"),
                    observation("src-1"), ObservationDisposition.ELIGIBLE,
                    "the observation was applied", "ep-1", "sig-1", INSTANT);
            String occurrenceId = ObservationOccurrence.idForEvidence("evd-1");
            EvidenceAttestation measurement = attestation("att-1", occurrenceId, "witness-domain", "true");
            StandingDecision decision = StandingDecision.of(OccurrenceStanding.REJECTED,
                    "CONTRADICTED_BY_INDEPENDENT_SOURCE", "the channel measured a different value");

            store.recordAttestation(measurement, decision);
            store.recordAttestation(measurement, decision);
            assertThat(store.attestations(WORKSPACE)).hasSize(1);

            // The SAME id with a DIFFERENT content: another failure domain, and therefore
            // another measurement. It is a conflict, never a silent overwrite.
            EvidenceAttestation different = attestation("att-1", occurrenceId, "another-domain",
                    "true");
            assertThatThrownBy(() -> store.recordAttestation(different, decision))
                    .isInstanceOf(ObservationConflictException.class);
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("REJECTING ONE OCCURRENCE does not reject the other occurrences of the same case")
    void rejectingOneOccurrenceDoesNotRejectTheOthers() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            store.recordObservationOccurrence(WORKSPACE, source("src-1"), evidence("evd-1", "src-1"),
                    observation("src-1"), ObservationDisposition.ELIGIBLE,
                    "the observation was applied", "ep-1", "sig-1", INSTANT);
            store.recordObservationOccurrence(WORKSPACE, source("src-2"), evidence("evd-2", "src-2"),
                    observation("src-2"), ObservationDisposition.ELIGIBLE,
                    "the observation was applied again", "ep-2", "sig-2", INSTANT);

            String first = ObservationOccurrence.idForEvidence("evd-1");
            String second = ObservationOccurrence.idForEvidence("evd-2");
            store.recordAttestation(attestation("att-1", first, "witness-domain", "true"),
                    StandingDecision.of(OccurrenceStanding.REJECTED,
                            "CONTRADICTED_BY_INDEPENDENT_SOURCE",
                            "the independent channel measured a different value"));

            Map<String, OccurrenceStanding> standings = store.standingsOfCase(WORKSPACE, CASE_ID);
            assertThat(standings).containsEntry(first, OccurrenceStanding.REJECTED);
            assertThat(standings).doesNotContainKey(second);

            // The case is NOT condemned: the other act of observing the same fact still stands.
            assertThat(store.caseStanding(WORKSPACE, CASE_ID)).isEqualTo(OccurrenceStanding.UNRESOLVED);

            // And when the second act is admitted in its own right, the case is supported.
            store.recordAttestation(attestation("att-2", second, "other-domain", "false"),
                    StandingDecision.of(OccurrenceStanding.ADMITTED,
                            "CONFIRMED_BY_INDEPENDENT_SOURCE",
                            "the independent channel measured the same value"));
            assertThat(store.caseStanding(WORKSPACE, CASE_ID)).isEqualTo(OccurrenceStanding.ADMITTED);
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("a channel cannot be declared in two failure domains")
    void aChannelHasOneFailureDomain() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            store.registerSourceFailureDomain(new SourceFailureDomain("witness-1", WORKSPACE,
                    "witness-domain", SourceFailureDomain.Reliability.INDEPENDENT_MEASUREMENT, INSTANT));
            store.registerSourceFailureDomain(new SourceFailureDomain("witness-1", WORKSPACE,
                    "witness-domain", SourceFailureDomain.Reliability.INDEPENDENT_MEASUREMENT, INSTANT));

            assertThatThrownBy(() -> store.registerSourceFailureDomain(new SourceFailureDomain(
                    "witness-1", WORKSPACE, "another-domain",
                    SourceFailureDomain.Reliability.INDEPENDENT_MEASUREMENT, INSTANT)))
                    .isInstanceOf(ObservationConflictException.class);
        } finally {
            store.close();
        }
    }

    @Test
    @DisplayName("an INADMISSIBLE decision writes no standing at all")
    void anInadmissibleDecisionWritesNothing() {
        KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"));
        try {
            store.recordObservationOccurrence(WORKSPACE, source("src-1"), evidence("evd-1", "src-1"),
                    observation("src-1"), ObservationDisposition.ELIGIBLE,
                    "the observation was applied", "ep-1", "sig-1", INSTANT);
            String occurrenceId = ObservationOccurrence.idForEvidence("evd-1");

            store.recordAttestation(attestation("att-1", occurrenceId, "witness-domain", "true"),
                    StandingDecision.refusing("UNAUTHORIZED_PRINCIPAL",
                            "the principal was not entitled to ask for the measurement"));

            assertThat(store.standingOf(WORKSPACE, occurrenceId)).isNull();
            assertThat(store.attestations(WORKSPACE)).isEmpty();
        } finally {
            store.close();
        }
    }

    /** The attestation of one measurement. */
    private EvidenceAttestation attestation(String attestationId, String occurrenceId,
            String failureDomain, String measured) {
        return new EvidenceAttestation(attestationId, WORKSPACE, occurrenceId, CASE_ID, "witness-1",
                failureDomain, measured, "env-1", "epoch-1", "rev-1", "local", "req-1",
                measured.equals("true") ? AttestationOutcome.CONTRADICTED : AttestationOutcome.CONFIRMED,
                INSTANT, ASSIGNMENT);
    }

    /** The circumstances an occurrence was observed in. */
    private OccurrenceBinding binding(String occurrenceId) {
        return new OccurrenceBinding(WORKSPACE, occurrenceId, CASE_ID, ASSIGNMENT, "env-1",
                "epoch-1", "rev-1");
    }

    /** The source of an observation. */
    private Source source(String sourceId) {
        return new Source(sourceId, WORKSPACE, SourceKind.OBSERVATION, "an example",
                "power=1,switch=1", 40, 60, "the lamp was on", INSTANT, "hash", null, null, null);
    }

    /** The evidence an observation produces. */
    private Evidence evidence(String evidenceId, String sourceId) {
        return new Evidence(evidenceId, WORKSPACE, "clm-1", sourceId,
                EvidenceRelation.EXEMPLIFIES, "the lamp was on", 50, INSTANT);
    }

    /** The assignment the occurrences of this test observed. */
    private static final String ASSIGNMENT = "power=1,switch=1";

    /** The canonical case: the same conditions and the same outcome. */
    private Case observation(String sourceId) {
        return new Case(CASE_ID, WORKSPACE, "cpt-1", "the lamp was on", "power=1,switch=1",
                "the lamp was on", sourceId, Case.Origin.OBSERVED, INSTANT);
    }
}
