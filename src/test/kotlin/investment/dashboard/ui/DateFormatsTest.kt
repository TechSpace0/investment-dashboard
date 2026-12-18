package investment.dashboard.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.time.Instant

class DateFormatsTest {

    @Test
    fun `toDisplayDate should format as DD-MM-YYYY`() {
        assertEquals("28/11/2026", Instant.parse("2026-11-28T00:00:00Z").toDisplayDate())
        assertEquals("01/01/2017", Instant.parse("2017-01-01T00:00:00Z").toDisplayDate())
        // A non-midnight time is reduced to the UTC day
        assertEquals("28/11/2026", Instant.parse("2026-11-28T23:30:00Z").toDisplayDate())
    }

    @Test
    fun `toLocalDateUtc should give the UTC day`() {
        assertEquals(LocalDate.of(2026, 11, 28), Instant.parse("2026-11-28T15:00:00Z").toLocalDateUtc())
    }

    @Test
    fun `DISPLAY_DATE_FORMATTER should parse DD-MM-YYYY`() {
        assertEquals(LocalDate.of(2026, 11, 28), LocalDate.parse("28/11/2026", DISPLAY_DATE_FORMATTER))
    }
}
