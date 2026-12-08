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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.breezyweather.R
import java.text.DateFormat
import java.util.Date

@Composable
internal fun FlightWindPanel(current: FlightWeather?, hours: List<FlightWeather>, timeFormat: DateFormat) {
    var expanded by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    val spacing = dimensionResource(R.dimen.small_margin)
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        FlightVerdict(current.assessFlight())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (current == null) {
                    stringResource(R.string.flight_weather_wind_now)
                } else {
                    stringResource(R.string.flight_weather_wind_now_at, timeFormat.at(current.time))
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall
            )
            IconButton(onClick = { showDetails = true }) {
                Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.flight_weather_details))
            }
        }

        if (current == null) {
            Text(stringResource(R.string.flight_weather_current_unavailable))
        } else {
            CurrentWind(current)
        }

        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.flight_weather_next_24h),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall
            )
            if (hours.isNotEmpty()) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(
                        stringResource(
                            if (expanded) R.string.flight_weather_hide_hours else R.string.flight_weather_show_hours
                        )
                    )
                }
            }
        }
        if (hours.isEmpty()) {
            Text(stringResource(R.string.flight_weather_hourly_unavailable))
        } else {
            WindOutlook(hours, timeFormat)
            if (expanded) HourlyWindTable(hours, timeFormat)
        }
    }

    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            title = { Text(stringResource(R.string.flight_weather_details)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                    Text(stringResource(R.string.flight_weather_limits, WIND_CAUTION, AVATA_2_WIND_LIMIT))
                    Text(stringResource(R.string.flight_weather_outlook_key))
                    Text(stringResource(R.string.flight_weather_source))
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetails = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun CurrentWind(weather: FlightWeather) {
    val spacing = dimensionResource(R.dimen.small_margin)
    Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
        WindTile(R.string.flight_weather_height_10m, weather.wind10m, Modifier.weight(1f))
        WindTile(R.string.flight_weather_height_60m, weather.wind60m, Modifier.weight(1f))
        WindTile(R.string.flight_weather_height_120m, weather.wind120m, Modifier.weight(1f))
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (weather.gusts10m == null) {
                stringResource(R.string.flight_weather_gusts_unavailable)
            } else {
                stringResource(R.string.flight_weather_gusts_value, speedText(weather.gusts10m))
            },
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium
        )
        weather.direction10m?.takeIf { it in 0..360 }?.let { direction ->
            Text(
                text = stringResource(R.string.flight_weather_direction, direction),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
    if (weather.windIncomplete && weather.windStatus != WindStatus.Incomplete) {
        Text(stringResource(R.string.flight_weather_wind_incomplete), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun WindTile(label: Int, speed: Double?, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(dimensionResource(R.dimen.material3_card_list_item_corner_radius))
    val spacing = dimensionResource(R.dimen.small_margin)
    Column(
        modifier = modifier
            .background(scheme.surfaceContainerHigh, shape)
            .padding(spacing * 1.5f),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(stringResource(label), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                speedText(speed),
                modifier = Modifier.alignByBaseline(),
                color = scheme.onSurface,
                style = MaterialTheme.typography.headlineSmall
            )
            if (speed != null) {
                Text(
                    stringResource(R.string.flight_weather_speed_unit),
                    modifier = Modifier.alignByBaseline(),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        val bar = RoundedCornerShape(50)
        Box(Modifier.fillMaxWidth().height(4.dp).background(scheme.outlineVariant, bar)) {
            if (speed != null && speed > 0) {
                val fraction = (speed / AVATA_2_WIND_LIMIT).coerceAtMost(1.0).toFloat()
                val status = windStatusForSpeed(speed)
                val fill = if (status == WindStatus.BelowCaution) scheme.primary else statusColor(status)
                Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(fill, bar))
            }
        }
    }
}

@Composable
private fun WindOutlook(hours: List<FlightWeather>, timeFormat: DateFormat) {
    val caution = hours.firstOrNull { it.windStatus == WindStatus.Caution }
    val atLimit = hours.firstOrNull { it.windStatus == WindStatus.AtLimit }
    val gaps = hours.any { it.windIncomplete } || hours.size < 24
    val adverse = hours.firstOrNull { it.adverseWeather == true }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (hour in hours) {
            Box(
                Modifier.weight(1f)
                    .height(12.dp)
                    .background(statusColor(hour.windStatus), RoundedCornerShape(2.dp))
            )
        }
    }
    caution?.let {
        ForecastMarker(R.string.flight_weather_wind_caution, statusColor(WindStatus.Caution), timeFormat.at(it.time))
    }
    atLimit?.let {
        ForecastMarker(R.string.flight_weather_wind_at_limit, statusColor(WindStatus.AtLimit), timeFormat.at(it.time))
    }
    if (gaps) {
        ForecastMarker(R.string.flight_weather_wind_incomplete, statusColor(WindStatus.Incomplete))
    } else if (caution == null && atLimit == null) {
        ForecastMarker(R.string.flight_weather_wind_below_caution, statusColor(WindStatus.BelowCaution))
    }
    adverse?.let {
        ForecastMarker(R.string.flight_weather_adverse_short, MaterialTheme.colorScheme.error, timeFormat.at(it.time))
    }
}

@Composable
private fun ForecastMarker(label: Int, color: Color, time: String? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_margin))
    ) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(
            text = stringResource(label),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium
        )
        if (time != null) {
            Text(time, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun HourlyWindTable(hours: List<FlightWeather>, timeFormat: DateFormat) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        HourlyWindRow(
            time = stringResource(R.string.flight_weather_speed_unit),
            values = listOf(
                stringResource(R.string.flight_weather_height_10m),
                stringResource(R.string.flight_weather_height_60m_short),
                stringResource(R.string.flight_weather_height_120m),
                stringResource(R.string.flight_weather_gusts_short)
            )
        )
        for (hour in hours) {
            HorizontalDivider()
            HourlyWindRow(
                time = timeFormat.at(hour.time),
                values = listOf(
                    speedText(hour.wind10m),
                    speedText(hour.wind60m),
                    speedText(hour.wind120m),
                    speedText(hour.gusts10m)
                ),
                weather = hour
            )
        }
    }
}

@Composable
private fun HourlyWindRow(time: String, values: List<String>, weather: FlightWeather? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Column(modifier = Modifier.weight(2.4f)) {
            Text(time, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
            if (weather != null) {
                if (weather.windStatus != WindStatus.BelowCaution) {
                    Text(
                        stringResource(weather.windStatus.label),
                        style = MaterialTheme.typography.labelSmall,
                        color = when (weather.windStatus) {
                            WindStatus.AtLimit -> MaterialTheme.colorScheme.error
                            WindStatus.Caution -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                if (weather.adverseWeather == true) {
                    Text(
                        stringResource(R.string.flight_weather_adverse_short),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        val accessibleLabels = listOf(
            stringResource(R.string.flight_weather_height_10m),
            stringResource(R.string.flight_weather_height_60m),
            stringResource(R.string.flight_weather_height_120m),
            stringResource(R.string.flight_weather_gusts_short)
        )
        values.forEachIndexed { index, value ->
            val cell = Modifier.weight(1f)
            val accessibleCell = if (weather == null) {
                cell
            } else {
                val unit = stringResource(R.string.flight_weather_speed_unit)
                val reading =
                    stringResource(R.string.flight_weather_accessible_reading, accessibleLabels[index], value, unit)
                cell.clearAndSetSemantics { contentDescription = reading }
            }
            Text(
                text = value,
                modifier = accessibleCell,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun FlightVerdict(assessment: FlightAssessment) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val (container, content) = when (assessment) {
        FlightAssessment.Favourable -> if (dark) {
            Color(0xFF163D29) to Color(0xFFB9F5CD)
        } else {
            Color(0xFFDDF5E6) to Color(0xFF174B2D)
        }
        FlightAssessment.Caution -> if (dark) {
            Color(0xFF4A3309) to Color(0xFFFFDE9A)
        } else {
            Color(0xFFFFE8B6) to Color(0xFF583900)
        }
        FlightAssessment.WindLimit, FlightAssessment.AdverseWeather -> scheme.errorContainer to scheme.onErrorContainer
        FlightAssessment.Unknown -> scheme.surfaceContainerHigh to scheme.onSurfaceVariant
    }
    val title = when (assessment) {
        FlightAssessment.Favourable -> R.string.flight_weather_favourable
        FlightAssessment.Caution -> R.string.flight_weather_use_caution
        FlightAssessment.WindLimit, FlightAssessment.AdverseWeather -> R.string.flight_weather_avoid
        FlightAssessment.Unknown -> R.string.flight_weather_check_conditions
    }
    val reason = when (assessment) {
        FlightAssessment.Favourable -> stringResource(R.string.flight_weather_check_launch)
        FlightAssessment.Caution -> stringResource(R.string.flight_weather_wind_threshold, WIND_CAUTION)
        FlightAssessment.WindLimit -> stringResource(R.string.flight_weather_wind_threshold, AVATA_2_WIND_LIMIT)
        FlightAssessment.AdverseWeather -> stringResource(R.string.flight_weather_adverse_reason)
        FlightAssessment.Unknown -> stringResource(R.string.flight_weather_data_incomplete)
    }
    val icon = when (assessment) {
        FlightAssessment.Favourable -> Icons.Outlined.CheckCircle
        FlightAssessment.Unknown -> Icons.Outlined.Info
        else -> Icons.Outlined.Warning
    }
    Row(
        modifier = Modifier.fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .background(
                container,
                RoundedCornerShape(dimensionResource(R.dimen.material3_card_list_item_corner_radius))
            )
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_margin)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = content)
        Column {
            Text(stringResource(title), color = content, style = MaterialTheme.typography.titleMedium)
            Text(reason, color = content, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun statusColor(status: WindStatus): Color = when (status) {
    WindStatus.AtLimit -> MaterialTheme.colorScheme.error
    WindStatus.Caution -> MaterialTheme.colorScheme.tertiary
    WindStatus.Incomplete -> MaterialTheme.colorScheme.outlineVariant
    WindStatus.BelowCaution -> MaterialTheme.colorScheme.secondaryContainer
}

private val WindStatus.label: Int
    get() = when (this) {
        WindStatus.AtLimit -> R.string.flight_weather_wind_at_limit
        WindStatus.Caution -> R.string.flight_weather_wind_caution
        WindStatus.Incomplete -> R.string.flight_weather_wind_incomplete
        WindStatus.BelowCaution -> R.string.flight_weather_wind_below_caution
    }

@Composable
private fun speedText(speed: Double?): String = if (speed == null) {
    stringResource(R.string.flight_weather_speed_unavailable)
} else {
    stringResource(R.string.flight_weather_speed, speed)
}

private fun DateFormat.at(seconds: Long): String = format(Date(seconds * 1_000))
