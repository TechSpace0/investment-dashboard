package investment.dashboard.repository

import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.InvestmentPortfolio
import investment.dashboard.model.ValuationPoint
import javafx.collections.FXCollections
import javafx.collections.ObservableList
import javafx.collections.ObservableMap
import java.util.*

/**
 * Centralized in-memory portfolio manager.
 *
 * Keeps the current portfolio state as an [ObservableList] so the UI
 * can react automatically to changes, as well as the valuation history
 * of each investment ([valuations]).
 */
class PortfolioManager {

    /** Observable list of the current portfolio */
    val portfolio: ObservableList<InvestmentHolder> = FXCollections.observableArrayList()

    /** Valuation history per investment (investment id -> chronological points) */
    val valuations: ObservableMap<UUID, MutableList<ValuationPoint>> = FXCollections.observableHashMap()

    private val listeners = mutableListOf<PortfolioChangeListener>()

    /**
     * Replaces the whole portfolio (valuations are kept).
     */
    fun setPortfolio(newPortfolio: InvestmentPortfolio) {
        portfolio.clear()
        portfolio.addAll(newPortfolio)
        notifyChanged()
    }

    /**
     * Replaces the whole portfolio and all valuations.
     */
    fun setAll(newPortfolio: InvestmentPortfolio, newValuations: Map<UUID, List<ValuationPoint>>) {
        portfolio.clear()
        portfolio.addAll(newPortfolio)
        valuations.clear()
        newValuations.forEach { (holderId, points) -> valuations[holderId] = points.toMutableList() }
        notifyChanged()
    }

    /**
     * Adds a holder to the portfolio.
     */
    fun addHolder(holder: InvestmentHolder) {
        portfolio.add(holder)
        notifyChanged()
    }

    /**
     * Removes a holder from the portfolio and the valuation history of its investments.
     */
    fun removeHolder(holder: InvestmentHolder) {
        portfolio.remove(holder)
        holder.investments.forEach { valuations.remove(it.id) }
        notifyChanged()
    }

    /**
     * Updates an existing holder (replacement by id).
     */
    fun updateHolder(updated: InvestmentHolder) {
        val index = portfolio.indexOfFirst { it.id == updated.id }
        if (index >= 0) {
            portfolio[index] = updated
            notifyChanged()
        }
    }

    /**
     * Adds an investment to an existing holder.
     */
    fun addInvestmentToHolder(holderId: UUID, investment: Investment) {
        val holder = portfolio.find { it.id == holderId } ?: return
        when (holder) {
            is InvestmentHolder.Multiple -> {
                val updated = holder.copy(investments = holder.investments + investment)
                updateHolder(updated)
            }
            is InvestmentHolder.Single -> {
                // Convert to Multiple when adding a second investment
                val updated = InvestmentHolder.Multiple(
                    id = holder.id,
                    name = holder.name,
                    opened = holder.opened,
                    fiscality = holder.fiscality,
                    investments = listOf(holder.investment, investment)
                )
                updateHolder(updated)
            }
        }
    }

    /**
     * Adds or replaces an investment in a holder (replacement by id).
     */
    fun upsertInvestment(holderId: UUID, investment: Investment) {
        val holder = portfolio.find { it.id == holderId } ?: return
        when (holder) {
            is InvestmentHolder.Multiple -> {
                val others = holder.investments.filter { it.id != investment.id }
                updateHolder(holder.copy(investments = others + investment))
            }
            is InvestmentHolder.Single -> {
                if (holder.investment.id == investment.id) {
                    updateHolder(
                        InvestmentHolder.Single(
                            fiscality = holder.fiscality,
                            investment = investment
                        )
                    )
                } else {
                    addInvestmentToHolder(holderId, investment)
                }
            }
        }
    }

    /**
     * Removes an investment from a holder.
     */
    fun removeInvestmentFromHolder(holderId: UUID, investmentId: UUID) {
        val holder = portfolio.find { it.id == holderId } ?: return
        valuations.remove(investmentId)
        when (holder) {
            is InvestmentHolder.Multiple -> {
                val remaining = holder.investments.filter { it.id != investmentId }
                when {
                    remaining.isEmpty() -> removeHolder(holder)
                    remaining.size == 1 -> {
                        // Convert to Single
                        val updated = InvestmentHolder.Single(
                            fiscality = holder.fiscality,
                            investment = remaining.first()
                        )
                        updateHolder(updated)
                    }
                    else -> {
                        val updated = holder.copy(investments = remaining)
                        updateHolder(updated)
                    }
                }
            }
            is InvestmentHolder.Single -> {
                if (holder.investment.id == investmentId) {
                    removeHolder(holder)
                }
            }
        }
    }

    /**
     * Finds a holder by its id.
     */
    fun findHolder(id: UUID): InvestmentHolder? = portfolio.find { it.id == id }

    /**
     * Finds an investment by its id across the whole portfolio.
     */
    fun findInvestment(id: UUID): Pair<InvestmentHolder, Investment>? {
        for (holder in portfolio) {
            val inv = holder.investments.find { it.id == id }
            if (inv != null) return holder to inv
        }
        return null
    }

    /**
     * Replaces the whole valuation history of an investment.
     */
    fun setValuations(investmentId: UUID, points: List<ValuationPoint>) {
        valuations[investmentId] = points.sortedBy { it.date }.toMutableList()
        notifyChanged()
    }

    /**
     * Adds a valuation point (replaces any point at the same date), sorted chronologically.
     */
    fun addValuationPoint(investmentId: UUID, point: ValuationPoint) {
        val list = valuations.getOrPut(investmentId) { mutableListOf() }
        list.removeAll { it.date == point.date }
        list.add(point)
        list.sortBy { it.date }
        notifyChanged()
    }

    /**
     * Returns the valuation history of an investment (empty list if none).
     */
    fun getValuations(investmentId: UUID): List<ValuationPoint> = valuations[investmentId]?.toList() ?: emptyList()

    /**
     * Latest known valuation of an investment, or null.
     */
    fun latestValuation(investmentId: UUID): ValuationPoint? = getValuations(investmentId).lastOrNull()

    /**
     * Adds a change listener.
     */
    fun addListener(listener: PortfolioChangeListener) {
        listeners.add(listener)
    }

    /**
     * Removes a listener.
     */
    fun removeListener(listener: PortfolioChangeListener) {
        listeners.remove(listener)
    }

    private fun notifyChanged() {
        listeners.forEach { it.onPortfolioChanged(portfolio.toList()) }
    }
}

/**
 * Interface for listening to portfolio changes.
 */
fun interface PortfolioChangeListener {
    fun onPortfolioChanged(portfolio: InvestmentPortfolio)
}
