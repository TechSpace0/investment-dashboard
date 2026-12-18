package investment.dashboard.ui

import investment.dashboard.model.Investment
import investment.dashboard.model.ValuationPoint
import investment.dashboard.simulation.InvestmentSimulator
import javafx.geometry.Insets
import javafx.scene.control.ButtonType
import javafx.scene.control.Dialog
import javafx.scene.control.Label
import javafx.scene.control.TextField
import javafx.scene.layout.GridPane
import javafx.stage.Modality
import javafx.stage.Stage
import kotlin.time.Clock

/**
 * Dialog for manually entering a valuation point
 * (useful for accounts without a CSV export, e.g. Fortuneo PEA/PEA-PME).
 */
class ValuationDialog(
    owner: Stage,
    private val investment: Investment
) : Dialog<ValuationPoint>() {

    private val datePicker = datePicker(Clock.System.now())
    private val valueField = TextField("")
    private val noteField = TextField("")

    init {
        title = "Add Valuation Point"
        headerText = "Valuation of ${investment.name} (invested: ${InvestmentSimulator.formatEuro(investment.amount.toLong())})"
        initOwner(owner)
        initModality(Modality.APPLICATION_MODAL)

        val grid = GridPane().apply {
            hgap = 10.0
            vgap = 10.0
            padding = Insets(20.0)

            add(Label("Date (DD/MM/YYYY):"), 0, 0)
            add(datePicker, 1, 0)
            add(Label("Total value (€):"), 0, 1)
            add(valueField, 1, 1)
            valueField.promptText = "e.g. 12345,67"
            add(Label("Note:"), 0, 2)
            add(noteField, 1, 2)
            noteField.promptText = "optional"
        }

        dialogPane.content = grid
        dialogPane.buttonTypes.addAll(ButtonType.OK, ButtonType.CANCEL)

        // OK is only enabled when the value parses as an amount
        val okButton = dialogPane.lookupButton(ButtonType.OK)
        okButton.isDisable = euroToCentimes(valueField.text) == null
        valueField.textProperty().addListener { _, _, _ ->
            okButton.isDisable = euroToCentimes(valueField.text) == null
        }

        setResultConverter { buttonType ->
            if (buttonType == ButtonType.OK) {
                val date = datePicker.toInstantOrNow()
                val valueCentimes = euroToCentimes(valueField.text)
                if (valueCentimes == null) return@setResultConverter null
                ValuationPoint(
                    date = date,
                    value = valueCentimes,
                    invested = investment.amount,
                    note = noteField.text.trim().ifEmpty { null }
                )
            } else null
        }
    }
}
