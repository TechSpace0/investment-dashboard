package investment.dashboard.simulation

import investment.dashboard.model.Fiscality
import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

class SavingSimulatorTest {

    @Test
    fun `simulation should produce output with expected headers`() {
        val output = StringBuilder()
        val simulator = SavingSimulator(
            savingPerMonth = 1000.0,
            interestRate = 5.0,
            interestTax = 30.0,
            timeToInvest = 0,
            output = output
        )

        simulator.compute(10000.0, 2026, 2)

        val result = output.toString()
        assertTrue(result.contains("Saving simulation"))
        assertTrue(result.contains("Initial Capital: 10000.00"))
        assertTrue(result.contains("Interest Rate: 5.00"))
        assertTrue(result.contains("YEAR"))
        assertTrue(result.contains("Tax to pay:"))
    }

    @Test
    fun `simulation should calculate interest over time`() {
        val output = StringBuilder()
        val simulator = SavingSimulator(
            savingPerMonth = 0.0,
            interestRate = 12.0, // 1% per month
            interestTax = 0.0,
            timeToInvest = 0,
            output = output
        )

        simulator.compute(1200.0, 2026, 1)

        val result = output.toString()
        // With 12% annual = 1% monthly, 1200 initial should grow
        assertTrue(result.contains("Final Capital:"))
        val finalCapitalLine = result.lines().find { it.contains("Final Capital:") }
        assertNotNull(finalCapitalLine)
        val finalCapital = finalCapitalLine!!.substringAfter("Final Capital: ").toDouble()
        assertTrue(finalCapital > 1200.0, "Capital should have grown with interest")
    }

    @Test
    fun `simulation should respect PEA-PME ceiling`() {
        val output = StringBuilder()
        val simulator = SavingSimulator(
            savingPerMonth = 100000.0, // Very high monthly saving
            interestRate = 0.0,
            interestTax = 0.0,
            timeToInvest = 0,
            output = output
        )

        simulator.compute(0.0, 2026, 3)

        val result = output.toString()
        val investLine = result.lines().find { it.contains("Invest from Saving:") }
        assertNotNull(investLine)
        val invested = investLine!!.substringAfter("Invest from Saving: ").toDouble()
        assertTrue(invested <= SavingSimulator.PEA_PME_MAX_INVEST + 1,
            "Invested amount should not exceed PEA-PME ceiling")
    }
}

class InvestmentSimulatorTest {

    private fun createTestInvestment(
        amount: Int = 100000, // 1000€ in centimes
        rate: String = "0.10" // 10%
    ) = Investment(
        id = UUID.randomUUID(),
        name = "Test",
        amount = amount,
        date = Instant.parse("2026-01-01T00:00:00Z"),
        start = Instant.parse("2026-01-01T00:00:00Z"),
        duration = Duration.INFINITE,
        interestRate = BigDecimal(rate)
    )

    private val noTax = Fiscality(emptyList())

    @Test
    fun `simulateInvestment should generate points over time`() {
        val investment = createTestInvestment()
        val simulator = InvestmentSimulator(
            portfolio = listOf(InvestmentHolder.Single(noTax, investment)),
            start = Instant.parse("2026-01-01T00:00:00Z"),
            end = Instant.parse("2027-01-01T00:00:00Z"),
            stepMonths = 1
        )

        val points = simulator.simulateInvestment(investment, noTax)

        assertTrue(points.size >= 12, "Should have at least 12 monthly points")
        assertEquals(investment.amount.toLong(), points.first().capital)
        assertTrue(points.last().capital > points.first().capital, "Capital should grow")
        assertTrue(points.last().interest > 0, "Should have generated interest")
    }

    @Test
    fun `simulatePortfolio should aggregate all holders`() {
        val inv1 = createTestInvestment(50000, "0.08")
        val inv2 = createTestInvestment(30000, "0.12")

        val portfolio = listOf(
            InvestmentHolder.Multiple(
                id = UUID.randomUUID(),
                name = "PEA",
                opened = Instant.parse("2026-01-01T00:00:00Z"),
                fiscality = noTax,
                investments = listOf(inv1, inv2)
            )
        )

        val simulator = InvestmentSimulator(
            portfolio = portfolio,
            start = Instant.parse("2026-01-01T00:00:00Z"),
            end = Instant.parse("2027-01-01T00:00:00Z"),
            stepMonths = 1
        )

        val result = simulator.simulatePortfolio()

        assertEquals(1, result.results.size)
        assertEquals(80000L, simulator.totalInvested())
        assertTrue(result.finalCapital > 80000L, "Final capital should exceed invested amount")
    }

    @Test
    fun `tax should be applied on interest`() {
        val tax = Fiscality(listOf(
            Fiscality.Tax(UUID.randomUUID(), "Flat tax", BigDecimal("0.30"))
        ))
        val investment = createTestInvestment(100000, "0.12") // 12% annual

        val simulator = InvestmentSimulator(
            portfolio = listOf(InvestmentHolder.Single(tax, investment)),
            start = Instant.parse("2026-01-01T00:00:00Z"),
            end = Instant.parse("2027-01-01T00:00:00Z"),
            stepMonths = 1
        )

        val result = simulator.simulatePortfolio()

        assertTrue(result.totalTax > 0, "Tax should be positive")
        assertTrue(result.totalInterest > result.totalTax, "Interest should exceed tax")
    }

    @Test
    fun `CAGR should be positive for growing investment`() {
        val investment = createTestInvestment(100000, "0.10")
        val portfolio = listOf(InvestmentHolder.Single(noTax, investment))

        val simulator = InvestmentSimulator(
            portfolio = portfolio,
            start = Instant.parse("2026-01-01T00:00:00Z"),
            end = Instant.parse("2036-01-01T00:00:00Z"),
            stepMonths = 1
        )

        val result = simulator.simulateHolder(portfolio[0])
        val cagr = simulator.calculateCAGR(result)

        assertTrue(cagr > 0, "CAGR should be positive")
        assertTrue(cagr > 5.0, "CAGR should be close to 10% for 10% rate over 10 years, got $cagr")
    }

    @Test
    fun `formatEuro should format centimes correctly`() {
        assertEquals("1 234,56 €", InvestmentSimulator.formatEuro(123456))
        assertEquals("0,00 €", InvestmentSimulator.formatEuro(0))
        assertEquals("10,00 €", InvestmentSimulator.formatEuro(1000))
    }

    @Test
    fun `formatPercent should format percentage correctly`() {
        assertEquals("8,50 %", InvestmentSimulator.formatPercent(8.5))
        assertEquals("0,00 %", InvestmentSimulator.formatPercent(0.0))
    }
}

class ZeroRateProlongationTest {

    @Test
    fun `investment with zero rate should be prolonged flat until the end without interest`() {
        // Case of the "invested capital" line created by a statement import (rate 0)
        val inv = Investment(
            id = UUID.randomUUID(),
            name = "Livret CMB",
            amount = 2244273,
            date = Instant.parse("2026-10-01T00:00:00Z"),
            start = Instant.parse("2026-10-01T00:00:00Z"),
            duration = Duration.INFINITE,
            interestRate = BigDecimal.ZERO
        )
        val start = Instant.parse("2026-10-01T00:00:00Z")
        val end = Instant.parse("2036-10-01T00:00:00Z")
        val simulator = InvestmentSimulator(listOf(InvestmentHolder.Single(Fiscality(emptyList()), inv)), start, end, 1)
        val points = simulator.simulateInvestment(inv, Fiscality(emptyList()))

        // Extended flat until the end
        assertEquals(end, points.last().date)
        assertTrue(points.size > 100) // ~120 months
        // Without applying a rate: constant capital, no interest, no tax
        assertTrue(points.all { it.capital == 2244273L }, "constant capital expected")
        assertTrue(points.all { it.interest == 0L })
        assertTrue(points.all { it.tax == 0L })
    }
}
