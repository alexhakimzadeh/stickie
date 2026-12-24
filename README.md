# Northstar TV

Northstar is a lightweight, framework-native Android TV launcher prototype for Fire OS 8 / Android 11. It stays a standalone TV app and does not claim the HOME role.

## Build

- JDK 17
- Android SDK platform 35 and build-tools 35.0.0
- Gradle wrapper 8.9
- Android Gradle Plugin 8.7.3
- Minimum SDK 30; target SDK 30

Set `JAVA_HOME` to JDK 17 and `ANDROID_HOME` / `ANDROID_SDK_ROOT` to the SDK, then run:

```sh
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. `local.properties` is machine-specific and intentionally ignored by Git.

## Controls

- D-pad: move focus through actions, favorites, and app tiles.
- Select: open the focused app or action.
- Hold Select or press Menu / Y on an app tile: toggle its favorite state.
- Fire TV Settings: open the system settings activity.
- Amazon Home: open the observed Amazon launcher component directly.

App entries are discovered from `LAUNCHER` and `LEANBACK_LAUNCHER` activities when the app opens or resumes. Favorite component IDs and order are stored in private preferences. An app-provided banner is shown when available; otherwise its icon is used. The weather card defaults to Houston, Texas; select it to change the city or postal code. It requests current conditions from Open-Meteo without using device location.

The manifest has no advertising, analytics, or telemetry permissions. Internet access is used only for the weather lookup. Northstar does not change the system launcher or modify Fire TV packages.
