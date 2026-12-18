package investment.dashboard.marketdata

import investment.dashboard.model.ValuationPoint
import investment.dashboard.repository.PortfolioManager
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.*
import kotlin.math.pow
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Service updating the valuation of listed investment lines,
 * via an interchangeable [MarketDataProvider].
 *
 * For each investment having a [symbol][investment.dashboard.model.Investment.symbol]:
 * - the current value is computed from the **invested amount** and the ratio
 *   `latest price / reference price` (price at the investment date) ;
 * - a [ValuationPoint] is recorded (trace over time) ;
 * - if the investment's rate is zero, it is initialized to the **historical CAGR**
 *   (automatically projected rate) for future simulation.
 */
object MarketDataService {

    /** Result of updating one line. */
    data class LineUpdate(
        val investmentId: UUID,
        val inputSymbol: String,
        val resolvedSymbol: String,
        val value: Int,          // centimes
        val appliedRate: BigDecimal
    )

    /** Global result of an update. */
    data class Result(
        val updated: List<LineUpdate>,
        val errors: List<String>
    )

    /**
     * Updates all portfolio lines that have a symbol.
     *
     * @param manager Portfolio manager
     * @param provider Quote provider (Yahoo by default)
     * @param now Date of the valuation point (default: now)
     */
    fun updateQuotes(
        manager: PortfolioManager,
        provider: MarketDataProvider,
        now: Instant = Clock.System.now()
    ): Result {
        val updated = mutableListOf<LineUpdate>()
        val errors = mutableListOf<String>()

        for (holder in manager.portfolio.toList()) {
            for (investment in holder.investments) {
                // Without an explicit symbol, try to resolve it from the line name
                // (e.g. Fortuneo label "QUADIENT" -> QDT.PA); non-stock lines
                // (savings accounts...) are silently skipped.
                // Resolution errors (network down, HTTP 429...) are collected as
                // errors instead of escaping and killing the whole update.
                val input = try {
                    investment.symbol ?: provider.findSymbolByName(investment.name)
                } catch (e: Exception) {
                    errors.add("${investment.name}: ${e.message ?: e.javaClass.simpleName}")
                    null
                } ?: continue
                try {
                    val resolved = provider.resolveSymbol(input)
                    val quote = provider.quote(resolved)

                    // Reference price: close at the investment date (or the closest before)
                    val ref = quote.history.firstOrNull { it.date <= investment.date }?.close
                        ?: quote.history.first().close
                    if (ref.signum() <= 0) throw MarketDataException("Null reference price for $resolved")

                    // value (centimes) = invested (centimes) * latest price / reference price
                    val value = BigDecimal(investment.amount)
                        .multiply(quote.lastPrice)
                        .divide(ref, 10, RoundingMode.HALF_UP)
                        .setScale(0, RoundingMode.HALF_UP)
                        .toInt()

                    manager.addValuationPoint(
                        investment.id,
                        ValuationPoint(now, value, investment.amount, "${provider.name}: $resolved")
                    )

                    // Projected rate = historical CAGR if the current rate is zero ;
                    // the resolved symbol is persisted on the line if absent
                    var rate = investment.interestRate
                    if (rate.signum() == 0) {
                        val first = quote.history.first()
                        val last = quote.history.last()
                        val days = (last.date - first.date).inWholeDays
                        if (days > 0) {
                            val cagr = (quote.lastPrice.toDouble() / ref.toDouble()).pow(365.25 / days) - 1.0
                            rate = BigDecimal.valueOf(cagr)
                        }
                    }
                    if (investment.symbol == null || rate != investment.interestRate) {
                        manager.upsertInvestment(
                            holder.id,
                            investment.copy(
                                symbol = investment.symbol ?: resolved,
                                interestRate = rate
                            )
                        )
                    }

                    updated.add(LineUpdate(investment.id, input, resolved, value, rate))
                } catch (e: Exception) {
                    errors.add("$input: ${e.message ?: e.javaClass.simpleName}")
                }
            }
        }
        return Result(updated, errors)
    }
}
