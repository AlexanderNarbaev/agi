package io.matrix.cognitive.hypothesis;

/**
 * CRJ-01 / HYPOTHESIS-FORMATION Stage 2 — the established insufficiency a construction is
 * triggered by.
 *
 * <p><b>Why the trigger is a record and not a boolean.</b> A construction that starts because a
 * caller said "start" is a construction that can be started for any reason, including a wrong one.
 * The trigger here is the durable verdict the existing mechanism already writes — a
 * {@code FAMILY_MISSPECIFICATION} ledger event with the reason it rests on — and the construction
 * refuses to run on anything else. A verdict without a reason is refused as well: the reason is the
 * reader's only proof of what the verdict rests on, and a construction built on an unexplained
 * verdict would inherit the unexplained.</p>
 *
 * <p>This record carries no world state, no truth table and no expected answer. It names the
 * family the verdict is about, so that a reader can see which prior was refuted — but the
 * construction does NOT verify that name against the family it is asked to be novel with respect
 * to: the family it receives is a list of candidate rules, not a family identifier, and inventing a
 * binding between the two would be an assumption the record does not support. A caller that mixes a
 * verdict about one family with a catalogue of another is therefore not caught here.</p>
 *
 * @param kind          the ledger kind of the verdict
 * @param assignmentKey the assignment at which the verdict was recorded
 * @param reason        the words the verdict rests on
 * @param familyId      the family the verdict refutes
 * @param modelVersion  the model version in force when the verdict was recorded
 */
public record InsufficiencyVerdict(String kind, String assignmentKey, String reason,
                                   String familyId, String modelVersion) {

    /** The ledger kind of a family verdict. */
    public static final String KIND_FAMILY_MISSPECIFICATION = "FAMILY_MISSPECIFICATION";

    /** Whether this verdict is an established family misspecification with a stated reason. */
    public boolean establishesInsufficiency() {
        return KIND_FAMILY_MISSPECIFICATION.equals(kind)
                && reason != null && !reason.isBlank()
                && familyId != null && !familyId.isBlank();
    }
}
