package io.matrix.cognitive.hypothesis;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static io.matrix.cognitive.hypothesis.TemporalEvidenceReview.*;
import static io.matrix.cognitive.hypothesis.TemporalEvidenceReview.Mode.*;
import static io.matrix.knowledge.standing.OccurrenceStanding.*;
import static org.junit.jupiter.api.Assertions.*;

class TemporalEvidenceReviewTest {
    private static final Sample FIRST = new Sample(1, "z", "key", true, ADMITTED);
    private static final Sample LATER = new Sample(3, "a", "key", false, ADMITTED);
    private static final Sample OTHER = new Sample(2, "b", "other", false, ADMITTED);

    @Test
    void orderIsByLedgerSequenceAndAnOppositeValueElsewhereIsNotAChange() {
        var rows = List.of(LATER, OTHER, FIRST);
        var review = summarize(rows, Set.of(), Set.of(), 1, RECHECK_CONTRAST);
        assertEquals(Status.CONTRAST, review.status());
        assertEquals(List.of(new Contrast("key", "z", "a")), review.contrasts());
        assertEquals("key", review.suggestedAssignment());
        assertEquals(review, summarize(rows.reversed(), Set.of(), Set.of(), 1, RECHECK_CONTRAST));
        var stable = List.of(OTHER, FIRST);
        assertEquals(Status.NO_CONTRAST, summarize(stable, Set.of(), Set.of(), 1, PASSIVE).status());
        assertNull(summarize(stable, Set.of(), Set.of(), 1, RECHECK_CONTRAST).suggestedAssignment());
        assertEquals("key", summarize(stable, Set.of(), Set.of(), 1, RECHECK_COVERAGE).suggestedAssignment());
    }

    @Test
    void missingStandingOrARejectedChannelCannotManufactureAContrast() {
        for (var standing : List.of(UNRESOLVED, REJECTED)) {
            var sample = new Sample(2, "u", "key", false, standing);
            var rows = List.of(FIRST, sample);
            var review = summarize(rows, Set.of(), Set.of(), 1, RECHECK_CONTRAST);
            assertEquals(Status.UNRESOLVED, review.status());
            assertTrue(review.contrasts().isEmpty());
            assertEquals(List.of("u"), review.unresolved());
            assertEquals("key", review.suggestedAssignment());
            assertNull(summarize(rows, Set.of(), Set.of("key"), 1, RECHECK_COVERAGE).suggestedAssignment());
        }
    }

    @Test
    void noProposalFromInvalidOrProtectedInputs() {
        var rows = List.of(FIRST, LATER);
        assertNull(summarize(rows, Set.of(), Set.of(), 0, RECHECK_CONTRAST).suggestedAssignment());
        assertNull(summarize(rows, Set.of(), Set.of(), 1, PASSIVE).suggestedAssignment());
        assertEquals(Status.CONTAMINATED, summarize(rows, Set.of("key"), Set.of(), 1, PASSIVE).status());
        assertEquals(Status.INCOMPLETE, summarize(List.of(FIRST, FIRST),
                Set.of(), Set.of(), 2, RECHECK_COVERAGE).status());
        assertEquals(Status.INCOMPLETE, summarize(List.of(), Set.of(), Set.of(), 1, PASSIVE).status());
    }
}
