package investment.dashboard.ui

import javafx.scene.control.DatePicker
import javafx.util.StringConverter
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

/** Display/entry date format for the user: DD/MM/YYYY. */
val DISPLAY_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/**
 * Formats an [Instant] as a displayable `DD/MM/YYYY` date (UTC time ignored).
 */
fun Instant.toDisplayDate(): String =
    toJavaInstant().atZone(ZoneOffset.UTC).format(DISPLAY_DATE_FORMATTER)

/**
 * Converts an [Instant] to a [LocalDate] (UTC day).
 */
fun Instant.toLocalDateUtc(): LocalDate =
    toJavaInstant().atZone(ZoneOffset.UTC).toLocalDate()

/**
 * Creates an editable [DatePicker] in `DD/MM/YYYY` format with a dropdown calendar.
 *
 * @param initial Initial date (null = today)
 */
fun datePicker(initial: Instant? = null): DatePicker =
    DatePicker(initial?.toLocalDateUtc() ?: LocalDate.now(ZoneOffset.UTC)).apply {
        isEditable = true
        editor.promptText = "DD/MM/YYYY"
        converter = object : StringConverter<LocalDate>() {
            override fun toString(date: LocalDate?): String =
                date?.format(DISPLAY_DATE_FORMATTER) ?: ""

            override fun fromString(text: String): LocalDate =
                if (text.isBlank()) {
                    LocalDate.now(ZoneOffset.UTC)
                } else {
                    LocalDate.parse(text.trim(), DISPLAY_DATE_FORMATTER)
                }
        }
    }

/**
 * [DatePicker] value converted to an [Instant] (midnight UTC); today if empty.
 */
fun DatePicker.toInstantOrNow(): Instant =
    (value ?: LocalDate.now(ZoneOffset.UTC))
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toKotlinInstant()
