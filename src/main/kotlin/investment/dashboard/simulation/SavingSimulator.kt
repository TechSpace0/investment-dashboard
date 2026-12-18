package investment.dashboard.simulation

import java.time.LocalDate

/**
 * Savings simulator with compound interest and taxation.
 *
 * Computes the evolution of a capital over several years, taking into account:
 * - monthly contributions
 * - monthly compound interest
 * - an investment cap (PEA-PME)
 * - taxation on generated interest
 *
 * @property savingPerMonth Amount saved each month (in euros)
 * @property interestRate Gross annual interest rate (in percent, e.g. 8.0 for 8%)
 * @property interestTax Tax rate on interest (in percent)
 * @property timeToInvest Delay in months before contributions start producing interest
 * @property output Output destination (console, file, etc.)
 */
class SavingSimulator(
    private val savingPerMonth: Double,
    private val interestRate: Double,
    private val interestTax: Double,
    private val timeToInvest: Int,
    private val output: Appendable
) {

    companion object {
        /** PEA-PME investment cap in euros */
        const val PEA_PME_MAX_INVEST = 225_000.0
    }

    /**
     * Runs the simulation.
     *
     * @param initialCapital Starting capital (in euros)
     * @param startYear Simulation start year (default: current year)
     * @param yearsToSimulate Number of years to simulate
     */
    fun compute(initialCapital: Double, startYear: Int = LocalDate.now().year, yearsToSimulate: Int) {
        appendLine("-------- Saving simulation --------")
        appendLine("Initial Capital: %.2f", initialCapital)
        appendLine("Interest Rate: %.2f", interestRate)
        appendLine("-----------------------------------")
        appendLine("| YEAR |   SAVING   |  INTEREST  |")
        appendTableLine(startYear, initialCapital, 0.0)

        val interestRatePerMonth = interestRate / 100.0 / 12.0
        var currentCapital = initialCapital
        var currentInvest = 0.0
        val nextInvest = if (timeToInvest > 0) DoubleArray(timeToInvest).toMutableList() else mutableListOf<Double>()
        var totalInterest = 0.0

        for (currentYear in (1 + startYear)..(yearsToSimulate + startYear)) {
            var yearInterest = 0.0

            for (month in 1..12) {
                val monthInterest = currentCapital * interestRatePerMonth

                yearInterest += monthInterest
                if (nextInvest.isNotEmpty()) {
                    currentCapital += nextInvest.removeFirst()
                }

                val investFromSaving = minOf(PEA_PME_MAX_INVEST - currentInvest, savingPerMonth)

                if (timeToInvest > 0) {
                    nextInvest.addLast(investFromSaving + monthInterest)
                } else {
                    currentCapital += investFromSaving + monthInterest
                }
                currentInvest += investFromSaving
            }

            val saving = currentCapital + nextInvest.sum()

            appendTableLine(currentYear, saving, yearInterest)

            totalInterest += yearInterest
        }

        appendLine("-----------------------------------")
        appendLine("Invest from Saving: %.2f", currentInvest)
        appendLine("Final Capital: %.2f", currentCapital + nextInvest.sum())
        appendLine("Total Interest: %.2f", totalInterest)
        appendLine("Interest Tax: %.2f", interestTax)
        appendLine("Tax to pay: %.2f", totalInterest * interestTax / 100.0)
    }

    private fun appendTableLine(year: Int, saving: Double, interest: Double) {
        appendTableColumnSeparator()
        appendTableColumnNumber(year, 6)
        appendTableColumnSeparator()
        appendTableColumnNumber(saving, 12)
        appendTableColumnSeparator()
        appendTableColumnNumber(interest, 12)
        appendTableColumnSeparator()
        output.appendLine()
    }

    private fun appendTableColumnSeparator() {
        output.append("|")
    }

    private fun appendTableColumnNumber(number: Int, width: Int) {
        val formatted = String.format(java.util.Locale.US, "%d", number)
        val missingIndex = width - formatted.length

        output.append(" ".repeat(missingIndex / 2 + missingIndex % 2))
        output.append(formatted)
        output.append(" ".repeat(missingIndex / 2))
    }

    private fun appendTableColumnNumber(number: Double, width: Int) {
        output.append(String.format(java.util.Locale.US, "%${width - 1}.2f ", number))
    }

    private fun appendLine(format: String, vararg args: Any) {
        output.appendLine(String.format(java.util.Locale.US, format, *args))
    }
}
