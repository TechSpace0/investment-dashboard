package investment.dashboard.simulation

import java.time.LocalDate

/**
 * Simulateur d'épargne avec intérêts composés et fiscalité.
 *
 * Calcule l'évolution d'un capital sur plusieurs années en prenant en compte :
 * - les versements mensuels
 * - les intérêts composés mensuels
 * - un plafond d'investissement (PEA-PME)
 * - la fiscalité sur les intérêts générés
 *
 * @property savingPerMonth Montant épargné chaque mois (en euros)
 * @property interestRate Taux d'intérêt annuel brut (en pourcentage, ex: 8.0 pour 8%)
 * @property interestTax Taux d'imposition sur les intérêts (en pourcentage)
 * @property timeToInvest Délai en mois avant que les versements ne produisent des intérêts
 * @property output Destination de la sortie (console, fichier, etc.)
 */
class SavingSimulator(
    private val savingPerMonth: Double,
    private val interestRate: Double,
    private val interestTax: Double,
    private val timeToInvest: Int,
    private val output: Appendable
) {

    companion object {
        /** Plafond d'investissement PEA-PME en euros */
        const val PEA_PME_MAX_INVEST = 225_000.0
    }

    /**
     * Lance la simulation.
     *
     * @param initialCapital Capital de départ (en euros)
     * @param startYear Année de début de la simulation (par défaut: année courante)
     * @param yearsToSimulate Nombre d'années à simuler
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
