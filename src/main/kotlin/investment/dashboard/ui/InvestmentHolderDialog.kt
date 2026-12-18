package investment.dashboard.ui

import investment.dashboard.model.Fiscality
import investment.dashboard.model.InvestmentHolder
import investment.dashboard.simulation.InvestmentSimulator
import javafx.geometry.Insets
import javafx.scene.control.*
import javafx.scene.layout.GridPane
import javafx.scene.layout.VBox
import javafx.stage.Modality
import javafx.stage.Stage
import java.math.BigDecimal
import java.util.*

/**
 * Dialog to create or edit an [InvestmentHolder].
 */
class InvestmentHolderDialog(
    owner: Stage,
    private val existing: InvestmentHolder? = null
) : Dialog<InvestmentHolder>() {

    private val nameField = TextField(existing?.name ?: "")
    private val openedPicker = datePicker(existing?.opened)
    private val taxNameField = TextField("")
    private val taxRateField = TextField("")
    private val taxesList = ListView<String>()

    private val taxes = mutableListOf<Fiscality.Tax>()

    init {
        title = if (existing == null) "New Investment Holder" else "Edit Investment Holder"
        headerText = if (existing == null) "Create a new investment holder" else "Edit ${existing.name}"
        initOwner(owner)
        initModality(Modality.APPLICATION_MODAL)

        // Pre-fill taxes when editing
        existing?.fiscality?.taxes?.let { taxes.addAll(it) }
        refreshTaxesList()

        val grid = GridPane().apply {
            hgap = 10.0
            vgap = 10.0
            padding = Insets(20.0)

            add(Label("Name:"), 0, 0)
            add(nameField, 1, 0)
            add(Label("Opened (DD/MM/YYYY):"), 0, 1)
            add(openedPicker, 1, 1)
            add(Label("Taxes:"), 0, 2)

            val taxBox = VBox(5.0).apply {
                val addRow = GridPane().apply {
                    hgap = 5.0
                    add(taxNameField, 0, 0)
                    taxNameField.promptText = "Tax name"
                    add(taxRateField, 1, 0)
                    taxRateField.promptText = "Rate %"
                    taxRateField.prefWidth = 80.0
                    val addBtn = Button("Add").apply {
                        setOnAction {
                            val name = taxNameField.text.trim()
                            val rateStr = taxRateField.text.trim().replace(',', '.')
                            if (name.isNotEmpty() && rateStr.isNotEmpty()) {
                                try {
                                    val rate = percentToRate(BigDecimal(rateStr))
                                    taxes.add(Fiscality.Tax(UUID.randomUUID(), name, rate))
                                    refreshTaxesList()
                                    taxNameField.clear()
                                    taxRateField.clear()
                                } catch (e: Exception) {
                                    // ignore invalid rate
                                }
                            }
                        }
                    }
                    add(addBtn, 2, 0)
                }
                children.addAll(taxesList, addRow)
            }
            add(taxBox, 1, 2)
        }

        dialogPane.content = grid
        dialogPane.buttonTypes.addAll(ButtonType.OK, ButtonType.CANCEL)

        // OK is only enabled when the name is non-blank
        val okButton = dialogPane.lookupButton(ButtonType.OK)
        okButton.isDisable = nameField.text.isBlank()
        nameField.textProperty().addListener { _, _, _ ->
            okButton.isDisable = nameField.text.isBlank()
        }

        setResultConverter { buttonType ->
            if (buttonType == ButtonType.OK) {
                val name = nameField.text.trim()
                val opened = openedPicker.toInstantOrNow()

                if (existing is InvestmentHolder.Multiple) {
                    existing.copy(name = name, opened = opened, fiscality = Fiscality(taxes.toList()))
                } else if (existing is InvestmentHolder.Single) {
                    // Keep the Single type semantics: a Single holder uses its investment's name,
                    // so editing it here produces a Multiple instead.
                    InvestmentHolder.Multiple(
                        id = existing.id,
                        name = name,
                        opened = opened,
                        fiscality = Fiscality(taxes.toList()),
                        investments = existing.investments
                    )
                } else {
                    InvestmentHolder.Multiple(
                        id = UUID.randomUUID(),
                        name = name,
                        opened = opened,
                        fiscality = Fiscality(taxes.toList()),
                        investments = emptyList()
                    )
                }
            } else null
        }
    }

    private fun refreshTaxesList() {
        taxesList.items.clear()
        taxesList.items.addAll(taxes.map { "${it.name}: ${InvestmentSimulator.formatRate(it.rate)}" })
    }
}
