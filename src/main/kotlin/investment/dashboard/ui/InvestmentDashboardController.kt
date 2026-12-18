package investment.dashboard.ui

import investment.dashboard.import.*
import investment.dashboard.marketdata.MarketDataProvider
import investment.dashboard.marketdata.MarketDataService
import investment.dashboard.marketdata.YahooFinanceProvider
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
import java.math.RoundingMode
import java.net.URL
import java.time.format.DateTimeFormatter
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Main controller of the Investment Dashboard application.
 *
 * Handles the portfolio display, the chart, the menus and user interactions.
 */
class InvestmentDashboardController : Initializable {

    // --- FXML components ---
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
    @FXML lateinit var menu_import_statement: MenuItem
    @FXML lateinit var menu_import_fortuneo: MenuItem
    @FXML lateinit var menu_update_prices: MenuItem
    @FXML lateinit var menu_add_valuation: MenuItem
    @FXML lateinit var menu_about: MenuItem

    // --- Internal state ---
    private val portfolioManager = PortfolioManager()
    private val repository = PortfolioRepository()
    private val marketDataProvider: MarketDataProvider = YahooFinanceProvider()
    private var currentFile: File? = null
    private var instantAxis: InstantAxis? = null

    override fun initialize(location: URL, resources: ResourceBundle?) {
        setupGraph()
        setupTreeView()
        setupSearch()
        setupMenus()
        setupPortfolioListener()

        // Load a default portfolio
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
        menu_import_statement.setOnAction { handleImportStatement() }
        menu_import_fortuneo.setOnAction { handleImportFortuneo() }
        menu_update_prices.setOnAction { handleUpdatePrices() }
        menu_add_valuation.setOnAction { handleAddValuation() }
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

    // --- UI refresh ---
    private fun refreshTreeView(filter: String? = null) {
        val root = TreeItem<TreeNode>()
        investment_list.root = root

        val filterLower = filter?.lowercase()?.trim().orEmpty()

        for (holder in portfolioManager.portfolio) {
            // Filter holders and investments
            val holderMatches = filterLower.isEmpty() || holder.name.lowercase().contains(filterLower)
            val matchingInvestments = holder.investments.filter {
                filterLower.isEmpty() || it.name.lowercase().contains(filterLower)
            }

            if (!holderMatches && matchingInvestments.isEmpty()) continue

            val valuedInvestments = holder.investments.mapNotNull { inv ->
                portfolioManager.latestValuation(inv.id)?.let { inv to it }
            }
            val holderValue = if (valuedInvestments.isEmpty()) null else Pair(
                valuedInvestments.sumOf { it.second.value },
                valuedInvestments.sumOf { it.first.amount }
            )
            val holderItem = TreeItem<TreeNode>(InvestmentHolderNode(holder, holderValue))
            root.children.add(holderItem)

            val investmentsToShow = if (holderMatches) holder.investments else matchingInvestments
            for (investment in investmentsToShow) {
                holderItem.children.add(TreeItem(InvestmentNode(investment, holder.id, portfolioManager.latestValuation(investment.id))))
            }

            if (holderMatches) holderItem.isExpanded = true
        }
    }

    private fun refreshGraph(portfolio: InvestmentPortfolio) {
        investment_graph.data.clear()

        if (portfolio.isEmpty()) return

        val defaultStart = Instant.parse("2026-10-01T00:00:00Z")
        val end = Instant.parse("2036-10-01T00:00:00Z")

        // History per investment: (holder, investment, sorted points)
        val histories = portfolio.flatMap { h ->
            h.investments.map { inv -> Triple(h, inv, portfolioManager.getValuations(inv.id)) }
        }
        val dataDates = histories.flatMap { (_, inv, pts) -> listOf(inv.date) + pts.map { it.date } }
        val start = dataDates.minOrNull()?.let { minOf(defaultStart, it) } ?: defaultStart

        // History aggregated by holder and by date. Several operations can share the same
        // value date: we keep the LAST point of the date (final cumulative balance),
        // never the sum (which would double-count).
        fun historyByDate(holder: InvestmentHolder): SortedMap<Instant, Int> {
            val perInvestment = histories
                .filter { it.first.id == holder.id }
                .map { (_, _, pts) -> pts.groupBy { it.date }.mapValues { (_, p) -> p.last().value } }
            return perInvestment
                .flatMap { it.entries }
                .groupBy({ it.key }, { it.value })
                .mapValues { it.value.sum() }
                .toSortedMap()
        }

        // Value of a series (sorted points) at a given date: last point <= date
        fun stepValueAt(points: List<Pair<Instant, Double>>, date: Instant): Double {
            var v = points.firstOrNull()?.second ?: 0.0
            for ((d, value) in points) {
                if (d <= date) v = value else break
            }
            return v
        }

        // --- Series per holder: actual history (shape of the invested capital) up to the
        // latest valuation, then simulated projection from that value ---
        val holderSeries = mutableListOf<Pair<InvestmentHolder, XYChart.Series<Instant, Number>>>()
        for (holder in portfolio) {
            val series = XYChart.Series<Instant, Number>()
            val invested = holder.amount.toLong()
            val hByDate = historyByDate(holder)
            if (hByDate.isEmpty()) {
                // No history: classic simulation from the start
                val sim = InvestmentSimulator(listOf(holder), start, end, 1)
                val res = sim.simulateHolder(holder)
                series.name = "${holder.name} (${InvestmentSimulator.formatEuro(invested)} | ${InvestmentSimulator.formatEuro(res.finalCapital)})"
                for (point in res.points) {
                    series.data.add(XYChart.Data(point.date, point.capital.toDouble() / 100.0))
                }
            } else {
                val lastDate = hByDate.keys.max()
                val lastValue = hByDate[lastDate]!!
                for ((d, v) in hByDate) {
                    series.data.add(XYChart.Data(d, v.toDouble() / 100.0))
                }
                // Projection from the latest observed value, at the holder's rate
                // (amount-weighted average rate if several lines)
                val totalAmount = holder.investments.sumOf { it.amount }.toLong()
                val rate = if (totalAmount > 0) {
                    holder.investments.sumOf { it.interestRate.toDouble() * it.amount } / totalAmount
                } else 0.0
                val projInv = Investment(
                    id = UUID.randomUUID(),
                    name = holder.name,
                    amount = lastValue,
                    date = lastDate,
                    start = lastDate,
                    duration = Duration.INFINITE,
                    interestRate = BigDecimal.valueOf(rate)
                )
                val projSim = InvestmentSimulator(
                    listOf(InvestmentHolder.Single(Fiscality(emptyList()), projInv)),
                    lastDate, end, 1
                )
                val projPoints = projSim.simulateInvestment(projInv, Fiscality(emptyList()))
                for (point in projPoints.drop(1)) {
                    series.data.add(XYChart.Data(point.date, point.capital.toDouble() / 100.0))
                }
                val finalValue = series.data.last().yValue.toDouble()
                series.name = "${holder.name} (${InvestmentSimulator.formatEuro(invested)} | ${InvestmentSimulator.formatEuro((finalValue * 100).toLong())})"
            }
            investment_graph.data.add(series)
            holderSeries.add(holder to series)
        }

        // --- Portfolio Total: sum of the holder series per date (step function) ---
        val allDates = holderSeries
            .flatMap { (_, s) -> s.data.map { it.xValue as Instant } }
            .distinct()
            .sorted()
        val totalSeries = XYChart.Series<Instant, Number>()
        totalSeries.name = "Portfolio Total"
        val seriesPoints = holderSeries.map { (_, s) -> s.data.map { it.xValue as Instant to it.yValue.toDouble() } }
        for (date in allDates) {
            val total = seriesPoints.sumOf { stepValueAt(it, date) }
            totalSeries.data.add(XYChart.Data(date, total))
        }
        investment_graph.data.add(0, totalSeries)

        // --- History per investment line, extended flat until the end ---
        for ((_, investment, history) in histories) {
            if (history.isEmpty()) continue
            val historySeries = XYChart.Series<Instant, Number>()
            val lastValue = history.last().value
            historySeries.name = "${investment.name} (${InvestmentSimulator.formatEuro(investment.amount.toLong())} | ${InvestmentSimulator.formatEuro(lastValue.toLong())})"
            for (point in history) {
                historySeries.data.add(XYChart.Data(point.date, point.value.toDouble() / 100.0))
            }
            if (history.last().date < end) {
                historySeries.data.add(XYChart.Data(end, lastValue.toDouble() / 100.0))
            }
            investment_graph.data.add(historySeries)
        }

        // --- Plage de l'axe : toutes les dates (historique + simulation) ---
        instantAxis?.let {
            val dates = allDates + dataDates
            val firstDate = dates.minOrNull() ?: start
            val lastDate = dates.maxOrNull() ?: end
            it.updateRange(firstDate..lastDate, investment_graph.width.takeIf { w -> w > 0 } ?: 800.0)
        }
    }

    private fun showDetails(node: TreeNode) {
        detail_label.text = when (node) {
            is InvestmentHolderNode -> {
                val h = node.holder
                buildString {
                    append("Holder: ${h.name}\n")
                    append("Amount: ${InvestmentSimulator.formatEuro(h.amount.toLong())}\n")
                    append("Opened: ${h.opened.toDisplayDate()}\n")
                    append("Fiscality: ${h.fiscality.taxes.joinToString { it.name + " (" + it.rate.multiply(BigDecimal(100)) + "%)" }}\n")
                    append("Investments: ${h.investments.size}")
                    val valued = h.investments.mapNotNull { inv ->
                        portfolioManager.latestValuation(inv.id)?.let { inv to it }
                    }
                    if (valued.isNotEmpty()) {
                        val totalValue = valued.sumOf { it.second.value }
                        val totalInvested = valued.sumOf { it.first.amount }
                        append("\n--- Valuation ---\n")
                        append("Total value: ${InvestmentSimulator.formatEuro(totalValue.toLong())}\n")
                        append("Invested (valued lines): ${InvestmentSimulator.formatEuro(totalInvested.toLong())}\n")
                        append("Gain/Loss: ${InvestmentSimulator.formatEuro((totalValue - totalInvested).toLong())}")
                    }
                }
            }
            is InvestmentNode -> {
                val inv = node.investment
                buildString {
                    append("Investment: ${inv.name}\n")
                    append("Invested: ${InvestmentSimulator.formatEuro(inv.amount.toLong())}\n")
                    append("Date: ${inv.date.toDisplayDate()}\n")
                    append("Start: ${inv.start.toDisplayDate()}\n")
                    append("Duration: ${inv.duration}\n")
                    append("Interest Rate: ${inv.interestRate.multiply(BigDecimal(100))}%")
                    val history = portfolioManager.getValuations(inv.id)
                    if (history.isNotEmpty()) {
                        val latest = history.last()
                        append("\n--- Valuation ---\n")
                        append("Latest value: ${InvestmentSimulator.formatEuro(latest.value.toLong())} (${latest.date.toDisplayDate()})\n")
                        append("Gain/Loss: ${InvestmentSimulator.formatEuro((latest.value - inv.amount).toLong())}\n")
                        append("History points: ${history.size}")
                    }
                }
            }
        }
    }

    private fun updateStatus(message: String) {
        status_left.text = message
    }

    // --- Actions des menus ---
    private fun handleNew() {
        portfolioManager.setAll(emptyList(), emptyMap())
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
            val data = repository.loadData(file)
            portfolioManager.setAll(
                data.holders,
                data.valuations.orEmpty().associate { it.investmentId to it.points }
            )
            currentFile = file
            updateStatus("Opened: ${file.name}")
        } catch (e: PortfolioPersistenceException) {
            showError("Failed to open file", e.message ?: "Unknown error")
        }
    }

    private fun handleSave() {
        val file = currentFile ?: return handleSaveAs()
        try {
            repository.save(
                portfolioManager.portfolio.toList(),
                portfolioManager.valuations.mapValues { it.value.toList() },
                file
            )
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
            repository.save(
                portfolioManager.portfolio.toList(),
                portfolioManager.valuations.mapValues { it.value.toList() },
                file
            )
            currentFile = file
            updateStatus("Saved as: ${file.name}")
        } catch (e: Exception) {
            showError("Failed to save file", e.message ?: "Unknown error")
        }
    }

    private fun handleClose() {
        portfolioManager.setAll(emptyList(), emptyMap())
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
                    // upsert by id: keeps the holder (even Single) and its attached valuations
                    portfolioManager.upsertInvestment(selected.holderId, updated)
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

    private fun handleImportStatement() {
        val fileChooser = FileChooser().apply {
            title = "Import Bank Statement (CSV)"
            extensionFilters.add(FileChooser.ExtensionFilter("CSV Files", "*.csv"))
        }
        val file = fileChooser.showOpenDialog(getStage()) ?: return

        try {
            val statement = StatementCsvParser.parse(file)
            val summary = StatementImporter.summarize(statement)

            val dialog = ImportStatementDialog(getStage(), summary, portfolioManager.portfolio.toList())
            val selection = dialog.showAndWait().orElse(null) ?: return

            val holder = StatementImporter.applyImport(
                portfolioManager,
                summary,
                selection.existingHolderId,
                selection.newHolderName,
                selection.knownCurrentValue
            )
            updateStatus(
                "Imported ${file.name}: invested=${InvestmentSimulator.formatEuro(summary.totalInvested.toLong())}, " +
                    "gains=${InvestmentSimulator.formatEuro(summary.totalGains.toLong())} -> holder '${holder.name}'"
            )
        } catch (e: StatementParseException) {
            showError("Failed to import statement", e.message ?: "Unknown error")
        } catch (e: Exception) {
            showError("Failed to import statement", e.message ?: "Unknown error")
        }
    }

    private fun handleImportFortuneo() {
        val fileChooser = FileChooser().apply {
            title = "Import Fortuneo Account (operations CSV)"
            extensionFilters.add(FileChooser.ExtensionFilter("CSV Files", "*.csv"))
        }
        val file = fileChooser.showOpenDialog(getStage()) ?: return

        try {
            if (!FortuneoOperationsParser.looksLikeOperationsFile(file)) {
                showError("Not a Fortuneo operations file", "Expected columns: libellé;Opération;…;Montant brut;… (Fortuneo format)")
                return
            }
            handleImportOperations(file)
        } catch (e: StatementParseException) {
            showError("Failed to import operations", e.message ?: "Unknown error")
        } catch (e: Exception) {
            showError("Failed to import operations", e.message ?: "Unknown error")
        }
    }

    private fun handleImportOperations(file: File) {
        val operations = FortuneoOperationsParser.parse(file)
        val lines = OperationsImporter.summarize(operations.entries) // purchases aggregated, fees ignored

        val dialog = ImportOperationsDialog(getStage(), operations.sourceName, lines, portfolioManager.portfolio.toList())
        val selection = dialog.showAndWait().orElse(null) ?: return

        val holder = OperationsImporter.applyImport(
            portfolioManager,
            lines,
            selection.existingHolderId,
            selection.newHolderName.ifBlank { StatementImporter.cleanSourceName(operations.sourceName) },
            provider = marketDataProvider // resolves stock codes from the labels
        )
        updateStatus(
            "Imported ${file.name}: ${lines.size} purchase line(s), " +
                "${InvestmentSimulator.formatEuro(lines.sumOf { it.totalAmount }.toLong())} -> holder '${holder.name}'"
        )
    }

    private fun handleUpdatePrices() {
        val result = MarketDataService.updateQuotes(portfolioManager, marketDataProvider)
        if (result.updated.isEmpty() && result.errors.isEmpty()) {
            updateStatus("No line with a stock code — fill in 'Stock code' via Edit Selected")
            return
        }
        val msg = buildString {
            append("Prices updated: ${result.updated.size} line(s)")
            for (u in result.updated) {
                append("\n  ${u.resolvedSymbol}: ${InvestmentSimulator.formatEuro(u.value.toLong())} (rate ${(u.appliedRate * BigDecimal(100)).setScale(2, RoundingMode.HALF_UP)}%)")
            }
        }
        updateStatus("Prices updated: ${result.updated.size} line(s)")
        if (result.errors.isNotEmpty()) {
            showError("Price update errors", result.errors.joinToString("\n"))
        } else {
            val alert = Alert(Alert.AlertType.INFORMATION).apply {
                title = "Prices updated"
                headerText = "${result.updated.size} line(s) valued via ${marketDataProvider.name}"
                contentText = msg
            }
            alert.showAndWait()
        }
    }

    private fun handleAddValuation() {
        val selected = investment_list.selectionModel.selectedItem?.value
        // Target: the selected investment line, or the single line of the selected holder
        val target: Investment = when (selected) {
            is InvestmentNode -> selected.investment
            is InvestmentHolderNode -> selected.holder.investments.singleOrNull() ?: run {
                showError("Multiple lines", "Select the investment line to value directly.")
                return
            }
            null -> {
                showError("No selection", "Select an investment or a holder to value.")
                return
            }
        }

        val dialog = ValuationDialog(getStage(), target)
        dialog.showAndWait().ifPresent { point ->
            portfolioManager.addValuationPoint(target.id, point)
            updateStatus("Valuation added for ${target.name}: ${InvestmentSimulator.formatEuro(point.value.toLong())}")
        }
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
        // Start with an empty portfolio: real data is imported
        // via File -> Import Bank Statement (CSV) or added manually.
        portfolioManager.setAll(emptyList(), emptyMap())
    }
}
