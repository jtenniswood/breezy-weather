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

package org.breezyweather.ui.settings.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import org.breezyweather.R
import org.breezyweather.common.extensions.plus
import org.breezyweather.domain.settings.DroneCategory
import org.breezyweather.domain.settings.DroneModel
import org.breezyweather.domain.settings.SettingsManager
import org.breezyweather.ui.common.widgets.Material3Scaffold
import org.breezyweather.ui.common.widgets.insets.FitStatusBarTopAppBar
import org.breezyweather.ui.settings.preference.composables.PreferenceScreen

@Composable
internal fun DroneSettingsScreen(onNavigateBack: () -> Unit) {
    val settings = SettingsManager.getInstance(LocalContext.current)
    val selected by settings.flightDrone.collectAsState()
    val uriHandler = LocalUriHandler.current
    var query by rememberSaveable { mutableStateOf("") }
    val options = DroneModel.entries.filter { it.displayName.contains(query.trim(), ignoreCase = true) }
    Material3Scaffold(
        topBar = {
            FitStatusBarTopAppBar(title = stringResource(R.string.settings_drone), onBackPressed = onNavigateBack)
        }
    ) { insets ->
        val margin = dimensionResource(R.dimen.normal_margin)
        PreferenceScreen(paddingValues = insets.plus(PaddingValues(horizontal = margin))) {
            item {
                Column(
                    modifier = Modifier.padding(vertical = margin),
                    verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_margin))
                ) {
                    Text(selected.displayName, style = MaterialTheme.typography.titleLarge)
                    val limit = selected.windLimit
                    Text(
                        if (limit == null) {
                            stringResource(R.string.flight_weather_wind_limit_unavailable)
                        } else {
                            stringResource(
                                R.string.settings_drone_thresholds,
                                requireNotNull(selected.cautionWind),
                                limit
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        stringResource(R.string.settings_drone_thresholds_explained),
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(onClick = { uriHandler.openUri(selected.specificationsUrl) }) {
                        Text(stringResource(R.string.settings_drone_specs))
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(R.string.settings_drone_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if (options.isEmpty()) {
                item { Text(stringResource(R.string.settings_drone_no_matches)) }
            }
            options.groupBy { it.category }.forEach { (category, drones) ->
                item(key = category.name) {
                    Text(
                        stringResource(category.title),
                        modifier = Modifier.padding(vertical = dimensionResource(R.dimen.small_margin)),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(drones, key = { it.name }) { drone ->
                    ListItem(
                        modifier = Modifier.selectable(
                            selected = drone == selected,
                            role = Role.RadioButton,
                            onClick = { settings.selectFlightDrone(drone) }
                        ),
                        leadingContent = { RadioButton(selected = drone == selected, onClick = null) }
                    ) {
                        Text(drone.displayName)
                    }
                }
            }
        }
    }
}

private val DroneCategory.title: Int
    get() = when (this) {
        DroneCategory.Camera -> R.string.settings_drone_camera
        DroneCategory.Enterprise -> R.string.settings_drone_enterprise
        DroneCategory.Agriculture -> R.string.settings_drone_agriculture
        DroneCategory.Delivery -> R.string.settings_drone_delivery
    }
