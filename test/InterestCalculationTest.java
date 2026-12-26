import entity.InterestCalculation;
import entity.Transaction;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

/** Dependency-free tests for transaction ordering, merging, validation, and slab totals. */
public class InterestCalculationTest {
    private static int failures;

    private static void check(String name, boolean condition) {
        if (!condition) failures++;
        System.out.println((condition ? "PASS " : "FAIL ") + name);
    }

    private static Transaction tx(String date, String amount) {
        return new Transaction(LocalDate.parse(date), new BigDecimal(amount));
    }

    private static InterestCalculation calculate(Transaction... transactions) {
        return InterestCalculation.calculate(Arrays.asList(transactions),
                LocalDate.parse("2026-01-31"), new BigDecimal("12"));
    }

    private static void rejects(String name, Runnable action) {
        try {
            action.run();
            check(name, false);
        } catch (IllegalArgumentException expected) {
            check(name, true);
        }
    }

    public static void main(String[] args) {
        InterestCalculation unsorted = calculate(
                tx("2026-01-21", "500"), tx("2026-01-01", "1000"));
        check("sorts transactions by date", unsorted.getSlabs().get(0).getStartDate()
                .equals(LocalDate.parse("2026-01-01")));
        check("calculates cumulative capital by slab",
                unsorted.getSlabs().get(0).getCapital().compareTo(new BigDecimal("1000")) == 0
                && unsorted.getSlabs().get(1).getCapital().compareTo(new BigDecimal("1500")) == 0);
        check("calculates slab durations", unsorted.getSlabs().get(0).getDays() == 20
                && unsorted.getSlabs().get(1).getDays() == 10
                && unsorted.getTotalDays() == 30);
        check("calculates total interest", unsorted.getTotalInterest()
                .setScale(2, RoundingMode.HALF_UP).toPlainString().equals("11.51"));

        InterestCalculation sameDay = calculate(tx("2026-01-01", "1000"),
                tx("2026-01-01", "500"));
        check("merges same-date transactions", sameDay.getSlabs().size() == 1
                && sameDay.getSlabs().get(0).getCapital().compareTo(new BigDecimal("1500")) == 0);

        InterestCalculation zeroDay = InterestCalculation.calculate(
                Collections.singletonList(tx("2026-01-31", "1000")),
                LocalDate.parse("2026-01-31"), new BigDecimal("12"));
        check("end date equal to transaction date gives zero days and interest",
                zeroDay.getTotalDays() == 0 && zeroDay.getTotalInterest().signum() == 0);

        rejects("rejects end date before last transaction", () ->
                InterestCalculation.calculate(Collections.singletonList(tx("2026-01-02", "100")),
                        LocalDate.parse("2026-01-01"), new BigDecimal("12")));
        rejects("rejects empty transaction list", () ->
                InterestCalculation.calculate(Collections.<Transaction>emptyList(),
                        LocalDate.parse("2026-01-31"), new BigDecimal("12")));
        rejects("rejects negative annual rate", () ->
                InterestCalculation.calculate(Collections.singletonList(tx("2026-01-01", "100")),
                        LocalDate.parse("2026-01-31"), new BigDecimal("-1")));
        rejects("rejects negative capital change", () -> tx("2026-01-01", "-1"));

        System.out.println(failures == 0 ? "\nAll tests passed." : "\n" + failures + " test(s) FAILED.");
        if (failures != 0) System.exit(1);
    }
}
