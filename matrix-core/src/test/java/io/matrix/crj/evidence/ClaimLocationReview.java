package io.matrix.crj.evidence;

import io.matrix.contract.Provenance.Span;
import io.matrix.knowledge.ClaimSpan;

/**
 * Read-only DEV diagnostic on extracted text. The literal search never repairs
 * a stored interval and never contributes to a score or a claim's standing.
 */
record ClaimLocationReview(Span stored, Coverage coverage, Span uniqueLiteral) {
    enum Coverage { EXACT, CONTAINS, MISSES, OUT_OF_BOUNDS, UNAVAILABLE, MALFORMED }

    static ClaimLocationReview inspect(String text, String proposition, String context) {
        if (proposition == null || proposition.isBlank()) {
            throw new IllegalArgumentException("A location needs a proposition");
        }
        Span literal = uniqueOccurrence(text, proposition);
        if (context == null || !context.contains("[characters ")) {
            return new ClaimLocationReview(null, Coverage.UNAVAILABLE, literal);
        }
        Span span;
        try {
            span = ClaimSpan.parse(context);
        } catch (IllegalArgumentException invalid) {
            return new ClaimLocationReview(null, Coverage.MALFORMED, literal);
        }
        // A heading can itself contain a marker. Never select the first of two
        // locations, or accept a marker followed by a whole-document fallback.
        int marker = context.indexOf("[characters ");
        if (span == null || marker != context.lastIndexOf("[characters ")
                || context.indexOf(']', marker) != context.length() - 1
                || ClaimSpan.isWholeDocument(context)) {
            return new ClaimLocationReview(null, Coverage.MALFORMED, literal);
        }
        if (span.end() == null) {
            return new ClaimLocationReview(span, Coverage.UNAVAILABLE, literal);
        }
        if (span.end() > text.codePointCount(0, text.length())) {
            return new ClaimLocationReview(span, Coverage.OUT_OF_BOUNDS, literal);
        }
        String slice = text.substring(text.offsetByCodePoints(0, (int) span.start()),
                text.offsetByCodePoints(0, span.end().intValue()));
        Coverage coverage = slice.equals(proposition) ? Coverage.EXACT
                : slice.contains(proposition) ? Coverage.CONTAINS : Coverage.MISSES;
        return new ClaimLocationReview(span, coverage, literal);
    }

    private static Span uniqueOccurrence(String text, String proposition) {
        int at = text.indexOf(proposition);
        if (at < 0 || at != text.lastIndexOf(proposition)) return null;
        int start = text.codePointCount(0, at);
        return Span.characters(start, start + proposition.codePointCount(0, proposition.length()));
    }
}
