package investment.dashboard.repository

import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.InvestmentPortfolio
import jakarta.json.bind.JsonbBuilder
import jakarta.json.bind.JsonbConfig
import jakarta.json.bind.annotation.JsonbCreator
import jakarta.json.bind.annotation.JsonbProperty
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

/**
 * Wrapper pour la sérialisation JSON du portfolio.
 */
data class PortfolioData @JsonbCreator constructor(
    @JsonbProperty("holders") val holders: List<InvestmentHolder>
)

/**
 * Repository pour la persistance du portfolio en JSON.
 *
 * Utilise Jakarta JSON-B (Yasson) pour la sérialisation/désérialisation.
 */
class PortfolioRepository {

    private val jsonb = JsonbBuilder.create(
        JsonbConfig()
            .withFormatting(true)
            .withAdapters(InstantAdapter(), DurationAdapter())
    )

    /**
     * Sauvegarde le portfolio dans un fichier JSON.
     */
    fun save(portfolio: InvestmentPortfolio, file: File) {
        val data = PortfolioData(portfolio)
        val json = jsonb.toJson(data)
        file.writeText(json)
    }

    /**
     * Sauvegarde le portfolio dans un chemin donné.
     */
    fun save(portfolio: InvestmentPortfolio, path: Path) {
        val data = PortfolioData(portfolio)
        val json = jsonb.toJson(data)
        Files.writeString(path, json)
    }

    /**
     * Charge un portfolio depuis un fichier JSON.
     *
     * @throws PortfolioPersistenceException si le fichier est invalide ou illisible
     */
    fun load(file: File): InvestmentPortfolio {
        if (!file.exists()) {
            throw PortfolioPersistenceException("File not found: ${file.absolutePath}")
        }
        return try {
            val data = jsonb.fromJson(file.readText(), PortfolioData::class.java)
            data.holders
        } catch (e: Exception) {
            throw PortfolioPersistenceException("Failed to parse portfolio from ${file.absolutePath}: ${e.message}", e)
        }
    }

    /**
     * Charge un portfolio depuis un chemin donné.
     *
     * @throws PortfolioPersistenceException si le fichier est invalide ou illisible
     */
    fun load(path: Path): InvestmentPortfolio {
        if (!Files.exists(path)) {
            throw PortfolioPersistenceException("File not found: $path")
        }
        return try {
            val data = jsonb.fromJson(Files.readString(path), PortfolioData::class.java)
            data.holders
        } catch (e: Exception) {
            throw PortfolioPersistenceException("Failed to parse portfolio from $path: ${e.message}", e)
        }
    }
}

/**
 * Exception levée lors des opérations de persistance du portfolio.
 */
class PortfolioPersistenceException(message: String, cause: Throwable? = null) : Exception(message, cause)
