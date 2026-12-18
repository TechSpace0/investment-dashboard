package investment.dashboard.model

import jakarta.json.bind.annotation.JsonbCreator
import jakarta.json.bind.annotation.JsonbProperty
import java.util.*
import kotlin.time.Instant

/**
 * Represents a point in the valuation history of an [Investment].
 *
 * Keeps track over time of the actual value of an investment line
 * (entered manually or reconstructed from a bank statement) and of the
 * capital actually invested at that date, in order to deduce
 * the gain directly on the line: gains = value - invested.
 *
 * @property date Date at which the valuation was observed
 * @property value Total value of the line at that date (in centimes)
 * @property invested Net capital invested at that date (in centimes, excluding gains)
 * @property note Operation label or free-form comment (optional)
 */
data class ValuationPoint @JsonbCreator constructor(
    @JsonbProperty("date") val date: Instant,
    @JsonbProperty("value") val value: Int,
    @JsonbProperty("invested") val invested: Int,
    @JsonbProperty("note") val note: String? = null
) {

    /** Gains observed at that date (in centimes): value - invested */
    val gains: Int
        get() = value - invested
}

/**
 * Valuation history of an [Investment], identified by its id.
 *
 * @property investmentId Id of the investment concerned
 * @property points Chronological valuation points
 */
data class InvestmentValuation @JsonbCreator constructor(
    @JsonbProperty("investment_id") val investmentId: UUID,
    @JsonbProperty("points") val points: List<ValuationPoint>
)
