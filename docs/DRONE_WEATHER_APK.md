## Flight Weather APK builds

Every push to this fork’s `main` branch builds one signed APK and publishes it to [GitHub Releases](https://github.com/jtenniswood/flight-weather/releases/latest). For a first installation, download and open `drone-weather.apk`. It appears on Android as **Flight Weather** and can be installed alongside existing test builds.

If you installed an early build tagged `main-3` or `main-4`, install the current APK from GitHub Releases once. Android treats those early builds as a separate app. Later builds share the same Android app ID and signing key, so updating to Flight Weather keeps your existing settings. You can remove the earlier copy after installing the current one.

Flight Weather checks for a newer build when its main screen opens. It downloads and verifies the APK, then offers to install it. On the first in-app update, Android may ask you to allow Flight Weather to install apps. When you return from Settings, tap **Install update** and confirm in Android. If a download is interrupted, the app retries the next time it opens.

The release workflow uses two repository Actions secrets, `DRONE_WEATHER_KEYSTORE` (a base64-encoded PKCS#12 keystore containing the `drone-weather` key) and `DRONE_WEATHER_KEYSTORE_PASSWORD`. Keep a secure backup of the keystore and password. Android uses the signing key to accept updates to existing installs.
