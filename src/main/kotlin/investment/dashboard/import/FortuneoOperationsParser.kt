package investment.dashboard.import

import java.io.File
import java.math.BigDecimal
import kotlin.time.Instant

/**
 * A line of a Fortuneo operations history (PEA / PEA-PME / CTO).
 *
 * @property label Security label (e.g. "QUADIENT")
 * @property operation Operation type (e.g. "Achat Comptant", "TAXE TRANSAC FINAN")
 * @property place Listing market (e.g. "Euronext Paris")
 * @property date Operation date
 * @property quantity Number of shares
 * @property price Unit execution price
 * @property grossAmount Signed gross amount in centimes (negative = debit)
 * @property netAmount Signed net amount in centimes (gross + fees)
 * @property currency Currency (e.g. "EUR")
 */
data class OperationEntry(
    val label: String,
    val operation: String,
    val place: String,
    val date: Instant,
    val quantity: Double,
    val price: BigDecimal,
    val grossAmount: Int,
    val netAmount: Int,
    val currency: String
)

/**
 * Parsed Fortuneo operations history.
 */
data class ParsedOperations(
    val sourceName: String,
    val entries: List<OperationEntry>
)

/**
 * Parser for the Fortuneo "Historique des opérations" export (PEA, PEA-PME, CTO):
 *
 * `libellé;Opération;Place;Date;Qté;Prix d'exé;Montant brut;Courtage/Prélèvement;Montant net;Devise;`
 *
 * - `;` separator, unquoted fields, ISO-8859-1/Windows-1252 encoding, dates `DD/MM/YYYY`
 * - negative amounts (debits) with dot or comma decimal separator
 */
object FortuneoOperationsParser {

    /** Detects whether a file is a Fortuneo operations export (vs an account statement). */
    fun looksLikeOperationsFile(file: File): Boolean {
        val text = StatementCsvParser.readTextDetectingCharset(file)
        val header = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return false
        return looksLikeOperationsHeader(header)
    }

    internal fun looksLikeOperationsHeader(headerLine: String): Boolean {
        val header = StatementCsvParser.splitCsvLine(headerLine, StatementCsvParser.detectDelimiter(headerLine))
            .map { StatementCsvParser.normalizeHeader(it) }
        return header.any { it.contains("operation") } && header.any { it.contains("montant brut") }
    }

    fun parse(file: File): ParsedOperations {
        if (!file.exists()) throw StatementParseException("File not found: ${file.absolutePath}")
        val text = StatementCsvParser.readTextDetectingCharset(file)
        return parseText(text, file.nameWithoutExtension)
    }

    fun parseText(text: String, sourceName: String = "operations"): ParsedOperations {
        val lines = text.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) throw StatementParseException("The file is empty")

        val headerLine = lines.first()
        val delimiter = StatementCsvParser.detectDelimiter(headerLine)
        val header = StatementCsvParser.splitCsvLine(headerLine, delimiter).map { StatementCsvParser.normalizeHeader(it) }

        fun idx(vararg keys: String): Int = header.indexOfFirst { h -> keys.any { h.contains(it) } }

        val labelIdx = idx("libelle", "valeur")
        val operationIdx = idx("operation")
        val placeIdx = idx("place")
        val dateIdx = idx("date")
        val qtyIdx = idx("qte", "quantite")
        val priceIdx = idx("prix")
        val grossIdx = idx("montant brut")
        val netIdx = idx("montant net")
        val currencyIdx = idx("devise")

        if (labelIdx < 0 || operationIdx < 0 || dateIdx < 0 || grossIdx < 0) {
            throw StatementParseException("Unrecognized operations header: $headerLine")
        }

        val entries = mutableListOf<OperationEntry>()
        for (line in lines.drop(1)) {
            val cols = StatementCsvParser.splitCsvLine(line, delimiter)
            fun col(i: Int): String = if (i in cols.indices) cols[i].trim().trim('"') else ""
            try {
                entries.add(
                    OperationEntry(
                        label = col(labelIdx),
                        operation = col(operationIdx),
                        place = col(placeIdx),
                        date = StatementCsvParser.parseDate(col(dateIdx)),
                        quantity = col(qtyIdx).replace(',', '.').toDoubleOrNull() ?: 0.0,
                        price = col(priceIdx).replace(',', '.').toBigDecimalOrNull() ?: BigDecimal.ZERO,
                        grossAmount = StatementCsvParser.parseAmountToCentimes(col(grossIdx)),
                        netAmount = if (netIdx >= 0) StatementCsvParser.parseAmountToCentimes(col(netIdx)) else StatementCsvParser.parseAmountToCentimes(col(grossIdx)),
                        currency = col(currencyIdx).ifEmpty { "EUR" }
                    )
                )
            } catch (e: Exception) {
                throw StatementParseException("Unreadable line: \"$line\" (${e.message})", e)
            }
        }
        if (entries.isEmpty()) throw StatementParseException("No operation found in the file")
        return ParsedOperations(sourceName, entries)
    }

    /** True if the operation is a security purchase (e.g. "Achat Comptant"). */
    fun isPurchase(operation: String): Boolean =
        StatementCsvParser.normalizeHeader(operation).contains("achat")

    /** True if the operation is a fee / tax / levy (ignored for now). */
    fun isFee(operation: String): Boolean {
        val op = StatementCsvParser.normalizeHeader(operation)
        return listOf("taxe", "frais", "courtage", "prelevement", "commission").any { op.contains(it) }
    }
}
