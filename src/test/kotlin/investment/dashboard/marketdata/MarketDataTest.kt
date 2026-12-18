package investment.dashboard.marketdata

import investment.dashboard.model.Fiscality
import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.repository.PortfolioManager
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

class YahooFinanceProviderTest {

    // 2025-01-01T00:00:00Z and 2026-01-01T00:00:00Z
    private val chartJson = """
        {"chart":{"result":[{"meta":{"currency":"EUR","symbol":"AI.PA","regularMarketPrice":121.0},
        "timestamp":[1735689600,1767225600,1767312000],
        "indicators":{"quote":[{"close":[100.0,121.0,null]}],"adjclose":[{"adjclose":[100.0,121.0,null]}]}}],
        "error":null}}
    """.trimIndent()

    private val searchJson = """{"quotes":[
        {"symbol":"AI.PA","exchange":"PAR","quoteType":"EQUITY","shortname":"Air Liquide","longname":"Air Liquide SA"},
        {"symbol":"QDT.PA","exchange":"PAR","quoteType":"EQUITY","shortname":"Quadient","longname":"Quadient SA"},
        {"symbol":"QDT.L","exchange":"LSE","quoteType":"EQUITY","shortname":"Quadient Ltd","longname":"Quadient Ltd"}
    ]}"""

    private fun provider(bodyFor: (String) -> String) = YahooFinanceProvider(fetcher = bodyFor)

    @Test
    fun `resolveSymbol should map ISIN via search, keep ticker with suffix, default to Euronext Paris`() {
        val p = provider { url ->
            when {
                url.contains("/v1/finance/search") -> searchJson
                else -> chartJson
            }
        }
        assertEquals("AI.PA", p.resolveSymbol("FR0000120073"))
        assertEquals("AI.PA", p.resolveSymbol("ai.pa"))
        assertEquals("AI.PA", p.resolveSymbol("AI"))
        assertEquals("AAPL.US", YahooFinanceProvider(defaultSuffix = ".US", fetcher = { chartJson }).resolveSymbol("AAPL"))
    }

    @Test
    fun `resolveSymbol should resolve a french name to the Euronext Paris ticker`() {
        val p = provider { url -> if (url.contains("/v1/finance/search")) searchJson else chartJson }
        assertEquals("QDT.PA", p.resolveSymbol("QUADIENT")) // PAR + exact name, not QDT.L
    }

    @Test
    fun `findSymbolByName should return a reliable match or null`() {
        val p = provider { url -> if (url.contains("/v1/finance/search")) searchJson else chartJson }
        assertEquals("QDT.PA", p.findSymbolByName("QUADIENT"))
        assertEquals("AI.PA", p.findSymbolByName("Air Liquide"))
        assertNull(p.findSymbolByName("Livret CMB")) // not a stock -> null
    }

    @Test
    fun `quote should parse history and last price, skipping null closes`() {
        val p = provider { chartJson }
        val q = p.quote("AI.PA")
        assertEquals("AI.PA", q.symbol)
        assertEquals("EUR", q.currency)
        assertEquals(0, BigDecimal("121.0").compareTo(q.lastPrice))
        assertEquals(2, q.history.size) // the null is skipped
        assertEquals(Instant.parse("2025-01-01T00:00:00Z"), q.history[0].date)
        assertEquals(0, BigDecimal("100.0").compareTo(q.history[0].close))
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), q.history[1].date)
        assertEquals(0, BigDecimal("121.0").compareTo(q.history[1].close))
    }

    @Test
    fun `quote should throw MarketDataException on yahoo error`() {
        val p = provider { """{"chart":{"result":null,"error":{"code":"Not Found","description":"No data found, symbol may be delisted"}}}""" }
        val e = assertThrows<MarketDataException> { p.quote("XXX.PA") }
        assertTrue(e.message!!.contains("delisted"))
    }
}

class FakeProvider(
    private val quotes: Map<String, MarketQuote>,
    private val failOn: Set<String> = emptySet(),
    private val names: Map<String, String> = emptyMap() // label -> symbol
) : MarketDataProvider {
    override val name = "Fake"
    override fun resolveSymbol(query: String) = query.uppercase()
    override fun findSymbolByName(label: String): String? = names[label.uppercase()]
    override fun quote(symbol: String, maxDays: Int): MarketQuote {
        if (symbol in failOn) throw MarketDataException("network unavailable")
        return quotes[symbol] ?: throw MarketDataException("unknown symbol $symbol")
    }
}

class MarketDataServiceTest {

    private fun quote(last: Double, ref: Double, days: Long = 365) = MarketQuote(
        symbol = "AI.PA",
        currency = "EUR",
        lastPrice = BigDecimal.valueOf(last),
        history = listOf(
            PricePoint(Instant.parse("2025-01-01T00:00:00Z"), BigDecimal.valueOf(ref)),
            PricePoint(Instant.parse("2025-01-01T00:00:00Z").plus(Duration.parse("${days}d")), BigDecimal.valueOf(last))
        )
    )

    @Test
    fun `updateQuotes should value line from invested amount and price ratio, set CAGR rate, record valuation`() {
        val manager = PortfolioManager()
        val inv = Investment(
            id = UUID.randomUUID(),
            name = "Air Liquide",
            amount = 1000000, // 10 000.00 EUR invested
            date = Instant.parse("2025-06-01T00:00:00Z"),
            start = Instant.parse("2025-06-01T00:00:00Z"),
            duration = Duration.INFINITE,
            interestRate = BigDecimal.ZERO,
            symbol = "ai.pa"
        )
        val holder = InvestmentHolder.Single(Fiscality(emptyList()), inv)
        manager.addHolder(holder)

        val provider = FakeProvider(mapOf("AI.PA" to quote(last = 121.0, ref = 100.0)))
        val now = Instant.parse("2026-11-28T00:00:00Z")
        val result = MarketDataService.updateQuotes(manager, provider, now)

        assertEquals(1, result.updated.size)
        assertTrue(result.errors.isEmpty())
        val u = result.updated.single()
        assertEquals("AI.PA", u.resolvedSymbol)
        // value = 1 000 000 * 121/100 = 1 210 000 centimes = 12 100.00 EUR
        assertEquals(1210000, u.value)
        // CAGR ~ 21% over 1 year
        assertTrue(u.appliedRate.toDouble() in 0.20..0.22, "CAGR=${u.appliedRate}")

        // Valuation recorded
        val v = manager.latestValuation(inv.id)
        assertNotNull(v)
        assertEquals(1210000, v!!.value)
        assertEquals(1000000, v.invested)
        assertEquals(210000, v.gains)
        assertEquals(now, v.date)
        assertEquals("Fake: AI.PA", v.note)

        // Investment rate updated (CAGR) for the projection
        val updated = manager.findInvestment(inv.id)!!.second
        assertTrue(updated.interestRate.toDouble() in 0.20..0.22)
    }

    @Test
    fun `updateQuotes should skip lines without symbol and collect errors`() {
        val manager = PortfolioManager()
        val withSymbol = Investment(UUID.randomUUID(), "X", 100000, Instant.parse("2025-06-01T00:00:00Z"), Instant.parse("2025-06-01T00:00:00Z"), Duration.INFINITE, BigDecimal.ZERO, "BAD.PA")
        val noSymbol = Investment(UUID.randomUUID(), "Livret", 500000, Instant.parse("2025-06-01T00:00:00Z"), Instant.parse("2025-06-01T00:00:00Z"), Duration.INFINITE, BigDecimal("0.03"))
        manager.addHolder(InvestmentHolder.Multiple(UUID.randomUUID(), "CTO", Instant.parse("2025-01-01T00:00:00Z"), Fiscality(emptyList()), listOf(withSymbol, noSymbol)))

        val provider = FakeProvider(emptyMap(), failOn = setOf("BAD.PA"))
        val result = MarketDataService.updateQuotes(manager, provider, Instant.parse("2026-11-28T00:00:00Z"))

        assertEquals(0, result.updated.size)
        assertEquals(1, result.errors.size)
        assertTrue(result.errors.single().contains("BAD.PA"))
        assertTrue(manager.getValuations(noSymbol.id).isEmpty())
    }

    @Test
    fun `updateQuotes should resolve symbol from the line label and persist it`() {
        val manager = PortfolioManager()
        // Line imported from Fortuneo: no symbol, name = label
        val stock = Investment(UUID.randomUUID(), "QUADIENT", 29820, Instant.parse("2026-10-01T00:00:00Z"), Instant.parse("2026-10-01T00:00:00Z"), Duration.INFINITE, BigDecimal.ZERO, null)
        val livret = Investment(UUID.randomUUID(), "Livret CMB", 2244273, Instant.parse("2025-01-01T00:00:00Z"), Instant.parse("2025-01-01T00:00:00Z"), Duration.INFINITE, BigDecimal("0.03"), null)
        manager.addHolder(InvestmentHolder.Multiple(UUID.randomUUID(), " portefeuille ", Instant.parse("2025-01-01T00:00:00Z"), Fiscality(emptyList()), listOf(stock, livret)))

        val provider = FakeProvider(
            quotes = mapOf("QDT.PA" to quote(last = 121.0, ref = 100.0)),
            names = mapOf("QUADIENT" to "QDT.PA") // "Livret CMB" not found -> skipped
        )
        val result = MarketDataService.updateQuotes(manager, provider, Instant.parse("2026-11-28T00:00:00Z"))

        assertEquals(1, result.updated.size)
        assertTrue(result.errors.isEmpty())
        assertEquals("QDT.PA", result.updated.single().resolvedSymbol)

        // The resolved symbol is persisted on the line
        val updated = manager.findInvestment(stock.id)!!.second
        assertEquals("QDT.PA", updated.symbol)
        // The savings account was left untouched
        assertNull(manager.findInvestment(livret.id)!!.second.symbol)
        assertTrue(manager.getValuations(livret.id).isEmpty())
    }

    @Test
    fun `updateQuotes should not overwrite a manually set rate`() {
        val manager = PortfolioManager()
        val inv = Investment(UUID.randomUUID(), "Air Liquide", 100000, Instant.parse("2025-06-01T00:00:00Z"), Instant.parse("2025-06-01T00:00:00Z"), Duration.INFINITE, BigDecimal("0.08"), "AI.PA")
        manager.addHolder(InvestmentHolder.Single(Fiscality(emptyList()), inv))

        val provider = FakeProvider(mapOf("AI.PA" to quote(last = 121.0, ref = 100.0)))
        val result = MarketDataService.updateQuotes(manager, provider, Instant.parse("2026-11-28T00:00:00Z"))

        assertEquals(0, BigDecimal("0.08").compareTo(result.updated.single().appliedRate))
        assertEquals(0, BigDecimal("0.08").compareTo(manager.findInvestment(inv.id)!!.second.interestRate))
    }

    @Test
    fun `updateQuotes should collect symbol resolution failures as errors instead of throwing`() {
        // Regression test: findSymbolByName used to be called outside the try/catch,
        // so a network error (e.g. HTTP 429) escaped and killed the whole update
        // with an uncaught exception on the JavaFX thread.
        val manager = PortfolioManager()
        val inv = Investment(UUID.randomUUID(), "QUADIENT", 29820, Instant.parse("2026-10-01T00:00:00Z"), Instant.parse("2026-10-01T00:00:00Z"), Duration.INFINITE, BigDecimal.ZERO, null)
        manager.addHolder(InvestmentHolder.Single(Fiscality(emptyList()), inv))

        val failingProvider = object : MarketDataProvider {
            override val name = "Failing"
            override fun resolveSymbol(query: String): String = query
            override fun findSymbolByName(label: String): String =
                throw MarketDataException("HTTP 429 for https://query1.finance.yahoo.com/v1/finance/search?q=$label")
            override fun quote(symbol: String, maxDays: Int): MarketQuote =
                throw MarketDataException("should not be called")
        }

        val result = MarketDataService.updateQuotes(manager, failingProvider, Instant.parse("2026-11-28T00:00:00Z"))

        assertEquals(0, result.updated.size)
        assertEquals(1, result.errors.size)
        assertTrue(result.errors.single().contains("HTTP 429"), result.errors.single())
        assertTrue(result.errors.single().contains("QUADIENT"))
    }
}
