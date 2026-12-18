package investment.dashboard.ui

import investment.dashboard.model.Investment
import investment.dashboard.model.ValuationPoint
import investment.dashboard.simulation.InvestmentSimulator
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

class EuroParsingTest {

    @Test
    fun `euroToCentimes should parse without floating point rounding error`() {
        // 22442.73 * 100 as Double gives 2244272.999... -> the old code truncated to 2244272
        assertEquals(2244273, euroToCentimes("22442,73"))
        assertEquals(2244273, euroToCentimes("22442.73"))
        assertEquals(100000, euroToCentimes("1000"))
        assertEquals(41861, euroToCentimes("418,61"))
        assertEquals(-1000, euroToCentimes("-10,00"))
    }

    @Test
    fun `euroToCentimes should return null on invalid input`() {
        assertNull(euroToCentimes("abc"))
        assertNull(euroToCentimes(""))
    }
}

class PercentToRateTest {

    private fun assertRate(expected: String, percent: String) {
        assertEquals(0, BigDecimal(expected).compareTo(percentToRate(BigDecimal(percent))), "$percent -> $expected")
    }

    @Test
    fun `percentToRate should not truncate to zero like the raw operator`() {
        // Kotlin's / operator gave 0 for "30" and 0.2 for "18.6"
        assertRate("0.30", "30")
        assertRate("0.186", "18.6")
        assertRate("0.08", "8")
        assertRate("0.0000123", "0.00123")
    }

    @Test
    fun `percentToRate should round to 5 significant digits`() {
        assertRate("0.12346", "12.345678")
    }

    @Test
    fun `divPrecise should handle non terminating division without exception`() {
        assertEquals(0, BigDecimal("0.33333").compareTo(BigDecimal(1).divPrecise(BigDecimal(3))))
    }
}

class TreeNodeDisplayTest {

    @Test
    fun `investment node should compute gains from current amount, not historical snapshot`() {
        val investment = Investment(
            id = UUID.randomUUID(),
            name = "Livret CMB",
            amount = 3000000, // edited amount: 30 000.00 EUR
            date = Instant.parse("2025-01-01T00:00:00Z"),
            start = Instant.parse("2025-01-01T00:00:00Z"),
            duration = Duration.INFINITE,
            interestRate = BigDecimal.ZERO
        )
        // Latest valuation point: value 23 353.42 EUR, invested snapshot 22 442.73 EUR
        val valuation = ValuationPoint(
            date = Instant.parse("2026-01-01T00:00:00Z"),
            value = 2335342,
            invested = 2244273,
            note = "INTERETS 2025"
        )
        val node = InvestmentNode(investment, UUID.randomUUID(), valuation)
        val text = node.toString()

        val gainsCentimes = 2335342 - 3000000 // current gain = value - current amount
        val sign = if (gainsCentimes >= 0) "+" else ""
        // New format: "name  —  invested → value (gain) @ rate"
        // Amounts are formatted with the deterministic French-style formatter
        // (the old assertions used the default-locale String.format, which only
        // passed by accident on machines whose locale matched).
        assertTrue(text.contains(InvestmentSimulator.formatEuro(2335342)), text)
        assertTrue(text.contains("($sign${InvestmentSimulator.formatEuro(gainsCentimes.toLong())}"), text)
        // and not the old snapshot (which gave +910.69 EUR)
        assertTrue(!text.contains(InvestmentSimulator.formatEuro(91069)), text)
    }
}
