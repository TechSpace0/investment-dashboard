package investment.dashboard.import

import investment.dashboard.model.Fiscality
import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.ValuationPoint
import investment.dashboard.repository.PortfolioManager
import java.math.BigDecimal
import java.text.Normalizer
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Summary of an imported bank statement.
 *
 * @property sourceName Source name (imported file)
 * @property totalInvested Net capital invested over the period (in centimes): deposits - withdrawals, excluding interest
 * @property totalGains Gains observed over the period (in centimes): « INTÉRÊTS » lines for a savings account
 * @property currentValue Reconstructed account value at the end of the statement (in centimes): invested + gains
 * @property points Reconstructed history (date, value, invested) sorted by increasing value date
 * @property firstDate First operation of the statement
 * @property lastDate Last operation of the statement
 */
data class StatementSummary(
    val sourceName: String,
    val totalInvested: Int,
    val totalGains: Int,
    val currentValue: Int,
    val points: List<ValuationPoint>,
    val firstDate: Instant,
    val lastDate: Instant
) {

    val entryCount: Int get() = points.size
}

/**
 * Turns a parsed bank statement into portfolio data:
 * - separates capital movements (deposits/withdrawals) from gains (interest) ;
 * - reconstructs the account's valuation history by chronological accumulation.
 *
 * Assumptions: the statement covers the whole life of the account from a zero balance
 * (true for CMB/Fortuneo exports which include the account creation).
 * A value offset can be applied if the user knows the actual current value
 * (partial statement or account opened before the exported period).
 */
object StatementImporter {

    /**
     * Builds a readable name from a statement file name
     * (e.g. "RELEVE_LIVRET_CMB_2026_11_28_15_15_33" -> "Livret cmb"):
     * removes the RELEVE_ prefix and the date/time embedded in the name.
     */
    fun cleanSourceName(raw: String): String {
        val cleaned = raw.removePrefix("RELEVE_")
            .replace(Regex("_\\d{4}_\\d{2}_\\d{2}(_\\d{2}){0,2}.*$"), "")
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        // Keep acronyms uppercase (CMB, PEA...), title-case the rest
        return cleaned.split(' ').joinToString(" ") { word ->
            when {
                word == "ET" -> "et"
                Regex("[A-Z]{2,4}").matches(word) -> word // acronyme : CMB, PEA...
                else -> word.lowercase().replaceFirstChar { it.uppercaseChar() }
            }
        }
    }

    /**
     * Tells whether a label corresponds to interest (a gain), not a capital movement.
     */
    fun isInterestLabel(label: String): Boolean =
        Normalizer.normalize(label, Normalizer.Form.NFD)
            .replace("\\p{M}".toRegex(), "")
            .uppercase()
            .contains("INTERET")

    /**
     * Builds the summary of a parsed statement.
     *
     * @param statement Parsed statement
     * @param valueOffset Centimes to add to each reconstructed point (0 by default)
     */
    fun summarize(statement: ParsedStatement, valueOffset: Int = 0): StatementSummary {
        // Chronological accumulation: invested = net capital (excluding interest), value = invested + gains (+ offset).
        var invested = 0
        var gains = 0
        val points = statement.entries
            .sortedWith(compareBy({ it.valueDate }, { it.date }))
            .map { e ->
                if (isInterestLabel(e.label)) gains += e.amount else invested += e.amount
                ValuationPoint(e.valueDate, invested + gains + valueOffset, invested, e.label)
            }
        val first = points.first().date
        val last = points.last().date
        return StatementSummary(
            sourceName = statement.sourceName,
            totalInvested = invested,
            totalGains = gains,
            currentValue = invested + gains + valueOffset,
            points = points,
            firstDate = first,
            lastDate = last
        )
    }

    /**
     * Applies a statement import to the portfolio:
     * - creates the holder if it does not exist (default fiscality: 30% flat tax, typical of savings accounts) ;
     * - updates the account's investment line (named after the holder)
     *   with the net invested capital ;
     * - replaces this line's valuation history with the one reconstructed from the statement.
     *
     * @param manager Target portfolio manager
     * @param summary Statement summary
     * @param existingHolderId Existing holder to update, or null to create a new one
     * @param newHolderName Name of the holder to create if [existingHolderId] is null
     * @param knownCurrentValue Known current value (in centimes), optional: used to recalibrate
     *   a partial statement on the account's actual value
     * @return The created or updated holder
     */
    fun applyImport(
        manager: PortfolioManager,
        summary: StatementSummary,
        existingHolderId: UUID?,
        newHolderName: String,
        knownCurrentValue: Int? = null
    ): InvestmentHolder {
        val offset = knownCurrentValue?.let { it - (summary.totalInvested + summary.totalGains) } ?: 0
        val points = summary.points.map { it.copy(value = it.value + offset) }

        val holder = existingHolderId?.let { manager.findHolder(it) }
            ?: InvestmentHolder.Multiple(
                id = UUID.randomUUID(),
                name = newHolderName.ifBlank { cleanSourceName(summary.sourceName) },
                opened = summary.firstDate,
                fiscality = Fiscality(
                    listOf(Fiscality.Tax(UUID.randomUUID(), "Flat tax", BigDecimal("0.30")))
                ),
                investments = emptyList()
            ).also { manager.addHolder(it) }

        // Update the account line, named after the holder (for a Single holder,
        // this is already the name of its only investment).
        val accountInvestment = holder.investments.firstOrNull { it.name == holder.name }
        val investment = Investment(
            id = accountInvestment?.id ?: UUID.randomUUID(),
            name = holder.name,
            amount = summary.totalInvested,
            date = accountInvestment?.date ?: summary.firstDate,
            start = accountInvestment?.start ?: summary.firstDate,
            duration = Duration.INFINITE,
            interestRate = BigDecimal.ZERO // actual rate to fill in manually
        )
        manager.upsertInvestment(holder.id, investment)

        // Valuation history reconstructed from the statement, carried by the investment
        // line (recalibrated if a current value is known).
        manager.setValuations(investment.id, points)

        return manager.findHolder(holder.id) ?: holder
    }
}
