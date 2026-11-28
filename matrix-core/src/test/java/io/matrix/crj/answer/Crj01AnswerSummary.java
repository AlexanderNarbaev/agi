package io.matrix.crj.answer;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRJ-01 / ANSWER-NECESSITY — the summary of the grid: the confusion matrix with every
 * denominator, and the paired comparison with its exact uncertainty.
 *
 * <p><b>What a rate carries.</b> Its formula, its numerator, its denominator and — when the
 * denominator is empty — the word <b>UNDEFINED</b> and no value at all. A rate with no denominator
 * is never written as {@code 0.0} and never as {@code 1.0}.</p>
 *
 * <p><b>What the paired comparison carries.</b> The number of <b>discordant</b> pairs, the two
 * counts that make it up, and the <b>exact</b> McNemar p-value — computed in integer arithmetic
 * from the binomial coefficients, with <b>no randomness and no seed</b>. When there are no
 * discordant pairs the p-value is <b>UNDEFINED</b>, and that is reported rather than a number
 * that would mean nothing.</p>
 */
public final class Crj01AnswerSummary {

    /**
     * A rate, with its formula and its denominator.
     *
     * @param label      the formula
     * @param numerator  the numerator
     * @param denominator the denominator
     * @param value      the value, or null when the denominator is empty
     */
    public record Rate(String label, int numerator, int denominator, Double value) {

        /**
         * The rate as a reader sees it.
         *
         * @return the label, the fraction and the value, or the word UNDEFINED
         */
        public String text() {
            if (denominator == 0) {
                return "UNDEFINED (0 denominator)";
            }
            return numerator + "/" + denominator + " = " + value;
        }
    }

    /**
     * One cell of the confusion matrix: a rule under an oracle.
     *
     * @param key            the cell's key
     * @param criterion      the rule
     * @param oracle         the oracle
     * @param counts         the four counts
     * @param fpr            the false admission rate
     * @param fnr            the false rejection rate
     * @param falseDiscovery the false discovery rate
     * @param falseOmission  the false omission rate
     */
    public record Cell(String key, String criterion, String oracle, Map<String, Integer> counts,
            Rate fpr, Rate fnr, Rate falseDiscovery, Rate falseOmission) {
    }

    /**
     * The paired comparison of two rules: the discordant pairs and the exact p-value.
     *
     * @param left        the first rule
     * @param right       the second rule
     * @param oracle      the oracle
     * @param leftOnly    the pairs the left rule decided correctly and the right one did not
     * @param rightOnly   the pairs the right rule decided correctly and the left one did not
     * @param concordant  the pairs both rules decided the same way
     * @param pValue      the exact McNemar p-value, or null when there are no discordant pairs
     * @param pValueText  the p-value as a reader sees it
     * @param negativeCounterexamples the cases where the left rule is WORSE than the right one
     */
    public record Pairing(String left, String right, String oracle, int leftOnly, int rightOnly,
            int concordant, Double pValue, String pValueText, List<String> negativeCounterexamples) {

        public Pairing {
            negativeCounterexamples = List.copyOf(
                    negativeCounterexamples == null ? List.of() : negativeCounterexamples);
        }
    }

    /**
     * The whole summary.
     *
     * @param cells      the confusion-matrix cells
     * @param pairings   the paired comparisons
     * @param totals     the row counts by rule and oracle
     */
    public record Summary(List<Cell> cells, List<Pairing> pairings, Map<String, Integer> totals,
            List<Cost> costs) {

        public Summary {
            cells = List.copyOf(cells == null ? List.of() : cells);
            pairings = List.copyOf(pairings == null ? List.of() : pairings);
            costs = List.copyOf(costs == null ? List.of() : costs);
            // A TreeMap, not Map.copyOf: the retained summary's BYTES must be reproducible
            // from run to run, and Map.copyOf randomises the key order.
            totals = java.util.Collections.unmodifiableMap(
                    new java.util.TreeMap<>(totals == null ? Map.of() : totals));
        }

        /**
         * The cell of a rule under an oracle.
         *
         * @param criterion the rule
         * @param oracle    the oracle
         * @return the cell, or null when the summary does not carry it
         */
        public Cell cell(String criterion, String oracle) {
            for (Cell cell : cells) {
                if (cell.criterion().equals(criterion) && cell.oracle().equals(oracle)) {
                    return cell;
                }
            }
            return null;
        }
    }

    private Crj01AnswerSummary() {
    }

    /**
     * Summarises the rows.
     *
     * @param rows the measured rows
     * @return the summary
     */
    public static Summary summarise(List<Crj01AnswerGrid.Row> rows) {
        Map<String, Map<String, Integer>> counts = new LinkedHashMap<>();
        Map<String, Integer> totals = new LinkedHashMap<>();
        for (Crj01AnswerGrid.Row row : rows) {
            String key = "rule:" + row.criterion() + "|oracle:" + row.oracle();
            counts.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
                    .merge(row.classification(), 1, Integer::sum);
            totals.merge(key, 1, Integer::sum);
        }
        List<Cell> cells = new ArrayList<>();
        for (Map.Entry<String, Map<String, Integer>> entry : counts.entrySet()) {
            String criterion = entry.getKey().substring("rule:".length(),
                    entry.getKey().indexOf("|oracle:"));
            String oracle = entry.getKey().substring(entry.getKey().indexOf("|oracle:") + 8);
            Map<String, Integer> own = entry.getValue();
            int tp = own.getOrDefault("TP", 0);
            int fp = own.getOrDefault("FP", 0);
            int tn = own.getOrDefault("TN", 0);
            int fn = own.getOrDefault("FN", 0);
            cells.add(new Cell(entry.getKey(), criterion, oracle, own,
                    rate("FPR = FP / (FP + TN)", fp, fp + tn),
                    rate("FNR = FN / (FN + TP)", fn, fn + tp),
                    rate("FP/(TP+FP)", fp, tp + fp),
                    rate("FN/(TN+FN)", fn, tn + fn)));
        }

        List<Pairing> pairings = new ArrayList<>();
        List<String> rules = new ArrayList<>();
        for (Crj01AnswerGrid.Row row : rows) {
            if (!rules.contains(row.criterion())) {
                rules.add(row.criterion());
            }
        }
        for (int left = 0; left < rules.size(); left++) {
            for (int right = left + 1; right < rules.size(); right++) {
                for (String oracle : Crj01AnswerGrid.ORACLES) {
                    pairings.add(pair(rows, rules.get(left), rules.get(right), oracle));
                }
            }
        }
        return new Summary(cells, pairings, totals, costs(rows));
    }

    /**
     * A rate, with its formula and its denominator.
     *
     * @param label      the formula
     * @param numerator  the numerator
     * @param denominator the denominator
     * @return the rate
     */
    private static Rate rate(String label, int numerator, int denominator) {
        if (denominator == 0) {
            return new Rate(label, numerator, denominator, null);
        }
        return new Rate(label, numerator, denominator, (double) numerator / (double) denominator);
    }

    /**
     * The paired comparison of two rules.
     *
     * @param rows   the measured rows
     * @param left   the first rule
     * @param right  the second rule
     * @param oracle the oracle
     * @return the pairing
     */
    private static Pairing pair(List<Crj01AnswerGrid.Row> rows, String left, String right,
            String oracle) {
        int leftOnly = 0;
        int rightOnly = 0;
        int concordant = 0;
        List<String> negatives = new ArrayList<>();
        for (Crj01AnswerGrid.Row row : rows) {
            if (!row.oracle().equals(oracle)) {
                continue;
            }
            // ONE PAIR, ONCE. The loop walks the LEFT rule's rows only: a pair is the two
            // decisions the two rules made on the SAME input, so walking both rules' rows
            // would count every pair twice and double every count the pairing reports.
            if (!row.criterion().equals(left)) {
                continue;
            }
            String other = right;
            Crj01AnswerGrid.Row counterpart = null;
            for (Crj01AnswerGrid.Row candidate : rows) {
                if (candidate.oracle().equals(oracle)
                        && candidate.criterion().equals(other)
                        && candidate.domain().equals(row.domain())
                        && candidate.condition().equals(row.condition())
                        && candidate.strategy().equals(row.strategy())
                        && candidate.caseId().equals(row.caseId())) {
                    counterpart = candidate;
                    break;
                }
            }
            if (counterpart == null) {
                continue;
            }
            boolean leftCorrect = correct(row);
            boolean rightCorrect = correct(counterpart);
            if (leftCorrect == rightCorrect) {
                concordant++;
            } else if (leftCorrect) {
                leftOnly++;
            } else {
                rightOnly++;
            }
            // THE NEGATIVE COUNTEREXAMPLE — the left rule decided worse than the right one.
            if (!leftCorrect && rightCorrect) {
                negatives.add(row.domain() + "/" + row.condition() + "/" + row.strategy() + "/"
                        + row.caseId() + " (" + row.caseCondition() + ")");
            }
        }
        String text;
        Double pValue;
        if (leftOnly + rightOnly == 0) {
            pValue = null;
            text = "UNDEFINED (0 discordant pairs)";
        } else {
            BigInteger numerator = binomialTail(leftOnly + rightOnly, Math.min(leftOnly, rightOnly));
            BigInteger denominator = BigInteger.ONE.shiftLeft(leftOnly + rightOnly);
            BigInteger doubled = numerator.shiftLeft(1);
            if (doubled.compareTo(denominator) > 0) {
                doubled = denominator;
            }
            pValue = exactValue(doubled, denominator);
            text = "exact McNemar, " + doubled.toString() + "/" + denominator.toString()
                    + " = " + pValue;
        }
        return new Pairing(left, right, oracle, leftOnly, rightOnly, concordant, pValue, text,
                negatives);
    }

    /**
     * The cost of each arm: the median of every measured phase, with the number of rows
     * behind it. Pre-registration §8 asks for the medians and the exact denominators, per
     * case, and never for one folded "speed" number.
     *
     * @param rows the measured rows
     * @return the costs
     */
    private static List<Cost> costs(List<Crj01AnswerGrid.Row> rows) {
        List<Cost> costs = new ArrayList<>();
        for (String criterion : List.of("ANCHOR", "NECESSARY_PREREQUISITE", "ANSWER_DEPENDENCY")) {
            List<Crj01AnswerGrid.Row> arm = rows.stream()
                    .filter(row -> row.oracle().equals(Crj01AnswerGrid.ORACLE_ACTIVE_VALID))
                    .filter(row -> row.criterion().equals(criterion)).toList();
            for (String phase : List.of("preparationNanos", "selectionNanos", "readNanos",
                    "fallbackNanos")) {
                List<Long> values = new ArrayList<>();
                for (Crj01AnswerGrid.Row row : arm) {
                    values.add(phaseValue(row, phase));
                }
                if (values.isEmpty()) {
                    continue;
                }
                List<Long> ordered = new ArrayList<>(values);
                java.util.Collections.sort(ordered);
                long median = ordered.get(ordered.size() / 2);
                costs.add(new Cost(criterion, phase, ordered.size(), median, ordered.get(0),
                        ordered.get(ordered.size() - 1)));
            }
        }
        return List.copyOf(costs);
    }

    /**
     * The value of one measured phase of a row.
     *
     * @param row   the row
     * @param phase the phase
     * @return the value
     */
    private static long phaseValue(Crj01AnswerGrid.Row row, String phase) {
        return switch (phase) {
            case "preparationNanos" -> row.preparationNanos();
            case "selectionNanos" -> row.selectionNanos();
            case "readNanos" -> row.readNanos();
            default -> row.fallbackNanos();
        };
    }

    /**
     * The cost of one arm's one phase.
     *
     * @param criterion the rule
     * @param phase     the phase
     * @param rows      the number of rows behind the median
     * @param median    the median
     * @param minimum   the smallest value
     * @param maximum   the largest value
     */
    public record Cost(String criterion, String phase, int rows, long median, long minimum,
            long maximum) {
    }

    /**
     * Whether a row's decision agrees with the oracle.
     *
     * @param row the row
     * @return whether the decision was right
     */
    private static boolean correct(Crj01AnswerGrid.Row row) {
        return row.oracleAdequate() == row.admitted();
    }

    /**
     * The binomial tail of a two-sided exact test.
     *
     * @param n    the number of trials
     * @param upto the largest count whose probability is summed
     * @return the tail, as an exact rational numerator over 2^n
     */
    private static BigInteger binomialTail(int n, int upto) {
        BigInteger sum = BigInteger.ZERO;
        BigInteger coefficient = BigInteger.ONE;
        for (int index = 0; index <= upto; index++) {
            if (index > 0) {
                coefficient = coefficient.multiply(BigInteger.valueOf(n - index + 1))
                        .divide(BigInteger.valueOf(index));
            }
            sum = sum.add(coefficient);
        }
        return sum;
    }

    /**
     * A decimal over an exact denominator, without a rounding surprise.
     *
     * @param numerator   the numerator
     * @param denominator the denominator
     * @return the value
     */
    private static double exactValue(BigInteger numerator, BigInteger denominator) {
        return numerator.doubleValue() / denominator.doubleValue();
    }
}
