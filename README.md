# stickie

stickie is a standalone Android TV app for Fire OS 8. Its home rail contains only apps selected in Manage apps. Settings also provides three animated background styles, weather visibility, and Home button configuration. Select an app there to add or remove it. Use Settings → Reorder apps to move selected apps. Previously saved Northstar favorites are carried forward. The weather location and clock time zone can be changed in Settings; the default time zone is America/Chicago and default weather location is Houston. Weather comes from Open-Meteo; no device location permission is used.

stickie retains the application ID `tv.northstar.launcher` and the existing debug signing configuration. It does not register as the system HOME activity. Fire TV Settings and Amazon Home are available in stickie settings.

Build with JDK 17, Android SDK 35 and `./gradlew :app:assembleDebug :app:lintDebug`. The APK is `app/build/outputs/apk/debug/app-debug.apk`.

## Rollback

Amazon HOME remains enabled and is the system default. To remove stickie and its stored preferences:

```sh
adb -s 10.0.0.26:5555 uninstall tv.northstar.launcher
```

V1 source is preserved in Git commit `2de41c2`. To rebuild V1 without modifying the current checkout, create a separate checkout of that commit, use the same debug signing key, then `adb install -r` its APK. Installing an older version may require `adb install -r -d` if version codes later change. Back up the app's preferences first if needed; uninstalling deletes them.

Home on Fire 1.5.2 is installed as `io.github.toolicious.homeonfire`, with stickie selected and the accessibility service enabled. It redirects after Amazon Home comes to the foreground; Amazon remains the OS HOME activity. To reach Amazon Home reliably, open stickie Settings → Amazon Home, open Home on Fire, turn off Replace Home button, then press Home. Re-enable the toggle in Home on Fire to restore the redirect. Home on Fire also offers long-press and double-press escape options; simulated presses did not reliably verify them on this device. Launch on boot and its Menu shortcut were turned off. To remove this integration, open Home on Fire and switch its Accessibility service off, then run:

```sh
adb -s 10.0.0.26:5555 shell pm revoke io.github.toolicious.homeonfire android.permission.WRITE_SECURE_SETTINGS
adb -s 10.0.0.26:5555 uninstall io.github.toolicious.homeonfire
```

Verify HOME using:

```sh
adb -s 10.0.0.26:5555 shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

## App discovery on the audited Fire TV

The Fire TV's package manager returned 41 distinct packages with `MAIN` plus either `LAUNCHER` or `LEANBACK_LAUNCHER`. The visible Manage Apps inventory contained 39 app names, including ESPN, HBO Max, MLB, NBA, Netflix, Downloader, and APKTime. stickie excludes its own activity; Amazon Home remains accessible through the documented fallback. The package manager's shell view and an app's package-visibility view can differ, so the count alone does not prove that every returned activity is usable by a third-party app.

Of the user packages in the original audit, 18 have one of those launcher activities. The three without one are `com.amazon.tv.legal.notices.overlay.localisation.common`, `com.amazon.tv.parentalcontrols.overlay.localisation.common`, and `com.amazon.tv.settings.v2.overlay.localisation.common`; these are localization overlays rather than launchable apps. Launching was checked for YouTube; the other entries have not all been launched individually. Apps with no exported and enabled launcher activity cannot be opened through the app picker.

The appearance menu offers Tidal, Dusk, and Ember backgrounds and an animation switch. The app retains the selected component IDs and their order across upgrades. An app is added to the home rail only when selected.
