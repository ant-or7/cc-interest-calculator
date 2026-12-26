
import entity.Calculator;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Dependency-free tests (no JUnit needed). Run from the project root:
 *   javac -d out src/entity/Calculator.java src/entity/Transaction.java src/entity/InterestCalculation.java test/CalculatorTest.java test/InterestCalculationTest.java
 *   java -cp out CalculatorTest
 *   java -cp out InterestCalculationTest
 */
public class CalculatorTest {

    private static int failures = 0;

    private static BigDecimal bd(String s) { return new BigDecimal(s); }

    private static void check(String name, String expected, BigDecimal actual) {
        String got = actual.setScale(2, RoundingMode.HALF_UP).toPlainString();
        boolean ok = got.equals(expected);
        if (!ok) failures++;
        System.out.println((ok ? "PASS " : "FAIL ") + name + " -> expected " + expected + ", got " + got);
    }

    public static void main(String[] args) {
        // 100000 * 0.12 / 365 * 30 = 986.30
        check("single slab", "986.30",
                new Calculator(30, bd("100000"), bd("12")).interest());

        // zero days -> zero interest
        check("zero-day slab", "0.00",
                new Calculator(0, bd("100000"), bd("12")).interest());

        // zero capital -> zero interest
        check("zero capital", "0.00",
                new Calculator(30, bd("0"), bd("12")).interest());

        // two slabs: 100000 for 20 days + 150000 for 10 days at 12%
        // 657.53424... + 493.15068... = 1150.68492... -> 1150.68
        BigDecimal total = new Calculator(20, bd("100000"), bd("12")).interest()
                .add(new Calculator(10, bd("150000"), bd("12")).interest());
        check("multi slab", "1150.68", total);

        // full year at 365 days equals capital * rate exactly: 50000 * 10% = 5000.00
        check("full year", "5000.00",
                new Calculator(365, bd("50000"), bd("10")).interest());

        // negative days must be rejected
        try {
            new Calculator(-1, bd("100"), bd("5"));
            failures++;
            System.out.println("FAIL negative days accepted");
        } catch (IllegalArgumentException e) {
            System.out.println("PASS negative days rejected");
        }

        System.out.println(failures == 0 ? "\nAll tests passed." : "\n" + failures + " test(s) FAILED.");
        if (failures != 0) System.exit(1);
    }
}
