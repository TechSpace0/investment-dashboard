package investment.dashboard.marketdata

import jakarta.json.Json
import jakarta.json.JsonArray
import jakarta.json.JsonObject
import jakarta.json.JsonValue
import java.io.StringReader
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import kotlin.time.Instant

/**
 * Quote provider based on Yahoo Finance's **unofficial but free** chart API.
 *
 * - No API key required, simple HTTP call with a browser User-Agent.
 * - Euronext Paris symbol: `AI.PA` (`.PA` suffix); default configurable via [defaultSuffix].
 * - An ISIN (e.g. `FR0000120073`) is resolved to a symbol via the `search` endpoint.
 *
 * The HTTP fetcher is injectable to allow tests without network.
 *
 * @property defaultSuffix Market suffix appended to bare tickers (default `.PA` = Euronext Paris)
 * @property fetcher Function URL -> response body (HTTP by default)
 */
class YahooFinanceProvider(
    private val defaultSuffix: String = ".PA",
    private val fetcher: (String) -> String = ::httpGet
) : MarketDataProvider {

    override val name: String = "Yahoo"

    override fun resolveSymbol(query: String): String {
        val q = query.trim().uppercase()
        if (q.isEmpty()) throw MarketDataException("Empty code")
        if (q.contains('.')) return q // full ticker (e.g. AI.PA)

        // ISIN, bare ticker or label (e.g. "QUADIENT") -> Yahoo search
        val results = search(q)

        // 1) exact symbol match (e.g. "AI" -> AI.PA)
        results.firstOrNull { it.getString("symbol", "").uppercase() == q }?.let {
            return it.getString("symbol")
        }
        // 2) best name match among equities, Euronext Paris (PAR) preferred
        val best = results
            .filter { it.getString("quoteType", "") == "EQUITY" }
            .map { it to matchScore(q, it) }
            .filter { it.second >= 50 }
            .maxByOrNull { it.second }
        if (best != null) return best.first.getString("symbol")

        // 3) fallback: default market suffix
        return "$q$defaultSuffix"
    }

    override fun findSymbolByName(label: String): String? {
        val q = label.trim().uppercase()
        if (q.isEmpty()) return null
        val results = search(q)
        // exact symbol (e.g. "AI" -> AI.PA)
        results.firstOrNull { it.getString("symbol", "").uppercase().removeSuffix(defaultSuffix) == q }?.let {
            return it.getString("symbol")
        }
        // Euronext Paris (PAR) equity whose name exactly matches the label
        return results
            .filter { it.getString("quoteType", "") == "EQUITY" }
            .firstOrNull { matchScore(q, it) >= 90 }
            ?.getString("symbol")
    }

    private fun search(q: String): List<JsonObject> {
        val body = fetcher("$SEARCH_URL?q=${q.replace(" ", "%20")}")
        val quotes = readJson(body).getJsonArray("quotes") ?: JsonArray.EMPTY_JSON_ARRAY
        return quotes.mapNotNull { it as? JsonObject }.filter { it.getString("symbol", "").isNotEmpty() }
    }

    /** Relevance score of a result for the query (PAR = +50, exact name = +40, partial = +20). */
    private fun matchScore(q: String, quote: JsonObject): Int {
        var score = 0
        if (quote.getString("exchange", "") == "PAR") score += 50
        val nq = normalizeName(q)
        val names = listOf(quote.getString("shortname", ""), quote.getString("longname", "")).map { normalizeName(it) }
        when {
            names.any { it == nq } -> score += 40
            names.any { it.isNotEmpty() && (it.contains(nq) || nq.contains(it)) } -> score += 20
        }
        return score
    }

    private fun normalizeName(s: String): String =
        java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
            .replace("\\p{M}".toRegex(), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "")


    override fun quote(symbol: String, maxDays: Int): MarketQuote {
        val range = when {
            maxDays >= 365 * 10 -> "max"
            maxDays >= 365 * 5 -> "5y"
            maxDays >= 365 * 2 -> "2y"
            maxDays >= 365 -> "1y"
            maxDays >= 180 -> "6mo"
            maxDays >= 30 -> "1mo"
            else -> "5d"
        }
        val body = fetcher("$CHART_URL/$symbol?range=$range&interval=1d")
        val chart = readJson(body).getJsonObject("chart")
            ?: throw MarketDataException("Invalid response for $symbol")
        val error = chart.get("error")
        if (error != null && error != JsonValue.NULL) {
            throw MarketDataException("Yahoo: ${chart.getJsonObject("error").getString("description", error.toString())}")
        }
        val result = chart.getJsonArray("result")?.firstOrNull() as? JsonObject
            ?: throw MarketDataException("No result for $symbol")

        val meta = result.getJsonObject("meta") ?: throw MarketDataException("No meta for $symbol")
        val currency = meta.getString("currency", "EUR")

        val timestamps = result.getJsonArray("timestamp") ?: JsonArray.EMPTY_JSON_ARRAY
        // indicators.adjclose = [ { "adjclose": [...] } ] (single-element array)
        val adjclose = (result.getJsonObject("indicators")?.getJsonArray("adjclose")?.firstOrNull() as? JsonObject)
            ?.getJsonArray("adjclose") ?: JsonArray.EMPTY_JSON_ARRAY

        val history = (0 until minOf(timestamps.size, adjclose.size)).mapNotNull { i ->
            val close = adjclose[i]
            if (close == null || close == JsonValue.NULL) null
            else PricePoint(
                Instant.fromEpochSeconds(timestamps.getJsonNumber(i).longValue()),
                (close as jakarta.json.JsonNumber).bigDecimalValue()
            )
        }.sortedBy { it.date }

        if (history.isEmpty()) throw MarketDataException("Empty history for $symbol")

        val lastPrice = meta.getJsonNumber("regularMarketPrice")?.bigDecimalValue()
            ?: history.last().close

        return MarketQuote(symbol, currency, lastPrice, history)
    }

    private fun readJson(body: String): JsonObject = Json.createReader(StringReader(body)).readObject()

    companion object {
        const val CHART_URL = "https://query1.finance.yahoo.com/v8/finance/chart"
        const val SEARCH_URL = "https://query1.finance.yahoo.com/v1/finance/search"

        /** Real HTTP call (browser User-Agent required by Yahoo). */
        fun httpGet(url: String): String {
            val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
            val request = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/126 Safari/537.36")
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() != 200) {
                throw MarketDataException("HTTP ${response.statusCode()} for $url")
            }
            return response.body()
        }
    }
}
