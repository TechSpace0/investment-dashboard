package investment.dashboard.repository

import investment.dashboard.model.Fiscality
import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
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
}
