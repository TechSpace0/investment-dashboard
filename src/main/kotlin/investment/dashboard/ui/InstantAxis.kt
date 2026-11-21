package investment.dashboard.ui

import javafx.scene.chart.Axis
import java.time.format.DateTimeFormatter
import kotlin.time.Instant
import kotlin.time.toJavaInstant

class InstantAxis(
    range: ClosedRange<Instant>,
    private val formatter: DateTimeFormatter
) : Axis<Instant>() {

    private var range: Range = Range(range, 1.0)

    override fun autoRange(length: Double): Any {
        val start = Instant.parse("2026-10-01T00:00:00Z")
        val end = Instant.parse("2026-10-31T00:00:00Z")

        return Range(start..end, length)
    }

    override fun setRange(range: Any, animate: Boolean) {
        this.range = range as Range
    }

    override fun getRange(): Any {
        return range
    }

    override fun getZeroPosition(): Double {
        return 0.0
    }

    override fun getDisplayPosition(value: Instant): Double {
        return toNumericValue(value) * range.length
    }

    override fun getValueForDisplay(displayPosition: Double): Instant {
        return toRealValue(displayPosition / range.length)
    }

    override fun isValueOnAxis(value: Instant): Boolean {
        return value in range
    }

    override fun toNumericValue(value: Instant): Double {
        return (value - range.start) / (range.end - range.start)
    }

    override fun toRealValue(value: Double): Instant {
        return range.start + (range.end - range.start) * value
    }

    override fun calculateTickValues(length: Double, range: Any): List<Instant> {
        val range = range as Range
        val tickCount = (length / 100.0).toInt()

        return (0..tickCount).map { i -> range.start + (range.end - range.start) * i }
    }

    override fun getTickMarkLabel(value: Instant): String {
        return formatter.format(value.toJavaInstant())
    }

    private data class Range(val range: ClosedRange<Instant>, val length: Double) {

        val start by range::start
        val end by range::endInclusive

        operator fun contains(value: Instant): Boolean {
            return range.contains(value)
        }
    }
}