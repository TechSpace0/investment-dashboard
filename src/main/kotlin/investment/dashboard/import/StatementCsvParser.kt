package investment.dashboard.import

import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.text.Normalizer
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

/**
 * A line of a bank statement.
 *
 * @property date Operation date
 * @property valueDate Value date (may differ from the operation date)
 * @property label Operation label
 * @property amount Signed amount in centimes (positive = credit/in, negative = debit/out)
 */
data class StatementEntry(
    val date: Instant,
    val valueDate: Instant,
    val label: String,
    val amount: Int
)

/**
 * Parsed bank statement.
 *
 * @property sourceName Source name (e.g. imported file name)
 * @property entries Statement lines, in file order
 */
data class ParsedStatement(
    val sourceName: String,
    val entries: List<StatementEntry>
)

/**
 * Thrown when a CSV file cannot be interpreted as a bank statement.
 */
class StatementParseException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Bank statement parser in CSV format.
 *
 * Supports the usual French bank exports (Crédit Mutuel, Fortuneo, etc.):
 * - `;`, `,` or tab separator (detected on the header)
 * - quoted fields, escaped quotes `""`
 * - amounts with decimal comma and thousand spaces (`1 234,56`)
 * - dates in `DD/MM/YYYY` format (or ISO `YYYY-MM-DD`)
 * - separate `Debit`/`Credit` columns or a signed `Montant` column
 * - UTF-8 encoding, with Windows-1252 fallback
 */
object StatementCsvParser {

    /**
     * Parses a bank statement CSV file.
     *
     * @throws StatementParseException if the format is not recognized
     */
    fun parse(file: File): ParsedStatement {
        if (!file.exists()) throw StatementParseException("File not found: ${file.absolutePath}")
        val text = readTextDetectingCharset(file)
        return parseText(text, file.nameWithoutExtension)
    }

    /**
     * Parses bank statement CSV content.
     */
    fun parseText(text: String, sourceName: String = "statement"): ParsedStatement {
        val lines = text.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) throw StatementParseException("The file is empty")

        val headerLine = lines.first()
        val delimiter = detectDelimiter(headerLine)
        val header = splitCsvLine(headerLine, delimiter).map { normalizeHeader(it) }

        val dateIdx = header.indexOfFirst { it == "date" || it.contains("date operation") || it.contains("date doperation") }
        val valueDateIdx = header.indexOfFirst { it.contains("date valeur") || it.contains("date de valeur") }
        val labelIdx = header.indexOfFirst { it.contains("libelle") || it == "label" || it.contains("intitule") || it.contains("description") }
        val debitIdx = header.indexOfFirst { it.contains("debit") }
        val creditIdx = header.indexOfFirst { it.contains("credit") }
        val amountIdx = header.indexOfFirst { it == "montant" || it == "amount" || it == "valeur" }

        if (dateIdx < 0 || labelIdx < 0 || (amountIdx < 0 && (debitIdx < 0 || creditIdx < 0))) {
            throw StatementParseException(
                "Unrecognized header: ${headerLine.trim()}. " +
                    "Expected columns: Date, Libelle, Debit/Credit (or Montant)."
            )
        }

        val entries = mutableListOf<StatementEntry>()
        for (line in lines.drop(1)) {
            val cols = splitCsvLine(line, delimiter)
            fun col(idx: Int): String = if (idx in cols.indices) cols[idx].trim() else ""

            val dateRaw = col(dateIdx)
            if (dateRaw.isEmpty()) continue
            try {
                val date = parseDate(dateRaw)
                val valueDate = if (valueDateIdx >= 0 && col(valueDateIdx).isNotEmpty()) parseDate(col(valueDateIdx)) else date
                val label = col(labelIdx)
                val amount = if (amountIdx >= 0) {
                    parseAmountToCentimes(col(amountIdx))
                } else {
                    parseAmountToCentimes(col(creditIdx)) - parseAmountToCentimes(col(debitIdx))
                }
                entries.add(StatementEntry(date, valueDate, label, amount))
            } catch (e: Exception) {
                throw StatementParseException("Unreadable line: \"$line\" (${e.message})", e)
            }
        }

        if (entries.isEmpty()) throw StatementParseException("No operation found in the file")
        return ParsedStatement(sourceName, entries)
    }

    /** Detects the header separator (the most frequent one). */
    internal fun detectDelimiter(headerLine: String): Char =
        listOf(';', ',', '\t').maxByOrNull { headerLine.count { c -> c == it } }
            ?.takeIf { headerLine.count { c -> c == it } > 0 } ?: ';'

    /** Splits a CSV line, honoring quotes and escaped quotes. */
    internal fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    sb.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        result.add(sb.toString())
                        sb.clear()
                    }
                    else -> sb.append(c)
                }
            }
            i++
        }
        result.add(sb.toString())
        return result
    }

    /** Reads a file as strict UTF-8, falling back to Windows-1252 if the content is not valid UTF-8. */
    internal fun readTextDetectingCharset(file: File): String {
        val bytes = Files.readAllBytes(file.toPath())
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, charset("windows-1252"))
        }
    }

    /** Normalizes a column name: lowercase, no accents, no superfluous punctuation. */
    internal fun normalizeHeader(raw: String): String =
        Normalizer.normalize(raw.trim().trim('"'), Normalizer.Form.NFD)
            .replace("\\p{M}".toRegex(), "")
            .lowercase()
            .replace("[^a-z0-9 ]".toRegex(), " ")
            .trim()
            .replace("\\s+".toRegex(), " ")

    /** Parses an amount into centimes: `"1 234,56"` -> 123456, `"-10,00"` -> -1000. */
    internal fun parseAmountToCentimes(raw: String): Int {
        val cleaned = raw.trim()
            .replace(" ", "")
            .replace(" ", "")
            .replace(" ", "")
            .replace("€", "")
            .replace("\"", "")
            .trim()
        if (cleaned.isEmpty()) return 0
        val normalized = cleaned.replace(',', '.')
        return BigDecimal(normalized)
            .multiply(BigDecimal(100))
            .setScale(0, RoundingMode.HALF_UP)
            .toInt()
    }

    /** Parses a `DD/MM/YYYY` or ISO `YYYY-MM-DD` date into an [Instant] (midnight UTC). */
    internal fun parseDate(raw: String): Instant {
        val t = raw.trim().trim('"')
        val localDate = if (t.contains('/')) {
            val parts = t.split('/')
            LocalDate.of(parts[2].toInt(), parts[1].toInt(), parts[0].toInt())
        } else {
            LocalDate.parse(t)
        }
        return localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toKotlinInstant()
    }
}
