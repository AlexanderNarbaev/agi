package io.matrix.crj.evidence;

import io.matrix.contract.Provenance.Span;
import io.matrix.knowledge.ClaimSpan;
import io.matrix.knowledge.acquisition.TextDocumentExtractor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static io.matrix.crj.evidence.ClaimLocationReview.Coverage.CONTAINS;
import static io.matrix.crj.evidence.ClaimLocationReview.Coverage.EXACT;
import static io.matrix.crj.evidence.ClaimLocationReview.Coverage.MALFORMED;
import static io.matrix.crj.evidence.ClaimLocationReview.Coverage.MISSES;
import static io.matrix.crj.evidence.ClaimLocationReview.Coverage.OUT_OF_BOUNDS;
import static io.matrix.crj.evidence.ClaimLocationReview.Coverage.UNAVAILABLE;
import static io.matrix.crj.evidence.ClaimLocationReview.inspect;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClaimLocationReviewTest {
    @Test
    void checksCodePointsAfterNormalizationIncludingTheLastCharacter() {
        String text = TextDocumentExtractor.normalize("# 🗼  \r\n\r\n\r\nA🌍e\u0301.\r\n");
        String quote = "A🌍e\u0301.";
        assertThat(text).isEqualTo("# 🗼\n\n" + quote);
        var exact = Span.characters(5, 10);
        assertThat(inspect(text, quote, ClaimSpan.format("example", exact)))
                .isEqualTo(new ClaimLocationReview(exact, EXACT, exact));
        assertThat(inspect(text, quote, "[characters 0-10]").coverage()).isEqualTo(CONTAINS);
        var shifted = inspect(text, quote, "[characters 4-9]");
        assertThat(shifted.coverage()).isEqualTo(MISSES);
        assertThat(shifted.uniqueLiteral()).isEqualTo(exact);
        assertThat(inspect(text, quote, "[characters 6-12]").coverage()).isEqualTo(OUT_OF_BOUNDS);
        assertThat(inspect(text, quote, "[characters 5-9223372036854775807]").coverage())
                .isEqualTo(OUT_OF_BOUNDS);
    }

    @Test
    void doesNotGuessWhichOccurrenceOrNormalizeTheQuote() {
        var repeated = inspect("aaa", "aa", "[characters 1-3]");
        assertThat(repeated.coverage()).isEqualTo(EXACT);
        assertThat(repeated.uniqueLiteral()).isNull();
        var absent = inspect("e\u0301", "é", "[characters 0-2]");
        assertThat(absent.coverage()).isEqualTo(MISSES);
        assertThat(absent.uniqueLiteral()).isNull();
        assertThatThrownBy(() -> inspect("text", "  ", null)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"[characters 1-1]", "[characters 1-0]", "[characters -1-3]",
            "[characters 0-3] heading [characters 2-3]", "[characters 0-3] [the whole document]",
            "[characters 0-3] trailing", "[characters 0-3", "[characters 0-x]"})
    void malformedContextCannotBorrowCreditFromTheLiteral(String context) {
        var check = inspect("abc", "abc", context);
        assertThat(check.uniqueLiteral()).isEqualTo(Span.characters(0, 3));
        assertThat(check.coverage()).isEqualTo(MALFORMED);
    }

    @Test
    void requiresTwoBoundsForAnExactLocation() {
        for (String context : new String[]{null, "", ClaimSpan.format("file", null), "[characters 0-]"}) {
            assertThat(inspect("abc", "abc", context).coverage()).isEqualTo(UNAVAILABLE);
        }
    }
}
