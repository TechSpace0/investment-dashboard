package investment.dashboard.ui

import investment.dashboard.import.OperationsImporter
import investment.dashboard.import.StatementImporter
import investment.dashboard.model.InvestmentHolder
import javafx.geometry.Insets
import javafx.scene.control.*
import javafx.scene.layout.GridPane
import javafx.stage.Modality
import javafx.stage.Stage

/**
 * Dialog to import a Fortuneo operations history (PEA/PEA-PME/CTO).
 *
 * Shows the detected purchase lines (fees ignored) and asks for the target holder.
 */
class ImportOperationsDialog(
    owner: Stage,
    private val sourceName: String,
    lines: List<OperationsImporter.PurchaseLine>,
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
    private val newNameField = TextField(StatementImporter.cleanSourceName(sourceName))

    init {
        title = "Import Operations History"
        headerText = "Import $sourceName"
        initOwner(owner)
        initModality(Modality.APPLICATION_MODAL)

        val total = lines.sumOf { it.totalAmount }
        val summaryLabel = Label(
            "${lines.size} purchase line(s) — total invested: ${String.format("%,.2f", total / 100.0)} €\n" +
                "(fee/tax lines are ignored)"
        )
        val linesList = ListView<String>().apply {
            items.addAll(lines.map { line ->
                "${line.label} — ${line.totalQuantity} shares @ ${line.averagePrice} € (avg) = ${String.format("%,.2f", line.totalAmount / 100.0)} €, on ${line.firstDate.toDisplayDate()}"
            })
            prefHeight = 160.0
        }

        val grid = GridPane().apply {
            hgap = 10.0
            vgap = 10.0
            padding = Insets(20.0)
            add(summaryLabel, 0, 0, 2, 1)
            add(linesList, 0, 1, 2, 1)
            add(Label("Target holder:"), 0, 2)
            add(holderCombo, 1, 2)
            add(Label("New holder name:"), 0, 3)
            add(newNameField, 1, 3)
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
                    knownCurrentValue = null
                )
            } else null
        }
    }
}
