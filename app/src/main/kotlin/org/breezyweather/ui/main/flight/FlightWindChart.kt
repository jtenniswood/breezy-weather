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

import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerVisibilityListener
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import org.breezyweather.R
import org.breezyweather.common.extensions.toBitmap
import org.breezyweather.domain.settings.DroneModel
import org.breezyweather.domain.weather.model.drawableArrow
import org.breezyweather.ui.common.charts.compose.BreezyLineChart
import org.breezyweather.ui.common.charts.compose.IconCartesianMarker
import java.util.Date
import kotlin.math.ceil

internal enum class WindSeries(val label: Int, val value: (FlightWeather) -> Double?) {
    Surface(R.string.flight_weather_height_10m, FlightWeather::wind10m),
    Mid(R.string.flight_weather_height_60m, FlightWeather::wind60m),
    High(R.string.flight_weather_height_120m, FlightWeather::wind120m),
    Gusts(R.string.flight_weather_gusts_10m, FlightWeather::gusts10m),
}

@Composable
internal fun flightChartColours(): Map<WindSeries, Color> {
    val scheme = MaterialTheme.colorScheme
    return mapOf(
        WindSeries.Surface to scheme.primary,
        WindSeries.Mid to if (scheme.surface.luminance() < 0.5f) Color(0xFF7EDAC2) else Color(0xFF007C68),
        WindSeries.High to scheme.tertiary,
        WindSeries.Gusts to scheme.onSurfaceVariant
    )
}

@Composable
internal fun ChartLegend(colours: Map<WindSeries, Color>) {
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
internal fun FlightChart(
    location: Location,
    day: Date,
    hours: List<FlightWeather>,
    colours: Map<WindSeries, Color>,
    drone: DroneModel,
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
    val maxY = ceil(maxOf(10.0, highest, (drone.windLimit ?: 0.0) + 1.0) / 5.0) * 5.0
    val iconSize = with(LocalDensity.current) { IconCartesianMarker.DEFAULT_ICON_SIZE.roundToPx() }
    val mappedHours = remember(hours) { hours.associateBy { it.time * 1_000 } }
    val description = stringResource(R.string.flight_weather_chart_description)
    val limit = drone.windLimit
    val referenceLines = if (limit != null) {
        val caution = requireNotNull(drone.cautionWind)
        persistentMapOf(
            caution to stringResource(R.string.flight_weather_plot_caution, caution),
            limit to stringResource(R.string.flight_weather_plot_limit, limit)
        )
    } else {
        persistentMapOf()
    }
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
        trendHorizontalLines = referenceLines,
        showReferenceLines = true,
        fillFirstSeries = false,
        markerVisibilityListener = listener,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description }
    )
}
