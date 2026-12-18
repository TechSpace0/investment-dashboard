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
 */
class InvestmentDialog(
    owner: Stage,
    private val holderId: UUID,
    private val existing: Investment? = null
) : Dialog<Investment>() {

    private val nameField = TextField(existing?.name ?: "")
    private val amountField = TextField(existing?.amount?.let { (it / 100.0).toString() } ?: "")
    private val datePicker = datePicker(existing?.date)
    private val startPicker = datePicker(existing?.start)
    private val rateField = TextField(existing?.interestRate?.multiply(BigDecimal(100))?.toPlainString() ?: "")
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
            add(Label("Date (DD/MM/YYYY):"), 0, 2)
            add(datePicker, 1, 2)
            add(Label("Start (DD/MM/YYYY):"), 0, 3)
            add(startPicker, 1, 3)
            add(Label("Interest Rate (%):"), 0, 4)
            add(rateField, 1, 4)
            add(Label("Stock code (Yahoo/ISIN):"), 0, 5)
            add(symbolField, 1, 5)
            symbolField.promptText = "e.g. AI.PA or FR0000120073"
        }

        dialogPane.content = grid
        dialogPane.buttonTypes.addAll(ButtonType.OK, ButtonType.CANCEL)

        setResultConverter { buttonType ->
            if (buttonType == ButtonType.OK) {
                val name = nameField.text.trim().ifEmpty { "Unnamed" }
                val amountCentimes = euroToCentimes(amountField.text) ?: 0
                val date = datePicker.toInstantOrNow()
                val start = startPicker.toInstantOrNow()
                val rateStr = rateField.text.trim().replace(',', '.')
                val rate = try { percentToRate(BigDecimal(rateStr)) } catch (e: Exception) { BigDecimal.ZERO }

                Investment(
                    id = existing?.id ?: UUID.randomUUID(),
                    name = name,
                    amount = amountCentimes,
                    date = date,
                    start = start,
                    duration = existing?.duration ?: Duration.INFINITE,
                    interestRate = rate,
                    symbol = symbolField.text.trim().ifEmpty { null }
                )
            } else null
        }
    }
}
