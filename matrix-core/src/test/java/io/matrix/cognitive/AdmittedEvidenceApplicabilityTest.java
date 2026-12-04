package io.matrix.cognitive;

import static org.assertj.core.api.Assertions.assertThat;

import io.matrix.cognitive.microworld.ObservationDisposition;
import io.matrix.knowledge.Case;
import io.matrix.knowledge.Evidence;
import io.matrix.knowledge.EvidenceRelation;
import io.matrix.knowledge.KnowledgeStore;
import io.matrix.knowledge.ObservationOccurrence;
import io.matrix.knowledge.OccurrenceBinding;
import io.matrix.knowledge.Source;
import io.matrix.knowledge.SourceKind;
import io.matrix.knowledge.standing.AttestationOutcome;
import io.matrix.knowledge.standing.EvidenceAttestation;
import io.matrix.knowledge.standing.ModelRevisionBinding;
import io.matrix.knowledge.standing.OccurrenceStanding;
import io.matrix.knowledge.standing.StandingDecision;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * CRJ-01-EA.1 — the applicability review: an ADMITTED occurrence may certify a claim only when
 * the circumstances it was observed in still apply to the claim.
 *
 * <p><b>The defect this pins.</b> The certification paths read every occurrence of the
 * workspace whose standing is ADMITTED and parsed it under the CURRENT vocabulary. The durable
 * circumstances of the act — the environment, the epoch and the model revision — were never
 * consulted, so a confirmed act of observing from ANOTHER environment or from an epoch the
 * world has already moved past could refute the family of the regime in force. Both
 * certification branches (the live family verdict and the repeated-investigation verdict)
 * consume the same list, so both inherited the defect.</p>
 *
 * <p><b>What must not be lost.</b> A measurement made under a LATER, MODEL-ONLY revision is
 * still about the same world, so an occurrence observed under revision {@code v1} stays
 * applicable when the claim is made under a revision that replaced {@code v1} while the world
 * stood still. The gate must refuse the foreign and the superseded without refusing that.</p>
 */
class AdmittedEvidenceApplicabilityTest {

    private static final String INSTANT = "2026-12-05T00:00:00Z";
    private static final String WORKSPACE = "microworld";
    private static final String ASSIGNMENT = "power=1,switch=1";
    private static final String CURRENT_ENVIRONMENT = "micro-world.lamp";
    private static final String CURRENT_EPOCH = "epoch-2";
    private static final String MODEL = "wm-lamp";

    @TempDir
    Path directory;

    /** The durable revisions: v1 was replaced by v2 while the world stood still. */
    private static List<ModelRevisionBinding> revisions() {
        return List.of(
                new ModelRevisionBinding(MODEL, "v1", null, "epoch-2", CURRENT_ENVIRONMENT),
                new ModelRevisionBinding(MODEL, "v2", "v1", "epoch-2", CURRENT_ENVIRONMENT),
                new ModelRevisionBinding(MODEL, "v9", "v1", "epoch-1", "another-environment"));
    }

    @Test
    @DisplayName("an ADMITTED occurrence of ANOTHER ENVIRONMENT or of a SUPERSEDED EPOCH does not "
            + "certify the claim made now, and the matched positive does")
    void foreignAndSupersededOccurrencesDoNotCertify() {
        try (KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"))) {
            String foreign = admitted(store, "evd-foreign", "case-foreign", "another-environment",
                    "epoch-2", MODEL + "@v1");
            String superseded = admitted(store, "evd-superseded", "case-superseded",
                    CURRENT_ENVIRONMENT, "epoch-1", MODEL + "@v1");
            String current = admitted(store, "evd-current", "case-current", CURRENT_ENVIRONMENT,
                    CURRENT_EPOCH, MODEL + "@v1");

            List<ObservationOccurrence> applicable = CognitiveKernel.applicableAdmittedOccurrences(
                    store, WORKSPACE, CURRENT_ENVIRONMENT, CURRENT_EPOCH, MODEL + "@v1",
                    revisions());

            assertThat(applicable).extracting(ObservationOccurrence::id)
                    .containsExactly(current)
                    .doesNotContain(foreign, superseded);
        }
    }

    @Test
    @DisplayName("an occurrence observed under a revision the model has since REPLACED without the "
            + "world moving stays applicable")
    void aModelOnlyRevisionKeepsTheOccurrenceApplicable() {
        try (KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"))) {
            String observedUnderV1 = admitted(store, "evd-v1", "case-v1", CURRENT_ENVIRONMENT,
                    CURRENT_EPOCH, MODEL + "@v1");

            assertThat(CognitiveKernel.applicableAdmittedOccurrences(store, WORKSPACE,
                    CURRENT_ENVIRONMENT, CURRENT_EPOCH, MODEL + "@v2", revisions()))
                    .extracting(ObservationOccurrence::id)
                    .containsExactly(observedUnderV1);
        }
    }

    @Test
    @DisplayName("an occurrence observed under an UNRELATED revision does not certify")
    void anUnrelatedRevisionDoesNotCertify() {
        try (KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"))) {
            admitted(store, "evd-other", "case-other", CURRENT_ENVIRONMENT, CURRENT_EPOCH,
                    MODEL + "@v9");

            assertThat(CognitiveKernel.applicableAdmittedOccurrences(store, WORKSPACE,
                    CURRENT_ENVIRONMENT, CURRENT_EPOCH, MODEL + "@v1", revisions())).isEmpty();
        }
    }

    @Test
    @DisplayName("a LEGACY occurrence with no durable circumstances certifies NOTHING")
    void aLegacyOccurrenceWithoutABindingDoesNotCertify() {
        try (KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"))) {
            String legacy = admitted(store, "evd-legacy", "case-legacy", null, null, null);

            assertThat(store.occurrenceBinding(WORKSPACE, legacy)).isNull();
            assertThat(CognitiveKernel.applicableAdmittedOccurrences(store, WORKSPACE,
                    CURRENT_ENVIRONMENT, CURRENT_EPOCH, MODEL + "@v1", revisions())).isEmpty();
        }
    }

    @Test
    @DisplayName("an occurrence that does not stand ADMITTED is absent whatever its circumstances")
    void anUnadmittedOccurrenceIsAbsent() {
        try (KnowledgeStore store = new KnowledgeStore(directory.resolve("knowledge.sqlite"))) {
            String occurrenceId = occurrence(store, "evd-refuted", "case-refuted",
                    CURRENT_ENVIRONMENT, CURRENT_EPOCH, MODEL + "@v1");
            store.recordAttestation(attestation("att-refuted", occurrenceId, "case-refuted"),
                    StandingDecision.of(OccurrenceStanding.REJECTED,
                            "CONTRADICTED_BY_INDEPENDENT_SOURCE",
                            "the independent channel measured a different value"));

            assertThat(CognitiveKernel.applicableAdmittedOccurrences(store, WORKSPACE,
                    CURRENT_ENVIRONMENT, CURRENT_EPOCH, MODEL + "@v1", revisions())).isEmpty();
        }
    }

    /** Records one occurrence in the given circumstances and admits it. */
    private String admitted(KnowledgeStore store, String evidenceId, String caseId,
            String environmentId, String epoch, String revision) {
        String occurrenceId = occurrence(store, evidenceId, caseId, environmentId, epoch, revision);
        store.recordAttestation(attestation("att-" + evidenceId, occurrenceId, caseId),
                StandingDecision.of(OccurrenceStanding.ADMITTED, "CONFIRMED_BY_INDEPENDENT_SOURCE",
                        "the independent channel measured the same value"));
        assertThat(store.standingOf(WORKSPACE, occurrenceId))
                .isEqualTo(OccurrenceStanding.ADMITTED);
        return occurrenceId;
    }

    /** Records one occurrence, with or without the circumstances it was observed in. */
    private String occurrence(KnowledgeStore store, String evidenceId, String caseId,
            String environmentId, String epoch, String revision) {
        Source source = new Source("src-" + evidenceId, WORKSPACE, SourceKind.OBSERVATION,
                "an example", ASSIGNMENT, 40, 60, "the lamp was on", INSTANT, "hash", null, null,
                null);
        Evidence evidence = new Evidence(evidenceId, WORKSPACE, "clm-1", source.id(),
                EvidenceRelation.EXEMPLIFIES, "the lamp was on", 50, INSTANT);
        Case observed = new Case(caseId, WORKSPACE, "cpt-1", "the lamp was on", ASSIGNMENT,
                "the lamp was on", source.id(), Case.Origin.OBSERVED, INSTANT);
        OccurrenceBinding binding = environmentId == null ? null
                : new OccurrenceBinding(WORKSPACE, ObservationOccurrence.idForEvidence(evidenceId),
                        caseId, ASSIGNMENT, environmentId, epoch, revision);
        store.recordObservationOccurrence(WORKSPACE, source, evidence, observed,
                ObservationDisposition.ELIGIBLE, "the observation was applied", "ep-1", "sig-1",
                INSTANT, ObservationDisposition.ELIGIBLE, binding);
        return ObservationOccurrence.idForEvidence(evidenceId);
    }

    /** The measurement that confirms one occurrence. */
    private EvidenceAttestation attestation(String attestationId, String occurrenceId,
            String caseId) {
        return new EvidenceAttestation(attestationId, WORKSPACE, occurrenceId, caseId, "witness-1",
                "witness-domain", "true", CURRENT_ENVIRONMENT, CURRENT_EPOCH, MODEL + "@v1",
                "local", "req-1", AttestationOutcome.CONFIRMED, INSTANT, ASSIGNMENT);
    }
}
