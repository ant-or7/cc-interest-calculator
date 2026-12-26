# CC Interest Calculator

A Windows desktop calculator for simple interest when the amount of capital changes over time. Enter each addition with its date, and the calculator works out the interest for each period using the running balance.

## Why I built it

My father often asked me to calculate interest on an amount when he needed help with the calculation. I did it by hand several times. Whenever more capital was added, I had to add it to the previous balance and calculate interest for the next period using the new total.

I looked for a calculator that handled this method but couldn’t find one that suited our needs. As a Data Science student at American Internation University-Bangladesh, I knew a little programming and thought I could put the steps I was doing by hand into code.

This is my first Java project. I built it to make these calculations quicker for my father and anyone else who needs them.

## Features

- Calculate daily simple interest using a fixed 365-day year.
- Add dated capital contributions and see the running balance for each period.
- Enter transactions in any order. Contributions on the same date are combined.
- View total interest, final capital, total days, and a breakdown by period.
- Get a message when a date, rate, or amount needs correction.

## Download and use

Download `CC Interest Calculator-1.0.0.exe` from the repository’s Releases page and run the installer on Windows. The installer includes the Java runtime.

1. Open **CC Interest Calculator**.
2. Under **Loan terms**, enter the annual rate as a percentage and the end date in `dd-MM-yyyy` format.
3. Under **Transactions**, enter the date and amount of each addition to the capital. Use **+** to add a row or **−** to remove the selected row.
4. Select **Calculate interest** to see the result and breakdown.

## How the calculation works

For each period, the calculator uses

```text
Interest = capital × (annual rate / 100) × (days / 365)
```

The capital is the sum of all contributions up to the start of that period. Days are counted between dates, with the end date excluded. Interest is not added to the capital. The calculator accepts zero or positive contributions and rates. It does not currently support withdrawals.

For example, at 12% a year, add 1,000 on 01-01-2026 and 2,000 on 11-01-2026, then use 21-01-2026 as the end date.

| Period | Capital | Days | Interest |
| --- | ---: | ---: | ---: |
| 01-01-2026 to 11-01-2026 | 1,000 | 10 | 3.29 |
| 11-01-2026 to 21-01-2026 | 3,000 | 10 | 9.86 |
| **Total** | | **20** | **13.15** |

Amounts in the table are rounded to two decimal places for display.

## Build from source

The project uses Java Swing and has no external Java library dependencies. The Windows installer was built with JDK 25. From the project folder, use a JDK to compile and run the app in PowerShell.

```powershell
New-Item -ItemType Directory -Force -Path out/assets | Out-Null
javac -d out src/Start.java src/updates/UpdateChecker.java src/entity/Calculator.java src/entity/Transaction.java src/entity/InterestCalculation.java src/gui/InterestCalculatorGUI.java
Copy-Item assets/interest-calculator-icon.png out/assets/
java -cp out Start
```

## Run the tests

The tests use plain Java and do not require JUnit. From the project folder, run

```powershell
New-Item -ItemType Directory -Force -Path out | Out-Null
javac -d out src/entity/Calculator.java src/entity/Transaction.java src/entity/InterestCalculation.java test/CalculatorTest.java test/InterestCalculationTest.java
java -cp out CalculatorTest
java -cp out InterestCalculationTest
```

## Project layout

```text
src/       Java source for the interface and calculation logic
test/      Tests for interest calculations and transactions
assets/    Application icon and the script used to draw it
```

## Author

Atik Hasan Antor, Data Science student at American Internation University-Bangladesh.
