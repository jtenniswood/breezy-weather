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
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Url
import java.io.IOException
import javax.inject.Inject
import javax.inject.Named
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan

internal class RainRadarSource @Inject constructor(@Named("JsonClient") builder: Retrofit.Builder) {
    private val api = builder.baseUrl("https://api.rainviewer.com/").build().create(RainRadarApi::class.java)

    suspend fun loadTimeline(): RainRadarTimeline {
        val maps = api.weatherMaps()
        val host = maps.host.toHttpUrlOrNull()
        if (host == null || !host.isHttps || host.host != "tilecache.rainviewer.com") {
            throw IOException("Invalid RainViewer tile host")
        }
        val frames = maps.radar.past.filter { it.time > 0 && FRAME_PATH.matches(it.path) }
            .distinctBy { it.time }
            .sortedBy { it.time }
            .takeLast(13)
        if (frames.isEmpty()) throw IOException("RainViewer returned no radar frames")
        return RainRadarTimeline("https://${host.host}", frames)
    }

    suspend fun loadMap(viewport: RadarViewport): Bitmap =
        loadLayer(viewport) { "https://tile.openstreetmap.org/$it.png" }

    suspend fun loadCoverage(viewport: RadarViewport, timeline: RainRadarTimeline): Bitmap =
        loadLayer(viewport) { "${timeline.host}/v2/coverage/0/256/$it/0/0_0.png" }

    suspend fun loadFrame(viewport: RadarViewport, timeline: RainRadarTimeline, frame: RainRadarFrame): Bitmap =
        loadLayer(viewport) { "${timeline.host}${frame.path}/256/$it/2/1_1.png" }

    private suspend fun loadLayer(viewport: RadarViewport, url: (String) -> String): Bitmap =
        withContext(Dispatchers.IO) {
            val tiles = viewport.tiles.map { tile ->
                async {
                    val image = api.tile(url(tile.path)).use {
                        BitmapFactory.decodeStream(it.byteStream()) ?: throw IOException("Invalid radar map tile")
                    }
                    tile to image
                }
            }.awaitAll()
            val layer = Bitmap.createBitmap(RadarViewport.TILE_SIZE, RadarViewport.TILE_SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(layer)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            for ((tile, image) in tiles) {
                val left = tile.left.toFloat()
                val top = tile.top.toFloat()
                val size = RadarViewport.TILE_SIZE
                canvas.drawBitmap(image, null, RectF(left, top, left + size, top + size), paint)
            }
            layer
        }

    private companion object {
        val FRAME_PATH = Regex("/v2/radar/[a-zA-Z0-9]+")
    }
}

internal data class RadarViewport(val tiles: List<Tile>) {
    data class Tile(val path: String, val left: Int, val top: Int)

    companion object {
        const val TILE_SIZE = 256
        private const val ZOOM = 7
        private const val WORLD_TILES = 1 shl ZOOM

        fun centredOn(latitude: Double, longitude: Double): RadarViewport {
            val worldSize = WORLD_TILES * TILE_SIZE
            val latitudeRadians = Math.toRadians(latitude.coerceIn(-85.05112878, 85.05112878))
            val left = floor((longitude + 180) / 360 * worldSize).toInt() - TILE_SIZE / 2
            val top = floor((1 - asinh(tan(latitudeRadians)) / Math.PI) / 2 * worldSize).toInt() - TILE_SIZE / 2
            val firstX = Math.floorDiv(left, TILE_SIZE)
            val firstY = Math.floorDiv(top, TILE_SIZE)
            val lastX = Math.floorDiv(left + TILE_SIZE - 1, TILE_SIZE)
            val lastY = Math.floorDiv(top + TILE_SIZE - 1, TILE_SIZE)
            return RadarViewport(
                buildList {
                    for (y in firstY.coerceAtLeast(0)..lastY.coerceAtMost(WORLD_TILES - 1)) {
                        for (x in firstX..lastX) {
                            add(
                                Tile(
                                    "$ZOOM/${Math.floorMod(x, WORLD_TILES)}/$y",
                                    x * TILE_SIZE - left,
                                    y * TILE_SIZE - top
                                )
                            )
                        }
                    }
                }
            )
        }
    }
}

internal data class RainRadarTimeline(val host: String, val frames: List<RainRadarFrame>)

@Serializable
internal data class RainRadarFrame(val time: Long, val path: String)

@Serializable
internal data class RainRadarMaps(val host: String, val radar: RainRadarPast)

@Serializable
internal data class RainRadarPast(val past: List<RainRadarFrame>)

internal interface RainRadarApi {
    @GET("public/weather-maps.json")
    suspend fun weatherMaps(): RainRadarMaps

    @GET
    @Headers("User-Agent: FlightWeatherRadar/1.0 (+https://github.com/jtenniswood/flight-weather)")
    suspend fun tile(@Url url: String): ResponseBody
}
