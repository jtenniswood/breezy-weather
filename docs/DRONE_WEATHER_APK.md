## Drone Weather APK builds

Every push to this fork’s `main` branch builds one signed APK and publishes it to [GitHub Releases](https://github.com/jtenniswood/breezy-weather/releases/latest). Install the first `drone-weather.apk` from there. It appears on Android as **Drone Weather** and can be installed alongside existing test builds.

If you installed an early build tagged `main-3` or `main-4`, install the current APK from GitHub Releases once. Android treats the new Drone Weather app ID as a separate app, with fresh settings. You can remove the earlier copy after installing the current one.

Drone Weather checks for a newer build when its main screen opens. It downloads and verifies the APK, then offers to install it. On the first in-app update, Android may ask you to allow Drone Weather to install apps. When you return from Settings, tap **Install update** and confirm in Android. If a download is interrupted, the app retries the next time it opens.

The release workflow uses two repository Actions secrets, `DRONE_WEATHER_KEYSTORE` (a base64-encoded PKCS#12 keystore containing the `drone-weather` key) and `DRONE_WEATHER_KEYSTORE_PASSWORD`. Keep a secure backup of the keystore and password. Android uses the signing key to accept updates to existing installs.
