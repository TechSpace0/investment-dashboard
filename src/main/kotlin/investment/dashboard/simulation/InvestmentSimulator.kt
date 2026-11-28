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
 * Résultat d'une simulation pour un investissement à une date donnée.
 *
 * @property date Date du point de simulation
 * @property capital Capital à cette date (en centimes)
 * @property interest Intérêts cumulés à cette date (en centimes)
 * @property tax Impôts cumulés à payer à cette date (en centimes)
 */
data class SimulationPoint(
    val date: Instant,
    val capital: Long,
    val interest: Long,
    val tax: Long
)

/**
 * Résultat complet d'une simulation pour un holder.
 *
 * @property holderName Nom du holder simulé
 * @property points Liste des points de simulation chronologiques
 * @property finalCapital Capital final (en centimes)
 * @property totalInterest Intérêts totaux générés (en centimes)
 * @property totalTax Impôts totaux à payer (en centimes)
 */
data class HolderSimulationResult(
    val holderName: String,
    val points: List<SimulationPoint>,
    val finalCapital: Long,
    val totalInterest: Long,
    val totalTax: Long
)

/**
 * Résultat complet d'une simulation de portfolio.
 *
 * @property results Résultats par holder
 * @property finalCapital Capital total final (en centimes)
 * @property totalInterest Intérêts totaux générés (en centimes)
 * @property totalTax Impôts totaux à payer (en centimes)
 */
data class PortfolioSimulationResult(
    val results: List<HolderSimulationResult>,
    val finalCapital: Long,
    val totalInterest: Long,
    val totalTax: Long
)

/**
 * Simulateur générique d'investissements.
 *
 * Projette l'évolution d'un [InvestmentPortfolio] sur une période donnée
 * en appliquant les taux d'intérêt et la fiscalité de chaque holder.
 *
 * @property portfolio Le portfolio à simuler
 * @property start Date de début de la simulation
 * @property end Date de fin de la simulation
 * @property stepMonths Nombre de mois entre deux points de simulation (par défaut: 1 mois)
 */
class InvestmentSimulator(
    private val portfolio: InvestmentPortfolio,
    private val start: Instant,
    private val end: Instant,
    private val stepMonths: Int = 1
) {

    /**
     * Simule un investissement individuel.
     *
     * @param investment L'investissement à simuler
     * @param fiscality La fiscalité applicable
     * @return La liste des points de simulation chronologiques
     */
    fun simulateInvestment(investment: Investment, fiscality: Fiscality): List<SimulationPoint> {
        val points = mutableListOf<SimulationPoint>()

        var capital = investment.amount.toLong()
        var totalInterest = 0L
        var totalTax = 0L

        // Taux d'intérêt annuel sous forme de coefficient (ex: 0.1 pour 10%)
        val annualRate = investment.interestRate.toDouble()
        val monthlyRate = annualRate / 12.0

        // Taux de taxe total
        val totalTaxRate = fiscality.taxes.sumOf { it.rate.toDouble() }

        // Conversion en java.time pour les calculs de date
        var currentDate = start.toJavaInstant().atOffset(ZoneOffset.UTC).toLocalDate()
        val endDate = end.toJavaInstant().atOffset(ZoneOffset.UTC).toLocalDate()

        // Point initial
        points.add(SimulationPoint(start, capital, 0L, 0L))

        while (currentDate < endDate) {
            // Calcul des intérêts mensuels
            val monthInterest = (capital * monthlyRate).toLong()
            totalInterest += monthInterest
            capital += monthInterest

            // Calcul de la taxe sur les intérêts du mois
            val monthTax = (monthInterest * totalTaxRate).toLong()
            totalTax += monthTax

            // Avancer d'un mois
            currentDate = currentDate.plusMonths(stepMonths.toLong())
            val instant = currentDate.atStartOfDay(ZoneOffset.UTC).toInstant().toKotlinInstant()

            points.add(SimulationPoint(instant, capital, totalInterest, totalTax))
        }

        return points
    }

    /**
     * Simule un holder complet (tous ses investissements).
     */
    fun simulateHolder(holder: InvestmentHolder): HolderSimulationResult {
        val allPoints = mutableListOf<SimulationPoint>()

        for (investment in holder.investments) {
            val invPoints = simulateInvestment(investment, holder.fiscality)
            allPoints.addAll(invPoints)
        }

        // Agréger les points par date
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
     * Simule le portfolio entier.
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
     * Calcule le taux de rendement annualisé (CAGR) pour un holder.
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
     * Calcule le montant total investi (somme des montants initiaux).
     */
    fun totalInvested(): Long = portfolio.sumOf { it.amount.toLong() }

    companion object {
        /**
         * Formate un montant en centimes vers une chaîne en euros.
         */
        fun formatEuro(centimes: Long): String {
            val euros = centimes / 100.0
            val formatted = String.format(java.util.Locale.US, "%,.2f", euros)
            return formatted.replace(",", " ").replace(".", ",") + " €"
        }

        /**
         * Formate un pourcentage.
         */
        fun formatPercent(rate: Double): String {
            return String.format(java.util.Locale.US, "%,.2f %%", rate).replace(".", ",")
        }
    }
}
