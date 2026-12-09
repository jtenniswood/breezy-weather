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

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import breezyweather.domain.location.model.Location
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerVisibilityListener
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.breezyweather.R
import org.breezyweather.common.extensions.toTimezoneSpecificHour
import org.breezyweather.domain.settings.DroneModel
import org.breezyweather.sources.openmeteo.OpenMeteoService
import org.breezyweather.ui.common.widgets.Material3Scaffold
import org.breezyweather.ui.common.widgets.insets.BWCenterAlignedTopAppBar
import org.breezyweather.ui.details.DailyPagerIndicator
import java.util.Date

@Composable
internal fun FlightForecastScreen(
    location: Location,
    source: OpenMeteoService,
    drone: DroneModel,
    onBack: () -> Unit,
) {
    var hours by remember { mutableStateOf<List<FlightWeather>?>(null) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(location, attempt) {
        hours = null
        hours = try {
            val forecast = source.requestFlightWeather(location.latitude, location.longitude, multiDay = true)
            val startOfToday = Date().toTimezoneSpecificHour(location.timeZone, 0).time / 1_000
            forecast.flightHours().filter { it.time >= startOfToday }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    Material3Scaffold(
        topBar = {
            BWCenterAlignedTopAppBar(title = stringResource(R.string.flight_weather_forecast), onBackPressed = onBack)
        }
    ) { insets ->
        val forecast = hours
        Column(Modifier.fillMaxSize().padding(insets)) {
            when {
                forecast == null -> Text(
                    stringResource(R.string.flight_weather_loading),
                    modifier = Modifier.padding(dimensionResource(R.dimen.normal_margin))
                )
                forecast.isEmpty() -> Column(Modifier.padding(dimensionResource(R.dimen.normal_margin))) {
                    Text(stringResource(R.string.flight_weather_unavailable))
                    TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.flight_weather_retry)) }
                }
                else -> FlightDays(location, forecast, drone)
            }
        }
    }
}

@Composable
private fun FlightDays(location: Location, hours: List<FlightWeather>, drone: DroneModel) {
    val days = remember(location.timeZone, hours) {
        hours.sortedBy { it.time }.groupBy { Date(it.time * 1_000).toTimezoneSpecificHour(location.timeZone, 0) }
    }
    val dates = remember(days) { days.keys.toImmutableList() }
    val today = remember(dates, location.timeZone) {
        dates.indexOf(Date().toTimezoneSpecificHour(location.timeZone, 0)).takeIf { it >= 0 }
    }
    val pager = rememberPagerState(initialPage = today ?: 0) { dates.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        DailyPagerIndicator(dates, pager.currentPage, location, { index ->
            scope.launch { pager.animateScrollToPage(index) }
        }, todayIndex = today)
        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { index ->
            val day = dates[index]
            FlightDay(location, day, days.getValue(day), drone)
        }
    }
}

@Composable
private fun FlightDay(location: Location, day: Date, hours: List<FlightWeather>, drone: DroneModel) {
    val context = LocalContext.current
    val spacing = dimensionResource(R.dimen.small_margin)
    val timeFormat = remember(context, location.timeZone) {
        DateFormat.getTimeFormat(context).apply { timeZone = location.timeZone }
    }
    val mappedHours = remember(hours) { hours.associateBy { it.time * 1_000 } }
    var active by remember(hours) { mutableStateOf<FlightWeather?>(null) }
    val listener = remember(mappedHours) {
        object : CartesianMarkerVisibilityListener {
            override fun onShown(marker: CartesianMarker, targets: List<CartesianMarker.Target>) {
                active = targets.firstOrNull()?.let { mappedHours[it.x.toLong()] }
            }

            override fun onUpdated(marker: CartesianMarker, targets: List<CartesianMarker.Target>) {
                onShown(marker, targets)
            }

            override fun onHidden(marker: CartesianMarker) {
                active = null
            }
        }
    }
    val dailyWarnings = remember(hours, drone) {
        val assessments = hours.map { it to it.assessFlight(drone) }
        val avoid = assessments.firstOrNull { (_, assessment) ->
            assessment == FlightAssessment.WindLimit || assessment == FlightAssessment.AdverseWeather
        }
        val caution = assessments.firstOrNull { (_, assessment) -> assessment == FlightAssessment.Caution }
        listOfNotNull(avoid, caution).sortedBy { it.first.time }
    }
    val warnings = active?.let { listOf(it to it.assessFlight(drone)) } ?: dailyWarnings
    val colours = flightChartColours()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(dimensionResource(R.dimen.normal_margin)),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlightChart(location, day, hours, colours, drone, listener)
                ChartLegend(colours)
            }
        }
        if (warnings.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                    warnings.forEach { (reading, assessment) ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                            Text(
                                text = stringResource(assessment.detailTitle),
                                modifier = Modifier.weight(1f),
                                color = assessment.detailColor(),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                timeFormat.format(Date(reading.time * 1_000)),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalDivider()
                Text(
                    stringResource(R.string.flight_weather_hourly_readings),
                    style = MaterialTheme.typography.titleMedium
                )
                HourlyWindTable(hours, timeFormat, drone)
            }
        }
        item {
            Text(stringResource(R.string.flight_weather_chart_source), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private val FlightAssessment.detailTitle: Int
    get() = when (this) {
        FlightAssessment.Favourable -> R.string.flight_weather_favourable
        FlightAssessment.Caution -> R.string.flight_weather_use_caution
        FlightAssessment.WindLimit -> R.string.flight_weather_avoid_wind
        FlightAssessment.AdverseWeather -> R.string.flight_weather_avoid_weather
        FlightAssessment.Unknown -> R.string.flight_weather_check_conditions
    }

@Composable
private fun FlightAssessment.detailColor(): Color = when (this) {
    FlightAssessment.WindLimit, FlightAssessment.AdverseWeather -> MaterialTheme.colorScheme.error
    FlightAssessment.Caution -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.onSurface
}
