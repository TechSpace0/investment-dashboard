package investment.dashboard.ui

import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.ValuationPoint
import java.math.BigDecimal
import java.util.*

/** Node displayed in the investment tree. */
sealed interface TreeNode {
    override fun toString(): String
}

/** Tree node for an [InvestmentHolder], with its latest aggregate value if any. */
data class InvestmentHolderNode(val holder: InvestmentHolder, val holderValue: Pair<Int, Int>? = null) : TreeNode {
    override fun toString(): String {
        val amountEuro = holder.amount / 100.0
        val base = "${holder.name} (${String.format("%,.2f €", amountEuro)})"
        val (value, invested) = holderValue ?: return base
        val gains = value - invested
        val sign = if (gains >= 0) "+" else ""
        return "$base — value: ${String.format("%,.2f €", value / 100.0)} ($sign${String.format("%,.2f €", gains / 100.0)})"
    }
}

/** Tree node for an [Investment] line, with its latest valuation point if any. */
data class InvestmentNode(val investment: Investment, val holderId: UUID, val latestValuation: ValuationPoint? = null) : TreeNode {
    override fun toString(): String {
        val amountEuro = investment.amount / 100.0
        val ratePct = investment.interestRate.multiply(BigDecimal(100))
        val valuation = latestValuation
        if (valuation == null) {
            return "${investment.name} - ${String.format("%,.2f €", amountEuro)} @ ${ratePct.toPlainString()}%"
        }
        // Current gain: latest observed value - current amount of the line
        val gains = valuation.value - investment.amount
        val sign = if (gains >= 0) "+" else ""
        return "${investment.name} — invested ${String.format("%,.2f €", amountEuro)} | value ${String.format("%,.2f €", valuation.value / 100.0)} ($sign${String.format("%,.2f €", gains / 100.0)}) @ ${ratePct.toPlainString()}%"
    }
}
