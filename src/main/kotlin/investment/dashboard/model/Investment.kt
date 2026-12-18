package investment.dashboard.model

import jakarta.json.bind.annotation.JsonbCreator
import jakarta.json.bind.annotation.JsonbProperty
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Represent an investment
 *
 * @property id Unique investment identifier
 * @property name Investment name
 * @property amount Invested amount in centimes
 * @property date Date at which the investment is performed
 * @property start Date from which investment start to produce interest
 * @property interestRate Coefficient to apply to [amount] to deduce interest generated each year
 * @property symbol Optional stock code (Yahoo ticker e.g. "AI.PA", or ISIN) for price updates
 */
data class Investment @JsonbCreator constructor(
    @JsonbProperty("id") val id: UUID,
    @JsonbProperty("name") val name: String,
    @JsonbProperty("amount") val amount: Int,
    @JsonbProperty("date") val date: Instant,
    @JsonbProperty("start") val start: Instant,
    @JsonbProperty("duration") val duration: Duration,
    @JsonbProperty("interest_rate") val interestRate: BigDecimal,
    @JsonbProperty("symbol") val symbol: String? = null,
)
