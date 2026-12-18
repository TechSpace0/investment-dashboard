package investment.dashboard.ui

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Precision (significant digits) used for [BigDecimal] divisions.
 *
 * Kotlin's `/` operator on BigDecimal divides at the preferred scale
 * (this.scale - divisor.scale): `BigDecimal("30") / BigDecimal(100)` yields 0,
 * `BigDecimal("18.6") / BigDecimal(100)` yields 0.2. We therefore divide
 * explicitly with a [MathContext] of 5 significant digits, enough for rates.
 */
val BD_DIVISION_PRECISION = MathContext(5)

/** Divides two [BigDecimal] with a controlled precision (see [BD_DIVISION_PRECISION]). */
internal fun BigDecimal.divPrecise(other: BigDecimal): BigDecimal = divide(other, BD_DIVISION_PRECISION)

/** Converts a entered percentage (e.g. "18.6") into a coefficient (0.186). */
internal fun percentToRate(percent: BigDecimal): BigDecimal = percent.divPrecise(BigDecimal(100))

/**
 * Parses an amount entered in euros ("1 234,56") into centimes, without rounding error.
 * Returns null if the input is invalid.
 */
internal fun euroToCentimes(text: String): Int? =
    text.trim().replace(',', '.').toBigDecimalOrNull()
        ?.multiply(BigDecimal(100))
        ?.setScale(0, RoundingMode.HALF_UP)
        ?.toInt()
