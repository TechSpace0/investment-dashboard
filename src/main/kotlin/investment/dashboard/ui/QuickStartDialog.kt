package investment.dashboard.ui

import investment.dashboard.model.InvestmentHolder
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.control.*
import javafx.scene.layout.GridPane
import javafx.scene.layout.HBox
import javafx.scene.layout.StackPane
import javafx.scene.layout.VBox
import javafx.stage.Modality
import javafx.stage.Stage
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.time.toKotlinInstant

/**
 * Quick Start wizard dialog that helps users create their first portfolio
 * using pre-configured templates for common French investment vehicles.
 *
 * Displays visual cards for Livret A, PEA, and PEA-PME with descriptions,
 * typical rates, tax information, and ceilings. Selecting a card opens a
 * pre-filled form to create the investment.
 */
class QuickStartDialog(owner: Stage) : Dialog<InvestmentHolder>() {

    private var selectedTemplate: PortfolioTemplates.Template? = null

    // Form fields (shown after template selection)
    private val holderNameField = TextField()
    private val investmentNameField = TextField()
    private val amountField = TextField()
    private val rateField = TextField()
    private val datePicker = DatePicker(LocalDate.now())

    private val cardContainer = HBox(16.0).apply {
        alignment = Pos.CENTER
        padding = Insets(20.0)
    }

    private val formContainer = VBox(12.0).apply {
        padding = Insets(20.0)
        isVisible = false
        isManaged = false
    }

    private val backButton = Button("← Back to templates").apply {
        isVisible = false
        setOnAction { showTemplateSelection() }
    }

    init {
        title = "Quick Start — Create Your Portfolio"
        headerText = "Choose an investment type to get started"
        initOwner(owner)
        initModality(Modality.APPLICATION_MODAL)

        dialogPane.prefWidth = 700.0

        // Build template cards
        PortfolioTemplates.all.forEach { template ->
            cardContainer.children.add(createTemplateCard(template))
        }

        // Build form (initially hidden)
        buildForm()

        val root = VBox(0.0).apply {
            children.addAll(
                backButton,
                cardContainer,
                formContainer,
            )
        }

        dialogPane.content = root
        dialogPane.buttonTypes.addAll(ButtonType.CANCEL, ButtonType.OK)

        // OK button is only enabled when form is valid
        val okButton = dialogPane.lookupButton(ButtonType.OK)
        okButton.isDisable = true

        // Validate form on any change
        listOf(holderNameField, investmentNameField, amountField, rateField).forEach { field ->
            field.textProperty().addListener { _, _, _ ->
                okButton.isDisable = !isFormValid()
            }
        }

        setResultConverter { buttonType ->
            if (buttonType == ButtonType.OK && selectedTemplate != null) {
                buildHolderFromForm()
            } else null
        }
    }

    // ==================== TEMPLATE CARDS ====================

    private fun createTemplateCard(template: PortfolioTemplates.Template): VBox {
        val card = VBox(8.0).apply {
            alignment = Pos.TOP_CENTER
            padding = Insets(20.0)
            prefWidth = 200.0
            styleClass.add("template-card")
            style = """
                -fx-background-color: #232733;
                -fx-background-radius: 12;
                -fx-border-color: #3a3f4f;
                -fx-border-width: 1;
                -fx-border-radius: 12;
                -fx-cursor: hand;
            """.trimIndent()

            // Hover effect
            setOnMouseEntered {
                style = """
                    -fx-background-color: #2a2e3a;
                    -fx-background-radius: 12;
                    -fx-border-color: #4f8ef7;
                    -fx-border-width: 2;
                    -fx-border-radius: 12;
                    -fx-cursor: hand;
                """.trimIndent()
            }
            setOnMouseExited {
                style = """
                    -fx-background-color: #232733;
                    -fx-background-radius: 12;
                    -fx-border-color: #3a3f4f;
                    -fx-border-width: 1;
                    -fx-border-radius: 12;
                    -fx-cursor: hand;
                """.trimIndent()
            }
            setOnMouseClicked { selectTemplate(template) }
        }

        val iconNode = InvestmentIcons.create(template.id, size = 64.0)

        val icon = StackPane(iconNode).apply {
            minWidth = 70.0; prefWidth = 70.0; maxWidth = 70.0
            minHeight = 70.0; prefHeight = 70.0; maxHeight = 70.0
            alignment = Pos.CENTER
        }

        val name = Label(template.name).apply {
            style = "-fx-font-size: 18px; -fx-font-weight: 700; -fx-text-fill: #e8eaf0;"
        }

        // Card content width: prefWidth 200 - 2*20 padding = 160
        val description = Label(template.description).apply {
            setWrapText(true)
            maxWidth = 160.0
            style = "-fx-font-size: 12px; -fx-text-fill: #8b92a5;"
            alignment = Pos.TOP_CENTER
        }

        val rate = Label(template.rateLabel).apply {
            setWrapText(true)
            maxWidth = 160.0
            style = "-fx-font-size: 12px; -fx-text-fill: #4ade80; -fx-font-weight: 600;"
            alignment = Pos.TOP_CENTER
        }

        val ceiling = Label(template.ceilingLabel).apply {
            setWrapText(true)
            maxWidth = 160.0
            style = "-fx-font-size: 11px; -fx-text-fill: #8b92a5;"
            alignment = Pos.TOP_CENTER
        }

        val tax = Label(template.taxDescription).apply {
            setWrapText(true)
            maxWidth = 160.0
            style = "-fx-font-size: 11px; -fx-text-fill: #fbbf24;"
            alignment = Pos.TOP_CENTER
        }

        card.children.addAll(icon, name, description, Separator(), rate, ceiling, tax)
        return card
    }

    // ==================== FORM ====================

    private fun buildForm() {
        val grid = GridPane().apply {
            hgap = 12.0
            vgap = 12.0
        }

        grid.add(Label("Holder name:"), 0, 0)
        holderNameField.promptText = "e.g., My Savings"
        holderNameField.prefWidth = 300.0
        grid.add(holderNameField, 1, 0)

        grid.add(Label("Investment name:"), 0, 1)
        investmentNameField.promptText = "e.g., Livret A"
        grid.add(investmentNameField, 1, 1)

        grid.add(Label("Amount (€):"), 0, 2)
        amountField.promptText = "e.g., 1000"
        grid.add(amountField, 1, 2)

        grid.add(Label("Interest rate (%):"), 0, 3)
        rateField.promptText = "e.g., 1.7"
        grid.add(rateField, 1, 3)

        grid.add(Label("Opening date:"), 0, 4)
        grid.add(datePicker, 1, 4)

        val adviceLabel = Label().apply {
            setWrapText(true)
            maxWidth = 500.0
            style = "-fx-font-size: 12px; -fx-text-fill: #8b92a5; -fx-padding: 12 0 0 0;"
        }

        formContainer.children.addAll(
            Label("Enter your investment details:").apply {
                style = "-fx-font-size: 14px; -fx-font-weight: 600; -fx-text-fill: #e8eaf0;"
            },
            grid,
            adviceLabel,
        )

        // Store advice label reference for updates
        formContainer.properties["adviceLabel"] = adviceLabel
    }

    // ==================== STATE MANAGEMENT ====================

    private fun selectTemplate(template: PortfolioTemplates.Template) {
        selectedTemplate = template

        // Pre-fill form with template defaults
        holderNameField.text = template.name
        investmentNameField.text = template.name
        rateField.text = template.typicalRate.multiply(BigDecimal(100)).toPlainString()
        amountField.text = ""

        // Update advice
        val adviceLabel = formContainer.properties["adviceLabel"] as? Label
        adviceLabel?.text = "Tip: ${template.advice}"

        // Switch views
        cardContainer.isVisible = false
        cardContainer.isManaged = false
        formContainer.isVisible = true
        formContainer.isManaged = true
        backButton.isVisible = true
        headerText = "Create ${template.name}"

        // Focus amount field
        amountField.requestFocus()
    }

    private fun showTemplateSelection() {
        selectedTemplate = null
        cardContainer.isVisible = true
        cardContainer.isManaged = true
        formContainer.isVisible = false
        formContainer.isManaged = false
        backButton.isVisible = false
        headerText = "Choose an investment type to get started"

        val okButton = dialogPane.lookupButton(ButtonType.OK)
        okButton.isDisable = true
    }

    private fun isFormValid(): Boolean {
        if (selectedTemplate == null) return false
        if (holderNameField.text.isBlank()) return false
        if (investmentNameField.text.isBlank()) return false
        if (euroToCentimes(amountField.text) == null) return false
        if (rateField.text.toBigDecimalOrNull() == null) return false
        return true
    }

    private fun buildHolderFromForm(): InvestmentHolder? {
        val template = selectedTemplate ?: return null
        val amountCentimes = euroToCentimes(amountField.text) ?: return null
        val ratePercent = rateField.text.replace(',', '.').toBigDecimalOrNull() ?: return null
        val rate = percentToRate(ratePercent)
        val date = datePicker.value?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toKotlinInstant()
            ?: return null

        return PortfolioTemplates.createHolder(
            template = template,
            holderName = holderNameField.text.trim(),
            investmentName = investmentNameField.text.trim(),
            amountCentimes = amountCentimes,
            interestRate = rate,
            openedDate = date,
        )
    }
}
