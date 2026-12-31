# LG webOS Remote

Native Kotlin/Jetpack Compose Android remote for LG webOS TVs.

## Build

1. Install Android Studio, JDK 17, Android SDK 35, and Build Tools 35.
2. Set `ANDROID_HOME` to the SDK directory.
3. Open the project in Android Studio or run:

```bat
set JAVA_HOME=C:\Program Files\Microsoft\jdk-17.0.21.103-hotspot
set ANDROID_HOME=C:\Android\Sdk
gradlew.bat assembleDebug
```

For a signed APK, create `keystore.properties` locally with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`, then configure signing in `app/build.gradle.kts`. The properties file must not be committed.

## Install

Enable **Install unknown apps** for the sideloading app or file manager, then install `app/build/outputs/apk/debug/app-debug.apk`.

## Pair and reconnect

Connect the phone and TV to the same network. On first connection, the TV should show a pairing PIN; enter it in the app. The app securely saves the registration key and reuses it on later connections. While the app remains open, it retries a dropped TV connection with an increasing delay, up to 30 seconds between attempts.

Use the keyboard icon in the top bar to type into the currently focused text field on the TV. Focus a text-entry field on the TV before typing.

## Remote controls

The sound icon reads the TV's current mute status and toggles between mute and unmute. In **Trackpad**, press **Scroll** to switch the pad to scrolling; press **Close scroll** (the same toggle) to return to pointer movement. The main controls use a high-contrast white theme and adapt to narrower screens.

## Real-TV verification

Mute-state responses and scroll direction should still be verified on the LG UN7340PVC. Record the firmware's accepted protocol, register manifest, launch-point IDs, pointer button names, MAC-address source, and WoL behaviour here while testing.

## Startup recovery

If a saved TV cannot be reached at startup, the app exits the Connecting screen and opens the saved-TV recovery screen. Retry uses the saved pairing key, refreshes the TV IP through SSDP when possible, and uses Wake-on-LAN when a MAC address has been saved. If the TV IP changed and multiple TVs are found, choose the correct TV from the discovery list and tap **Use saved** to reuse the existing pairing key.
