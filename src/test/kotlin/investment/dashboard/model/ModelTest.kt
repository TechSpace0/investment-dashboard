package investment.dashboard.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

class InvestmentTest {

    @Test
    fun `investment should have correct properties`() {
        val id = UUID.randomUUID()
        val date = Instant.parse("2026-10-06T00:00:00Z")
        val investment = Investment(
            id = id,
            name = "Test ETF",
            amount = 10000,
            date = date,
            start = date,
            duration = Duration.INFINITE,
            interestRate = BigDecimal("0.08")
        )

        assertEquals(id, investment.id)
        assertEquals("Test ETF", investment.name)
        assertEquals(10000, investment.amount)
        assertEquals(date, investment.date)
        assertEquals(BigDecimal("0.08"), investment.interestRate)
    }
}

class InvestmentHolderTest {

    @Test
    fun `single holder should delegate to investment`() {
        val investment = Investment(
            id = UUID.randomUUID(),
            name = "Livret A",
            amount = 50000,
            date = Instant.parse("2026-01-01T00:00:00Z"),
            start = Instant.parse("2026-01-01T00:00:00Z"),
            duration = Duration.INFINITE,
            interestRate = BigDecimal("0.03")
        )
        val fiscality = Fiscality(emptyList())

        val holder = InvestmentHolder.Single(fiscality, investment)

        assertEquals(investment.id, holder.id)
        assertEquals("Livret A", holder.name)
        assertEquals(50000, holder.amount)
        assertEquals(1, holder.investments.size)
        assertEquals(investment, holder.investments[0])
    }

    @Test
    fun `multiple holder should sum investment amounts`() {
        val inv1 = Investment(
            id = UUID.randomUUID(),
            name = "ETF1",
            amount = 10000,
            date = Instant.parse("2026-01-01T00:00:00Z"),
            start = Instant.parse("2026-01-01T00:00:00Z"),
            duration = Duration.INFINITE,
            interestRate = BigDecimal("0.08")
        )
        val inv2 = Investment(
            id = UUID.randomUUID(),
            name = "ETF2",
            amount = 20000,
            date = Instant.parse("2026-02-01T00:00:00Z"),
            start = Instant.parse("2026-02-01T00:00:00Z"),
            duration = Duration.INFINITE,
            interestRate = BigDecimal("0.10")
        )

        val holder = InvestmentHolder.Multiple(
            id = UUID.randomUUID(),
            name = "PEA",
            opened = Instant.parse("2026-01-01T00:00:00Z"),
            fiscality = Fiscality(emptyList()),
            investments = listOf(inv1, inv2)
        )

        assertEquals(30000, holder.amount)
        assertEquals(2, holder.investments.size)
    }
}

class FiscalityTest {

    @Test
    fun `fiscality should contain taxes`() {
        val tax = Fiscality.Tax(
            id = UUID.randomUUID(),
            name = "Social tax",
            rate = BigDecimal("0.186")
        )
        val fiscality = Fiscality(listOf(tax))

        assertEquals(1, fiscality.taxes.size)
        assertEquals("Social tax", fiscality.taxes[0].name)
        assertEquals(BigDecimal("0.186"), fiscality.taxes[0].rate)
    }
}
