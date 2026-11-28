package investment.dashboard.repository

import jakarta.json.bind.adapter.JsonbAdapter
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Adaptateur JSON-B pour convertir [Instant] en chaîne ISO-8601 et inversement.
 */
class InstantAdapter : JsonbAdapter<Instant, String> {
    override fun adaptToJson(instant: Instant): String = instant.toString()
    override fun adaptFromJson(str: String): Instant = Instant.parse(str)
}

/**
 * Adaptateur JSON-B pour convertir [Duration] en chaîne ISO-8601 et inversement.
 */
class DurationAdapter : JsonbAdapter<Duration, String> {
    override fun adaptToJson(duration: Duration): String = duration.toIsoString()
    override fun adaptFromJson(str: String): Duration = Duration.parse(str)
}
