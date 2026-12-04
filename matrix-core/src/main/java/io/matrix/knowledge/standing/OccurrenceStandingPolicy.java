package io.matrix.knowledge.standing;

import java.util.Set;

/**
 * CRJ-01-EA.1 — the rule that decides what standing ONE attestation gives ONE occurrence.
 *
 * <p><b>Why the rule lives in one place.</b> The same class of mistake recurs in this project
 * in a predictable shape: a rule that is written down in prose and enforced in several places
 * is enforced differently by each of them, and the difference is discovered by a failure that
 * nobody can explain. The transition table of the dispositions lives in
 * {@code ObservationDisposition} for exactly this reason. The standing rule belongs here for
 * the same reason, and every writer of a standing — the store, the workbench, the kernel —
 * asks this class and none of them decides anything on its own.</p>
 *
 * <p><b>The order of the rules, and why it is this order.</b> The rules are ordered from the
 * most fundamental to the most contingent, and the FIRST one that applies decides. A
 * misbound attestation is refused before anything else is asked of it, because an attestation
 * that is about another occurrence says nothing about this one, whatever it measures — and a
 * measurement of another ASSIGNMENT of the world says nothing about this one either, however
 * exactly it was made. An unauthorised attestation is refused next, because a measurement
 * nobody was entitled to ask for is not evidence at all. Applicability comes next: an
 * observation made in another environment, or in another epoch, is about a different state of
 * the world, and a measurement made under a revision this occurrence never had is not about
 * this occurrence. Only then is the substance of the measurement asked about: did the channel
 * fail, was it ambiguous, does it fail together with the channel the occurrence came from,
 * has its failure domain already been counted, and what did it actually measure.</p>
 *
 * <p><b>What the rule deliberately does NOT do.</b> It does not compare the measurement with
 * the model's belief, and it does not count how many times the channel agrees with the
 * system. Agreement with the prior is not evidence, and repetition is not independence. The
 * only comparison the rule makes about the two values is the factual one: does the
 * measurement say the same thing as the occurrence, or the opposite.</p>
 *
 * <p><b>Why a failure yields UNRESOLVED and a misbinding yields REJECTED.</b> A failed or
 * ambiguous channel, a shared failure domain or an inapplicable context leave the question
 * OPEN: nothing is known, and the occurrence stays what it was. A misbound or unauthorised
 * attestation is a different matter: the thing that was submitted is not evidence about this
 * occurrence and must not be recorded as its standing, so nothing is written and the
 * submission is refused outright. The distinction matters to the reader: "we looked and found
 * nothing" and "this was never a measurement of this" are different scientific facts.</p>
 *
 * <p><b>Why the SECOND half of the rule lives here too.</b> The rule above says what standing
 * ONE attestation gives ONE occurrence. This class also says what happens when a SECOND
 * attestation arrives and the occurrence already stands somewhere: that is the projection rule,
 * and it is here for the same reason the first half is — a rule written in prose and enforced
 * in several places is enforced differently by each of them, and the difference is discovered
 * by a failure nobody can explain. A writer that overwrote the projection in place would let
 * the LAST measurement decide, and the last measurement is often the one that settles
 * NOTHING.</p>
 */
public final class OccurrenceStandingPolicy {

    private OccurrenceStandingPolicy() {
    }

    /**
     * Decides the standing an attestation gives an occurrence.
     *
     * @param attestation            the independent measurement
     * @param context                the context the occurrence was observed in
     * @param authorizedPrincipals   the principals that may request an attestation; empty means
     *                                that no principal check is made
     * @param countedFailureDomains  the failure domains already counted for this occurrence;
     *                                a channel whose domain is already counted is not a second
     *                                piece of evidence
     * @return the decision
     */
    public static StandingDecision evaluate(EvidenceAttestation attestation, OccurrenceContext context,
            Set<String> authorizedPrincipals, Set<String> countedFailureDomains) {

        if (attestation == null || context == null) {
            throw new IllegalArgumentException("the policy needs an attestation and a context");
        }
        Set<String> principals = authorizedPrincipals == null ? Set.of() : authorizedPrincipals;
        Set<String> counted = countedFailureDomains == null ? Set.of() : countedFailureDomains;

        // 1. The binding. An attestation about another occurrence, case or workspace says
        //    nothing about this one.
        if (!attestation.occurrenceId().equals(context.occurrenceId())) {
            return reject("MISBOUND_OCCURRENCE",
                    "the attestation is about the occurrence '" + attestation.occurrenceId()
                            + "' and not about '" + context.occurrenceId() + "'");
        }
        if (!attestation.caseId().equals(context.caseId())) {
            return reject("MISBOUND_CASE",
                    "the attestation names the case '" + attestation.caseId() + "' and not '"
                            + context.caseId() + "'");
        }
        if (!attestation.workspaceId().equals(context.workspaceId())) {
            return reject("MISBOUND_WORKSPACE",
                    "the attestation belongs to the workspace '" + attestation.workspaceId()
                            + "' and not to '" + context.workspaceId() + "'");
        }

        // 2. The authority. Authentication is not correctness, but an unauthorised request is
        //    not a request at all.
        if (isBlank(attestation.principal())) {
            return reject("MISSING_PRINCIPAL",
                    "the attestation names no principal, so nobody was entitled to ask for it");
        }
        if (!principals.isEmpty() && !principals.contains(attestation.principal())) {
            return reject("UNAUTHORIZED_PRINCIPAL",
                    "the principal '" + attestation.principal() + "' is not one of the principals "
                            + "that may request an attestation");
        }
        if (isBlank(attestation.requestId())) {
            return reject("MISSING_REQUEST_ID",
                    "the attestation belongs to no request, so it cannot be bound to one");
        }

        // 2a. The ASSIGNMENT the measurement was made at. A measurement is a measurement OF
        //     something: a channel that measured another corner of the world says nothing
        //     about this one, whatever value it measured. A measurement that does not say
        //     which assignment it measured settles nothing at all, and an occurrence whose
        //     own assignment is unknown cannot be compared with anything. A channel that
        //     produced NO measurement has nothing to bind, and is asked about the substance
        //     below.
        if (attestation.outcome().carriesMeasurement()) {
            if (isBlank(context.observedAssignment())) {
                return unresolved("MISSING_OCCURRENCE_ASSIGNMENT",
                        "the occurrence does not say which assignment it observed, so a measurement "
                                + "cannot be compared with it");
            }
            if (isBlank(attestation.measuredAssignment())) {
                return unresolved("MISSING_ASSIGNMENT_BINDING",
                        "the attestation does not say which assignment the channel measured, so it "
                                + "carries no evidence about the assignment this occurrence observed");
            }
            if (!attestation.measuredAssignment().equals(context.observedAssignment())) {
                return reject("MISBOUND_ASSIGNMENT",
                        "the measurement was made at the assignment '" + attestation.measuredAssignment()
                                + "' and the occurrence observed '" + context.observedAssignment() + "'");
            }
        }

        // 3. Applicability. The environment and the epoch decide whether the world may have
        //    changed under the observation. The model revision does not: a revision of the model
        //    does not change the world — but a measurement must still be bound to a revision
        //    this occurrence can have had.
        if (isBlank(context.environmentId()) || !context.environmentId().equals(attestation.environmentId())) {
            return unresolved("INAPPLICABLE_ENVIRONMENT",
                    "the measurement was made in the environment '" + attestation.environmentId()
                            + "' and the occurrence was observed in '" + context.environmentId() + "'");
        }
        if (!sameEpoch(context.epoch(), attestation.epoch())) {
            return unresolved("STALE_EPOCH",
                    "the measurement belongs to the epoch '" + attestation.epoch()
                            + "' and the occurrence to the epoch '" + context.epoch() + "'");
        }
        if (isBlank(context.modelRevisionId()) && isBlank(attestation.modelRevisionId())) {
            // A system with no revision regime at all declares none on either side, and that
            // is not a mismatch: there is no revision to be bound to. The same reasoning the
            // epoch rule uses.
        } else if (isBlank(context.modelRevisionId())) {
            return unresolved("MISSING_OCCURRENCE_REVISION",
                    "the occurrence was observed under no known model revision, so a measurement "
                            + "made under one cannot be shown to be about the same world");
        } else if (isBlank(attestation.modelRevisionId())) {
            return unresolved("MISSING_REVISION_BINDING",
                    "the attestation does not say which model revision was in force, so its "
                            + "applicability cannot be established");
        } else if (!context.appliesToRevision(attestation.modelRevisionId())) {
            return reject("MISBOUND_REVISION",
                    "the measurement was made under the model revision '"
                            + attestation.modelRevisionId() + "', which is not a revision this "
                            + "occurrence can have had: it was observed under '"
                            + context.modelRevisionId() + "'");
        }

        // 4. The substance of the measurement. A channel that failed or could not decide has
        //    produced no evidence, and the absence of evidence is not a contradiction.
        if (attestation.outcome() == AttestationOutcome.FAILED) {
            return unresolved("WITNESS_FAILED",
                    "the channel '" + attestation.sourceId() + "' could not measure, so there is "
                            + "no evidence either way");
        }
        if (attestation.outcome() == AttestationOutcome.AMBIGUOUS) {
            return unresolved("WITNESS_AMBIGUOUS",
                    "the channel '" + attestation.sourceId() + "' could not decide, so there is "
                            + "no evidence either way");
        }

        // 5. Independence. A channel that fails together with the channel the occurrence came
        //    from is the same channel twice, and a channel whose domain has already been
        //    counted for this occurrence adds nothing.
        if (isBlank(context.primaryFailureDomainId())) {
            return unresolved("UNDECLARED_PRIMARY_DOMAIN",
                    "the failure domain of the channel the occurrence came from was never "
                            + "declared, so independence cannot be shown");
        }
        if (attestation.failureDomainId().equals(context.primaryFailureDomainId())) {
            return unresolved("SHARED_FAILURE_DOMAIN",
                    "the channel '" + attestation.sourceId() + "' and the channel the occurrence "
                            + "came from share the failure domain '"
                            + attestation.failureDomainId() + "'");
        }
        if (counted.contains(attestation.failureDomainId())) {
            return unresolved("REPEATED_FAILURE_DOMAIN",
                    "the failure domain '" + attestation.failureDomainId() + "' has already been "
                            + "counted for this occurrence, and repetition is not independence");
        }

        // 6. The measurement itself. The comparison is factual: does the channel say the same
        //    thing as the occurrence, or the opposite? The attestation's outcome carries that
        //    comparison, and the values are checked against it: an attestation whose outcome
        //    and whose value disagree with each other is an inconsistent record, and an
        //    inconsistent record settles nothing.
        String measured = attestation.measuredValue() == null
                ? "" : attestation.measuredValue().trim();
        String reported = context.reportedValue() == null
                ? "" : context.reportedValue().trim();
        boolean agrees = measured.equalsIgnoreCase(reported);
        if (attestation.outcome() == AttestationOutcome.MEASURED) {
            return unresolved("UNCOMPARED_MEASUREMENT",
                    "the measurement of the channel '" + attestation.sourceId() + "' was never "
                            + "compared with the observation, so it carries no verdict");
        }
        if (attestation.outcome() == AttestationOutcome.CONFIRMED && !agrees) {
            return unresolved("INCONSISTENT_ATTESTATION",
                    "the attestation says the channel confirmed the observation, but the value it "
                            + "carries is a different one");
        }
        if (attestation.outcome() == AttestationOutcome.CONTRADICTED && agrees) {
            return unresolved("INCONSISTENT_ATTESTATION",
                    "the attestation says the channel contradicted the observation, but the value it "
                            + "carries is the same one");
        }
        if (agrees) {
            return StandingDecision.of(OccurrenceStanding.ADMITTED, "CONFIRMED_BY_INDEPENDENT_SOURCE",
                    "the independent channel '" + attestation.sourceId() + "' measured the same "
                            + "value the occurrence reports, in the failure domain '"
                            + attestation.failureDomainId() + "'");
        }
        return StandingDecision.of(OccurrenceStanding.REJECTED, "CONTRADICTED_BY_INDEPENDENT_SOURCE",
                "the independent channel '" + attestation.sourceId() + "' measured a different "
                        + "value than the occurrence reports, in the failure domain '"
                        + attestation.failureDomainId() + "'");
    }

    /** A decision that refuses the attestation: it is not evidence about this occurrence. */
    private static StandingDecision reject(String code, String reason) {
        return StandingDecision.refusing(code, reason);
    }

    /**
     * The standing an occurrence has NOW, as the durable projection holds it.
     *
     * <p>This is the state a new measurement arrives at: what the occurrence stands in, whether
     * that standing is the result of a CONFLICT between two decisive measurements, and the
     * measurement it rests on.</p>
     *
     * @param standing        the standing the occurrence stands in
     * @param conflicted      whether the standing is an unresolved conflict between two decisive
     *                         measurements
     * @param attestationId   the measurement the standing rests on
     * @param sourceId        the channel that measurement came from
     * @param failureDomainId the failure domain that channel belongs to
     * @param reason          the sentence that says why the occurrence stands there
     */
    public record State(OccurrenceStanding standing, boolean conflicted, String attestationId,
            String sourceId, String failureDomainId, String reason) {

        public State {
            if (standing == null) {
                throw new IllegalArgumentException("a standing state must say what it stands in");
            }
        }
    }

    /**
     * The EFFECTIVE standing of an occurrence after a submission.
     *
     * @param standing the standing the occurrence has after the submission
     * @param code     the stable name of the reason the standing is what it is
     * @param reason   the sentence a reader can audit
     * @param conflict whether the standing is an unresolved conflict
     * @param rewrite  whether the durable projection must be written
     */
    public record Projection(OccurrenceStanding standing, String code, String reason, boolean conflict,
            boolean rewrite) {

        public Projection {
            if (standing == null) {
                throw new IllegalArgumentException("a projection must say what it projects to");
            }
            if (code == null || code.isBlank()) {
                throw new IllegalArgumentException("a projection must carry a code");
            }
            if (reason == null || reason.isBlank()) {
                throw new IllegalArgumentException("a projection must carry a reason");
            }
        }

        /**
         * The projection as the decision a caller may act on.
         *
         * <p>It is the EFFECTIVE standing of the occurrence, not the evaluation of the
         * submission: a caller that reads it reads where the occurrence stands after the
         * submission, which is the same thing the durable record says.</p>
         *
         * @return the decision
         */
        public StandingDecision asDecision() {
            return StandingDecision.of(standing, code, reason);
        }
    }

    /**
     * CRJ-01-EA.1 — the standing an occurrence has AFTER a submission, and whether the durable
     * projection must be written.
     *
     * <p><b>The rule, and why it is this rule.</b> A measurement that settles NOTHING never
     * moves a standing that is already settled: the absence of evidence is not a contradiction
     * and not a confirmation, and a channel that failed must not be able to erase the verdict a
     * working channel produced. Two DECISIVE measurements that disagree leave the occurrence
     * UNRESOLVED — an explicit conflict, named and durable — because a standing that depends on
     * the order in which the measurements arrived is not a standing at all: it is a race. The
     * conflict is not settled by a third measurement, because no rule of this milestone says
     * that two measurements outweigh one, and inventing such a rule here would be inventing
     * science. It is settled by a review, which is the thing this layer leaves to the reader.</p>
     *
     * <p><b>Why the projection is written only when it changes.</b> A standing that rests on
     * decisive evidence keeps naming the evidence it rests on: a later measurement that settles
     * nothing must not be attached to the certificate as if it had produced it.</p>
     *
     * @param current    the standing the occurrence has now, or null when it stands nowhere yet
     * @param submission the measurement that was submitted
     * @param decision   what the rule above decided about that measurement
     * @return the projection
     */
    public static Projection project(State current, EvidenceAttestation submission,
            StandingDecision decision) {
        if (submission == null || decision == null) {
            throw new IllegalArgumentException("the projection needs a measurement and a decision");
        }
        OccurrenceStanding submitted = decision.standing();
        boolean decisive = submitted == OccurrenceStanding.ADMITTED
                || submitted == OccurrenceStanding.REJECTED;

        if (current == null) {
            // The occurrence stands nowhere yet: the submission establishes the standing.
            return new Projection(submitted, decision.code(), decision.reason(), false, true);
        }
        if (current.conflicted()) {
            // The conflict stands. Another measurement does not settle it, and the occurrence
            // is neither certified nor condemned while the two disagree.
            return new Projection(OccurrenceStanding.UNRESOLVED, "CONFLICTING_DECISIVE_EVIDENCE",
                    current.reason() + "; the measurement '" + submission.attestationId()
                            + "' does not settle that conflict", true, false);
        }
        if (!decisive) {
            if (current.standing() == OccurrenceStanding.UNRESOLVED) {
                // Nothing was known and nothing new is known: the question stays open.
                return new Projection(OccurrenceStanding.UNRESOLVED, decision.code(), decision.reason(),
                        false, false);
            }
            // The occurrence already stands on decisive evidence, and the absence of evidence
            // does not move it.
            return new Projection(current.standing(), "STANDING_KEPT_OVER_INCONCLUSIVE_EVIDENCE",
                    current.reason() + "; the measurement '" + submission.attestationId()
                            + "' carries no evidence either way (" + decision.code()
                            + "), so it does not change the standing", false, false);
        }
        if (current.standing() == OccurrenceStanding.UNRESOLVED || current.standing() == submitted) {
            // Either the occurrence stood nowhere decisive, or it stands where this measurement
            // puts it: the submission establishes the standing.
            return new Projection(submitted, decision.code(), decision.reason(), false, true);
        }
        // The submission contradicts a decisive standing. That is a CONFLICT, and it is
        // explicit: the occurrence stands UNRESOLVED until the conflict is resolved.
        return new Projection(OccurrenceStanding.UNRESOLVED, "CONFLICTING_DECISIVE_EVIDENCE",
                "the measurement '" + submission.attestationId() + "' of the channel '"
                        + submission.sourceId() + "' in the failure domain '"
                        + submission.failureDomainId() + "' disagrees with the measurement '"
                        + current.attestationId() + "' of the channel '" + current.sourceId()
                        + "', and two decisive measurements that disagree leave the occurrence "
                        + "UNRESOLVED until the conflict is resolved", true, true);
    }

    /** A decision that leaves the question open: nothing is known. */
    private static StandingDecision unresolved(String code, String reason) {
        return StandingDecision.of(OccurrenceStanding.UNRESOLVED, code, reason);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * Whether two epochs say the same thing.
     *
     * <p>A system with no epoch regime at all declares none on either side, and that is not a
     * mismatch: there is no regime to be stale with respect to. A measurement that names an
     * epoch the occurrence does not have is a mismatch, and so is the other way round.</p>
     */
    private static boolean sameEpoch(String contextEpoch, String attestationEpoch) {
        boolean contextBlank = isBlank(contextEpoch);
        boolean attestationBlank = isBlank(attestationEpoch);
        if (contextBlank && attestationBlank) {
            return true;
        }
        if (contextBlank || attestationBlank) {
            return false;
        }
        return contextEpoch.equals(attestationEpoch);
    }
}
