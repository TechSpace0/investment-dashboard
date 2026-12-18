package investment.dashboard.import

import investment.dashboard.model.Fiscality
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.repository.PortfolioManager
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.math.BigDecimal
import java.util.*
import kotlin.time.Instant

class StatementCsvParserTest {

    private val sampleCsv = """
        "Date operation";"Date valeur";"Libelle";"Debit";"Credit"
        "31/12/2025";"01/01/2026";"INTERETS 2025";"";"418,61"
        "29/12/2025";"01/01/2026";"VIR de COMPTE CHEQUES 1";"";"2 500,00"
        "26/12/2025";"16/12/2025";"VIR vers COMPTE CHEQUES 1";"2500,00";""
        "11/10/2025";"16/10/2025";"VIR CREATION VI";"";"10,00"
    """.trimIndent()

    @Test
    fun `parse should read quoted semicolon CSV with decimal comma`() {
        val statement = StatementCsvParser.parseText(sampleCsv, "test")

        assertEquals("test", statement.sourceName)
        assertEquals(4, statement.entries.size)

        val interest = statement.entries[0]
        assertEquals(Instant.parse("2025-12-31T00:00:00Z"), interest.date)
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), interest.valueDate)
        assertEquals("INTERETS 2025", interest.label)
        assertEquals(41861, interest.amount) // positive credit

        val deposit = statement.entries[1]
        assertEquals(250000, deposit.amount) // "2 500,00" with thousand space

        val withdrawal = statement.entries[2]
        assertEquals(-250000, withdrawal.amount) // negative debit
    }

    @Test
    fun `parse should throw on unrecognized header`() {
        assertThrows<StatementParseException> {
            StatementCsvParser.parseText("foo;bar\n1;2", "bad")
        }
    }

    @Test
    fun `parse should throw on empty content`() {
        assertThrows<StatementParseException> {
            StatementCsvParser.parseText("   \n ", "empty")
        }
    }

    @Test
    fun `splitCsvLine should handle escaped quotes`() {
        val cols = StatementCsvParser.splitCsvLine("\"a\"\"b\";\"c\"", ';')
        assertEquals(listOf("a\"b", "c"), cols)
    }

    @Test
    fun `parseAmountToCentimes should handle formats`() {
        assertEquals(41861, StatementCsvParser.parseAmountToCentimes("418,61"))
        assertEquals(123456, StatementCsvParser.parseAmountToCentimes("1 234,56"))
        assertEquals(-1000, StatementCsvParser.parseAmountToCentimes("-10,00"))
        assertEquals(0, StatementCsvParser.parseAmountToCentimes(""))
    }

    @Test
    fun `parseDate should handle french and ISO formats`() {
        assertEquals(Instant.parse("2026-11-28T00:00:00Z"), StatementCsvParser.parseDate("28/11/2026"))
        assertEquals(Instant.parse("2026-11-28T00:00:00Z"), StatementCsvParser.parseDate("2026-11-28"))
    }
}

class StatementImporterTest {

    private val sampleCsv = """
        "Date operation";"Date valeur";"Libelle";"Debit";"Credit"
        "31/12/2025";"01/01/2026";"INTERETS 2025";"";"4,21"
        "01/11/2026";"16/11/2026";"VIR de COMPTE CHEQUES 1";"";"1200,00"
        "24/11/2026";"16/11/2026";"VIR vers COMPTE CHEQUES 1";"1000,00";""
        "11/10/2025";"16/10/2025";"VIR CREATION VI";"";"10,00"
    """.trimIndent()

    @Test
    fun `summarize should separate invested from gains and build cumulative history`() {
        val summary = StatementImporter.summarize(StatementCsvParser.parseText(sampleCsv, "LDD"))

        // invested = 10.00 + 1200.00 - 1000.00 = 210.00 ; gains = 4.21
        assertEquals(21000, summary.totalInvested)
        assertEquals(421, summary.totalGains)
        assertEquals(21421, summary.currentValue)

        // History sorted by increasing value date
        assertEquals(4, summary.points.size)
        assertEquals(Instant.parse("2025-10-16T00:00:00Z"), summary.points[0].date)
        assertEquals(1000, summary.points[0].value)
        assertEquals(1000, summary.points[0].invested)
        assertEquals(0, summary.points[0].gains)

        val last = summary.points.last()
        assertEquals(Instant.parse("2026-11-16T00:00:00Z"), last.date)
        assertEquals(21421, last.value)
        assertEquals(21000, last.invested)
        assertEquals(421, last.gains)
    }

    @Test
    fun `summarize should apply value offset only on value`() {
        val summary = StatementImporter.summarize(StatementCsvParser.parseText(sampleCsv, "LDD"), valueOffset = 50000)
        assertEquals(21000, summary.totalInvested)
        assertEquals(71421, summary.currentValue)
        assertEquals(21000, summary.points.last().invested)
        assertEquals(71421, summary.points.last().value)
    }

    @Test
    fun `cleanSourceName should remove prefix and embedded date`() {
        assertEquals("Livret CMB", StatementImporter.cleanSourceName("RELEVE_LIVRET_CMB_2026_11_28_15_15_33"))
        assertEquals("Livret Dev. Durable et Solidaire", StatementImporter.cleanSourceName("RELEVE_LIVRET_DEV._DURABLE_ET_SOLIDAIRE_2026_11_28_15_15_30.csv"))
        assertEquals("Livret A", StatementImporter.cleanSourceName("Livret A"))
        assertEquals("PEA Fortuneo", StatementImporter.cleanSourceName("PEA_FORTUNEO_2026_01_01"))
    }

    @Test
    fun `isInterestLabel should detect accented labels`() {
        assertTrue(StatementImporter.isInterestLabel("INTÉRÊTS 2025"))
        assertTrue(StatementImporter.isInterestLabel("Interets annuels"))
        assertFalse(StatementImporter.isInterestLabel("VIR de COMPTE CHEQUES 1"))
    }

    @Test
    fun `applyImport should create holder, account investment and valuation history on the line`() {
        val manager = PortfolioManager()
        val summary = StatementImporter.summarize(StatementCsvParser.parseText(sampleCsv, "LDD"))

        val holder = StatementImporter.applyImport(manager, summary, null, "Livret LDD", null)

        assertEquals("Livret LDD", holder.name)
        assertEquals(1, manager.portfolio.size)

        // Investment line named after the account
        val accountLine = holder.investments.single { it.name == "Livret LDD" }
        assertEquals(21000, accountLine.amount)
        assertEquals(summary.firstDate, accountLine.date)

        // Valuation history carried by the investment line
        val valuations = manager.getValuations(accountLine.id)
        assertEquals(4, valuations.size)
        assertEquals(21421, valuations.last().value)
        assertEquals(421, valuations.last().gains)

        // Default fiscality: 30% flat tax
        assertEquals(BigDecimal("0.30"), holder.fiscality.taxes.single().rate)
    }

    @Test
    fun `applyImport should update existing holder and recal with known value`() {
        val manager = PortfolioManager()
        val existing = InvestmentHolder.Multiple(
            id = UUID.randomUUID(),
            name = "Livret CMB",
            opened = Instant.parse("2020-01-01T00:00:00Z"),
            fiscality = Fiscality(emptyList()),
            investments = emptyList()
        )
        manager.addHolder(existing)

        val summary = StatementImporter.summarize(StatementCsvParser.parseText(sampleCsv, "CMB"))
        // Known actual value higher than the reconstructed value (partial statement)
        val holder = StatementImporter.applyImport(manager, summary, existing.id, "", knownCurrentValue = 100000)

        assertEquals(1, manager.portfolio.size)
        assertEquals(existing.id, holder.id)

        val line = holder.investments.single()
        val valuations = manager.getValuations(line.id)
        // offset = 100000 - 21421 = 78579 applied to values, invested unchanged
        assertEquals(100000, valuations.last().value)
        assertEquals(21000, valuations.last().invested)
        assertEquals(4, valuations.size)
    }

    @Test
    fun `applyImport should update account line on reimport without duplicate`() {
        val manager = PortfolioManager()
        val summary = StatementImporter.summarize(StatementCsvParser.parseText(sampleCsv, "LDD"))
        val holder = StatementImporter.applyImport(manager, summary, null, "LDD", null)

        // Re-import: no duplicate investment
        StatementImporter.applyImport(manager, summary, holder.id, "", null)
        val updated = manager.findHolder(holder.id)!!
        assertEquals(1, updated.investments.size)
        assertEquals("LDD", updated.investments.single().name)
        assertEquals(4, manager.getValuations(updated.investments.single().id).size)
    }

}
