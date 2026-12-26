package entity;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A dated change to the principal balance. */
public final class Transaction {
    private final LocalDate date;
    private final BigDecimal capitalChange;

    public Transaction(LocalDate date, BigDecimal capitalChange) {
        if (date == null || capitalChange == null) {
            throw new IllegalArgumentException("Transaction date and capital change are required.");
        }
        if (capitalChange.signum() < 0) {
            throw new IllegalArgumentException("Capital change cannot be negative.");
        }
        this.date = date;
        this.capitalChange = capitalChange;
    }

    public LocalDate getDate() { return date; }
    public BigDecimal getCapitalChange() { return capitalChange; }
}
