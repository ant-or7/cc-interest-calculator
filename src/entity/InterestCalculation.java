package entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Date-based simple-interest calculation, independent of the Swing interface. */
public final class InterestCalculation {
    private final List<Slab> slabs;
    private final BigDecimal totalInterest;
    private final BigDecimal finalCapital;
    private final long totalDays;

    private InterestCalculation(List<Slab> slabs, BigDecimal totalInterest,
                                BigDecimal finalCapital, long totalDays) {
        this.slabs = Collections.unmodifiableList(new ArrayList<>(slabs));
        this.totalInterest = totalInterest;
        this.finalCapital = finalCapital;
        this.totalDays = totalDays;
    }

    public static InterestCalculation calculate(List<Transaction> transactions,
                                                LocalDate endDate, BigDecimal annualRate) {
        if (transactions == null || transactions.isEmpty()) {
            throw new IllegalArgumentException("At least one transaction is required.");
        }
        if (endDate == null || annualRate == null) {
            throw new IllegalArgumentException("End date and annual rate are required.");
        }
        if (annualRate.signum() < 0) {
            throw new IllegalArgumentException("Interest rate cannot be negative.");
        }

        List<Transaction> sorted = new ArrayList<>(transactions);
        if (sorted.contains(null)) throw new IllegalArgumentException("Transactions cannot be null.");
        Collections.sort(sorted, Comparator.comparing(Transaction::getDate));

        List<Transaction> merged = new ArrayList<>();
        for (Transaction transaction : sorted) {
            int last = merged.size() - 1;
            if (last >= 0 && merged.get(last).getDate().equals(transaction.getDate())) {
                Transaction prior = merged.remove(last);
                merged.add(new Transaction(transaction.getDate(),
                        prior.getCapitalChange().add(transaction.getCapitalChange())));
            } else {
                merged.add(transaction);
            }
        }

        if (endDate.isBefore(merged.get(merged.size() - 1).getDate())) {
            throw new IllegalArgumentException("End date is earlier than the last transaction date.");
        }

        List<Slab> slabs = new ArrayList<>();
        BigDecimal capital = BigDecimal.ZERO;
        BigDecimal interest = BigDecimal.ZERO;
        long totalDays = 0;
        for (int i = 0; i < merged.size(); i++) {
            Transaction transaction = merged.get(i);
            capital = capital.add(transaction.getCapitalChange());
            LocalDate slabEnd = (i + 1 == merged.size()) ? endDate : merged.get(i + 1).getDate();
            long days = ChronoUnit.DAYS.between(transaction.getDate(), slabEnd);
            BigDecimal slabInterest = new Calculator(Math.toIntExact(days), capital, annualRate).interest();
            slabs.add(new Slab(transaction.getDate(), slabEnd, capital, days, slabInterest));
            interest = interest.add(slabInterest);
            totalDays += days;
        }
        return new InterestCalculation(slabs, interest, capital, totalDays);
    }

    public List<Slab> getSlabs() { return slabs; }
    public BigDecimal getTotalInterest() { return totalInterest; }
    public BigDecimal getFinalCapital() { return finalCapital; }
    public long getTotalDays() { return totalDays; }

    public static final class Slab {
        private final LocalDate startDate, endDate;
        private final BigDecimal capital, interest;
        private final long days;

        private Slab(LocalDate startDate, LocalDate endDate, BigDecimal capital,
                     long days, BigDecimal interest) {
            this.startDate = startDate;
            this.endDate = endDate;
            this.capital = capital;
            this.days = days;
            this.interest = interest;
        }
        public LocalDate getStartDate() { return startDate; }
        public LocalDate getEndDate() { return endDate; }
        public BigDecimal getCapital() { return capital; }
        public long getDays() { return days; }
        public BigDecimal getInterest() { return interest; }
    }
}
