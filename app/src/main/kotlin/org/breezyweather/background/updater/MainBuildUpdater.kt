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

package org.breezyweather.background.updater

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.HashingSource
import okio.blackholeSink
import okio.buffer
import okio.sink
import okio.source
import org.breezyweather.BuildConfig
import org.breezyweather.R
import org.breezyweather.common.extensions.hasNotificationPermission
import org.breezyweather.common.utils.helpers.LogHelper
import org.breezyweather.domain.settings.SettingsManager
import org.breezyweather.remoteviews.Notifications
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MainBuildUpdater @Inject constructor(private val client: OkHttpClient) {

    private val updateLock = Mutex()

    private data class AvailableUpdate(val tag: String, val version: Int, val size: Long, val digest: String)

    private data class DownloadedUpdate(val version: Int, val apk: File)

    suspend fun checkForUpdate(activity: AppCompatActivity, manual: Boolean) {
        if (manual) Toast.makeText(activity, R.string.main_update_checking, Toast.LENGTH_SHORT).show()
        val update = try {
            updateLock.withLock {
                withContext(Dispatchers.IO) {
                    val release = findAvailableUpdate(forceNetwork = true)
                    if (release == null) {
                        File(activity.cacheDir, "main-updates").deleteRecursively()
                        AppUpdateNotifier(activity).cancel()
                        null
                    } else {
                        notifyUpdate(activity, release.version)
                        downloadUpdate(activity.cacheDir, release)
                    }
                }
            }
        } catch (e: IOException) {
            LogHelper.log(msg = "Flight Weather update check failed: ${e.message}")
            if (manual) Toast.makeText(activity, R.string.main_update_check_failed, Toast.LENGTH_LONG).show()
            return
        } catch (e: JSONException) {
            LogHelper.log(msg = "Flight Weather release data was invalid: ${e.message}")
            if (manual) Toast.makeText(activity, R.string.main_update_check_failed, Toast.LENGTH_LONG).show()
            return
        }

        if (update == null) {
            if (manual) Toast.makeText(activity, R.string.main_update_up_to_date, Toast.LENGTH_SHORT).show()
            return
        }

        val canInstall = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            activity.packageManager.canRequestPackageInstalls()
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.notification_app_update_available)
            .setMessage(
                if (canInstall) {
                    activity.getString(R.string.main_update_ready, update.version)
                } else {
                    activity.getString(R.string.main_update_allow_install)
                }
            )
            .setNegativeButton(R.string.main_update_later, null)
            .setPositiveButton(if (canInstall) R.string.main_update_install else R.string.action_settings) { _, _ ->
                openInstaller(activity, update.apk, canInstall)
            }
            .show()
        try {
            awaitCancellation()
        } finally {
            dialog.dismiss()
        }
    }

    suspend fun notifyIfUpdateAvailable(context: Context) {
        if (!context.hasNotificationPermission) return
        try {
            updateLock.withLock {
                withContext(Dispatchers.IO) {
                    val release = findAvailableUpdate(forceNetwork = false)
                    if (release != null) {
                        notifyUpdate(context, release.version)
                    } else {
                        AppUpdateNotifier(context).cancel()
                    }
                }
            }
        } catch (e: IOException) {
            LogHelper.log(msg = "Flight Weather background update check failed: ${e.message}")
        } catch (e: JSONException) {
            LogHelper.log(msg = "Flight Weather release data was invalid: ${e.message}")
        }
    }

    private fun notifyUpdate(context: Context, version: Int) {
        val settings = SettingsManager.getInstance(context)
        if (version <= settings.lastNotifiedMainBuild || !context.hasNotificationPermission) return

        val manager = NotificationManagerCompat.from(context)
        val channel = manager.getNotificationChannelCompat(Notifications.CHANNEL_APP_UPDATE)
        if (!manager.areNotificationsEnabled() || channel?.importance == NotificationManagerCompat.IMPORTANCE_NONE) {
            return
        }

        AppUpdateNotifier(context).promptMainBuildUpdate(version)
        settings.lastNotifiedMainBuild = version
    }

    private fun findAvailableUpdate(forceNetwork: Boolean): AvailableUpdate? {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$REPOSITORY/releases/latest")
            .apply { if (forceNetwork) cacheControl(CacheControl.FORCE_NETWORK) }
            .build()
        val release = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub release lookup returned HTTP ${response.code}")
            JSONObject(response.body.string())
        }

        val tag = release.getString("tag_name")
        // A different tag prefix keeps early builds with the old Android app ID on their own update channel.
        val version = tag.takeIf { it.startsWith(RELEASE_TAG_PREFIX) }
            ?.removePrefix(RELEASE_TAG_PREFIX)
            ?.toIntOrNull()
            ?.takeIf { it > 0 } ?: throw IOException("GitHub returned an unrecognized update tag")
        if (version <= BuildConfig.VERSION_CODE) return null

        val assets = release.getJSONArray("assets")
        val asset = (0 until assets.length())
            .map(assets::getJSONObject)
            .firstOrNull { it.optString("name") == APK_NAME && it.optString("state") == "uploaded" }
            ?: throw IOException("The release does not contain an uploaded APK")
        val digest = asset.getString("digest")
        val size = asset.getLong("size")
        if (!digest.matches(Regex("sha256:[a-f0-9]{64}")) || size !in 1..MAX_APK_BYTES) {
            throw IOException("Invalid update size or checksum")
        }

        return AvailableUpdate(tag, version, size, digest)
    }

    private suspend fun downloadUpdate(cacheDir: File, release: AvailableUpdate): DownloadedUpdate {
        val (tag, version, size, digest) = release
        val directory = File(cacheDir, "main-updates")
        directory.mkdirs()
        val apk = File(directory, "$tag.apk")
        if (apk.length() == size && sha256(apk) == digest) return DownloadedUpdate(version, apk)

        val partial = File(directory, "$tag.part")
        try {
            val download = Request.Builder()
                .url("https://github.com/$REPOSITORY/releases/download/$tag/$APK_NAME")
                .build()
            client.newCall(download).execute().use { response ->
                if (!response.isSuccessful) throw IOException("APK download returned HTTP ${response.code}")
                response.body.source().use { source ->
                    partial.sink().buffer().use { sink ->
                        val coroutine = currentCoroutineContext()
                        var total = 0L
                        while (true) {
                            coroutine.ensureActive()
                            val read = source.read(sink.buffer, 8192)
                            if (read == -1L) break
                            total += read
                            if (total > size) throw IOException("The update is larger than expected")
                            sink.emitCompleteSegments()
                        }
                    }
                }
            }
            if (partial.length() != size || sha256(partial) != digest) {
                throw IOException("The downloaded update did not match its size or checksum")
            }
            if (!partial.renameTo(apk)) throw IOException("Could not save the downloaded update")
            directory.listFiles()?.filter { it != apk }?.forEach { it.delete() }
            return DownloadedUpdate(version, apk)
        } finally {
            partial.delete()
        }
    }

    private fun sha256(file: File): String {
        return HashingSource.sha256(file.source()).use { source ->
            blackholeSink().use { sink -> source.buffer().readAll(sink) }
            "sha256:${source.hash.hex()}"
        }
    }

    private fun openInstaller(context: Context, apk: File, canInstall: Boolean) {
        try {
            val intent = if (canInstall) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
            }
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.main_update_install_failed, Toast.LENGTH_LONG).show()
        } catch (e: SecurityException) {
            Toast.makeText(context, R.string.main_update_install_failed, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        internal val isSupported = BuildConfig.MAIN_DISTRIBUTION && BuildConfig.FLAVOR == "basic"

        private const val REPOSITORY = "${BuildConfig.GITHUB_ORG}/${BuildConfig.GITHUB_REPO}"
        private const val RELEASE_TAG_PREFIX = "drone-weather-main-"
        private const val APK_NAME = "drone-weather.apk"
        private const val MAX_APK_BYTES = 250L * 1024 * 1024
    }
}
