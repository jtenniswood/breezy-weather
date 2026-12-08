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

package org.breezyweather.domain.settings

import kotlin.math.roundToInt

internal enum class DroneCategory {
    Camera,
    Enterprise,
    Agriculture,
    Delivery,
}

/** DJI aircraft catalog. Use the lower published takeoff or landing limit where one is specified. */
internal enum class DroneModel(
    val displayName: String,
    val category: DroneCategory,
    val windLimit: Double?,
    val specificationsUrl: String,
) {
    Avata2("DJI Avata 2", DroneCategory.Camera, 10.7, "https://www.dji.com/avata-2/specs"),
    Avata360("DJI Avata 360", DroneCategory.Camera, 10.7, "https://www.dji.com/avata-360/specs"),
    Neo2("DJI Neo 2", DroneCategory.Camera, 10.7, "https://www.dji.com/neo-2/specs"),
    Neo("DJI Neo", DroneCategory.Camera, 8.0, "https://www.dji.com/neo/specs"),
    Flip("DJI Flip", DroneCategory.Camera, 10.7, "https://www.dji.com/flip/specs"),
    LitoX1("DJI Lito X1", DroneCategory.Camera, 10.7, "https://www.dji.com/lito-x1/specs"),
    Lito1("DJI Lito 1", DroneCategory.Camera, 10.7, "https://www.dji.com/lito-1/specs"),
    Mini5Pro("DJI Mini 5 Pro", DroneCategory.Camera, 12.0, "https://www.dji.com/mini-5-pro/specs"),
    Mini4Pro("DJI Mini 4 Pro", DroneCategory.Camera, 10.7, "https://www.dji.com/mini-4-pro/specs"),
    Mini4K("DJI Mini 4K", DroneCategory.Camera, 10.7, "https://www.dji.com/mini-2-se/specs"),
    Mini3("DJI Mini 3", DroneCategory.Camera, 10.7, "https://www.dji.com/mini-3/specs"),
    Mini2SE("DJI Mini 2 SE", DroneCategory.Camera, 10.7, "https://www.dji.com/mini-2-se/specs"),
    Air3S("DJI Air 3S", DroneCategory.Camera, 12.0, "https://www.dji.com/air-3s/specs"),
    Air3("DJI Air 3", DroneCategory.Camera, 12.0, "https://www.dji.com/air-3/specs"),
    Mavic4Pro("DJI Mavic 4 Pro", DroneCategory.Camera, 12.0, "https://www.dji.com/mavic-4-pro/specs"),
    Mavic3Pro("DJI Mavic 3 Pro", DroneCategory.Camera, 12.0, "https://www.dji.com/mavic-3-pro/specs"),
    Mavic3ProCine("DJI Mavic 3 Pro Cine", DroneCategory.Camera, 12.0, "https://www.dji.com/mavic-3-pro/specs"),
    Mavic3Classic("DJI Mavic 3 Classic", DroneCategory.Camera, 12.0, "https://www.dji.com/mavic-3-classic/specs"),
    Inspire3("DJI Inspire 3", DroneCategory.Camera, 12.0, "https://www.dji.com/inspire-3/specs"),

    Matrice400("DJI Matrice 400", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/matrice-400/specs"),
    Matrice350Rtk(
        "DJI Matrice 350 RTK",
        DroneCategory.Enterprise,
        12.0,
        "https://enterprise.dji.com/matrice-350-rtk/specs"
    ),
    Matrice5T("DJI Matrice 5T", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/matrice-5t/specs"),
    Matrice5TD("DJI Matrice 5TD", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/dock-4/specs"),
    Matrice4E("DJI Matrice 4E", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/matrice-4-series/specs"),
    Matrice4T("DJI Matrice 4T", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/matrice-4-series/specs"),
    Matrice4D("DJI Matrice 4D", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/dock-3/specs"),
    Matrice4TD("DJI Matrice 4TD", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/dock-3/specs"),
    Matrice3D("DJI Matrice 3D", DroneCategory.Enterprise, 8.0, "https://enterprise.dji.com/dock-2/specs"),
    Matrice3TD("DJI Matrice 3TD", DroneCategory.Enterprise, 8.0, "https://enterprise.dji.com/dock-2/specs"),
    Matrice30("DJI Matrice 30", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/matrice-30/specs"),
    Matrice30T("DJI Matrice 30T", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/matrice-30/specs"),
    Mavic3E("DJI Mavic 3E", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/mavic-3-enterprise/specs"),
    Mavic3T("DJI Mavic 3T", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/mavic-3-enterprise/specs"),
    Mavic3TA(
        "DJI Mavic 3T Advanced",
        DroneCategory.Enterprise,
        12.0,
        "https://enterprise.dji.com/mavic-3-enterprise/specs"
    ),
    Mavic3M("DJI Mavic 3M", DroneCategory.Enterprise, 12.0, "https://enterprise.dji.com/mavic-3-m/specs"),

    AgrasT200(
        "DJI Agras T200",
        DroneCategory.Agriculture,
        null,
        "https://repair.dji.com/help/content?customId=01700009427&lang=zh-CN"
    ),
    AgrasT100S(
        "DJI Agras T100S",
        DroneCategory.Agriculture,
        6.0,
        "https://dl.djicdn.com/downloads/t100s_t70s_t55/20260427/T100S_T70S_%E7%94%A8%E6%88%B7%E6%89%8B%E5%86%8C_v1.2_%E4%B8%AD.pdf#page=36"
    ),
    AgrasT100("DJI Agras T100", DroneCategory.Agriculture, 6.0, "https://ag.dji.com/t100/specs"),
    AgrasT70S(
        "DJI Agras T70S",
        DroneCategory.Agriculture,
        6.0,
        "https://dl.djicdn.com/downloads/t100s_t70s_t55/20260427/T100S_T70S_%E7%94%A8%E6%88%B7%E6%89%8B%E5%86%8C_v1.2_%E4%B8%AD.pdf#page=36"
    ),
    AgrasT70P("DJI Agras T70P", DroneCategory.Agriculture, 6.0, "https://ag.dji.com/t70p/specs"),
    AgrasT70(
        "DJI Agras T70",
        DroneCategory.Agriculture,
        6.0,
        "https://dl.djicdn.com/downloads/t70_t100/20250327/T70%E7%B3%BB%E5%88%97_%E7%94%A8%E6%88%B7%E6%89%8B%E5%86%8C_v1.1_CHS.pdf#page=26"
    ),
    AgrasT60(
        "DJI Agras T60",
        DroneCategory.Agriculture,
        6.0,
        "https://dl.djicdn.com/downloads/t60_t25p/20250107/T60_T25P_%E7%94%A8%E6%88%B7%E6%89%8B%E5%86%8C_v1.2_%E4%B8%AD.pdf#page=73"
    ),
    AgrasT55("DJI Agras T55", DroneCategory.Agriculture, 6.0, "https://ag.dji.com/t55/specs"),
    AgrasT50("DJI Agras T50", DroneCategory.Agriculture, 6.0, "https://ag.dji.com/t50/specs"),
    AgrasT25P("DJI Agras T25P", DroneCategory.Agriculture, 6.0, "https://ag.dji.com/t25p/specs"),
    AgrasT25("DJI Agras T25", DroneCategory.Agriculture, 6.0, "https://ag.dji.com/t25/specs"),
    AgrasT20P("DJI Agras T20P", DroneCategory.Agriculture, 6.0, "https://ag.dji.com/t20p/specs"),

    FlyCart200(
        "DJI FlyCart 200",
        DroneCategory.Delivery,
        null,
        "https://terra-1-g.djicdn.com/6189933d30024fc1b331bffe4fe41837/flycart-200/UM/20261013/DJI_FlyCart_200_User_Manual_v1.0_zh-cn.pdf#page=37"
    ),
    FlyCart100("DJI FlyCart 100", DroneCategory.Delivery, 12.0, "https://www.dji.com/flycart-100/specs"),
    FlyCart30("DJI FlyCart 30", DroneCategory.Delivery, 12.0, "https://www.dji.com/flycart-30/specs"), ;

    // App planning threshold, at 75% of the DJI limit rounded to the displayed precision.
    val cautionWind: Double?
        get() = windLimit?.let { (it * 7.5).roundToInt() / 10.0 }

    companion object {
        fun fromPreference(value: String?): DroneModel = entries.firstOrNull { it.name == value } ?: Avata2
    }
}
