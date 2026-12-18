package investment.dashboard.import

import investment.dashboard.repository.PortfolioManager
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import kotlin.time.Instant

class FortuneoOperationsParserTest {

    // Simulated Fortuneo PEA export (with accents and fees)
    private val sample = """
        libellé;Opération;Place;Date;Qté;Prix d'exé;Montant brut;Courtage/Prélèvement;Montant net;Devise;
        QUADIENT;Achat Comptant;Euronext Paris;12/10/2026;3.0;15.28;-45.84;-0.16;-46.0;EUR;
        QUADIENT;Achat Comptant;Euronext Paris;01/10/2026;18.0;14.02;-252.36;0.0;-252.36;EUR;
        METROPOLE TV;TAXE TRANSAC FINAN;Euronext Paris;30/09/2026;23.0;0.0;-1.01;0.0;-1.01;EUR;
        METROPOLE TV;Achat Comptant;Euronext Paris;30/09/2026;23.0;11.0;-253.0;0.0;-253.0;EUR;
        TF1;TAXE TRANSAC FINAN;Euronext Paris;30/09/2026;40.0;0.0;-0.99;0.0;-0.99;EUR;
        TF1;Achat Comptant;Euronext Paris;30/09/2026;40.0;6.2;-248.0;-0.87;-248.87;EUR;
    """.trimIndent()

    @Test
    fun `looksLikeOperationsHeader should detect fortuneo format and reject releve format`() {
        assertTrue(FortuneoOperationsParser.looksLikeOperationsHeader(sample.lineSequence().first()))
        assertFalse(FortuneoOperationsParser.looksLikeOperationsHeader("\"Date operation\";\"Date valeur\";\"Libelle\";\"Debit\";\"Credit\""))
    }

    @Test
    fun `parse should read operations with quantities, prices and signed amounts`() {
        val ops = FortuneoOperationsParser.parseText(sample, "PEA_test")
        assertEquals(6, ops.entries.size)

        val achat = ops.entries[0]
        assertEquals("QUADIENT", achat.label)
        assertEquals("Achat Comptant", achat.operation)
        assertEquals("Euronext Paris", achat.place)
        assertEquals(Instant.parse("2026-10-12T00:00:00Z"), achat.date)
        assertEquals(3.0, achat.quantity)
        assertEquals(0, BigDecimal("15.28").compareTo(achat.price))
        assertEquals(-4584, achat.grossAmount) // -45.84 EUR
        assertEquals(-4600, achat.netAmount)
        assertEquals("EUR", achat.currency)
    }

    @Test
    fun `purchase and fee classification should work with accents`() {
        assertTrue(FortuneoOperationsParser.isPurchase("Achat Comptant"))
        assertFalse(FortuneoOperationsParser.isPurchase("TAXE TRANSAC FINAN"))
        assertTrue(FortuneoOperationsParser.isFee("TAXE TRANSAC FINAN"))
        assertTrue(FortuneoOperationsParser.isFee("Frais de courtage"))
        assertTrue(FortuneoOperationsParser.isFee("Prélèvement"))
        assertFalse(FortuneoOperationsParser.isFee("Achat Comptant"))
    }
}

class OperationsImporterTest {

    private val sample = """
        libellé;Opération;Place;Date;Qté;Prix d'exé;Montant brut;Courtage/Prélèvement;Montant net;Devise;
        QUADIENT;Achat Comptant;Euronext Paris;12/10/2026;3.0;15.28;-45.84;-0.16;-46.0;EUR;
        QUADIENT;Achat Comptant;Euronext Paris;01/10/2026;18.0;14.02;-252.36;0.0;-252.36;EUR;
        METROPOLE TV;TAXE TRANSAC FINAN;Euronext Paris;30/09/2026;23.0;0.0;-1.01;0.0;-1.01;EUR;
        METROPOLE TV;Achat Comptant;Euronext Paris;30/09/2026;23.0;11.0;-253.0;0.0;-253.0;EUR;
        TF1;Achat Comptant;Euronext Paris;30/09/2026;40.0;6.2;-248.0;-0.87;-248.87;EUR;
    """.trimIndent()

    @Test
    fun `summarize should aggregate purchases by label and ignore fees`() {
        val ops = FortuneoOperationsParser.parseText(sample, "PEA_test")
        val lines = OperationsImporter.summarize(ops.entries)

        // 3 lines (QUADIENT aggregated, METROPOLE TV, TF1); the 2 TAXE lines are ignored
        assertEquals(3, lines.size)

        val quad = lines.single { it.label == "QUADIENT" }
        assertEquals(4584 + 25236, quad.totalAmount) // 298.20 EUR in centimes
        assertEquals(21.0, quad.totalQuantity)
        assertEquals(Instant.parse("2026-10-01T00:00:00Z"), quad.firstDate)
        // weighted average price = 29820 / 21 / 100 = 14.20 EUR
        assertEquals(0, BigDecimal("14.20").compareTo(quad.averagePrice))
    }

    @Test
    fun `applyImport should create one investment line per stock in the holder`() {
        val manager = PortfolioManager()
        val lines = OperationsImporter.summarize(FortuneoOperationsParser.parseText(sample, "PEA").entries)

        val holder = OperationsImporter.applyImport(manager, lines, null, "PEA")

        assertEquals("PEA", holder.name)
        assertEquals(3, holder.investments.size)
        val quad = holder.investments.single { it.name == "QUADIENT" }
        assertEquals(29820, quad.amount)
        assertEquals(Instant.parse("2026-10-01T00:00:00Z"), quad.date)
        assertEquals(0, BigDecimal.ZERO.compareTo(quad.interestRate))
        assertNull(quad.symbol)
    }

    @Test
    fun `applyImport should resolve stock symbol from label via provider`() {
        val manager = PortfolioManager()
        val lines = OperationsImporter.summarize(FortuneoOperationsParser.parseText(sample, "PEA").entries)
        val provider = investment.dashboard.marketdata.FakeProvider(
            emptyMap(),
            names = mapOf("QUADIENT" to "QDT.PA", "TF1" to "TFI.PA", "METROPOLE TV" to "MMT.PA")
        )

        val holder = OperationsImporter.applyImport(manager, lines, null, "PEA", provider)

        assertEquals("QDT.PA", holder.investments.single { it.name == "QUADIENT" }.symbol)
        assertEquals("TFI.PA", holder.investments.single { it.name == "TF1" }.symbol)
        assertEquals("MMT.PA", holder.investments.single { it.name == "METROPOLE TV" }.symbol)
    }

    @Test
    fun `applyImport without provider should leave symbol null`() {
        val manager = PortfolioManager()
        val lines = OperationsImporter.summarize(FortuneoOperationsParser.parseText(sample, "PEA").entries)
        val holder = OperationsImporter.applyImport(manager, lines, null, "PEA")
        assertTrue(holder.investments.all { it.symbol == null })
    }

    @Test
    fun `applyImport should update existing lines by name and keep symbol and valuations`() {
        val manager = PortfolioManager()
        val lines = OperationsImporter.summarize(FortuneoOperationsParser.parseText(sample, "PEA").entries)
        val holder = OperationsImporter.applyImport(manager, lines, null, "PEA")

        // The user filled in a symbol on QUADIENT + a valuation
        val quadId = holder.investments.single { it.name == "QUADIENT" }.id
        manager.upsertInvestment(holder.id, holder.investments.single { it.name == "QUADIENT" }.copy(symbol = "QDT.PA"))
        manager.addValuationPoint(quadId, investment.dashboard.model.ValuationPoint(Instant.parse("2026-11-01T00:00:00Z"), 30000, 29820, "Yahoo: QDT.PA"))

        // Re-import: no duplicate, amount recomputed, symbol and valuation kept
        OperationsImporter.applyImport(manager, lines, holder.id, "")
        val updated = manager.findHolder(holder.id)!!
        assertEquals(3, updated.investments.size)
        val quad = updated.investments.single { it.name == "QUADIENT" }
        assertEquals(quadId, quad.id)
        assertEquals("QDT.PA", quad.symbol)
        assertEquals(1, manager.getValuations(quadId).size)
    }
}
