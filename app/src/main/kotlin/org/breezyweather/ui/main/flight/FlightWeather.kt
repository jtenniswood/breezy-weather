/*
 * This file is part of Breezy Weather.
 *
 * Breezy Weather is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by the
 * Free Software Foundation, version 3 of the License.
 *
 * Breezy Weather is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public
 * License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Breezy Weather. If not, see <https://www.gnu.org/licenses/>.
 */

package org.breezyweather.ui.main.flight

import org.breezyweather.domain.settings.DroneModel
import org.breezyweather.sources.openmeteo.json.OpenMeteoFlightForecast

private const val FORECAST_SECONDS = 24 * 60 * 60
private const val CURRENT_MAX_AGE_SECONDS = 15 * 60L
private val adverseWeatherCodes = setOf(
    45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99
)

internal enum class WindStatus {
    BelowCaution,
    Caution,
    AtLimit,
    Incomplete,
}

internal enum class FlightAssessment {
    Favourable,
    Caution,
    WindLimit,
    AdverseWeather,
    Unknown,
}

internal data class FlightWeather(
    val time: Long,
    val wind10m: Double?,
    val wind80m: Double?,
    val wind120m: Double?,
    val gusts10m: Double?,
    val weatherCode: Int?,
    val precipitation: Double?,
    val direction10m: Int? = null,
) {
    val wind60m: Double?
        get() = if (wind10m != null && wind80m != null) {
            wind10m + (wind80m - wind10m) * (50.0 / 70.0)
        } else {
            null
        }

    fun windStatus(drone: DroneModel): WindStatus {
        val peak = listOfNotNull(wind10m, wind60m, wind120m, gusts10m).maxOrNull()
        return windStatusForSpeed(peak, drone, incomplete = windIncomplete)
    }

    val windIncomplete: Boolean
        get() = wind10m == null || wind60m == null || wind120m == null || gusts10m == null

    val adverseWeather: Boolean?
        get() = when {
            precipitation != null && precipitation > 0.0 -> true
            weatherCode in adverseWeatherCodes -> true
            weatherCode != null && weatherCode in 0..3 && precipitation != null -> false
            else -> null
        }
}

internal fun FlightWeather?.assessFlight(drone: DroneModel): FlightAssessment {
    if (this == null) return FlightAssessment.Unknown
    val status = windStatus(drone)
    val weather = adverseWeather
    return when {
        status == WindStatus.AtLimit -> FlightAssessment.WindLimit
        weather == true -> FlightAssessment.AdverseWeather
        status == WindStatus.Caution -> FlightAssessment.Caution
        status == WindStatus.Incomplete || weather == null -> FlightAssessment.Unknown
        else -> FlightAssessment.Favourable
    }
}

internal fun OpenMeteoFlightForecast.currentForFlight(now: Long): FlightWeather? = current
    ?.takeIf { now - it.time in 0L..CURRENT_MAX_AGE_SECONDS }
    ?.let {
        FlightWeather(
            time = it.time,
            wind10m = it.wind10m,
            wind80m = it.wind80m,
            wind120m = it.wind120m,
            gusts10m = it.gusts10m,
            weatherCode = it.weatherCode,
            precipitation = it.precipitation,
            direction10m = it.direction10m
        )
    }

internal fun OpenMeteoFlightForecast.hoursForFlight(now: Long): List<FlightWeather> =
    flightHours().filter { it.time > now && it.time <= now + FORECAST_SECONDS }

internal fun OpenMeteoFlightForecast.flightHours(): List<FlightWeather> {
    val hours = hourly ?: return emptyList()
    return hours.time.mapIndexed { index, time ->
        FlightWeather(
            time,
            hours.wind10m.getOrNull(index),
            hours.wind80m.getOrNull(index),
            hours.wind120m.getOrNull(index),
            hours.gusts10m.getOrNull(index),
            hours.weatherCode.getOrNull(index),
            hours.precipitation.getOrNull(index),
            hours.direction10m.getOrNull(index)
        )
    }
}

internal fun windStatusForSpeed(
    speed: Double?,
    drone: DroneModel,
    incomplete: Boolean = speed == null,
): WindStatus {
    val limit = drone.windLimit ?: return WindStatus.Incomplete
    val caution = requireNotNull(drone.cautionWind)
    return when {
        speed != null && speed >= limit -> WindStatus.AtLimit
        speed != null && speed >= caution -> WindStatus.Caution
        incomplete -> WindStatus.Incomplete
        else -> WindStatus.BelowCaution
    }
}
