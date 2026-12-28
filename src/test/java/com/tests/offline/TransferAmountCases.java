package com.tests.offline;

import java.util.List;
import java.util.regex.Pattern;

/** Synthetic input cases only. Does not load the Selenium suite or any external data. */
public final class TransferAmountCases {

    private static final Pattern AMOUNT = Pattern.compile("[0-9]+(?:[.][0-9]{1,2})?");
    private static final Pattern NON_ZERO_DIGIT = Pattern.compile("[1-9]");

    public record AmountCase(String name, String input, boolean expectedValid) {}

    private TransferAmountCases() {}

    public static boolean isValid(String input) {
        // The accepted syntax is unsigned, so positivity needs no numeric conversion.
        return input != null && AMOUNT.matcher(input).matches()
                && NON_ZERO_DIGIT.matcher(input).find();
    }

    public static List<AmountCase> cases() {
        return List.of(
                new AmountCase("whole", "12", true),
                new AmountCase("one decimal", "12.5", true),
                new AmountCase("two decimals", "12.50", true),
                new AmountCase("smallest positive fraction", "0.01", true),
                new AmountCase("leading zeros", "000.01", true),
                new AmountCase("zero with leading zeros", "000.0", false),
                new AmountCase("explicit plus", "+12", false),
                new AmountCase("missing whole part", ".50", false),
                new AmountCase("trailing newline", "12\n", false),
                new AmountCase("Arabic-Indic digits", "\u0661\u0662", false),
                new AmountCase("Persian digits", "\u06F1\u06F2", false),
                new AmountCase("mixed fractional digits", "12.5\u0660", false),
                new AmountCase("missing", null, false),
                new AmountCase("empty", "", false),
                new AmountCase("blank", "  ", false),
                new AmountCase("zero", "0", false),
                new AmountCase("decimal zero", "0.00", false),
                new AmountCase("negative", "-1.25", false),
                new AmountCase("excess precision", "0.001", false),
                new AmountCase("scientific notation", "1e2", false),
                new AmountCase("group separator", "1,000", false),
                new AmountCase("missing fraction", "12.", false),
                new AmountCase("padded", " 12.50 ", false));
    }

    private static void check(String name, String input, boolean expectedValid) {
        if (isValid(input) != expectedValid) {
            throw new AssertionError("Unexpected result for case " + name);
        }
    }

    private static void checkFractionBoundaries() {
        for (int whole : new int[] {0, 7}) {
            for (int tenths = 0; tenths <= 9; tenths++) {
                String prefix = whole + "." + tenths;
                boolean positive = whole > 0 || tenths > 0;
                check("tenths " + prefix, prefix, positive);
                for (int hundredths = 0; hundredths <= 9; hundredths++) {
                    String amount = prefix + hundredths;
                    check("hundredths " + amount, amount, positive || hundredths > 0);
                    // An extra zero changes precision even though the numeric value is unchanged.
                    check("extra zero after " + amount, amount + "0", false);
                }
            }
        }
    }

    public static void main(String[] args) {
        var fixtures = cases();
        for (var fixture : fixtures) {
            check(fixture.name(), fixture.input(), fixture.expectedValid());
        }
        checkFractionBoundaries();
        System.out.println("Passed " + fixtures.size() + " synthetic amount cases and fraction checks.");
    }
}
