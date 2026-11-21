package investment.dashboard.ui

import investment.dashboard.model.Fiscality
import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.InvestmentPortfolio
import javafx.collections.FXCollections
import javafx.fxml.Initializable
import javafx.scene.chart.LineChart
import javafx.scene.chart.XYChart
import javafx.scene.control.TreeItem
import javafx.scene.control.TreeView
import java.math.BigDecimal
import java.net.URL
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

class InvestmentDashboardController : Initializable {

    lateinit var investment_graph: LineChart<Instant, Double>
    lateinit var investment_list: TreeView<TreeNode>

    override fun initialize(location: URL, resources: ResourceBundle?) {
        val portfolio = getPortfolio()
        val root = TreeItem<TreeNode>().also { investment_list.root = it }
        val list = root.children

        investment_list.isShowRoot = false

        for (holder in portfolio) {
            val item = TreeItem<TreeNode>(InvestmentHolderNode(holder)).also(list::add)

            holder.investments.mapTo(item.children) { TreeItem(InvestmentNode(it)) }

            for (investment in holder.investments) {

                val line = FXCollections.observableArrayList(XYChart.Data(investment.start, investment.amount / 100.0))

                investment_graph.data.add(XYChart.Series("name", line))
            }
        }
    }

    sealed interface TreeNode

    data class InvestmentHolderNode(
        val investmentHolder: InvestmentHolder
    ) : TreeNode {
        override fun toString() = investmentHolder.name
    }

    data class InvestmentNode(
        val investment: Investment
    ) : TreeNode {
        override fun toString() = investment.name
    }

    private fun getPortfolio(): InvestmentPortfolio {
        return listOf(
            InvestmentHolder.Multiple(
                id = UUID.randomUUID(),
                name = "PEA",
                opened = Instant.parse("2026-10-06T00:00:00Z"),
                fiscality = Fiscality(listOf(
                    Fiscality.Tax(
                        id = UUID.randomUUID(),
                        name = "Social tax",
                        rate = BigDecimal("18.6") / BigDecimal("100")
                    )
                )),
                investments = listOf(
                    Investment(
                        id = UUID.randomUUID(),
                        name = "RNO",
                        amount = 25300,
                        date = Instant.parse("2026-10-06T00:00:00Z"),
                        start = Instant.parse("2026-10-06T00:00:00Z"),
                        duration = Duration.INFINITE,
                        interestRate = BigDecimal("0.1")
                    ),
                    Investment(
                        id = UUID.randomUUID(),
                        name = "RNO",
                        amount = 23112,
                        date = Instant.parse("2026-10-06T00:00:00Z"),
                        start = Instant.parse("2026-10-07T00:00:00Z"),
                        duration = Duration.INFINITE,
                        interestRate = BigDecimal("0.1")
                    )
                )
            )
        )
    }
}