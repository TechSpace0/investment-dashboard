package investment.dashboard.repository

import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.InvestmentPortfolio
import javafx.collections.FXCollections
import javafx.collections.ObservableList

/**
 * Gestionnaire centralisé du portfolio en mémoire.
 *
 * Maintient l'état courant du portfolio sous forme d'[ObservableList] pour
 * permettre à l'UI de réagir automatiquement aux changements.
 */
class PortfolioManager {

    /** Liste observable du portfolio courant */
    val portfolio: ObservableList<InvestmentHolder> = FXCollections.observableArrayList()

    private val listeners = mutableListOf<PortfolioChangeListener>()

    /**
     * Remplace tout le portfolio.
     */
    fun setPortfolio(newPortfolio: InvestmentPortfolio) {
        portfolio.clear()
        portfolio.addAll(newPortfolio)
        notifyChanged()
    }

    /**
     * Ajoute un holder au portfolio.
     */
    fun addHolder(holder: InvestmentHolder) {
        portfolio.add(holder)
        notifyChanged()
    }

    /**
     * Supprime un holder du portfolio.
     */
    fun removeHolder(holder: InvestmentHolder) {
        portfolio.remove(holder)
        notifyChanged()
    }

    /**
     * Met à jour un holder existant (remplace par id).
     */
    fun updateHolder(updated: InvestmentHolder) {
        val index = portfolio.indexOfFirst { it.id == updated.id }
        if (index >= 0) {
            portfolio[index] = updated
            notifyChanged()
        }
    }

    /**
     * Ajoute un investissement à un holder existant.
     */
    fun addInvestmentToHolder(holderId: java.util.UUID, investment: Investment) {
        val holder = portfolio.find { it.id == holderId } ?: return
        when (holder) {
            is InvestmentHolder.Multiple -> {
                val updated = holder.copy(investments = holder.investments + investment)
                updateHolder(updated)
            }
            is InvestmentHolder.Single -> {
                // Convertir en Multiple si on ajoute un second investissement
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
     * Supprime un investissement d'un holder.
     */
    fun removeInvestmentFromHolder(holderId: java.util.UUID, investmentId: java.util.UUID) {
        val holder = portfolio.find { it.id == holderId } ?: return
        when (holder) {
            is InvestmentHolder.Multiple -> {
                val remaining = holder.investments.filter { it.id != investmentId }
                when {
                    remaining.isEmpty() -> removeHolder(holder)
                    remaining.size == 1 -> {
                        // Convertir en Single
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
     * Trouve un holder par son id.
     */
    fun findHolder(id: java.util.UUID): InvestmentHolder? = portfolio.find { it.id == id }

    /**
     * Trouve un investissement par son id dans tout le portfolio.
     */
    fun findInvestment(id: java.util.UUID): Pair<InvestmentHolder, Investment>? {
        for (holder in portfolio) {
            val inv = holder.investments.find { it.id == id }
            if (inv != null) return holder to inv
        }
        return null
    }

    /**
     * Ajoute un listener de changement.
     */
    fun addListener(listener: PortfolioChangeListener) {
        listeners.add(listener)
    }

    /**
     * Supprime un listener.
     */
    fun removeListener(listener: PortfolioChangeListener) {
        listeners.remove(listener)
    }

    private fun notifyChanged() {
        listeners.forEach { it.onPortfolioChanged(portfolio.toList()) }
    }
}

/**
 * Interface pour écouter les changements du portfolio.
 */
fun interface PortfolioChangeListener {
    fun onPortfolioChanged(portfolio: InvestmentPortfolio)
}
