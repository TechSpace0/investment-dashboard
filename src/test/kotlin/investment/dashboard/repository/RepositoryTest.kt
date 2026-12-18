package investment.dashboard.repository

import investment.dashboard.model.Fiscality
import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.ValuationPoint
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.math.BigDecimal
import java.nio.file.Path
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

class PortfolioRepositoryTest {

    @TempDir
    lateinit var tempDir: Path

    private fun createSamplePortfolio(): List<InvestmentHolder> {
        return listOf(
            InvestmentHolder.Multiple(
                id = UUID.randomUUID(),
                name = "PEA",
                opened = Instant.parse("2026-10-06T00:00:00Z"),
                fiscality = Fiscality(listOf(
                    Fiscality.Tax(UUID.randomUUID(), "Social tax", BigDecimal("0.186"))
                )),
                investments = listOf(
                    Investment(
                        id = UUID.randomUUID(),
                        name = "World ETF",
                        amount = 25300,
                        date = Instant.parse("2026-10-06T00:00:00Z"),
                        start = Instant.parse("2026-10-06T00:00:00Z"),
                        duration = Duration.INFINITE,
                        interestRate = BigDecimal("0.08")
                    )
                )
            )
        )
    }

    @Test
    fun `save and load should roundtrip correctly`() {
        val repository = PortfolioRepository()
        val original = createSamplePortfolio()
        val file = tempDir.resolve("portfolio.json").toFile()

        repository.save(original, file)
        assertTrue(file.exists())

        val loaded = repository.load(file)
        assertEquals(original.size, loaded.size)
        assertEquals(original[0].name, loaded[0].name)
        assertEquals(original[0].id, loaded[0].id)
        assertEquals(original[0].investments.size, loaded[0].investments.size)
        assertEquals(original[0].investments[0].name, loaded[0].investments[0].name)
        assertEquals(original[0].investments[0].amount, loaded[0].investments[0].amount)
    }

    @Test
    fun `load should throw exception for non-existent file`() {
        val repository = PortfolioRepository()
        val nonExistent = tempDir.resolve("nonexistent.json").toFile()

        assertThrows<PortfolioPersistenceException> {
            repository.load(nonExistent)
        }
    }

    @Test
    fun `load should throw exception for invalid JSON`() {
        val repository = PortfolioRepository()
        val invalidFile = tempDir.resolve("invalid.json").toFile()
        invalidFile.writeText("{ this is not valid json !!!")

        assertThrows<PortfolioPersistenceException> {
            repository.load(invalidFile)
        }
    }

    @Test
    fun `save and load with Path should work`() {
        val repository = PortfolioRepository()
        val original = createSamplePortfolio()
        val path = tempDir.resolve("portfolio_path.json")

        repository.save(original, path)
        assertTrue(path.toFile().exists())

        val loaded = repository.load(path)
        assertEquals(original.size, loaded.size)
    }
}

class PortfolioManagerTest {

    @Test
    fun `add and remove holder should work`() {
        val manager = PortfolioManager()
        val holder = InvestmentHolder.Multiple(
            id = UUID.randomUUID(),
            name = "Test",
            opened = Instant.parse("2026-01-01T00:00:00Z"),
            fiscality = Fiscality(emptyList()),
            investments = emptyList()
        )

        manager.addHolder(holder)
        assertEquals(1, manager.portfolio.size)

        manager.removeHolder(holder)
        assertEquals(0, manager.portfolio.size)
    }

    @Test
    fun `addInvestmentToHolder should convert Single to Multiple`() {
        val manager = PortfolioManager()
        val inv1 = Investment(
            id = UUID.randomUUID(),
            name = "Inv1",
            amount = 1000,
            date = Instant.parse("2026-01-01T00:00:00Z"),
            start = Instant.parse("2026-01-01T00:00:00Z"),
            duration = Duration.INFINITE,
            interestRate = BigDecimal("0.05")
        )
        val holder = InvestmentHolder.Single(Fiscality(emptyList()), inv1)
        manager.addHolder(holder)

        val inv2 = Investment(
            id = UUID.randomUUID(),
            name = "Inv2",
            amount = 2000,
            date = Instant.parse("2026-02-01T00:00:00Z"),
            start = Instant.parse("2026-02-01T00:00:00Z"),
            duration = Duration.INFINITE,
            interestRate = BigDecimal("0.08")
        )
        manager.addInvestmentToHolder(holder.id, inv2)

        val updated = manager.findHolder(holder.id)
        assertNotNull(updated)
        assertTrue(updated is InvestmentHolder.Multiple)
        assertEquals(2, updated!!.investments.size)
    }

    @Test
    fun `upsertInvestment should replace investment in Single holder without removing it`() {
        val manager = PortfolioManager()
        val inv = Investment(
            id = UUID.randomUUID(),
            name = "Livret A",
            amount = 1000,
            date = Instant.parse("2026-01-01T00:00:00Z"),
            start = Instant.parse("2026-01-01T00:00:00Z"),
            duration = Duration.INFINITE,
            interestRate = BigDecimal("0.03")
        )
        val holder = InvestmentHolder.Single(Fiscality(emptyList()), inv)
        manager.addHolder(holder)

        // Edit: same id, new amount (simulates handleEdit)
        manager.upsertInvestment(holder.id, inv.copy(amount = 2500, name = "Livret A"))

        val updated = manager.findHolder(holder.id)
        assertNotNull(updated)
        assertTrue(updated is InvestmentHolder.Single)
        assertEquals(2500, updated!!.investments.single().amount)
    }

    @Test
    fun `listener should be notified on changes`() {
        val manager = PortfolioManager()
        var notified = false
        manager.addListener { notified = true }

        val holder = InvestmentHolder.Multiple(
            id = UUID.randomUUID(),
            name = "Test",
            opened = Instant.parse("2026-01-01T00:00:00Z"),
            fiscality = Fiscality(emptyList()),
            investments = emptyList()
        )
        manager.addHolder(holder)

        assertTrue(notified)
    }

    // ===== Regression tests: silent-delete bug =====
    // Converting a Multiple holder down to a Single changes the holder id
    // (a Single delegates its id to the remaining investment), so an id-based
    // replacement used to miss and the deletion silently no-oped.

    private fun makeInvestment(name: String, amount: Int = 100_000) = Investment(
        id = UUID.randomUUID(),
        name = name,
        amount = amount,
        date = Instant.parse("2026-01-01T00:00:00Z"),
        start = Instant.parse("2026-01-01T00:00:00Z"),
        duration = Duration.INFINITE,
        interestRate = BigDecimal("0.07")
    )

    private fun makeMultipleHolder(vararg investments: Investment) = InvestmentHolder.Multiple(
        id = UUID.randomUUID(),
        name = "PEA",
        opened = Instant.parse("2026-01-01T00:00:00Z"),
        fiscality = Fiscality(emptyList()),
        investments = investments.toList()
    )

    @Test
    fun `removing an investment from a Multiple holder down to one line must succeed`() {
        val manager = PortfolioManager()
        val kept = makeInvestment("ETF World")
        val removed = makeInvestment("ETF EM")
        val holder = makeMultipleHolder(kept, removed)
        manager.addHolder(holder)

        val result = manager.removeInvestmentFromHolder(holder.id, removed.id)

        assertTrue(result, "delete should report success")
        assertEquals(1, manager.portfolio.size, "holder must still exist")
        val remaining = manager.portfolio.single()
        assertTrue(remaining is InvestmentHolder.Single, "holder should be converted to Single, was $remaining")
        assertEquals(listOf(kept.id), remaining.investments.map { it.id })
        assertTrue(manager.getValuations(removed.id).isEmpty())
    }

    @Test
    fun `removing the original line also works after a Single to Multiple to Single round trip`() {
        val manager = PortfolioManager()
        val first = makeInvestment("Livret A")
        val holder = InvestmentHolder.Single(Fiscality(emptyList()), first)
        manager.addHolder(holder)

        // Single to Multiple (the Multiple takes the first investment id as holder id)
        val second = makeInvestment("PEA ETF")
        assertTrue(manager.addInvestmentToHolder(holder.id, second))
        val multiple = manager.portfolio.single() as InvestmentHolder.Multiple
        assertEquals(2, multiple.investments.size)

        // Delete the ORIGINAL line: the remaining investment has a different id
        // than the Multiple holder id, which the old code silently failed on.
        assertTrue(manager.removeInvestmentFromHolder(multiple.id, first.id))
        val remaining = manager.portfolio.single()
        assertTrue(remaining is InvestmentHolder.Single)
        assertEquals(listOf(second.id), remaining.investments.map { it.id })
    }

    @Test
    fun `removing the only investment of a Single holder removes the holder`() {
        val manager = PortfolioManager()
        val inv = makeInvestment("Livret A")
        val holder = InvestmentHolder.Single(Fiscality(emptyList()), inv)
        manager.addHolder(holder)

        assertTrue(manager.removeInvestmentFromHolder(holder.id, inv.id))
        assertTrue(manager.portfolio.isEmpty())
    }

    @Test
    fun `removing an unknown investment or holder returns false and changes nothing`() {
        val manager = PortfolioManager()
        val inv = makeInvestment("ETF World")
        val holder = makeMultipleHolder(inv, makeInvestment("ETF EM"))
        manager.addHolder(holder)

        assertFalse(manager.removeInvestmentFromHolder(holder.id, UUID.randomUUID()))
        assertFalse(manager.removeInvestmentFromHolder(UUID.randomUUID(), inv.id))
        assertEquals(2, manager.portfolio.single().investments.size)
    }

    @Test
    fun `updateHolder returns false instead of silently no-oping on unknown id`() {
        val manager = PortfolioManager()
        val holder = makeMultipleHolder(makeInvestment("ETF World"))
        manager.addHolder(holder)

        assertFalse(manager.updateHolder(makeMultipleHolder(makeInvestment("Other"))))
        assertEquals(holder, manager.portfolio.single())
    }

    @Test
    fun `removeHolder returns false for an unknown holder`() {
        val manager = PortfolioManager()
        assertFalse(manager.removeHolder(makeMultipleHolder(makeInvestment("ETF World"))))
    }
}

class PortfolioValuationPersistenceTest {

    @TempDir
    lateinit var tempDir: Path

    private fun samplePortfolio(): List<InvestmentHolder> = listOf(
        InvestmentHolder.Multiple(
            id = UUID.randomUUID(),
            name = "Livret CMB",
            opened = Instant.parse("2020-01-01T00:00:00Z"),
            fiscality = Fiscality(listOf(Fiscality.Tax(UUID.randomUUID(), "Flat tax", BigDecimal("0.30")))),
            investments = listOf(
                Investment(
                    id = UUID.randomUUID(),
                    name = "Livret CMB",
                    amount = 21000,
                    date = Instant.parse("2025-10-16T00:00:00Z"),
                    start = Instant.parse("2025-10-16T00:00:00Z"),
                    duration = Duration.INFINITE,
                    interestRate = BigDecimal.ZERO
                )
            )
        )
    )

    @Test
    fun `save and load with valuations should roundtrip by investment id`() {
        val repository = PortfolioRepository()
        val portfolio = samplePortfolio()
        val investmentId = portfolio[0].investments[0].id
        val valuations = mapOf(
            investmentId to listOf(
                ValuationPoint(Instant.parse("2026-01-01T00:00:00Z"), 21421, 21000, "INTERETS 2025"),
                ValuationPoint(Instant.parse("2026-11-28T00:00:00Z"), 25000, 21000, "Valorisation manuelle")
            )
        )
        val file = tempDir.resolve("with_valuations.json").toFile()

        repository.save(portfolio, valuations, file)
        val data = repository.loadData(file)

        assertEquals(1, data.holders.size)
        assertEquals(1, data.valuations!!.size)
        assertEquals(investmentId, data.valuations[0].investmentId)
        assertEquals(2, data.valuations[0].points.size)
        assertEquals(21421, data.valuations[0].points[0].value)
        assertEquals(421, data.valuations[0].points[0].gains)
        assertEquals("Valorisation manuelle", data.valuations[0].points[1].note)
    }

    @Test
    fun `file without valuations key should load with null valuations`() {
        val repository = PortfolioRepository()
        val jsonWithoutValuations = """
            {
              "holders": [
                {
                  "@type": "multiple",
                  "id": "11111111-1111-1111-1111-111111111111",
                  "name": "PEA",
                  "opened": "2026-10-06T00:00:00Z",
                  "fiscality": { "taxes": [] },
                  "investments": []
                }
              ]
            }
        """.trimIndent()
        val file = tempDir.resolve("no_valuations_key.json").toFile()
        file.writeText(jsonWithoutValuations)

        val data = repository.loadData(file)
        assertEquals(1, data.holders.size)
        assertEquals("PEA", data.holders[0].name)
        assertNull(data.valuations)
    }

    @Test
    fun `save without valuations should not write the key`() {
        val repository = PortfolioRepository()
        val file = tempDir.resolve("no_valuations.json").toFile()

        repository.save(samplePortfolio(), file)
        val text = file.readText()
        assertFalse(text.contains("valuations"))

        // Et le fichier reste rechargeable
        val data = repository.loadData(file)
        assertNull(data.valuations)
    }
}
