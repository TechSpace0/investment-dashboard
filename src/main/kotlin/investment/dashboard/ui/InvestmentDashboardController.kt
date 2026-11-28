package investment.dashboard.ui

import investment.dashboard.model.Fiscality
import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.model.InvestmentPortfolio
import investment.dashboard.repository.PortfolioManager
import investment.dashboard.repository.PortfolioPersistenceException
import investment.dashboard.repository.PortfolioRepository
import investment.dashboard.simulation.InvestmentSimulator
import javafx.application.Platform
import javafx.fxml.FXML
import javafx.fxml.Initializable
import javafx.scene.chart.LineChart
import javafx.scene.chart.NumberAxis
import javafx.scene.chart.XYChart
import javafx.scene.control.*
import javafx.scene.layout.AnchorPane
import javafx.stage.FileChooser
import javafx.stage.Stage
import java.io.File
import java.math.BigDecimal
import java.net.URL
import java.time.format.DateTimeFormatter
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Contrôleur principal de l'application Investment Dashboard.
 *
 * Gère l'affichage du portfolio, le graphique, les menus et les interactions utilisateur.
 */
class InvestmentDashboardController : Initializable {

    // --- Composants FXML ---
    @FXML lateinit var graph_container: AnchorPane
    lateinit var investment_graph: LineChart<Instant, Number>
    @FXML lateinit var investment_list: TreeView<TreeNode>
    @FXML lateinit var search_field: TextField
    @FXML lateinit var detail_label: Label
    @FXML lateinit var status_left: Label
    @FXML lateinit var status_right: Label

    // Menu items
    @FXML lateinit var menu_new: MenuItem
    @FXML lateinit var menu_open: MenuItem
    @FXML lateinit var menu_save: MenuItem
    @FXML lateinit var menu_save_as: MenuItem
    @FXML lateinit var menu_close: MenuItem
    @FXML lateinit var menu_quit: MenuItem
    @FXML lateinit var menu_add_holder: MenuItem
    @FXML lateinit var menu_add_investment: MenuItem
    @FXML lateinit var menu_edit: MenuItem
    @FXML lateinit var menu_delete: MenuItem
    @FXML lateinit var menu_simulate: MenuItem
    @FXML lateinit var menu_about: MenuItem

    // --- État interne ---
    private val portfolioManager = PortfolioManager()
    private val repository = PortfolioRepository()
    private var currentFile: File? = null
    private var instantAxis: InstantAxis? = null

    // --- Nœuds de l'arbre ---
    sealed interface TreeNode {
        override fun toString(): String
    }

    data class InvestmentHolderNode(val holder: InvestmentHolder) : TreeNode {
        override fun toString(): String {
            val amountEuro = holder.amount / 100.0
            return "${holder.name} (${String.format("%,.2f €", amountEuro)})"
        }
    }

    data class InvestmentNode(val investment: Investment, val holderId: UUID) : TreeNode {
        override fun toString(): String {
            val amountEuro = investment.amount / 100.0
            val ratePct = investment.interestRate.multiply(BigDecimal(100))
            return "${investment.name} - ${String.format("%,.2f €", amountEuro)} @ ${ratePct.toPlainString()}%"
        }
    }

    // --- Initialisation ---
    override fun initialize(location: URL, resources: ResourceBundle?) {
        setupGraph()
        setupTreeView()
        setupSearch()
        setupMenus()
        setupPortfolioListener()

        // Charger un portfolio par défaut
        loadDefaultPortfolio()
        updateStatus("Ready")
    }

    private fun setupGraph() {
        val now = Instant.parse("2026-10-01T00:00:00Z")
        val inTenYears = Instant.parse("2036-10-01T00:00:00Z")
        val xAxis = InstantAxis(now..inTenYears, DateTimeFormatter.ofPattern("MM/yyyy"))
        instantAxis = xAxis
        val yAxis = NumberAxis().apply {
            label = "Value (€)"
        }

        investment_graph = LineChart(xAxis, yAxis).apply {
            title = "Portfolio Evolution"
            createSymbols = false
            isLegendVisible = true
            animated = false
        }

        AnchorPane.setTopAnchor(investment_graph, 10.0)
        AnchorPane.setBottomAnchor(investment_graph, 10.0)
        AnchorPane.setLeftAnchor(investment_graph, 10.0)
        AnchorPane.setRightAnchor(investment_graph, 10.0)
        graph_container.children.add(investment_graph)
    }

    private fun setupTreeView() {
        investment_list.isShowRoot = false
        investment_list.selectionModel.selectedItemProperty().addListener { _, _, newValue ->
            if (newValue != null) {
                showDetails(newValue.value)
            }
        }
    }

    private fun setupSearch() {
        search_field.textProperty().addListener { _, _, newValue ->
            refreshTreeView(newValue)
        }
    }

    private fun setupMenus() {
        menu_new.setOnAction { handleNew() }
        menu_open.setOnAction { handleOpen() }
        menu_save.setOnAction { handleSave() }
        menu_save_as.setOnAction { handleSaveAs() }
        menu_close.setOnAction { handleClose() }
        menu_quit.setOnAction { Platform.exit() }
        menu_add_holder.setOnAction { handleAddHolder() }
        menu_add_investment.setOnAction { handleAddInvestment() }
        menu_edit.setOnAction { handleEdit() }
        menu_delete.setOnAction { handleDelete() }
        menu_simulate.setOnAction { handleSimulate() }
        menu_about.setOnAction { handleAbout() }
    }

    private fun setupPortfolioListener() {
        portfolioManager.addListener { portfolio ->
            Platform.runLater {
                refreshTreeView(search_field.text)
                refreshGraph(portfolio)
            }
        }
    }

    // --- Rafraîchissement UI ---
    private fun refreshTreeView(filter: String? = null) {
        val root = TreeItem<TreeNode>()
        investment_list.root = root

        val filterLower = filter?.lowercase()?.trim().orEmpty()

        for (holder in portfolioManager.portfolio) {
            // Filtrer les holders et investissements
            val holderMatches = filterLower.isEmpty() || holder.name.lowercase().contains(filterLower)
            val matchingInvestments = holder.investments.filter {
                filterLower.isEmpty() || it.name.lowercase().contains(filterLower)
            }

            if (!holderMatches && matchingInvestments.isEmpty()) continue

            val holderItem = TreeItem<TreeNode>(InvestmentHolderNode(holder))
            root.children.add(holderItem)

            val investmentsToShow = if (holderMatches) holder.investments else matchingInvestments
            for (investment in investmentsToShow) {
                holderItem.children.add(TreeItem(InvestmentNode(investment, holder.id)))
            }

            if (holderMatches) holderItem.isExpanded = true
        }
    }

    private fun refreshGraph(portfolio: InvestmentPortfolio) {
        investment_graph.data.clear()

        if (portfolio.isEmpty()) return

        val start = Instant.parse("2026-10-01T00:00:00Z")
        val end = Instant.parse("2036-10-01T00:00:00Z")

        val simulator = InvestmentSimulator(portfolio, start, end, 1)
        val result = simulator.simulatePortfolio()

        // Agréger tous les points par date pour le graphique global
        val allPoints = result.results.flatMap { it.points }
            .groupBy { it.date }
            .map { (date, points) ->
                date to points.sumOf { it.capital }.toDouble() / 100.0
            }
            .sortedBy { it.first }

        val series = XYChart.Series<Instant, Number>()
        series.name = "Portfolio Total"
        for ((date, value) in allPoints) {
            series.data.add(XYChart.Data(date, value))
        }
        investment_graph.data.add(series)

        // Ajouter une série par holder
        for (holderResult in result.results) {
            val holderSeries = XYChart.Series<Instant, Number>()
            holderSeries.name = holderResult.holderName
            for (point in holderResult.points) {
                holderSeries.data.add(XYChart.Data(point.date, point.capital.toDouble() / 100.0))
            }
            investment_graph.data.add(holderSeries)
        }

        // Mettre à jour la plage de l'axe
        instantAxis?.let {
            val firstDate = allPoints.firstOrNull()?.first ?: start
            val lastDate = allPoints.lastOrNull()?.first ?: end
            it.updateRange(firstDate..lastDate, 800.0)
        }
    }

    private fun showDetails(node: TreeNode) {
        detail_label.text = when (node) {
            is InvestmentHolderNode -> {
                val h = node.holder
                buildString {
                    append("Holder: ${h.name}\n")
                    append("Amount: ${InvestmentSimulator.formatEuro(h.amount.toLong())}\n")
                    append("Opened: ${h.opened}\n")
                    append("Fiscality: ${h.fiscality.taxes.joinToString { it.name + " (" + it.rate.multiply(BigDecimal(100)) + "%)" }}\n")
                    append("Investments: ${h.investments.size}")
                }
            }
            is InvestmentNode -> {
                val inv = node.investment
                buildString {
                    append("Investment: ${inv.name}\n")
                    append("Amount: ${InvestmentSimulator.formatEuro(inv.amount.toLong())}\n")
                    append("Date: $inv.date\n")
                    append("Start: ${inv.start}\n")
                    append("Duration: ${inv.duration}\n")
                    append("Interest Rate: ${inv.interestRate.multiply(BigDecimal(100))}%")
                }
            }
        }
    }

    private fun updateStatus(message: String) {
        status_left.text = message
    }

    // --- Actions des menus ---
    private fun handleNew() {
        portfolioManager.setPortfolio(emptyList())
        currentFile = null
        updateStatus("New portfolio created")
    }

    private fun handleOpen() {
        val fileChooser = FileChooser().apply {
            title = "Open Portfolio"
            extensionFilters.add(FileChooser.ExtensionFilter("JSON Files", "*.json"))
        }
        val file = fileChooser.showOpenDialog(getStage()) ?: return

        try {
            val portfolio = repository.load(file)
            portfolioManager.setPortfolio(portfolio)
            currentFile = file
            updateStatus("Opened: ${file.name}")
        } catch (e: PortfolioPersistenceException) {
            showError("Failed to open file", e.message ?: "Unknown error")
        }
    }

    private fun handleSave() {
        val file = currentFile ?: return handleSaveAs()
        try {
            repository.save(portfolioManager.portfolio.toList(), file)
            updateStatus("Saved: ${file.name}")
        } catch (e: Exception) {
            showError("Failed to save file", e.message ?: "Unknown error")
        }
    }

    private fun handleSaveAs() {
        val fileChooser = FileChooser().apply {
            title = "Save Portfolio As"
            extensionFilters.add(FileChooser.ExtensionFilter("JSON Files", "*.json"))
        }
        val file = fileChooser.showSaveDialog(getStage()) ?: return

        try {
            repository.save(portfolioManager.portfolio.toList(), file)
            currentFile = file
            updateStatus("Saved as: ${file.name}")
        } catch (e: Exception) {
            showError("Failed to save file", e.message ?: "Unknown error")
        }
    }

    private fun handleClose() {
        portfolioManager.setPortfolio(emptyList())
        currentFile = null
        updateStatus("Portfolio closed")
    }

    private fun handleAddHolder() {
        val dialog = InvestmentHolderDialog(getStage())
        dialog.showAndWait().ifPresent { holder ->
            portfolioManager.addHolder(holder)
            updateStatus("Added holder: ${holder.name}")
        }
    }

    private fun handleAddInvestment() {
        val selected = investment_list.selectionModel.selectedItem?.value
        val holderId = when (selected) {
            is InvestmentHolderNode -> selected.holder.id
            is InvestmentNode -> selected.holderId
            null -> {
                showError("No holder selected", "Please select a holder first or create one.")
                return
            }
        }

        val dialog = InvestmentDialog(getStage(), holderId)
        dialog.showAndWait().ifPresent { investment ->
            portfolioManager.addInvestmentToHolder(holderId, investment)
            updateStatus("Added investment: ${investment.name}")
        }
    }

    private fun handleEdit() {
        val selected = investment_list.selectionModel.selectedItem?.value ?: run {
            showError("Nothing selected", "Please select an item to edit.")
            return
        }

        when (selected) {
            is InvestmentHolderNode -> {
                val dialog = InvestmentHolderDialog(getStage(), selected.holder)
                dialog.showAndWait().ifPresent { updated ->
                    portfolioManager.updateHolder(updated)
                    updateStatus("Updated holder: ${updated.name}")
                }
            }
            is InvestmentNode -> {
                val dialog = InvestmentDialog(getStage(), selected.holderId, selected.investment)
                dialog.showAndWait().ifPresent { updated ->
                    portfolioManager.removeInvestmentFromHolder(selected.holderId, selected.investment.id)
                    portfolioManager.addInvestmentToHolder(selected.holderId, updated)
                    updateStatus("Updated investment: ${updated.name}")
                }
            }
        }
    }

    private fun handleDelete() {
        val selected = investment_list.selectionModel.selectedItem?.value ?: run {
            showError("Nothing selected", "Please select an item to delete.")
            return
        }

        val confirm = Alert(Alert.AlertType.CONFIRMATION).apply {
            title = "Confirm Delete"
            headerText = "Delete selected item?"
            contentText = "This action cannot be undone."
        }
        if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return

        when (selected) {
            is InvestmentHolderNode -> {
                portfolioManager.removeHolder(selected.holder)
                updateStatus("Deleted holder: ${selected.holder.name}")
            }
            is InvestmentNode -> {
                portfolioManager.removeInvestmentFromHolder(selected.holderId, selected.investment.id)
                updateStatus("Deleted investment: ${selected.investment.name}")
            }
        }
    }

    private fun handleSimulate() {
        val portfolio = portfolioManager.portfolio.toList()
        if (portfolio.isEmpty()) {
            showError("Empty portfolio", "Add some investments before running a simulation.")
            return
        }

        val start = Instant.parse("2026-10-01T00:00:00Z")
        val end = Instant.parse("2036-10-01T00:00:00Z")
        val simulator = InvestmentSimulator(portfolio, start, end, 1)
        val result = simulator.simulatePortfolio()

        val summary = buildString {
            appendLine("=== Simulation Results (2026-2036) ===")
            appendLine("Total Invested: ${InvestmentSimulator.formatEuro(simulator.totalInvested())}")
            appendLine("Final Capital: ${InvestmentSimulator.formatEuro(result.finalCapital)}")
            appendLine("Total Interest: ${InvestmentSimulator.formatEuro(result.totalInterest)}")
            appendLine("Total Tax: ${InvestmentSimulator.formatEuro(result.totalTax)}")
            appendLine()
            for (r in result.results) {
                val cagr = simulator.calculateCAGR(r)
                appendLine("--- ${r.holderName} ---")
                appendLine("  Final: ${InvestmentSimulator.formatEuro(r.finalCapital)}")
                appendLine("  Interest: ${InvestmentSimulator.formatEuro(r.totalInterest)}")
                appendLine("  Tax: ${InvestmentSimulator.formatEuro(r.totalTax)}")
                appendLine("  CAGR: ${InvestmentSimulator.formatPercent(cagr)}")
            }
        }

        val alert = Alert(Alert.AlertType.INFORMATION).apply {
            title = "Simulation Results"
            headerText = "Portfolio Simulation (10 years)"
            contentText = summary
        }
        alert.dialogPane.prefWidth = 500.0
        alert.showAndWait()

        updateStatus("Simulation completed")
    }

    private fun handleAbout() {
        val alert = Alert(Alert.AlertType.INFORMATION).apply {
            title = "About Investment Dashboard"
            headerText = "Investment Dashboard v1.0.0"
            contentText = "A JavaFX application for tracking and simulating investments.\n\nBuilt with Kotlin, JavaFX, and Jakarta JSON-B."
        }
        alert.showAndWait()
    }

    // --- Helpers ---
    private fun getStage(): Stage = investment_list.scene.window as Stage

    private fun showError(title: String, message: String) {
        val alert = Alert(Alert.AlertType.ERROR).apply {
            this.title = title
            headerText = title
            contentText = message
        }
        alert.showAndWait()
        updateStatus("Error: $title")
    }

    private fun loadDefaultPortfolio() {
        val defaultPortfolio = listOf(
            InvestmentHolder.Multiple(
                id = UUID.randomUUID(),
                name = "PEA",
                opened = Instant.parse("2026-10-06T00:00:00Z"),
                fiscality = Fiscality(
                    listOf(
                        Fiscality.Tax(
                            id = UUID.randomUUID(),
                            name = "Social tax",
                            rate = BigDecimal("18.6") / BigDecimal(100)
                        ),
                        Fiscality.Tax(
                            id = UUID.randomUUID(),
                            name = "Income tax",
                            rate = BigDecimal("12.8") / BigDecimal(100)
                        )
                    )
                ),
                investments = listOf(
                    Investment(
                        id = UUID.randomUUID(),
                        name = "World ETF",
                        amount = 25300,
                        date = Instant.parse("2026-10-06T00:00:00Z"),
                        start = Instant.parse("2026-10-06T00:00:00Z"),
                        duration = Duration.INFINITE,
                        interestRate = BigDecimal("0.08")
                    ),
                    Investment(
                        id = UUID.randomUUID(),
                        name = "Emerging Markets",
                        amount = 23112,
                        date = Instant.parse("2026-10-07T00:00:00Z"),
                        start = Instant.parse("2026-10-07T00:00:00Z"),
                        duration = Duration.INFINITE,
                        interestRate = BigDecimal("0.10")
                    )
                )
            ),
            InvestmentHolder.Single(
                fiscality = Fiscality(
                    listOf(
                        Fiscality.Tax(
                            id = UUID.randomUUID(),
                            name = "Flat tax",
                            rate = BigDecimal("30.0") / BigDecimal(100)
                        )
                    )
                ),
                investment = Investment(
                    id = UUID.randomUUID(),
                    name = "Livret A",
                    amount = 500000,
                    date = Instant.parse("2026-01-15T00:00:00Z"),
                    start = Instant.parse("2026-01-15T00:00:00Z"),
                    duration = Duration.INFINITE,
                    interestRate = BigDecimal("0.03")
                )
            )
        )
        portfolioManager.setPortfolio(defaultPortfolio)
    }
}
