package investment.dashboard.ui

import investment.dashboard.model.Fiscality
import investment.dashboard.model.Investment
import investment.dashboard.model.InvestmentHolder
import javafx.geometry.Insets
import javafx.scene.control.*
import javafx.scene.layout.GridPane
import javafx.scene.layout.VBox
import javafx.stage.Modality
import javafx.stage.Stage
import java.math.BigDecimal
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Boîte de dialogue pour créer ou modifier un [InvestmentHolder].
 */
class InvestmentHolderDialog(
    owner: Stage,
    private val existing: InvestmentHolder? = null
) : Dialog<InvestmentHolder>() {

    private val nameField = TextField(existing?.name ?: "")
    private val openedField = TextField(existing?.opened?.toString() ?: Clock.System.now().toString())
    private val taxNameField = TextField("")
    private val taxRateField = TextField("")
    private val taxesList = ListView<String>()

    private val taxes = mutableListOf<Fiscality.Tax>()

    init {
        title = if (existing == null) "New Investment Holder" else "Edit Investment Holder"
        headerText = if (existing == null) "Create a new investment holder" else "Edit ${existing.name}"
        initOwner(owner)
        initModality(Modality.APPLICATION_MODAL)

        // Pré-remplir les taxes si édition
        existing?.fiscality?.taxes?.let { taxes.addAll(it) }
        refreshTaxesList()

        val grid = GridPane().apply {
            hgap = 10.0
            vgap = 10.0
            padding = Insets(20.0)

            add(Label("Name:"), 0, 0)
            add(nameField, 1, 0)
            add(Label("Opened (ISO-8601):"), 0, 1)
            add(openedField, 1, 1)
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
                                    val rate = BigDecimal(rateStr) / BigDecimal(100)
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

        setResultConverter { buttonType ->
            if (buttonType == ButtonType.OK) {
                val name = nameField.text.trim()
                val opened = try { Instant.parse(openedField.text.trim()) } catch (e: Exception) { Clock.System.now() }

                if (existing is InvestmentHolder.Multiple) {
                    existing.copy(name = name, opened = opened, fiscality = Fiscality(taxes.toList()))
                } else if (existing is InvestmentHolder.Single) {
                    // Garder le type Single, mais on ne peut pas changer son nom ici directement
                    // car Single utilise le nom de l'investissement. On crée un Multiple à la place.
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
                        name = name.ifEmpty { "New Holder" },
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
        taxesList.items.addAll(taxes.map { "${it.name}: ${it.rate.multiply(BigDecimal(100))}%" })
    }
}

/**
 * Boîte de dialogue pour créer ou modifier un [Investment].
 */
class InvestmentDialog(
    owner: Stage,
    private val holderId: UUID,
    private val existing: Investment? = null
) : Dialog<Investment>() {

    private val nameField = TextField(existing?.name ?: "")
    private val amountField = TextField(existing?.amount?.let { (it / 100.0).toString() } ?: "")
    private val dateField = TextField(existing?.date?.toString() ?: Clock.System.now().toString())
    private val startField = TextField(existing?.start?.toString() ?: Clock.System.now().toString())
    private val rateField = TextField(existing?.interestRate?.multiply(BigDecimal(100))?.toPlainString() ?: "")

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
            add(Label("Date (ISO-8601):"), 0, 2)
            add(dateField, 1, 2)
            add(Label("Start (ISO-8601):"), 0, 3)
            add(startField, 1, 3)
            add(Label("Interest Rate (%):"), 0, 4)
            add(rateField, 1, 4)
        }

        dialogPane.content = grid
        dialogPane.buttonTypes.addAll(ButtonType.OK, ButtonType.CANCEL)

        setResultConverter { buttonType ->
            if (buttonType == ButtonType.OK) {
                val name = nameField.text.trim().ifEmpty { "Unnamed" }
                val amountEuros = amountField.text.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
                val amountCentimes = (amountEuros * 100).toInt()
                val date = try { Instant.parse(dateField.text.trim()) } catch (e: Exception) { Clock.System.now() }
                val start = try { Instant.parse(startField.text.trim()) } catch (e: Exception) { date }
                val rateStr = rateField.text.trim().replace(',', '.')
                val rate = try { BigDecimal(rateStr) / BigDecimal(100) } catch (e: Exception) { BigDecimal.ZERO }

                Investment(
                    id = existing?.id ?: UUID.randomUUID(),
                    name = name,
                    amount = amountCentimes,
                    date = date,
                    start = start,
                    duration = existing?.duration ?: Duration.INFINITE,
                    interestRate = rate
                )
            } else null
        }
    }
}
