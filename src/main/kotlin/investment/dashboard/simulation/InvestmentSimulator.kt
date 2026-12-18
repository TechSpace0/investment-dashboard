package investment.dashboard.simulation

import investment.dashboard.model.Fiscality
import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.InvestmentPortfolio
import java.time.ZoneOffset
import kotlin.math.pow
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

/**
 * Result of a simulation for an investment at a given date.
 *
 * @property date Simulation point date
 * @property capital Capital at that date (in centimes)
 * @property interest Cumulative interest at that date (in centimes)
 * @property tax Cumulative tax payable at that date (in centimes)
 */
data class SimulationPoint(
    val date: Instant,
    val capital: Long,
    val interest: Long,
    val tax: Long
)

/**
 * Complete simulation result for a holder.
 *
 * @property holderName Name of the simulated holder
 * @property points Chronological simulation points
 * @property finalCapital Final capital (in centimes)
 * @property totalInterest Total generated interest (in centimes)
 * @property totalTax Total tax payable (in centimes)
 */
data class HolderSimulationResult(
    val holderName: String,
    val points: List<SimulationPoint>,
    val finalCapital: Long,
    val totalInterest: Long,
    val totalTax: Long
)

/**
 * Complete result of a portfolio simulation.
 *
 * @property results Results per holder
 * @property finalCapital Total final capital (in centimes)
 * @property totalInterest Total generated interest (in centimes)
 * @property totalTax Total tax payable (in centimes)
 */
data class PortfolioSimulationResult(
    val results: List<HolderSimulationResult>,
    val finalCapital: Long,
    val totalInterest: Long,
    val totalTax: Long
)

/**
 * Generic investment simulator.
 *
 * Projects the evolution of an [InvestmentPortfolio] over a given period
 * by applying each holder's interest rates and fiscality.
 *
 * @property portfolio The portfolio to simulate
 * @property start Simulation start date
 * @property end Simulation end date
 * @property stepMonths Number of months between two simulation points (default: 1 month)
 */
class InvestmentSimulator(
    private val portfolio: InvestmentPortfolio,
    private val start: Instant,
    private val end: Instant,
    private val stepMonths: Int = 1
) {

    /**
     * Simulates an individual investment.
     *
     * @param investment The investment to simulate
     * @param fiscality The applicable fiscality
     * @return The chronological simulation points
     */
    fun simulateInvestment(investment: Investment, fiscality: Fiscality): List<SimulationPoint> {
        val points = mutableListOf<SimulationPoint>()

        var capital = investment.amount.toLong()
        var totalInterest = 0L
        var totalTax = 0L

        // Annual interest rate as a coefficient (e.g. 0.1 for 10%)
        val annualRate = investment.interestRate.toDouble()
        val monthlyRate = annualRate / 12.0

        // Total tax rate
        val totalTaxRate = fiscality.taxes.sumOf { it.rate.toDouble() }

        // Conversion to java.time for date calculations
        var currentDate = start.toJavaInstant().atOffset(ZoneOffset.UTC).toLocalDate()
        val endDate = end.toJavaInstant().atOffset(ZoneOffset.UTC).toLocalDate()

        // Initial point
        points.add(SimulationPoint(start, capital, 0L, 0L))

        while (currentDate < endDate) {
            // Monthly interest calculation
            val monthInterest = (capital * monthlyRate).toLong()
            totalInterest += monthInterest
            capital += monthInterest

            // Tax on the month's interest
            val monthTax = (monthInterest * totalTaxRate).toLong()
            totalTax += monthTax

            // Move forward one month
            currentDate = currentDate.plusMonths(stepMonths.toLong())
            val instant = currentDate.atStartOfDay(ZoneOffset.UTC).toInstant().toKotlinInstant()

            points.add(SimulationPoint(instant, capital, totalInterest, totalTax))
        }

        return points
    }

    /**
     * Simulates a complete holder (all its investments).
     */
    fun simulateHolder(holder: InvestmentHolder): HolderSimulationResult {
        val allPoints = mutableListOf<SimulationPoint>()

        for (investment in holder.investments) {
            val invPoints = simulateInvestment(investment, holder.fiscality)
            allPoints.addAll(invPoints)
        }

        // Aggregate points by date
        val aggregated = allPoints
            .groupBy { it.date }
            .map { (date, points) ->
                SimulationPoint(
                    date = date,
                    capital = points.sumOf { it.capital },
                    interest = points.sumOf { it.interest },
                    tax = points.sumOf { it.tax }
                )
            }
            .sortedBy { it.date }

        val lastPoint = aggregated.lastOrNull()

        return HolderSimulationResult(
            holderName = holder.name,
            points = aggregated,
            finalCapital = lastPoint?.capital ?: 0L,
            totalInterest = lastPoint?.interest ?: 0L,
            totalTax = lastPoint?.tax ?: 0L
        )
    }

    /**
     * Simulates the whole portfolio.
     */
    fun simulatePortfolio(): PortfolioSimulationResult {
        val results = portfolio.map { simulateHolder(it) }

        return PortfolioSimulationResult(
            results = results,
            finalCapital = results.sumOf { it.finalCapital },
            totalInterest = results.sumOf { it.totalInterest },
            totalTax = results.sumOf { it.totalTax }
        )
    }

    /**
     * Computes the annualized rate of return (CAGR) for a holder.
     */
    fun calculateCAGR(result: HolderSimulationResult): Double {
        if (result.points.size < 2) return 0.0

        val initialCapital = result.points.first().capital.toDouble()
        val finalCapital = result.finalCapital.toDouble()

        if (initialCapital <= 0) return 0.0

        val firstDate = result.points.first().date.toJavaInstant()
        val lastDate = result.points.last().date.toJavaInstant()
        val years = java.time.Duration.between(firstDate, lastDate).toDays() / 365.25

        if (years <= 0) return 0.0

        return ((finalCapital / initialCapital).pow(1.0 / years) - 1.0) * 100.0
    }

    /**
     * Computes the total invested amount (sum of initial amounts).
     */
    fun totalInvested(): Long = portfolio.sumOf { it.amount.toLong() }

    companion object {
        /**
         * Formats an amount in centimes into a euro string.
         */
        fun formatEuro(centimes: Long): String {
            val euros = centimes / 100.0
            val formatted = String.format(java.util.Locale.US, "%,.2f", euros)
            return formatted.replace(",", " ").replace(".", ",") + " €"
        }

        /**
         * Formats a percentage (percent units, e.g. 7.23 -> "7,23 %").
         */
        fun formatPercent(rate: Double): String {
            return String.format(java.util.Locale.US, "%,.2f %%", rate).replace(".", ",")
        }

        /**
         * Formats an interest rate **coefficient** (e.g. 0.07 -> "7,00 %"),
         * consistently with [formatEuro] (French style, locale-independent).
         */
        fun formatRate(rate: java.math.BigDecimal): String =
            formatPercent(rate.multiply(java.math.BigDecimal(100)).toDouble())
    }
}
