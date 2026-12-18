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
import javafx.concurrent.Task
import javafx.fxml.FXML
import javafx.fxml.Initializable
import javafx.scene.chart.LineChart
import javafx.scene.chart.NumberAxis
import javafx.scene.chart.XYChart
import javafx.scene.control.*
import javafx.scene.layout.AnchorPane
import javafx.scene.layout.HBox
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
 * Main controller of the Investment Dashboard application.
 *
 * Handles the portfolio display, the chart, contextual menus, toolbar and user interactions.
 */
class InvestmentDashboardController : Initializable {

    // --- FXML components ---
    @FXML lateinit var graph_container: AnchorPane
    lateinit var investment_graph: LineChart<Instant, Number>
    @FXML lateinit var investment_list: TreeView<TreeNode>
    @FXML lateinit var tree_placeholder: Label
    @FXML lateinit var search_field: TextField
    @FXML lateinit var detail_label: Label
    @FXML lateinit var detail_title: Label
    @FXML lateinit var holder_count_label: Label
    @FXML lateinit var status_left: Label
    @FXML lateinit var status_right: Label

    // Toolbar buttons
    @FXML lateinit var btn_quick_start: Button
    @FXML lateinit var btn_add_holder: Button
    @FXML lateinit var btn_add_investment: Button
    @FXML lateinit var btn_simulate: Button
    @FXML lateinit var btn_update_prices: Button
    @FXML lateinit var btn_theme_toggle: Button

    // Title bar buttons
    @FXML lateinit var custom_title_bar: HBox
    @FXML lateinit var btn_minimize: Button
    @FXML lateinit var btn_maximize: Button
    @FXML lateinit var btn_close: Button

    // Menu items (minimal set)
    @FXML lateinit var menu_new: MenuItem
    @FXML lateinit var menu_open: MenuItem
    @FXML lateinit var menu_save: MenuItem
    @FXML lateinit var menu_save_as: MenuItem
    @FXML lateinit var menu_close: MenuItem
    @FXML lateinit var menu_quit: MenuItem
    @FXML lateinit var menu_about: MenuItem

    // --- Internal state ---
    private val portfolioManager = PortfolioManager()
    private val repository = PortfolioRepository()
    private val marketDataProvider: MarketDataProvider = YahooFinanceProvider()
    private var currentFile: File? = null
    private var instantAxis: InstantAxis? = null
    private var pricesUpdateRunning = false

    override fun initialize(location: URL, resources: ResourceBundle?) {
        setupGraph()
        setupTreeView()
        setupContextMenu()
        setupSearch()
        setupMenus()
        setupToolbar()
        setupTitleBar()
        setupPortfolioListener()

        // Apply theme via ThemeManager and listen for changes
        updateThemeButtonText(ThemeManager.isDark)
        ThemeManager.addListener { isDark ->
            Platform.runLater {
                updateThemeButtonText(isDark)
                investment_list.scene?.let { ThemeManager.applyTo(it) }
            }
        }

        // Load a default portfolio
        loadDefaultPortfolio()
        updateStatus("Ready")
    }

    // ==================== SETUP ====================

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
        investment_list.cellFactory = createTreeCellFactory()
        investment_list.selectionModel.selectedItemProperty().addListener { _, _, newValue ->
            if (newValue != null) {
                showDetails(newValue.value)
            } else {
                clearDetails()
            }
        }
    }

    /**
     * Custom tree cell factory that colors gain/loss values.
     */
    private fun createTreeCellFactory(): javafx.util.Callback<TreeView<TreeNode>, TreeCell<TreeNode>> {
        return javafx.util.Callback {
            object : TreeCell<TreeNode>() {
                override fun updateItem(item: TreeNode?, empty: Boolean) {
                    super.updateItem(item, empty)
                    if (empty || item == null) {
                        text = null
                        graphic = null
                        styleClass.removeAll("gain", "loss")
                    } else {
                        when (item) {
                            is InvestmentHolderNode -> {
                                text = item.displayText()
                                updateGainLossStyle(item.gainLoss())
                            }
                            is InvestmentNode -> {
                                text = item.displayText()
                                updateGainLossStyle(item.gainLoss())
                            }
                        }
                    }
                }

                private fun updateGainLossStyle(gainLoss: Long?) {
                    styleClass.removeAll("gain", "loss")
                    if (gainLoss != null) {
                        if (gainLoss >= 0) styleClass.add("gain") else styleClass.add("loss")
                    }
                }
            }
        }
    }

    /**
     * Contextual menu on tree nodes — right-click shows context-appropriate actions.
     */
    private fun setupContextMenu() {
        investment_list.setOnMouseClicked { event ->
            if (event.button == javafx.scene.input.MouseButton.SECONDARY) {
                val selected = investment_list.selectionModel.selectedItem?.value
                val contextMenu = buildContextMenu(selected)
                contextMenu.show(investment_list, event.screenX, event.screenY)
            }
        }
    }

    private fun buildContextMenu(node: TreeNode?): ContextMenu {
        val menu = ContextMenu()

        when (node) {
            is InvestmentHolderNode -> {
                menu.items.addAll(
                    createMenuItem("Edit Holder...") { handleEditHolder(node) },
                    createMenuItem("Add Investment...") { handleAddInvestmentToHolder(node.holder.id) },
                    createMenuItem("Add Valuation...") { handleAddValuationForHolder(node) },
                    SeparatorMenuItem(),
                    createMenuItem("Import Statement...") { handleImportStatement() },
                    createMenuItem("Import Operations...") { handleImportFortuneo() },
                    createMenuItem("Update Prices") { handleUpdatePrices() },
                    SeparatorMenuItem(),
                    createMenuItem("Delete Holder", danger = true) { handleDeleteHolder(node) }
                )
            }
            is InvestmentNode -> {
                menu.items.addAll(
                    createMenuItem("Edit Investment...") { handleEditInvestment(node) },
                    createMenuItem("Add Valuation...") { handleAddValuationForInvestment(node) },
                    createMenuItem("Update Prices") { handleUpdatePrices() },
                    SeparatorMenuItem(),
                    createMenuItem("Delete Investment", danger = true) { handleDeleteInvestment(node) }
                )
            }
            null -> {
                // Right-click on empty area
                menu.items.addAll(
                    createMenuItem("Add Holder...") { handleAddHolder() },
                    SeparatorMenuItem(),
                    createMenuItem("Import Statement...") { handleImportStatement() },
                    createMenuItem("Import Operations...") { handleImportFortuneo() }
                )
            }
        }

        return menu
    }

    private fun createMenuItem(label: String, danger: Boolean = false, action: () -> Unit): MenuItem {
        return MenuItem(label).apply {
            if (danger) styleClass.add("danger")
            setOnAction { action() }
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
        menu_about.setOnAction { handleAbout() }
    }

    private fun setupToolbar() {
        btn_quick_start.setOnAction { handleQuickStart() }
        btn_add_holder.setOnAction { handleAddHolder() }
        btn_add_investment.setOnAction { handleAddInvestment() }
        btn_simulate.setOnAction { handleSimulate() }
        btn_update_prices.setOnAction { handleUpdatePrices() }
        btn_theme_toggle.setOnAction { ThemeManager.toggle() }
    }

    private fun setupPortfolioListener() {
        portfolioManager.addListener { portfolio ->
            Platform.runLater {
                refreshTreeView(search_field.text)
                refreshGraph(portfolio)
                updateHolderCount()
            }
        }
    }

    // ==================== THEME ====================

    private fun updateThemeButtonText(isDark: Boolean) {
        btn_theme_toggle.text = if (isDark) "Dark" else "Light"
    }

    // ==================== TITLE BAR ====================

    private fun setupTitleBar() {
        // Defer until the scene is available
        Platform.runLater {
            val stage = getStage()

            btn_minimize.setOnAction { stage.isIconified = true }

            btn_maximize.setOnAction {
                stage.isMaximized = !stage.isMaximized
                btn_maximize.text = if (stage.isMaximized) "||" else "[]"
            }

            btn_close.setOnAction { stage.close() }
        }
    }

    // ==================== UI REFRESH ====================

    private fun refreshTreeView(filter: String? = null) {
        val root = TreeItem<TreeNode>()
        investment_list.root = root

        val filterLower = filter?.lowercase()?.trim().orEmpty()

        for (holder in portfolioManager.portfolio) {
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

        // Overlay message shown when the tree is empty (no holders, or no filter match)
        tree_placeholder.text =
            if (filterLower.isNotEmpty()) "No investments match \"${filter?.trim()}\""
            else "No holders yet — use Quick Start or + Holder"
        tree_placeholder.isVisible = root.children.isEmpty()
    }

    private fun updateHolderCount() {
        val count = portfolioManager.portfolio.size
        holder_count_label.text = "$count holder${if (count != 1) "s" else ""}"
    }

    private fun refreshGraph(portfolio: InvestmentPortfolio) {
        investment_graph.data.clear()

        val defaultStart = Instant.parse("2026-10-01T00:00:00Z")
        val end = Instant.parse("2036-10-01T00:00:00Z")

        if (portfolio.isEmpty()) {
            // Reset the axes so no stale scale from a previous portfolio remains
            instantAxis?.updateRange(
                defaultStart..end,
                investment_graph.width.takeIf { w -> w > 0 } ?: 800.0
            )
            (investment_graph.yAxis as? NumberAxis)?.apply {
                isAutoRanging = false
                lowerBound = 0.0
                upperBound = 100.0
                tickUnit = 20.0
            }
            return
        }

        // Auto-range the value axis whenever there is data
        (investment_graph.yAxis as? NumberAxis)?.isAutoRanging = true

        val histories = portfolio.flatMap { h ->
            h.investments.map { inv -> Triple(h, inv, portfolioManager.getValuations(inv.id)) }
        }
        val dataDates = histories.flatMap { (_, inv, pts) -> listOf(inv.date) + pts.map { it.date } }
        val start = dataDates.minOrNull()?.let { minOf(defaultStart, it) } ?: defaultStart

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

        fun stepValueAt(points: List<Pair<Instant, Double>>, date: Instant): Double {
            var v = points.firstOrNull()?.second ?: 0.0
            for ((d, value) in points) {
                if (d <= date) v = value else break
            }
            return v
        }

        val holderSeries = mutableListOf<Pair<InvestmentHolder, XYChart.Series<Instant, Number>>>()
        for (holder in portfolio) {
            val series = XYChart.Series<Instant, Number>()
            val invested = holder.amount.toLong()
            val hByDate = historyByDate(holder)
            if (hByDate.isEmpty()) {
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

        instantAxis?.let {
            val dates = allDates + dataDates
            val firstDate = dates.minOrNull() ?: start
            val lastDate = dates.maxOrNull() ?: end
            it.updateRange(firstDate..lastDate, investment_graph.width.takeIf { w -> w > 0 } ?: 800.0)
        }
    }

    private fun showDetails(node: TreeNode) {
        when (node) {
            is InvestmentHolderNode -> {
                detail_title.text = "HOLDER: ${node.holder.name}"
                detail_label.text = buildString {
                    val h = node.holder
                    append("Amount: ${InvestmentSimulator.formatEuro(h.amount.toLong())}  •  ")
                    append("Opened: ${h.opened.toDisplayDate()}  •  ")
                    append("Investments: ${h.investments.size}")
                    val valued = h.investments.mapNotNull { inv ->
                        portfolioManager.latestValuation(inv.id)?.let { inv to it }
                    }
                    if (valued.isNotEmpty()) {
                        val totalValue = valued.sumOf { it.second.value }
                        val totalInvested = valued.sumOf { it.first.amount }
                        val gainLoss = totalValue - totalInvested
                        val sign = if (gainLoss >= 0) "+" else ""
                        append("\nTotal value: ${InvestmentSimulator.formatEuro(totalValue.toLong())}  •  ")
                        append("Gain/Loss: $sign${InvestmentSimulator.formatEuro(gainLoss.toLong())}")
                    }
                }
            }
            is InvestmentNode -> {
                detail_title.text = "INVESTMENT: ${node.investment.name}"
                detail_label.text = buildString {
                    val inv = node.investment
                    append("Invested: ${InvestmentSimulator.formatEuro(inv.amount.toLong())}  •  ")
                    append("Rate: ${InvestmentSimulator.formatRate(inv.interestRate)}  •  ")
                    append("Opened: ${inv.date.toDisplayDate()}")
                    val history = portfolioManager.getValuations(inv.id)
                    if (history.isNotEmpty()) {
                        val latest = history.last()
                        val gainLoss = latest.value - inv.amount
                        val sign = if (gainLoss >= 0) "+" else ""
                        append("\nLatest value: ${InvestmentSimulator.formatEuro(latest.value.toLong())} (${latest.date.toDisplayDate()})  •  ")
                        append("Gain/Loss: $sign${InvestmentSimulator.formatEuro(gainLoss.toLong())}  •  ")
                        append("History: ${history.size} point${if (history.size > 1) "s" else ""}")
                    }
                }
            }
        }
    }

    /** Resets the details panel to its placeholder state. */
    private fun clearDetails() {
        detail_title.text = "SELECT AN ITEM"
        detail_label.text = "Click on a tree item to see details"
    }

    private fun updateStatus(message: String) {
        status_left.text = message
    }

    // ==================== MENU ACTIONS (global) ====================

    private fun handleNew() {
        portfolioManager.setAll(emptyList(), emptyMap())
        currentFile = null
        clearDetails()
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
        clearDetails()
        updateStatus("Portfolio closed")
    }

    private fun handleAbout() {
        // Version comes from the jar manifest (Implementation-Version); "dev" when
        // running from classes (IDE) where no manifest is present.
        val version = InvestmentDashboardApp::class.java.`package`?.implementationVersion ?: "dev"
        val alert = Alert(Alert.AlertType.INFORMATION).apply {
            title = "About Investment Dashboard"
            headerText = "Investment Dashboard v$version"
            contentText = "A JavaFX application for tracking and simulating investments.\n\nBuilt with Kotlin, JavaFX, and Jakarta JSON-B.\n\nRight-click on tree items for contextual actions."
        }
        ThemeManager.styleDialog(alert)
        alert.showAndWait()
    }

    // ==================== TOOLBAR / CONTEXT MENU ACTIONS ====================

    private fun handleQuickStart() {
        val dialog = QuickStartDialog(getStage())
        ThemeManager.styleDialog(dialog)
        dialog.showAndWait().ifPresent { holder ->
            portfolioManager.addHolder(holder)
            updateStatus("Quick Start: added ${holder.name}")
        }
    }

    private fun handleAddHolder() {
        val dialog = InvestmentHolderDialog(getStage())
        ThemeManager.styleDialog(dialog)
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
                showError("No holder selected", "Please select a holder first, or right-click on a holder to add an investment.")
                return
            }
        }
        handleAddInvestmentToHolder(holderId)
    }

    private fun handleAddInvestmentToHolder(holderId: UUID) {
        val dialog = InvestmentDialog(getStage(), holderId)
        ThemeManager.styleDialog(dialog)
        dialog.showAndWait().ifPresent { investment ->
            if (portfolioManager.addInvestmentToHolder(holderId, investment)) {
                updateStatus("Added investment: ${investment.name}")
            } else {
                showError("Add failed", "Investment '${investment.name}' could not be added (the holder no longer exists).")
            }
        }
    }

    private fun handleEditHolder(node: InvestmentHolderNode) {
        val dialog = InvestmentHolderDialog(getStage(), node.holder)
        ThemeManager.styleDialog(dialog)
        dialog.showAndWait().ifPresent { updated ->
            if (portfolioManager.updateHolder(updated)) {
                updateStatus("Updated holder: ${updated.name}")
            } else {
                showError("Update failed", "Holder '${updated.name}' could not be updated (it no longer exists).")
            }
        }
    }

    private fun handleEditInvestment(node: InvestmentNode) {
        val dialog = InvestmentDialog(getStage(), node.holderId, node.investment)
        ThemeManager.styleDialog(dialog)
        dialog.showAndWait().ifPresent { updated ->
            if (portfolioManager.upsertInvestment(node.holderId, updated)) {
                updateStatus("Updated investment: ${updated.name}")
            } else {
                showError("Update failed", "Investment '${updated.name}' could not be updated (its holder no longer exists).")
            }
        }
    }

    private fun handleDeleteHolder(node: InvestmentHolderNode) {
        val confirm = Alert(Alert.AlertType.CONFIRMATION).apply {
            title = "Confirm Delete"
            headerText = "Delete holder '${node.holder.name}'?"
            contentText = "This will also delete all its investments and valuations. This action cannot be undone."
        }
        ThemeManager.styleDialog(confirm)
        if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return

        if (portfolioManager.removeHolder(node.holder)) {
            investment_list.selectionModel.clearSelection()
            clearDetails()
            updateStatus("Deleted holder: ${node.holder.name}")
        } else {
            showError("Delete failed", "Holder '${node.holder.name}' could not be deleted (it no longer exists).")
        }
    }

    private fun handleDeleteInvestment(node: InvestmentNode) {
        val confirm = Alert(Alert.AlertType.CONFIRMATION).apply {
            title = "Confirm Delete"
            headerText = "Delete investment '${node.investment.name}'?"
            contentText = "This action cannot be undone."
        }
        ThemeManager.styleDialog(confirm)
        if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return

        if (portfolioManager.removeInvestmentFromHolder(node.holderId, node.investment.id)) {
            investment_list.selectionModel.clearSelection()
            clearDetails()
            updateStatus("Deleted investment: ${node.investment.name}")
        } else {
            showError("Delete failed", "Investment '${node.investment.name}' could not be deleted (its holder no longer exists).")
        }
    }

    private fun handleAddValuationForHolder(node: InvestmentHolderNode) {
        val target = node.holder.investments.singleOrNull() ?: run {
            showError("Multiple lines", "Select the specific investment line to value, or right-click on it directly.")
            return
        }
        handleAddValuationForInvestment(InvestmentNode(target, node.holder.id, portfolioManager.latestValuation(target.id)))
    }

    private fun handleAddValuationForInvestment(node: InvestmentNode) {
        val dialog = ValuationDialog(getStage(), node.investment)
        ThemeManager.styleDialog(dialog)
        dialog.showAndWait().ifPresent { point ->
            portfolioManager.addValuationPoint(node.investment.id, point)
            updateStatus("Valuation added for ${node.investment.name}: ${InvestmentSimulator.formatEuro(point.value.toLong())}")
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
        ThemeManager.styleDialog(alert)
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
            ThemeManager.styleDialog(dialog)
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
        val lines = OperationsImporter.summarize(operations.entries)

        val dialog = ImportOperationsDialog(getStage(), operations.sourceName, lines, portfolioManager.portfolio.toList())
        ThemeManager.styleDialog(dialog)
        val selection = dialog.showAndWait().orElse(null) ?: return

        val holder = OperationsImporter.applyImport(
            portfolioManager,
            lines,
            selection.existingHolderId,
            selection.newHolderName.ifBlank { StatementImporter.cleanSourceName(operations.sourceName) },
            provider = marketDataProvider
        )
        updateStatus(
            "Imported ${file.name}: ${lines.size} purchase line(s), " +
                "${InvestmentSimulator.formatEuro(lines.sumOf { it.totalAmount }.toLong())} -> holder '${holder.name}'"
        )
    }

    private fun handleUpdatePrices() {
        if (pricesUpdateRunning) return
        pricesUpdateRunning = true
        btn_update_prices.isDisable = true
        updateStatus("Updating prices…")

        // Network I/O runs on a background thread so the UI never freezes;
        // results are applied back on the FX thread via the task callbacks.
        val task = object : Task<MarketDataService.Result>() {
            override fun call(): MarketDataService.Result =
                MarketDataService.updateQuotes(portfolioManager, marketDataProvider)
        }
        task.setOnSucceeded {
            pricesUpdateRunning = false
            btn_update_prices.isDisable = false
            showPriceUpdateResult(task.value)
        }
        task.setOnFailed {
            pricesUpdateRunning = false
            btn_update_prices.isDisable = false
            val cause = task.exception
            showError("Price update failed", cause?.message ?: "Unknown error")
        }
        Thread(task).apply {
            isDaemon = true
            name = "price-update"
            start()
        }
    }

    /** Displays the outcome of a price update (runs on the FX thread). */
    private fun showPriceUpdateResult(result: MarketDataService.Result) {
        if (result.updated.isEmpty() && result.errors.isEmpty()) {
            updateStatus("No line with a stock code — fill in 'Stock code' via Edit on an investment")
            return
        }
        if (result.errors.isNotEmpty()) {
            showError("Price update errors", result.errors.joinToString("\n"))
        }
        if (result.updated.isNotEmpty()) {
            val msg = buildString {
                append("Prices updated: ${result.updated.size} line(s)")
                for (u in result.updated) {
                    append("\n  ${u.resolvedSymbol}: ${InvestmentSimulator.formatEuro(u.value.toLong())} (rate ${InvestmentSimulator.formatRate(u.appliedRate)})")
                }
            }
            val alert = Alert(Alert.AlertType.INFORMATION).apply {
                title = "Prices updated"
                headerText = "${result.updated.size} line(s) valued via ${marketDataProvider.name}"
                contentText = msg
            }
            ThemeManager.styleDialog(alert)
            alert.showAndWait()
            updateStatus("Prices updated: ${result.updated.size} line(s)")
        } else {
            updateStatus("Price update failed: ${result.errors.size} error(s)")
        }
    }

    // ==================== HELPERS ====================

    private fun getStage(): Stage = investment_list.scene.window as Stage

    private fun showError(title: String, message: String) {
        val alert = Alert(Alert.AlertType.ERROR).apply {
            this.title = title
            headerText = title
            contentText = message
        }
        ThemeManager.styleDialog(alert)
        alert.showAndWait()
        updateStatus("Error: $title")
    }

    private fun loadDefaultPortfolio() {
        portfolioManager.setAll(emptyList(), emptyMap())
    }
}
