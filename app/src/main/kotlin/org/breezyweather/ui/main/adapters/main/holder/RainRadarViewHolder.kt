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

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import breezyweather.domain.location.model.Location
import org.breezyweather.R
import org.breezyweather.common.activities.BreezyActivity
import org.breezyweather.common.extensions.getThemeColor
import org.breezyweather.ui.main.MainActivity
import org.breezyweather.ui.radar.RainRadarContent
import org.breezyweather.ui.theme.ThemeManager
import org.breezyweather.ui.theme.compose.BreezyWeatherTheme
import org.breezyweather.ui.theme.resource.providers.ResourceProvider

class RainRadarViewHolder(parent: ViewGroup) : AbstractMainCardViewHolder(
    LayoutInflater.from(parent.context).inflate(R.layout.container_main_rain_radar, parent, false)
) {
    private val content: ComposeView = itemView.findViewById(R.id.rain_radar_content)
    private val attached = mutableStateOf(itemView.isAttachedToWindow)

    init {
        itemView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                attached.value = true
            }

            override fun onViewDetachedFromWindow(view: View) {
                attached.value = false
            }
        })
    }

    override fun onBindView(
        activity: BreezyActivity,
        location: Location,
        provider: ResourceProvider,
        listAnimationEnabled: Boolean,
        itemAnimationEnabled: Boolean,
    ) {
        super.onBindView(activity, location, provider, listAnimationEnabled, itemAnimationEnabled)
        val source = (activity as MainActivity).rainRadarSource
        val titleColor = Color(content.context.getThemeColor(R.attr.colorTitleText))
        val bodyColor = Color(content.context.getThemeColor(R.attr.colorBodyText))
        content.setContent {
            BreezyWeatherTheme(!ThemeManager.isLightTheme(activity, location)) {
                CompositionLocalProvider(LocalContentColor provides bodyColor) {
                    val spacing = dimensionResource(R.dimen.large_margin)
                    Column(
                        Modifier.fillMaxWidth().padding(spacing),
                        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_margin))
                    ) {
                        Text(
                            stringResource(R.string.rain_radar_title),
                            modifier = Modifier.semantics { heading() },
                            color = titleColor,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            key(location.latitude, location.longitude) {
                                RainRadarContent(location, source, active = attached.value, inline = true)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onRecycleView() {
        super.onRecycleView()
        content.disposeComposition()
    }
}
