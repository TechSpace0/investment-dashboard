package investment.dashboard.marketdata

import java.math.BigDecimal
import kotlin.time.Instant

/**
 * A closing price at a given date.
 *
 * @property date Price date (trading day, midnight UTC)
 * @property close Adjusted closing price (dividends/splits included)
 */
data class PricePoint(val date: Instant, val close: BigDecimal)

/**
 * Current quote and history of an instrument.
 *
 * @property symbol Symbol resolved by the provider
 * @property currency Quote currency (e.g. "EUR")
 * @property lastPrice Latest known price
 * @property history Closing prices, sorted by increasing date
 */
data class MarketQuote(
    val symbol: String,
    val currency: String,
    val lastPrice: BigDecimal,
    val history: List<PricePoint>
)

/**
 * Interchangeable stock quote provider (Yahoo Finance, Stooq, Euronext…).
 *
 * Implementations must be stateless (no shared state) to be
 * interchangeable; network calls may fail with [MarketDataException].
 */
interface MarketDataProvider {

    /** Provider name (shown in valuation notes). */
    val name: String

    /**
     * Resolves a user input (ISIN or ticker) into a provider symbol.
     *
     * @throws MarketDataException if resolution fails
     */
    fun resolveSymbol(query: String): String

    /**
     * Finds a symbol from a **security label** (e.g. "QUADIENT" -> "QDT.PA").
     * Only returns a symbol when the match is reliable (Euronext Paris market
     * and exact name); otherwise returns null (the line is not a listed stock).
     */
    fun findSymbolByName(label: String): String?

    /**
     * Returns the latest price and the history of a symbol.
     *
     * @param symbol Provider symbol (see [resolveSymbol])
     * @param maxDays Requested history in days (bounded by the provider)
     * @throws MarketDataException on network error or unknown symbol
     */
    fun quote(symbol: String, maxDays: Int = 365 * 5): MarketQuote
}

/**
 * Error from a quote provider (network, unknown symbol, invalid response…).
 */
class MarketDataException(message: String, cause: Throwable? = null) : Exception(message, cause)
