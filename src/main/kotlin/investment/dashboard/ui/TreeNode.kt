package investment.dashboard.ui

import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.ValuationPoint
import java.math.BigDecimal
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
        val amountEuro = holder.amount / 100.0
        val base = "${holder.name}  (${String.format("%,.2f €", amountEuro)})"
        val (value, invested) = holderValue ?: return base
        val gains = value - invested
        val sign = if (gains >= 0) "+" else ""
        return "$base   ${String.format("%,.2f €", value / 100.0)} ($sign${String.format("%,.2f €", gains / 100.0)})"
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
        val amountEuro = investment.amount / 100.0
        val ratePct = investment.interestRate.multiply(BigDecimal(100))
        val valuation = latestValuation
        if (valuation == null) {
            return "${investment.name}  —  ${String.format("%,.2f €", amountEuro)} @ ${ratePct.toPlainString()}%"
        }
        val gains = valuation.value - investment.amount
        val sign = if (gains >= 0) "+" else ""
        return "${investment.name}  —  ${String.format("%,.2f €", amountEuro)} → ${String.format("%,.2f €", valuation.value / 100.0)} ($sign${String.format("%,.2f €", gains / 100.0)}) @ ${ratePct.toPlainString()}%"
    }

    override fun gainLoss(): Long? {
        val valuation = latestValuation ?: return null
        return (valuation.value - investment.amount).toLong()
    }
}
