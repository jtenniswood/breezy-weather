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
import org.breezyweather.sources.openmeteo.json.OpenMeteoFlightCurrent
import org.breezyweather.sources.openmeteo.json.OpenMeteoFlightForecast
import org.breezyweather.sources.openmeteo.json.OpenMeteoFlightHourly
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FlightWeatherTest {

    private val avata = DroneModel.Avata2
    private val calm = FlightWeather(
        time = 60_000L,
        wind10m = 2.0,
        wind80m = 7.0,
        wind120m = 7.0,
        gusts10m = 5.0,
        weatherCode = 0,
        precipitation = 0.0
    )

    @Test
    fun windCautionUsesAltitudeAndSurfaceGusts() {
        assertEquals(WindStatus.BelowCaution, calm.windStatus(avata))
        assertEquals(WindStatus.Caution, calm.copy(wind80m = 8.0).windStatus(avata))
        assertEquals(WindStatus.Caution, calm.copy(wind120m = 8.0).windStatus(avata))
        assertEquals(WindStatus.AtLimit, calm.copy(gusts10m = 10.7).windStatus(avata))
    }

    @Test
    fun missingWindDoesNotSuppressAKnownLimit() {
        val incomplete = calm.copy(wind80m = null)
        assertTrue(incomplete.windIncomplete)
        assertEquals(WindStatus.Incomplete, incomplete.windStatus(avata))
        assertEquals(WindStatus.AtLimit, incomplete.copy(wind120m = 11.0).windStatus(avata))
        assertEquals(WindStatus.AtLimit, calm.copy(wind10m = null, wind80m = 10.7).windStatus(avata))
    }

    @Test
    fun flagsFogAndPrecipitationEvenWhenOtherFieldsAreMissing() {
        assertEquals(false, calm.adverseWeather)
        assertEquals(true, calm.copy(weatherCode = 45, precipitation = null).adverseWeather)
        assertEquals(true, calm.copy(weatherCode = null, precipitation = 0.2).adverseWeather)
        assertNull(calm.copy(precipitation = null).adverseWeather)
    }

    @Test
    fun favourableWeatherRequiresCompleteCurrentData() {
        assertEquals(FlightAssessment.Favourable, calm.assessFlight(avata))
        assertEquals(FlightAssessment.Unknown, (null as FlightWeather?).assessFlight(avata))
        assertEquals(FlightAssessment.Unknown, calm.copy(wind120m = null).assessFlight(avata))
        assertEquals(FlightAssessment.Unknown, calm.copy(weatherCode = null).assessFlight(avata))
    }

    @Test
    fun knownHazardsTakePrecedenceOverIncompleteData() {
        assertEquals(FlightAssessment.Caution, calm.copy(wind120m = 8.0, gusts10m = null).assessFlight(avata))
        assertEquals(FlightAssessment.WindLimit, calm.copy(gusts10m = 10.7, precipitation = null).assessFlight(avata))
        assertEquals(FlightAssessment.AdverseWeather, calm.copy(weatherCode = 45, wind120m = null).assessFlight(avata))
        assertEquals(FlightAssessment.AdverseWeather, calm.copy(weatherCode = 95, wind120m = 9.0).assessFlight(avata))
    }

    @Test
    fun selectedDroneChangesAssessmentForSameForecast() {
        val forecast = calm.copy(wind120m = 7.0)
        assertEquals(FlightAssessment.Favourable, forecast.assessFlight(avata))
        assertEquals(FlightAssessment.Caution, forecast.assessFlight(DroneModel.Neo))
        assertEquals(FlightAssessment.WindLimit, forecast.assessFlight(DroneModel.AgrasT55))
        assertEquals(FlightAssessment.Unknown, forecast.assessFlight(DroneModel.AgrasT200))
    }

    @Test
    fun olderPreferencesDefaultToAvata2() {
        assertEquals(avata, DroneModel.fromPreference(null))
        assertEquals(avata, DroneModel.fromPreference("removedModel"))
        assertEquals(DroneModel.Matrice5T, DroneModel.fromPreference(DroneModel.Matrice5T.name))
        assertEquals(8.0, requireNotNull(avata.cautionWind), 0.001)
    }

    @Test
    fun filtersStaleCurrentAndKeepsHourlyReadings() {
        val forecast = OpenMeteoFlightForecast(
            current = OpenMeteoFlightCurrent(time = 10_000L),
            hourly = OpenMeteoFlightHourly(time = listOf(10_000L, 14_400L, 100_000L))
        )
        assertEquals(10_000L, forecast.currentForFlight(10_500L)?.time)
        assertNull(forecast.currentForFlight(11_001L))
        val hours = forecast.flightHours()
        assertEquals(listOf(10_000L, 14_400L, 100_000L), hours.map { it.time })
        assertTrue(hours.all { it.windIncomplete })
    }
}
