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

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import breezyweather.domain.location.model.Location
import dagger.hilt.android.AndroidEntryPoint
import org.breezyweather.common.activities.BreezyActivity
import org.breezyweather.common.extensions.setSystemBarStyle
import org.breezyweather.domain.settings.SettingsManager
import org.breezyweather.sources.openmeteo.OpenMeteoService
import org.breezyweather.ui.theme.ThemeManager
import org.breezyweather.ui.theme.compose.BreezyWeatherTheme
import javax.inject.Inject

@AndroidEntryPoint
class FlightForecastActivity : BreezyActivity() {

    @Inject
    lateinit var source: OpenMeteoService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val location = IntentCompat.getParcelableExtra(intent, LOCATION, Location::class.java)
        if (location == null || !location.isUsable) {
            finish()
            return
        }
        val lightTheme = ThemeManager.isLightTheme(this, location)
        window.setSystemBarStyle(lightTheme)
        setContent {
            val drone by SettingsManager.getInstance(this).flightDrone.collectAsState()
            BreezyWeatherTheme(!lightTheme) {
                FlightForecastScreen(location, source, drone, onBack = ::finish)
            }
        }
    }

    companion object {
        private const val LOCATION = "FLIGHT_LOCATION"

        internal fun open(context: Context, location: Location) {
            context.startActivity(
                Intent(context, FlightForecastActivity::class.java)
                    .putExtra(LOCATION, location.copy(weather = null))
            )
        }
    }
}
