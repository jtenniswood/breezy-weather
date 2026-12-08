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

package org.breezyweather.sources.openmeteo.json

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OpenMeteoFlightForecast(
    val current: OpenMeteoFlightCurrent? = null,
    val hourly: OpenMeteoFlightHourly? = null,
)

@Serializable
data class OpenMeteoFlightCurrent(
    val time: Long,
    @SerialName("wind_speed_10m") val wind10m: Double? = null,
    @SerialName("wind_speed_80m") val wind80m: Double? = null,
    @SerialName("wind_speed_120m") val wind120m: Double? = null,
    @SerialName("wind_gusts_10m") val gusts10m: Double? = null,
    @SerialName("wind_direction_10m") val direction10m: Int? = null,
    @SerialName("weather_code") val weatherCode: Int? = null,
    val precipitation: Double? = null,
)

@Serializable
data class OpenMeteoFlightHourly(
    val time: List<Long> = emptyList(),
    @SerialName("wind_speed_10m") val wind10m: List<Double?> = emptyList(),
    @SerialName("wind_speed_80m") val wind80m: List<Double?> = emptyList(),
    @SerialName("wind_speed_120m") val wind120m: List<Double?> = emptyList(),
    @SerialName("wind_gusts_10m") val gusts10m: List<Double?> = emptyList(),
    @SerialName("wind_direction_10m") val direction10m: List<Int?> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
)
