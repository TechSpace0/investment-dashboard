package investment.dashboard.ui

import investment.dashboard.model.Investment
import javafx.geometry.Insets
import javafx.scene.control.ButtonType
import javafx.scene.control.Dialog
import javafx.scene.control.Label
import javafx.scene.control.TextField
import javafx.scene.layout.GridPane
import javafx.stage.Modality
import javafx.stage.Stage
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration

/**
 * Dialog to create or edit an [Investment].
 *
 * The OK button stays disabled until the form is valid (non-blank name,
 * positive parseable amount, parseable rate) so empty/meaningless lines
 * can no longer be created by accident.
 */
class InvestmentDialog(
    owner: Stage,
    private val holderId: UUID,
    private val existing: Investment? = null
) : Dialog<Investment>() {

    private val nameField = TextField(existing?.name ?: "")
    private val amountField = TextField(existing?.amount?.let { centimes ->
        BigDecimal(centimes).movePointLeft(2).stripTrailingZeros().toPlainString()
    } ?: "")
    private val datePicker = datePicker(existing?.date)
    private val startPicker = datePicker(existing?.start)
    private val rateField = TextField(existing?.interestRate?.let { rate ->
        rate.multiply(BigDecimal(100)).stripTrailingZeros().toPlainString()
    } ?: "")
    private val symbolField = TextField(existing?.symbol ?: "")

    init {
        title = if (existing == null) "New Investment" else "Edit Investment"
        headerText = if (existing == null) "Add a new investment" else "Edit ${existing.name}"
        initOwner(owner)
        initModality(Modality.APPLICATION_MODAL)

        val grid = GridPane().apply {
            hgap = 10.0
            vgap = 10.0
            padding = Insets(20.0)

            add(Label("Name:"), 0, 0)
            add(nameField, 1, 0)
            add(Label("Amount (€):"), 0, 1)
            add(amountField, 1, 1)
            add(Label("Investment date:"), 0, 2)
            add(datePicker, 1, 2)
            add(Label("Interest start:"), 0, 3)
            add(startPicker, 1, 3)
            add(Label("Interest Rate (%):"), 0, 4)
            add(rateField, 1, 4)
            add(Label("Stock code (Yahoo/ISIN):"), 0, 5)
            add(symbolField, 1, 5)
            symbolField.promptText = "e.g. AI.PA or FR0000120073"
        }

        dialogPane.content = grid
        dialogPane.buttonTypes.addAll(ButtonType.OK, ButtonType.CANCEL)

        // OK is only enabled when the form is valid
        val okButton = dialogPane.lookupButton(ButtonType.OK)
        fun refreshOkState() {
            okButton.isDisable = !isFormValid()
        }
        listOf(nameField, amountField, rateField).forEach { field ->
            field.textProperty().addListener { _, _, _ -> refreshOkState() }
        }
        refreshOkState()

        setResultConverter { buttonType ->
            if (buttonType == ButtonType.OK && isFormValid()) {
                val rateStr = rateField.text.trim().replace(',', '.')
                val rate = if (rateStr.isEmpty()) BigDecimal.ZERO
                else rateStr.toBigDecimalOrNull()?.let { percentToRate(it) } ?: BigDecimal.ZERO

                Investment(
                    id = existing?.id ?: UUID.randomUUID(),
                    name = nameField.text.trim(),
                    amount = euroToCentimes(amountField.text)!!,
                    date = datePicker.toInstantOrNow(),
                    start = startPicker.toInstantOrNow(),
                    duration = existing?.duration ?: Duration.INFINITE,
                    interestRate = rate,
                    symbol = symbolField.text.trim().ifEmpty { null }
                )
            } else null
        }
    }

    /**
     * Form validity: non-blank name, positive parseable amount,
     * and a rate that is either empty (meaning 0%) or parseable.
     */
    private fun isFormValid(): Boolean {
        if (nameField.text.isBlank()) return false
        val amount = euroToCentimes(amountField.text) ?: return false
        if (amount <= 0) return false
        val rateStr = rateField.text.trim().replace(',', '.')
        if (rateStr.isNotEmpty() && rateStr.toBigDecimalOrNull() == null) return false
        return true
    }
}
