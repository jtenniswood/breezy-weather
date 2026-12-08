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
import android.widget.TextView
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import breezyweather.domain.location.model.Location
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.breezyweather.R
import org.breezyweather.common.activities.BreezyActivity
import org.breezyweather.common.extensions.getThemeColor
import org.breezyweather.domain.settings.DroneModel
import org.breezyweather.domain.settings.SettingsManager
import org.breezyweather.sources.openmeteo.OpenMeteoService
import org.breezyweather.sources.openmeteo.json.OpenMeteoFlightForecast
import org.breezyweather.ui.main.MainActivity
import org.breezyweather.ui.main.flight.FlightForecastActivity
import org.breezyweather.ui.main.flight.FlightWindPanel
import org.breezyweather.ui.main.flight.currentForFlight
import org.breezyweather.ui.main.flight.hoursForFlight
import org.breezyweather.ui.theme.ThemeManager
import org.breezyweather.ui.theme.compose.BreezyWeatherTheme
import org.breezyweather.ui.theme.resource.providers.ResourceProvider
import java.text.SimpleDateFormat

class FlightWeatherViewHolder(parent: ViewGroup) : AbstractMainCardViewHolder(
    LayoutInflater.from(parent.context).inflate(R.layout.container_main_flight_weather, parent, false)
) {
    private val aircraft: TextView = itemView.findViewById(R.id.flight_weather_subtitle)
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
        val settings = SettingsManager.getInstance(activity)
        aircraft.text = settings.flightDrone.value.displayName
        composeView.setContent {
            val drone by settings.flightDrone.collectAsState()
            SideEffect { aircraft.text = drone.displayName }
            BreezyWeatherTheme(!ThemeManager.isLightTheme(activity, location)) {
                CompositionLocalProvider(LocalContentColor provides bodyColor) {
                    FlightWeatherContent(location, source, activity.lifecycle, drone) {
                        FlightForecastActivity.open(activity, location)
                    }
                }
            }
        }
    }
}

@Composable
private fun FlightWeatherContent(
    location: Location,
    source: OpenMeteoService?,
    lifecycle: Lifecycle,
    drone: DroneModel,
    openForecast: () -> Unit,
) {
    val latitude = location.latitude
    val longitude = location.longitude
    var requested by remember(latitude, longitude, location.forecastSource) {
        mutableStateOf(location.forecastSource == "openmeteo")
    }
    var forecast by remember(latitude, longitude) { mutableStateOf<OpenMeteoFlightForecast?>(null) }
    var forecastTime by remember(latitude, longitude) { mutableStateOf(0L) }
    var failed by remember(latitude, longitude) { mutableStateOf(false) }
    var refresh by remember(latitude, longitude) { mutableStateOf(0) }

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

    val flightForecast = forecast
    when {
        source == null -> Text(stringResource(R.string.flight_weather_unavailable))
        !requested -> TextButton(onClick = { requested = true }) {
            Text(stringResource(R.string.flight_weather_load))
        }
        failed -> Column {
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
            FlightWindPanel(
                drone = drone,
                current = flightForecast.currentForFlight(forecastTime),
                hours = flightForecast.hoursForFlight(forecastTime),
                timeFormat = timeFormat,
                openForecast = openForecast
            )
        }
    }
}
