package io.matrix.brain.runtime.research;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Independent check of a small, unambiguous subset of Chain B replies. Accepts
 * single integer operations only. Operand bounds keep every product within a
 * long. Fractional division, unrelated replies and refusals stay unlabelled.
 * No call to the solver, prediction score, store, gold data or learning feed.
 */
public enum ArithmeticOutcome {
    CORRECT, INCORRECT, UNKNOWN, REFUSED;

    private static final Pattern TASK = Pattern.compile(
            "(?i)(?:(?:what is|compute|calculate)\\s+)?(-?[0-9]{1,9})"
            + "(?:\\s*([+*/-])\\s*|\\s+(plus|minus|times|divided by)\\s+)"
            + "(-?[0-9]{1,9})\\s*\\??");
    private static final Pattern ANSWER = Pattern.compile("-?[0-9]{1,18}");

    public static ArithmeticOutcome check(String input, String reply) {
        if (reply == null || reply.isBlank()) return REFUSED;
        Expression task = parse(input);
        if (task == null) return UNKNOWN;
        String answer = reply.strip();
        int eq = answer.indexOf('=');
        if (eq >= 0) {
            if (!ANSWER.matcher(answer.substring(eq + 1).strip()).matches()) return UNKNOWN;
            Expression echoed = parse(answer.substring(0, eq));
            if (echoed == null) return UNKNOWN;
            if (!task.equals(echoed)) return INCORRECT;
            answer = answer.substring(eq + 1).strip();
        }
        if (!ANSWER.matcher(answer).matches()) return UNKNOWN;
        long value = Long.parseLong(answer);
        // Check addition and subtraction by inversion. Division is exact by construction.
        boolean correct = switch (task.operator) {
            case '+' -> value - task.left == task.right;
            case '-' -> value + task.right == task.left;
            case '*' -> task.left * task.right == value;
            case '/' -> task.left / task.right == value;
            default -> throw new IllegalStateException();
        };
        return correct ? CORRECT : INCORRECT;
    }

    /** Group equivalent word/symbol spellings and commuted sums/products across the split. */
    static String inputKey(String input) {
        Expression expression = parse(input);
        return expression == null
                ? "text/" + input.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT)
                : "task/" + expression;
    }

    private record Expression(long left, char operator, long right) {}

    private static Expression parse(String input) {
        if (input == null) return null;
        Matcher match = TASK.matcher(input.strip());
        if (!match.matches()) return null;
        long left = Long.parseLong(match.group(1));
        long right = Long.parseLong(match.group(4));
        char op = match.group(2) != null ? match.group(2).charAt(0) :
                switch (match.group(3).toLowerCase(Locale.ROOT)) {
                    case "plus" -> '+';
                    case "minus" -> '-';
                    case "times" -> '*';
                    case "divided by" -> '/';
                    default -> throw new IllegalStateException();
                };
        if (op == '/' && (right == 0 || left % right != 0)) return null;
        return (op == '+' || op == '*') && left > right
                ? new Expression(right, op, left) : new Expression(left, op, right);
    }
}
