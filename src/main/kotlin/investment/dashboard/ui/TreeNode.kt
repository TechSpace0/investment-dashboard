package investment.dashboard.ui

import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.ValuationPoint
import investment.dashboard.simulation.InvestmentSimulator
import java.util.*

/** Node displayed in the investment tree. */
sealed interface TreeNode {
    override fun toString(): String
    /** Display text for the tree cell. */
    fun displayText(): String
    /** Gain/loss in cents, or null if no valuation available. Used for coloring. */
    fun gainLoss(): Long?
}

/** Tree node for an [InvestmentHolder], with its latest aggregate value if any. */
data class InvestmentHolderNode(val holder: InvestmentHolder, val holderValue: Pair<Int, Int>? = null) : TreeNode {
    override fun toString(): String = displayText()

    override fun displayText(): String {
        val base = "${holder.name}  (${InvestmentSimulator.formatEuro(holder.amount.toLong())})"
        val (value, invested) = holderValue ?: return base
        val gains = value - invested
        val sign = if (gains >= 0) "+" else ""
        return "$base   ${InvestmentSimulator.formatEuro(value.toLong())} ($sign${InvestmentSimulator.formatEuro(gains.toLong())})"
    }

    override fun gainLoss(): Long? {
        val (value, invested) = holderValue ?: return null
        return (value - invested).toLong()
    }
}

/** Tree node for an [Investment] line, with its latest valuation point if any. */
data class InvestmentNode(val investment: Investment, val holderId: UUID, val latestValuation: ValuationPoint? = null) : TreeNode {
    override fun toString(): String = displayText()

    override fun displayText(): String {
        val rate = InvestmentSimulator.formatRate(investment.interestRate)
        val valuation = latestValuation
        if (valuation == null) {
            return "${investment.name}  —  ${InvestmentSimulator.formatEuro(investment.amount.toLong())} @ $rate"
        }
        val gains = valuation.value - investment.amount
        val sign = if (gains >= 0) "+" else ""
        return "${investment.name}  —  ${InvestmentSimulator.formatEuro(investment.amount.toLong())} → ${InvestmentSimulator.formatEuro(valuation.value.toLong())} ($sign${InvestmentSimulator.formatEuro(gains.toLong())}) @ $rate"
    }

    override fun gainLoss(): Long? {
        val valuation = latestValuation ?: return null
        return (valuation.value - investment.amount).toLong()
    }
}
