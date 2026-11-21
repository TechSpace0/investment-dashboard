package investment.dashboard

import investment.dashboard.ui.InvestmentDashboardApp
import javafx.application.Application
import java.time.LocalDate

fun main() {
    Application.launch(InvestmentDashboardApp::class.java)

    val incomeTax = 12.8
    val socialTax = 18.6
    val interestTax = incomeTax + socialTax

    SavingSimulator(
        savingPerMonth = 1200.0,
        interestRate = 8.0,
        interestTax = socialTax,
        timeToInvest = 3,
        System.out
    ).compute(0.0, 2033, 17)
}

private class SavingSimulator(
    private val savingPerMonth: Double,
    private val interestRate: Double,
    private val interestTax: Double,
    private val timeToInvest: Int,
    private val output: Appendable
) {
    companion object {
        private const val PEA_PME_MAX_INVEST = 225_000.0
    }

    fun compute(initialCapital: Double, startYear: Int = LocalDate.now().year, yearsToSimulate: Int) {
        appendLine("-------- Saving simulation --------")
        appendLine("Initial Capital: %.2f", initialCapital)
        appendLine("Interest Rate: %.2f", interestRate)
        appendLine("-----------------------------------")
        appendLine("| YEAR |   SAVING   |  INTEREST  |")
        appendTableLine(startYear, initialCapital, 0.0)

        val interestRatePerMont = interestRate / 100.0 / 12.0
        var currentCapital = initialCapital
        var currentInvest = 0.0
        val nextInvest = DoubleArray(timeToInvest).toMutableList()
        var totalInterest = 0.0

        for (currentYear in (1 + startYear)..(yearsToSimulate + startYear)) {
            var yearInterest = 0.0

            for (month in 1..12) {
                val monthInterest = currentCapital * interestRatePerMont

                yearInterest += monthInterest
                currentCapital += nextInvest.removeFirst()

                val investFromSaving = minOf(PEA_PME_MAX_INVEST - currentInvest, savingPerMonth)

                nextInvest.addLast(investFromSaving + monthInterest)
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
        val formatted = String.format("%d", number)
        val missingIndex = width - formatted.length

        output.append(" ".repeat(missingIndex / 2 + missingIndex % 2))
        output.append(formatted)
        output.append(" ".repeat(missingIndex / 2))
    }

    private fun appendTableColumnNumber(number: Double, width: Int) {
        output.append(String.format("%${width-1}.2f ", number))
    }

    private fun appendLine(format: String, vararg args: Any) {
        output.appendLine(String.format(format, *args))
    }
}
