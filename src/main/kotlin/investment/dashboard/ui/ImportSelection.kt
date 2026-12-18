package investment.dashboard.ui

import java.util.*

/**
 * Result of the bank statement / operations import dialogs.
 *
 * @property existingHolderId Existing holder to update, or null to create a new one
 * @property newHolderName Name of the new holder (when [existingHolderId] is null)
 * @property knownCurrentValue Known current value of the account in centimes (optional),
 * used to recalibrate a partial statement
 */
data class ImportSelection(
    val existingHolderId: UUID?,
    val newHolderName: String,
    val knownCurrentValue: Int?
)
