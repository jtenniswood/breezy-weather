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
import androidx.compose.foundation.layout.heightIn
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
import org.breezyweather.domain.weather.model.drawableArrow
import org.breezyweather.ui.common.charts.compose.BreezyLineChart
import org.breezyweather.ui.common.charts.compose.IconCartesianMarker
import org.breezyweather.ui.common.charts.compose.TimeTopAxisItemPlacer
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
    listener: CartesianMarkerVisibilityListener? = null,
    timeRange: LongRange? = null,
    modifier: Modifier = Modifier,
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
        Text(
            text = stringResource(R.string.flight_weather_hourly_unavailable),
            modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)
        )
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
    val compact = timeRange != null
    val mappedHours = remember(hours, compact) {
        if (compact) emptyMap() else hours.associateBy { it.time * 1_000 }
    }
    val description = stringResource(
        if (compact) R.string.flight_weather_preview_description else R.string.flight_weather_chart_description
    )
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
        markerEnabled = !compact,
        timeRange = timeRange,
        bottomAxisItemPlacer = if (compact) {
            remember(hours) {
                TimeTopAxisItemPlacer(
                    hours.filterIndexed { index, _ -> index % 6 == 5 }.map { it.time * 1_000 }.toImmutableList()
                )
            }
        } else {
            null
        },
        chartHeight = if (compact) 152.dp else null,
        lineThickness = if (compact) 2.5.dp else 5.dp,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = description }
    )
}
