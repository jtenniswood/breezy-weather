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

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RadarViewportTest {
    @Test
    fun equatorAndPrimeMeridianMeetInTheMiddleOfTheViewport() {
        assertEquals(
            listOf(
                RadarViewport.Tile("7/63/63", -128, -128),
                RadarViewport.Tile("7/64/63", 128, -128),
                RadarViewport.Tile("7/63/64", -128, 128),
                RadarViewport.Tile("7/64/64", 128, 128)
            ),
            RadarViewport.centredOn(0.0, 0.0).tiles
        )
    }

    @Test
    fun wrapsLongitudeAndSkipsTilesOutsideThePolarEdge() {
        assertEquals(
            listOf("7/127/0", "7/0/0"),
            RadarViewport.centredOn(90.0, 180.0).tiles.map { it.path }
        )
    }
}
