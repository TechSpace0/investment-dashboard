package investment.dashboard.repository

import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.InvestmentPortfolio
import investment.dashboard.model.InvestmentValuation
import investment.dashboard.model.ValuationPoint
import jakarta.json.bind.JsonbBuilder
import jakarta.json.bind.JsonbConfig
import jakarta.json.bind.annotation.JsonbCreator
import jakarta.json.bind.annotation.JsonbProperty
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.*

/**
 * Wrapper for the JSON serialization of the portfolio.
 *
 * The [valuations] field is optional: it is omitted from the JSON when null.
 * Valuations are indexed by investment.
 */
data class PortfolioData @JsonbCreator constructor(
    @JsonbProperty("holders") val holders: List<InvestmentHolder>,
    @JsonbProperty("valuations") val valuations: List<InvestmentValuation>? = null
) {

    companion object {
        /** Converts the investment id -> points map into a serializable structure. */
        fun from(portfolio: InvestmentPortfolio, valuations: Map<UUID, List<ValuationPoint>>): PortfolioData =
            PortfolioData(
                portfolio,
                valuations.map { (investmentId, points) -> InvestmentValuation(investmentId = investmentId, points = points) }
                    .ifEmpty { null }
            )
    }
}

/**
 * Repository for JSON persistence of the portfolio.
 *
 * Uses Jakarta JSON-B (Yasson) for serialization/deserialization.
 */
class PortfolioRepository {

    private val jsonb = JsonbBuilder.create(
        JsonbConfig()
            .withFormatting(true)
            .withAdapters(InstantAdapter(), DurationAdapter())
    )

    /**
     * Saves the portfolio (without valuations) to a JSON file.
     */
    fun save(portfolio: InvestmentPortfolio, file: File) {
        save(portfolio, emptyMap(), file)
    }

    /**
     * Saves the portfolio and its valuations (indexed by investment id) to a JSON file.
     */
    fun save(portfolio: InvestmentPortfolio, valuations: Map<UUID, List<ValuationPoint>>, file: File) {
        val data = PortfolioData.from(portfolio, valuations)
        val json = jsonb.toJson(data)
        file.writeText(json)
    }

    /**
     * Saves the portfolio to a given path.
     */
    fun save(portfolio: InvestmentPortfolio, path: Path) {
        save(portfolio, emptyMap(), path)
    }

    /**
     * Saves the portfolio and its valuations to a given path.
     */
    fun save(portfolio: InvestmentPortfolio, valuations: Map<UUID, List<ValuationPoint>>, path: Path) {
        val data = PortfolioData.from(portfolio, valuations)
        val json = jsonb.toJson(data)
        Files.writeString(path, json)
    }

    /**
     * Loads a portfolio from a JSON file.
     *
     * @throws PortfolioPersistenceException if the file is invalid or unreadable
     */
    fun load(file: File): InvestmentPortfolio = loadData(file).holders

    /**
     * Loads a portfolio and its valuations from a JSON file.
     *
     * @throws PortfolioPersistenceException if the file is invalid or unreadable
     */
    fun loadData(file: File): PortfolioData {
        if (!file.exists()) {
            throw PortfolioPersistenceException("File not found: ${file.absolutePath}")
        }
        return try {
            jsonb.fromJson(file.readText(), PortfolioData::class.java)
        } catch (e: Exception) {
            throw PortfolioPersistenceException("Failed to parse portfolio from ${file.absolutePath}: ${e.message}", e)
        }
    }

    /**
     * Loads a portfolio from a given path.
     *
     * @throws PortfolioPersistenceException if the file is invalid or unreadable
     */
    fun load(path: Path): InvestmentPortfolio = loadData(path).holders

    /**
     * Loads a portfolio and its valuations from a given path.
     *
     * @throws PortfolioPersistenceException if the file is invalid or unreadable
     */
    fun loadData(path: Path): PortfolioData {
        if (!Files.exists(path)) {
            throw PortfolioPersistenceException("File not found: $path")
        }
        return try {
            jsonb.fromJson(Files.readString(path), PortfolioData::class.java)
        } catch (e: Exception) {
            throw PortfolioPersistenceException("Failed to parse portfolio from $path: ${e.message}", e)
        }
    }
}

/**
 * Thrown when a portfolio persistence operation fails.
 */
class PortfolioPersistenceException(message: String, cause: Throwable? = null) : Exception(message, cause)
