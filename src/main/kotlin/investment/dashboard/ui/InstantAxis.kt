package investment.dashboard.ui

import javafx.scene.chart.Axis
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.time.toJavaInstant

/**
 * Axe personnalisé JavaFX pour afficher des [Instant] (dates) sur un graphique.
 *
 * @param range Plage initiale de l'axe
 * @param formatter Formateur pour les labels des ticks
 */
class InstantAxis(
    range: ClosedRange<Instant>,
    private val formatter: DateTimeFormatter
) : Axis<Instant>() {

    private var range: Range = Range(range, 1.0)

    override fun autoRange(length: Double): Any {
        val start = range.start
        val end = range.endInclusive
        return Range(start..end, length)
    }

    override fun setRange(range: Any, animate: Boolean) {
        this.range = range as Range
    }

    /**
     * Met à jour la plage de l'axe publiquement.
     */
    fun updateRange(newRange: ClosedRange<Instant>, length: Double = range.length) {
        this.range = Range(newRange, length)
    }

    override fun getRange(): Any = range

    override fun getZeroPosition(): Double = 0.0

    override fun getDisplayPosition(value: Instant): Double {
        return toNumericValue(value) * range.length
    }

    override fun getValueForDisplay(displayPosition: Double): Instant {
        return toRealValue(displayPosition / range.length)
    }

    override fun isValueOnAxis(value: Instant): Boolean = value in range

    override fun toNumericValue(value: Instant): Double {
        val total = (range.endInclusive - range.start)
        val diff = (value - range.start)
        return if (total == Duration.ZERO) 0.0 else diff / total
    }

    override fun toRealValue(value: Double): Instant {
        return range.start + (range.endInclusive - range.start) * value
    }

    override fun calculateTickValues(length: Double, range: Any): List<Instant> {
        val r = range as Range
        val tickCount = (length / 100.0).toInt().coerceAtLeast(1)
        return (0..tickCount).map { i ->
            r.start + (r.endInclusive - r.start) * (i.toDouble() / tickCount)
        }
    }

    override fun getTickMarkLabel(value: Instant): String {
        return formatter.format(value.toJavaInstant().atZone(ZoneId.systemDefault()))
    }

    /**
     * Plage de l'axe avec sa longueur d'affichage.
     */
    data class Range(val range: ClosedRange<Instant>, val length: Double) {
        val start: Instant by range::start
        val endInclusive: Instant by range::endInclusive

        operator fun contains(value: Instant): Boolean = range.contains(value)
    }
}
