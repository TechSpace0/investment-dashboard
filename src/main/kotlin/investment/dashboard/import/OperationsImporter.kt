package investment.dashboard.import

import investment.dashboard.marketdata.MarketDataProvider
import investment.dashboard.model.Fiscality
import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.repository.PortfolioManager
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Turns a Fortuneo operations history (PEA/PEA-PME/CTO) into portfolio
 * investment lines.
 *
 * - purchase lines ("Achat Comptant") are aggregated by security label:
 *   one investment line per stock (amount = sum of gross amounts,
 *   date = first purchase, weighted average price kept for information) ;
 * - fee/tax lines ("TAXE TRANSAC FINAN", brokerage…) are ignored for now.
 */
object OperationsImporter {

    /**
     * A purchase line aggregated per security.
     *
     * @property label Security label (e.g. "QUADIENT")
     * @property totalAmount Total gross invested amount (centimes, positive)
     * @property totalQuantity Total number of shares
     * @property firstDate Date of the first purchase
     * @property averagePrice Weighted average purchase price
     */
    data class PurchaseLine(
        val label: String,
        val totalAmount: Int,
        val totalQuantity: Double,
        val firstDate: Instant,
        val averagePrice: BigDecimal
    )

    /**
     * Aggregates purchase operations by label. Fees are ignored.
     */
    fun summarize(entries: List<OperationEntry>): List<PurchaseLine> {
        val purchases = entries.filter { FortuneoOperationsParser.isPurchase(it.operation) }
        return purchases
            .groupBy { it.label }
            .map { (label, ops) ->
                val totalAmount = ops.sumOf { -it.grossAmount } // negative gross -> positive invested
                val totalQty = ops.sumOf { it.quantity }
                val avgPrice = if (totalQty > 0) {
                    BigDecimal(totalAmount).divide(BigDecimal.valueOf(totalQty), 4, RoundingMode.HALF_UP)
                        .divide(BigDecimal(100), 4, RoundingMode.HALF_UP)
                } else BigDecimal.ZERO
                PurchaseLine(
                    label = label,
                    totalAmount = totalAmount,
                    totalQuantity = totalQty,
                    firstDate = ops.minOf { it.date },
                    averagePrice = avgPrice
                )
            }
            .sortedBy { it.firstDate }
    }

    /**
     * Applies an operations import to the portfolio:
     * creates the holder if it does not exist, then creates/updates one
     * investment line per security (replacement by name, id kept if it exists).
     *
     * @param provider If provided, each line's stock code is resolved from its
     *   label (e.g. "QUADIENT" -> "QDT.PA"), best effort (no provider or no match: no symbol)
     * @return the created or updated holder
     */
    fun applyImport(
        manager: PortfolioManager,
        lines: List<PurchaseLine>,
        existingHolderId: UUID?,
        newHolderName: String,
        provider: MarketDataProvider? = null
    ): InvestmentHolder {
        val holder = existingHolderId?.let { manager.findHolder(it) }
            ?: InvestmentHolder.Multiple(
                id = UUID.randomUUID(),
                name = newHolderName,
                opened = lines.minOfOrNull { it.firstDate } ?: kotlin.time.Clock.System.now(),
                fiscality = Fiscality(
                    listOf(Fiscality.Tax(UUID.randomUUID(), "Flat tax", BigDecimal("0.30")))
                ),
                investments = emptyList()
            ).also { manager.addHolder(it) }

        for (line in lines) {
            val existing = holder.investments.firstOrNull { it.name == line.label }
            // Stock code: keep any existing code, otherwise resolve from the label
            val symbol = existing?.symbol ?: provider?.let { p ->
                try { p.findSymbolByName(line.label) } catch (e: Exception) { null }
            }
            val investment = Investment(
                id = existing?.id ?: UUID.randomUUID(),
                name = line.label,
                amount = line.totalAmount,
                date = line.firstDate,
                start = line.firstDate,
                duration = Duration.INFINITE,
                interestRate = BigDecimal.ZERO, // filled via Update Prices (CAGR) or manually
                symbol = symbol
            )
            manager.upsertInvestment(holder.id, investment)
        }
        return manager.findHolder(holder.id) ?: holder
    }
}
