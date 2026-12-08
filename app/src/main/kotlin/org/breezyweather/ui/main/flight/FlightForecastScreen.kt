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
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import breezyweather.domain.location.model.Location
import breezyweather.domain.weather.model.Wind
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerVisibilityListener
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.breezyweather.R
import org.breezyweather.common.extensions.toBitmap
import org.breezyweather.common.extensions.toTimezoneSpecificHour
import org.breezyweather.domain.weather.model.drawableArrow
import org.breezyweather.sources.openmeteo.OpenMeteoService
import org.breezyweather.ui.common.charts.compose.BreezyLineChart
import org.breezyweather.ui.common.charts.compose.IconCartesianMarker
import org.breezyweather.ui.common.widgets.Material3Scaffold
import org.breezyweather.ui.common.widgets.insets.BWCenterAlignedTopAppBar
import org.breezyweather.ui.details.DailyPagerIndicator
import java.util.Date
import kotlin.math.ceil

@Composable
internal fun FlightForecastScreen(location: Location, source: OpenMeteoService, onBack: () -> Unit) {
    var hours by remember { mutableStateOf<List<FlightWeather>?>(null) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(location, attempt) {
        hours = null
        hours = try {
            source.requestFlightWeather(location.latitude, location.longitude, multiDay = true).flightHours()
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
                else -> FlightDays(location, forecast)
            }
        }
    }
}

@Composable
private fun FlightDays(location: Location, hours: List<FlightWeather>) {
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
            FlightDay(location, day, days.getValue(day))
        }
    }
}

private enum class WindSeries(val label: Int, val value: (FlightWeather) -> Double?) {
    Surface(R.string.flight_weather_height_10m, FlightWeather::wind10m),
    Mid(R.string.flight_weather_height_60m, FlightWeather::wind60m),
    High(R.string.flight_weather_height_120m, FlightWeather::wind120m),
    Gusts(R.string.flight_weather_gusts_10m, FlightWeather::gusts10m),
}

@Composable
private fun FlightDay(location: Location, day: Date, hours: List<FlightWeather>) {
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
    val selected = active
    val colours = flightChartColours()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(dimensionResource(R.dimen.normal_margin)),
        verticalArrangement = Arrangement.spacedBy(spacing)
    ) {
        item {
            val displayed = selected?.let(::listOf) ?: hours
            val peaks = WindSeries.entries.filter { it != WindSeries.Gusts }.mapNotNull { series ->
                displayed.mapNotNull(series.value).maxOrNull()?.let { series to it }
            }
            val peak = peaks.maxByOrNull { it.second }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                PeakReading(
                    label = selected?.let { timeFormat.format(Date(it.time * 1_000)) }
                        ?: stringResource(R.string.flight_weather_peak_wind),
                    value = peak?.second,
                    subtitle = peak?.let {
                        stringResource(R.string.flight_weather_at_height, stringResource(it.first.label))
                    },
                    modifier = Modifier.weight(1f)
                )
                PeakReading(
                    label = stringResource(
                        if (selected ==
                            null
                        ) {
                            R.string.flight_weather_peak_gusts
                        } else {
                            R.string.flight_weather_gusts_short
                        }
                    ),
                    value = displayed.mapNotNull(FlightWeather::gusts10m).maxOrNull(),
                    subtitle = stringResource(
                        R.string.flight_weather_at_height,
                        stringResource(R.string.flight_weather_height_10m)
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            ChartLegend(colours)
        }
        item {
            FlightChart(location, day, hours, mappedHours, colours, listener)
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (selected != null) {
                    val assessment = selected.assessFlight()
                    Text(
                        text = stringResource(assessment.detailTitle),
                        color = assessment.detailColor(),
                        style = MaterialTheme.typography.titleSmall
                    )
                } else {
                    val avoid = hours.firstOrNull {
                        val assessment = it.assessFlight()
                        assessment == FlightAssessment.WindLimit || assessment == FlightAssessment.AdverseWeather
                    }
                    val caution = hours.firstOrNull { it.assessFlight() == FlightAssessment.Caution }
                    listOfNotNull(avoid, caution).sortedBy { it.time }.forEach { warning ->
                        val assessment = warning.assessFlight()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                            Text(
                                text = stringResource(assessment.detailTitle),
                                modifier = Modifier.weight(1f),
                                color = assessment.detailColor(),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                timeFormat.format(Date(warning.time * 1_000)),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
        item {
            HorizontalDivider(Modifier.padding(vertical = spacing))
            Text(stringResource(R.string.flight_weather_hourly_readings), style = MaterialTheme.typography.titleMedium)
        }
        item {
            HourlyWindTable(hours, timeFormat)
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

@Composable
private fun PeakReading(label: String, value: Double?, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(speedText(value), style = MaterialTheme.typography.headlineLarge)
            if (value != null) {
                Text(
                    stringResource(R.string.flight_weather_speed_unit),
                    modifier = Modifier.padding(bottom = 4.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        Text(subtitle.orEmpty().ifEmpty { " " }, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun flightChartColours(): Map<WindSeries, Color> {
    val scheme = MaterialTheme.colorScheme
    return mapOf(
        WindSeries.Surface to scheme.primary,
        WindSeries.Mid to if (scheme.surface.luminance() < 0.5f) Color(0xFF7EDAC2) else Color(0xFF007C68),
        WindSeries.High to scheme.tertiary,
        WindSeries.Gusts to scheme.onSurfaceVariant
    )
}

@Composable
private fun ChartLegend(colours: Map<WindSeries, Color>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.normal_margin)),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for ((series, colour) in colours) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).background(colour, CircleShape))
                Text(stringResource(series.label), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun FlightChart(
    location: Location,
    day: Date,
    hours: List<FlightWeather>,
    mappedHours: Map<Long, FlightWeather>,
    colours: Map<WindSeries, Color>,
    listener: CartesianMarkerVisibilityListener,
) {
    val context = LocalContext.current
    val segments = remember(hours) {
        WindSeries.entries.flatMap { series ->
            val runs = mutableListOf<List<Pair<Long, Double>>>()
            val run = mutableListOf<Pair<Long, Double>>()
            for (hour in hours) {
                val speed = series.value(hour)
                if (speed == null || (run.isNotEmpty() && hour.time * 1_000 - run.last().first != 3_600_000L)) {
                    if (run.size > 1) runs.add(run.toList())
                    run.clear()
                }
                if (speed != null) run.add(hour.time * 1_000 to speed)
            }
            if (run.size > 1) runs.add(run.toList())
            runs.map { series to it }
        }
    }
    if (segments.isEmpty()) {
        Text(stringResource(R.string.flight_weather_hourly_unavailable))
        return
    }
    val producer = remember(day) { CartesianChartModelProducer() }
    LaunchedEffect(segments) {
        producer.runTransaction {
            lineModel {
                for ((_, entries) in segments) {
                    series(entries.map { it.first }, entries.map { it.second })
                }
            }
        }
    }
    val highest = segments.maxOf { (_, points) -> points.maxOf { it.second } }
    val maxY = maxOf(15.0, ceil(highest / 5.0) * 5.0)
    val iconSize = with(LocalDensity.current) { IconCartesianMarker.DEFAULT_ICON_SIZE.roundToPx() }
    val description = stringResource(R.string.flight_weather_chart_description)
    BreezyLineChart(
        location = location,
        modelProducer = producer,
        theDay = day,
        minY = 0.0,
        maxY = maxY,
        endAxisValueFormatter = { _, value, _ -> context.getString(R.string.flight_weather_axis_speed, value) },
        endAxisItemPlacer = remember { VerticalAxis.ItemPlacer.step({ 5.0 }) },
        colors = segments.map { (series, _) ->
            val colour = colours.getValue(series)
            persistentMapOf(0f to colour, maxY.toFloat() to colour)
        }.toImmutableList(),
        topIconValues = remember(mappedHours) {
            mappedHours.filterValues { it.direction10m != null }.keys.toImmutableList()
        },
        topIconTint = MaterialTheme.colorScheme.onSurfaceVariant,
        topIconProvider = remember(mappedHours, iconSize) {
            { timestamp ->
                mappedHours[timestamp]?.direction10m?.let { Wind(degree = it.toDouble()).drawableArrow }
                    ?.let { AppCompatResources.getDrawable(context, it) }
                    ?.mutate()
                    ?.apply { setTintList(null) }
                    ?.toBitmap(iconSize, iconSize)
                    ?.asImageBitmap()
            }
        },
        trendHorizontalLines = persistentMapOf(
            WIND_CAUTION to stringResource(R.string.flight_weather_plot_caution, WIND_CAUTION),
            AVATA_2_WIND_LIMIT to stringResource(R.string.flight_weather_plot_limit, AVATA_2_WIND_LIMIT)
        ),
        showReferenceLines = true,
        fillFirstSeries = false,
        markerVisibilityListener = listener,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description }
    )
}
