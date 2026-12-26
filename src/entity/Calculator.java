package entity;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure business logic: simple daily interest for ONE slab
 * (a period during which the capital did not change).
 *
 * interest = capital * (rate / 100 / 365) * days
 *
 * BigDecimal is used so money is not affected by binary floating-point error.
 */
public class Calculator {

    /** Day-count basis. Fixed at 365 (actual days / 365). */
    public static final int DAYS_IN_YEAR = 365;

    private final int days;
    private final BigDecimal capital;
    private final BigDecimal rate;   // annual rate in percent, e.g. 12 means 12%

    public Calculator(int days, BigDecimal capital, BigDecimal rate) {
        if (days < 0) {
            throw new IllegalArgumentException("Days cannot be negative.");
        }
        if (capital == null || rate == null) {
            throw new IllegalArgumentException("Capital and rate are required.");
        }
        this.days = days;
        this.capital = capital;
        this.rate = rate;
    }

    public int getDays() {
        return days;
    }

    public BigDecimal getCapital() {
        return capital;
    }

    public BigDecimal getRate() {
        return rate;
    }

    /**
     * Interest for this slab, NOT rounded to 2 decimals (10 decimals kept).
     * Multiply first, divide once at the end, so there is only one rounding step.
     * Round to 2 decimals only when displaying the final total.
     */
    public BigDecimal interest() {
        return capital
                .multiply(rate)
                .multiply(BigDecimal.valueOf(days))
                .divide(BigDecimal.valueOf(100L * DAYS_IN_YEAR), 10, RoundingMode.HALF_UP);
    }

    public void showDetails() {
        System.out.println("Total interest= " + interest().setScale(2, RoundingMode.HALF_UP));
    }
}
