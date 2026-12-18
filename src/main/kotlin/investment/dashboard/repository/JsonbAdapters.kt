package investment.dashboard.repository

import jakarta.json.bind.adapter.JsonbAdapter
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * JSON-B adapter to convert [Instant] to an ISO-8601 string and back.
 */
class InstantAdapter : JsonbAdapter<Instant, String> {
    override fun adaptToJson(instant: Instant): String = instant.toString()
    override fun adaptFromJson(str: String): Instant = Instant.parse(str)
}

/**
 * JSON-B adapter to convert [Duration] to an ISO-8601 string and back.
 */
class DurationAdapter : JsonbAdapter<Duration, String> {
    override fun adaptToJson(duration: Duration): String = duration.toIsoString()
    override fun adaptFromJson(str: String): Duration = Duration.parse(str)
}
