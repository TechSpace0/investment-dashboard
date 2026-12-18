package investment.dashboard.ui

import investment.dashboard.import.StatementImporter
import investment.dashboard.import.StatementSummary
import investment.dashboard.model.InvestmentHolder
import javafx.geometry.Insets
import javafx.scene.control.*
import javafx.scene.layout.GridPane
import javafx.stage.Modality
import javafx.stage.Stage

/**
 * Dialog to import a bank statement (CSV).
 *
 * Shows the statement summary (invested capital, gains, reconstructed value, period)
 * and asks for the target holder (existing or new) plus an optional known current
 * value to recalibrate the history.
 */
class ImportStatementDialog(
    owner: Stage,
    private val summary: StatementSummary,
    holders: List<InvestmentHolder>
) : Dialog<ImportSelection>() {

    companion object {
        private const val NEW_HOLDER = "— New holder —"
    }

    private val holderCombo = ComboBox<String>().apply {
        items.add(NEW_HOLDER)
        items.addAll(holders.map { it.name })
        selectionModel.select(0)
    }
    private val newNameField = TextField(StatementImporter.cleanSourceName(summary.sourceName))
    private val knownValueField = TextField((summary.currentValue / 100.0).toString().replace('.', ','))

    init {
        title = "Import Bank Statement"
        headerText = "Import ${summary.sourceName}"
        initOwner(owner)
        initModality(Modality.APPLICATION_MODAL)

        val euro = { c: Int -> "${String.format("%,.2f", c / 100.0)} €" }
        val summaryLabel = Label(
            "Period: ${summary.firstDate.toDisplayDate()} → ${summary.lastDate.toDisplayDate()}\n" +
                "Entries: ${summary.entryCount}\n" +
                "Invested capital: ${euro(summary.totalInvested)}\n" +
                "Gains (interest): ${euro(summary.totalGains)}\n" +
                "Reconstructed value: ${euro(summary.currentValue)}"
        )

        val grid = GridPane().apply {
            hgap = 10.0
            vgap = 10.0
            padding = Insets(20.0)

            add(summaryLabel, 0, 0, 2, 1)
            add(Label("Target holder:"), 0, 1)
            add(holderCombo, 1, 1)
            add(Label("New holder name:"), 0, 2)
            add(newNameField, 1, 2)
            add(Label("Known current value (€):"), 0, 3)
            add(knownValueField, 1, 3)
            knownValueField.promptText = "optional — recalibrates the history on the actual value"
        }

        newNameField.isDisable = true
        holderCombo.setOnAction {
            newNameField.isDisable = holderCombo.selectionModel.selectedItem != NEW_HOLDER
        }

        dialogPane.content = grid
        dialogPane.buttonTypes.addAll(ButtonType.OK, ButtonType.CANCEL)

        setResultConverter { buttonType ->
            if (buttonType == ButtonType.OK) {
                val useNew = holderCombo.selectionModel.selectedItem == NEW_HOLDER
                ImportSelection(
                    existingHolderId = if (useNew) null else holders[holderCombo.selectionModel.selectedIndex - 1].id,
                    newHolderName = newNameField.text.trim(),
                    knownCurrentValue = euroToCentimes(knownValueField.text)
                )
            } else null
        }
    }
}
