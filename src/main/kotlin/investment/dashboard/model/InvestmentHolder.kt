package investment.dashboard.model

import jakarta.json.bind.annotation.JsonbCreator
import jakarta.json.bind.annotation.JsonbProperty
import jakarta.json.bind.annotation.JsonbSubtype
import jakarta.json.bind.annotation.JsonbTypeInfo
import java.util.UUID
import kotlin.time.Instant

/**
 * Represent an instrument holding one or multiple investment with a specific fiscality
 *
 * @property id Instrument unique identifier
 * @property name Instrument name
 * @property amount Invested amount held by the instrument
 * @property opened Date at which the instrument has been created
 * @property fiscality Specific fiscality applied to the investment
 * @property investments Investments held by the instrument
 */
@JsonbTypeInfo(
    key = "@type",
    value = [
        JsonbSubtype("single", InvestmentHolder.Single::class),
        JsonbSubtype("multiple", InvestmentHolder.Multiple::class)
    ]
)
sealed interface InvestmentHolder {

    val id: UUID

    val name: String

    val amount: Int

    val opened: Instant

    val fiscality: Fiscality

    val investments: List<Investment>

    data class Single @JsonbCreator constructor(
        @JsonbProperty("fiscality") override val fiscality: Fiscality,
        @JsonbProperty("investment") val investment: Investment,
    ) : InvestmentHolder {

        override val id: UUID by investment::id
        override val name: String by investment::name
        override val amount: Int by investment::amount
        override val opened: Instant by investment::date
        override val investments: List<Investment>
            get() = listOf(investment)
    }

    data class Multiple @JsonbCreator constructor(
        @JsonbProperty("id") override val id: UUID,
        @JsonbProperty("name") override val name: String,
        @JsonbProperty("opened") override val opened: Instant,
        @JsonbProperty("fiscality") override val fiscality: Fiscality,
        @JsonbProperty("investments") override val investments: List<Investment>
    ) : InvestmentHolder {

        override val amount: Int
            get() = investments.sumOf(Investment::amount)
    }
}