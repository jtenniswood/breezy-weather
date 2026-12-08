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

package org.breezyweather.ui.main.adapters.main.holder

import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import breezyweather.domain.location.model.Location
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.breezyweather.R
import org.breezyweather.common.activities.BreezyActivity
import org.breezyweather.common.extensions.getThemeColor
import org.breezyweather.sources.openmeteo.OpenMeteoService
import org.breezyweather.sources.openmeteo.json.OpenMeteoFlightForecast
import org.breezyweather.ui.main.MainActivity
import org.breezyweather.ui.main.flight.AVATA_2_WIND_LIMIT
import org.breezyweather.ui.main.flight.FlightWeather
import org.breezyweather.ui.main.flight.WIND_CAUTION
import org.breezyweather.ui.main.flight.WindStatus
import org.breezyweather.ui.main.flight.currentForFlight
import org.breezyweather.ui.main.flight.hoursForFlight
import org.breezyweather.ui.theme.ThemeManager
import org.breezyweather.ui.theme.compose.BreezyWeatherTheme
import org.breezyweather.ui.theme.resource.providers.ResourceProvider
import java.text.SimpleDateFormat
import java.util.Date

class FlightWeatherViewHolder(parent: ViewGroup) : AbstractMainCardViewHolder(
    LayoutInflater.from(parent.context).inflate(R.layout.container_main_flight_weather, parent, false)
) {
    private val composeView: ComposeView = itemView.findViewById(R.id.flight_weather_content)

    override fun onBindView(
        activity: BreezyActivity,
        location: Location,
        provider: ResourceProvider,
        listAnimationEnabled: Boolean,
        itemAnimationEnabled: Boolean,
    ) {
        super.onBindView(activity, location, provider, listAnimationEnabled, itemAnimationEnabled)
        val source = (activity as MainActivity).sourceManager.getWeatherSource("openmeteo") as? OpenMeteoService
        val bodyColor = Color(composeView.context.getThemeColor(R.attr.colorBodyText))
        composeView.setContent {
            BreezyWeatherTheme(!ThemeManager.isLightTheme(activity, location)) {
                CompositionLocalProvider(LocalContentColor provides bodyColor) {
                    FlightWeatherContent(location, source, activity.lifecycle)
                }
            }
        }
    }
}

@Composable
private fun FlightWeatherContent(location: Location, source: OpenMeteoService?, lifecycle: Lifecycle) {
    val latitude = location.latitude
    val longitude = location.longitude
    var requested by remember(latitude, longitude, location.forecastSource) {
        mutableStateOf(location.forecastSource == "openmeteo")
    }
    var forecast by remember(latitude, longitude) { mutableStateOf<OpenMeteoFlightForecast?>(null) }
    var forecastTime by remember(latitude, longitude) { mutableStateOf(0L) }
    var failed by remember(latitude, longitude) { mutableStateOf(false) }
    var refresh by remember(latitude, longitude) { mutableStateOf(0) }
    var expanded by remember(latitude, longitude) { mutableStateOf(false) }

    LaunchedEffect(lifecycle, source, latitude, longitude, requested, refresh) {
        if (!requested || source == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                failed = false
                forecast = null
                forecast = try {
                    source.requestFlightWeather(latitude, longitude)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed = true
                    null
                }
                forecastTime = System.currentTimeMillis() / 1_000
                delay(15 * 60 * 1_000L)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_margin))
    ) {
        val flightForecast = forecast
        when {
            source == null -> Text(stringResource(R.string.flight_weather_unavailable))
            !requested -> TextButton(onClick = { requested = true }) {
                Text(stringResource(R.string.flight_weather_load))
            }
            failed -> {
                Text(stringResource(R.string.flight_weather_unavailable))
                TextButton(onClick = { refresh++ }) { Text(stringResource(R.string.flight_weather_retry)) }
            }
            flightForecast == null -> Text(stringResource(R.string.flight_weather_loading))
            else -> {
                val context = LocalContext.current
                val timeFormat = remember(context, location.timeZone) {
                    val locale = context.resources.configuration.locales[0]
                    val skeleton = if (DateFormat.is24HourFormat(context)) "EEEHm" else "EEEhm"
                    SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).apply {
                        timeZone = location.timeZone
                    }
                }
                val current = flightForecast.currentForFlight(forecastTime)
                val hours = flightForecast.hoursForFlight(forecastTime)
                if (current == null) {
                    Text(stringResource(R.string.flight_weather_current_unavailable))
                } else {
                    Text(
                        stringResource(
                            R.string.flight_weather_current_at,
                            timeFormat.format(Date(current.time * 1_000))
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlightConditions(current)
                }

                val caution = hours.firstOrNull { it.windStatus == WindStatus.Caution }
                val atLimit = hours.firstOrNull { it.windStatus == WindStatus.AtLimit }
                caution?.let {
                    Text(
                        stringResource(R.string.flight_weather_caution_at, timeFormat.format(Date(it.time * 1_000)))
                    )
                }
                atLimit?.let {
                    Text(
                        stringResource(R.string.flight_weather_limit_at, timeFormat.format(Date(it.time * 1_000))),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (hours.isEmpty()) {
                    Text(stringResource(R.string.flight_weather_hourly_unavailable))
                } else {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(
                            stringResource(
                                if (expanded) R.string.flight_weather_hide_hours else R.string.flight_weather_hours
                            )
                        )
                    }
                    if (expanded) {
                        for (hour in hours) {
                            HorizontalDivider()
                            Text(
                                timeFormat.format(Date(hour.time * 1_000)),
                                style = MaterialTheme.typography.labelLarge
                            )
                            FlightConditions(hour)
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.flight_weather_limits, WIND_CAUTION, AVATA_2_WIND_LIMIT),
            style = MaterialTheme.typography.bodySmall
        )
        Text(stringResource(R.string.flight_weather_source), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun FlightConditions(weather: FlightWeather) {
    val status = when (weather.windStatus) {
        WindStatus.BelowCaution -> R.string.flight_weather_wind_below_caution
        WindStatus.Caution -> R.string.flight_weather_wind_caution
        WindStatus.AtLimit -> R.string.flight_weather_wind_at_limit
        WindStatus.Incomplete -> R.string.flight_weather_wind_incomplete
    }
    Text(
        text = stringResource(status),
        style = MaterialTheme.typography.titleSmall,
        color = if (weather.windStatus == WindStatus.AtLimit) {
            MaterialTheme.colorScheme.error
        } else {
            LocalContentColor.current
        }
    )
    if (weather.windIncomplete && weather.windStatus != WindStatus.Incomplete) {
        Text(stringResource(R.string.flight_weather_wind_incomplete), style = MaterialTheme.typography.bodySmall)
    }
    FlightWindRow(R.string.flight_weather_height_10m, weather.wind10m)
    FlightWindRow(R.string.flight_weather_height_60m, weather.wind60m)
    FlightWindRow(R.string.flight_weather_height_120m, weather.wind120m)
    FlightWindRow(R.string.flight_weather_gusts, weather.gusts10m)
    weather.direction10m?.takeIf { it in 0..360 }?.let { direction ->
        Text(stringResource(R.string.flight_weather_direction, direction), style = MaterialTheme.typography.bodySmall)
    }
    when (weather.adverseWeather) {
        true -> Text(stringResource(R.string.flight_weather_adverse), color = MaterialTheme.colorScheme.error)
        null -> Text(stringResource(R.string.flight_weather_precipitation_unavailable))
        false -> Unit
    }
}

@Composable
private fun FlightWindRow(label: Int, speed: Double?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_margin))
    ) {
        Text(stringResource(label), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            text = if (speed == null) {
                stringResource(R.string.flight_weather_speed_unavailable)
            } else {
                stringResource(R.string.flight_weather_speed, speed)
            },
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
