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

package org.breezyweather.ui.radar

import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import breezyweather.domain.location.model.Location
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import org.breezyweather.R
import org.breezyweather.domain.location.model.getPlace
import org.breezyweather.ui.common.widgets.Material3Scaffold
import org.breezyweather.ui.common.widgets.insets.BWCenterAlignedTopAppBar
import retrofit2.HttpException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date

private const val RAINVIEWER_URL = "https://www.rainviewer.com/"
private const val OPENSTREETMAP_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"

@Composable
internal fun RainRadarScreen(location: Location, source: RainRadarSource, onBack: () -> Unit) {
    Material3Scaffold(
        topBar = {
            BWCenterAlignedTopAppBar(title = stringResource(R.string.rain_radar_title), onBackPressed = onBack)
        }
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RainRadarContent(location, source, active = true, inline = false)
        }
    }
}

@Composable
internal fun RainRadarContent(
    location: Location,
    source: RainRadarSource,
    active: Boolean,
    inline: Boolean,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val viewport = remember(location.latitude, location.longitude) {
        RadarViewport.centredOn(location.latitude, location.longitude)
    }
    var radar by remember(viewport) { mutableStateOf<LoadedRadar?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var refreshing by remember { mutableStateOf(true) }
    var refreshFailed by remember { mutableStateOf(false) }

    LaunchedEffect(viewport, attempt, lifecycle, active) {
        if (!active) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                refreshing = true
                refreshFailed = false
                val previous = radar
                val updated = radarRequest {
                    val timeline = source.loadTimeline()
                    if (previous != null && previous.timeline == timeline) {
                        previous
                    } else {
                        coroutineScope {
                            val frame = timeline.frames.last()
                            val map = async { previous?.map ?: source.loadMap(viewport) }
                            val coverage = async { previous?.coverage ?: source.loadCoverage(viewport, timeline) }
                            val latest = async { source.loadFrame(viewport, timeline, frame) }
                            LoadedRadar(timeline, map.await(), coverage.await(), latest.await())
                        }
                    }
                }
                if (updated != null) radar = updated
                refreshFailed = updated == null
                refreshing = false
                delay(5 * 60_000L)
            }
        }
    }

    val loaded = radar
    when {
        loaded != null -> RadarPlayback(
            location,
            viewport,
            source,
            loaded,
            refreshing,
            refreshFailed,
            active,
            inline,
            onRefresh = { attempt++ }
        )
        refreshing -> Text(stringResource(R.string.rain_radar_loading))
        else -> Column {
            Text(stringResource(R.string.rain_radar_unavailable))
            if (!inline) {
                Button(onClick = { attempt++ }) { Text(stringResource(R.string.rain_radar_retry)) }
            }
        }
    }
}

@Composable
private fun RadarPlayback(
    location: Location,
    viewport: RadarViewport,
    source: RainRadarSource,
    radar: LoadedRadar,
    refreshing: Boolean,
    refreshFailed: Boolean,
    active: Boolean,
    inline: Boolean,
    onRefresh: () -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val frames = radar.timeline.frames
    val latestIndex = frames.lastIndex
    val images = remember(radar) { mutableMapOf(latestIndex to radar.latest) }
    var index by remember(radar) { mutableStateOf(latestIndex) }
    var image by remember(radar) { mutableStateOf(radar.latest) }
    var playing by remember(radar) { mutableStateOf(false) }
    var loading by remember(radar) { mutableStateOf(false) }
    var playbackFailed by remember(radar) { mutableStateOf(false) }

    LaunchedEffect(radar, lifecycle, playing, active, inline) {
        if ((!inline && !playing) || !active || frames.size < 2) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                var next = (index + 1) % frames.size
                while (true) {
                    loading = next !in images
                    val nextImage = images[next] ?: radarRequest {
                        source.loadFrame(viewport, radar.timeline, frames[next])
                    }
                    loading = false
                    if (nextImage != null) {
                        images[next] = nextImage
                        image = nextImage
                        index = next
                        delay(if (next == latestIndex) 1_200L else 600L)
                    } else {
                        if (!inline) {
                            playbackFailed = true
                            playing = false
                            break
                        }
                        delay(2_000L)
                    }
                    next = (next + 1) % frames.size
                }
            } finally {
                loading = false
            }
        }
    }

    val context = LocalContext.current
    val dateFormat = remember(context, location.timeZone) {
        val locale = context.resources.configuration.locales[0]
        val skeleton = if (DateFormat.is24HourFormat(context)) "MMMdHm" else "MMMdhm"
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton) + " z", locale).apply {
            timeZone = location.timeZone
        }
    }
    val locationName = location.getPlace(context)
    Column(Modifier.widthIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!inline) {
            Text(locationName, style = MaterialTheme.typography.titleLarge)
        }
        Text(
            stringResource(R.string.rain_radar_frame_time, dateFormat.format(Date(frames[index].time * 1_000))),
            style = MaterialTheme.typography.bodyMedium
        )

        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            RadarImage(radar.map, null, Modifier.matchParentSize())
            RadarImage(
                image,
                stringResource(R.string.rain_radar_map_description, locationName),
                Modifier.matchParentSize()
            )
            RadarImage(radar.coverage, null, Modifier.matchParentSize(), alpha = 0.35f)
            val marker = MaterialTheme.colorScheme.primary
            Canvas(Modifier.matchParentSize()) {
                drawCircle(Color.White, radius = 7.dp.toPx())
                drawCircle(marker, radius = 5.dp.toPx())
            }
            if (inline) {
                RadarMapAttribution(Modifier.align(Alignment.BottomEnd))
            }
        }

        if (inline) return@Column

        val uriHandler = LocalUriHandler.current
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { uriHandler.openUri(RAINVIEWER_URL) }) {
                Text(stringResource(R.string.rain_radar_attribution), style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = { uriHandler.openUri(OPENSTREETMAP_COPYRIGHT_URL) }) {
                Text(stringResource(R.string.rain_radar_map_attribution), style = MaterialTheme.typography.labelSmall)
            }
        }
        Text(stringResource(R.string.rain_radar_coverage), style = MaterialTheme.typography.bodySmall)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    playbackFailed = false
                    playing = !playing
                },
                enabled = frames.size > 1
            ) {
                Text(stringResource(if (playing) R.string.rain_radar_pause else R.string.rain_radar_play))
            }
            TextButton(
                onClick = {
                    playing = false
                    playbackFailed = false
                    image = radar.latest
                    index = latestIndex
                    onRefresh()
                },
                enabled = !refreshing
            ) {
                Text(stringResource(R.string.rain_radar_refresh))
            }
        }

        when {
            refreshFailed -> Text(stringResource(R.string.rain_radar_refresh_unavailable))
            playbackFailed -> Text(stringResource(R.string.rain_radar_playback_unavailable))
            loading -> Text(stringResource(R.string.rain_radar_loading_playback))
        }
    }
}

@Composable
private fun RadarMapAttribution(modifier: Modifier) {
    val uriHandler = LocalUriHandler.current
    var expanded by remember { mutableStateOf(false) }
    val shortMapCredit = stringResource(R.string.rain_radar_map_attribution_short)
    val credit = buildAnnotatedString {
        withLink(LinkAnnotation.Url(OPENSTREETMAP_COPYRIGHT_URL)) { append(shortMapCredit) }
    }

    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            credit,
            modifier = Modifier.background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.extraSmall)
                .padding(horizontal = 6.dp, vertical = 3.dp),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelSmall
        )
        Box {
            IconButton(onClick = { expanded = true }) {
                Box(
                    Modifier.size(28.dp).background(MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = stringResource(R.string.rain_radar_map_credits),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.rain_radar_attribution)) },
                    onClick = {
                        expanded = false
                        uriHandler.openUri(RAINVIEWER_URL)
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.rain_radar_map_attribution)) },
                    onClick = {
                        expanded = false
                        uriHandler.openUri(OPENSTREETMAP_COPYRIGHT_URL)
                    }
                )
            }
        }
    }
}

@Composable
private fun RadarImage(bitmap: Bitmap, description: String?, modifier: Modifier, alpha: Float = 1f) {
    Image(
        bitmap = remember(bitmap) { bitmap.asImageBitmap() },
        contentDescription = description,
        modifier = modifier,
        contentScale = ContentScale.FillBounds,
        alpha = alpha
    )
}

private data class LoadedRadar(
    val timeline: RainRadarTimeline,
    val map: Bitmap,
    val coverage: Bitmap,
    val latest: Bitmap,
)

private suspend fun <T> radarRequest(request: suspend () -> T): T? = try {
    request()
} catch (_: IOException) {
    null
} catch (_: HttpException) {
    null
} catch (_: SerializationException) {
    null
}
