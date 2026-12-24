# stickie

stickie is a standalone Android TV app for Fire OS 8. Its home rail contains only apps selected in Manage apps. Settings also provides three animated background styles, weather visibility, and Home button configuration. Select an app there to add or remove it. Use Settings → Reorder apps to move selected apps. Previously saved Northstar favorites are carried forward. The weather location and clock time zone can be changed in Settings; the default time zone is America/Chicago and default weather location is Houston. Weather comes from Open-Meteo; no device location permission is used.

stickie retains the application ID `tv.northstar.launcher` and the existing debug signing configuration. It does not register as the system HOME activity. Fire TV Settings and Amazon Home are available in stickie settings.

## Build and signing

The project uses JDK 17, Android SDK platform 35, Android Gradle Plugin 8.7.3, and the Gradle 8.9 wrapper. It supports Android 11 / API 30 and later. On the development Mac, set the SDK location in an untracked `local.properties` file or export `ANDROID_HOME`:

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
./gradlew :app:assembleDebug :app:lintDebug
```

The build writes `app/build/outputs/apk/debug/app-debug.apk`. The saved checkpoint APK is `artifacts/stickie-v4-aurora-stable-debug.apk` (version 4.0, version code 4), SHA-256 `c04770723352828da719ed8fe54de84e57e68a095792bbc64ff1536e703e009b`. It is signed with the Android debug key that was present on this Mac. The key is not in Git; a build signed with a different key cannot upgrade the existing installation. Preserve that key securely outside the repository if future in-place upgrades are needed. This is a debug build, not a production release signature.

## ADB connection and deployment

With ADB already enabled and authorized on the Fire TV, connect and check the device:

```sh
adb connect 10.0.0.26:5555
adb devices -l
adb -s 10.0.0.26:5555 get-state
```

After approving installation, upgrade the installed app without clearing its private preferences and open it directly:

```sh
adb -s 10.0.0.26:5555 install -r artifacts/stickie-v4-aurora-stable-debug.apk
adb -s 10.0.0.26:5555 shell am start -n tv.northstar.launcher/.MainActivity
```

The IP address can change. `install -r` requires an APK signed with the same key as the installed app.

## Home button integration

The Fire TV's system HOME remains Amazon's `com.amazon.tv.launcher/.ui.HomeActivity_vNext`. Home on Fire 1.5.2 (`io.github.toolicious.homeonfire`) uses an enabled accessibility service to notice Amazon Home and open stickie. It is a redirect, not a system-level launcher replacement; Amazon Home may briefly appear. The optional boot launch and Menu shortcut were turned off during setup. The app has the ADB-granted `android.permission.WRITE_SECURE_SETTINGS` permission to manage its accessibility toggle. The integration is local and separate from stickie.

To access Amazon Home, use stickie Settings → Amazon Home → Open Home on Fire, turn off **Replace Home button**, and press Home. Turn the toggle back on in Home on Fire to restore the redirect. Home on Fire also offers long-press and double-press escapes; simulated presses did not reliably verify those shortcuts on this device. Confirm the system HOME handler with:

```sh
adb -s 10.0.0.26:5555 shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

## Rollback

Amazon HOME remains enabled and is the system default. To remove stickie and its stored preferences:

```sh
adb -s 10.0.0.26:5555 uninstall tv.northstar.launcher
```

V1 source is preserved in Git commit `2de41c2`. To rebuild V1 without modifying the current checkout, create a separate checkout of that commit, use the same debug signing key, then `adb install -r` its APK. Installing an older version may require `adb install -r -d` if version codes later change. Back up the app's preferences first if needed; uninstalling deletes them.

To remove the Home redirect, first open Home on Fire and switch its Accessibility service off, then revoke its grant and uninstall it:

```sh
adb -s 10.0.0.26:5555 shell pm revoke io.github.toolicious.homeonfire android.permission.WRITE_SECURE_SETTINGS
adb -s 10.0.0.26:5555 uninstall io.github.toolicious.homeonfire
```

Verify HOME using:

```sh
adb -s 10.0.0.26:5555 shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

To restore this stable checkpoint after a later compatible build, reinstall the saved APK:

```sh
adb -s 10.0.0.26:5555 install -r -d artifacts/stickie-v4-aurora-stable-debug.apk
```

The installed package must have the same signing certificate. Downgrades may leave preferences in a format an older build does not understand; uninstalling first removes all stickie preferences. To restore source, inspect the `stickie-v4-aurora-stable` tag or check it out in a separate worktree.

## App discovery on the audited Fire TV

The Fire TV's package manager returned 41 distinct packages with `MAIN` plus either `LAUNCHER` or `LEANBACK_LAUNCHER`. The visible Manage Apps inventory contained 39 app names, including ESPN, HBO Max, MLB, NBA, Netflix, Downloader, and APKTime. stickie excludes its own activity; Amazon Home remains accessible through the documented fallback. The package manager's shell view and an app's package-visibility view can differ, so the count alone does not prove that every returned activity is usable by a third-party app.

Of the user packages in the original audit, 18 have one of those launcher activities. The three without one are `com.amazon.tv.legal.notices.overlay.localisation.common`, `com.amazon.tv.parentalcontrols.overlay.localisation.common`, and `com.amazon.tv.settings.v2.overlay.localisation.common`; these are localization overlays rather than launchable apps. Launching was checked for YouTube; the other entries have not all been launched individually. Apps with no exported and enabled launcher activity cannot be opened through the app picker.

The appearance menu offers Adaptive, Ocean, and Ember aurora variations and an animation switch. The aurora follows the focused app using locally cached colors sampled from its installed artwork. The last successfully started selected app is saved locally and appears above the rail. The app retains the selected component IDs and their order across upgrades. An app is added to the home rail only when selected.

V3 source is checkpointed in Git commit `e55d84a`. Stable visual comparison captures are in `screenshots/`; other recordings and intermediate captures remain local and are ignored by Git.
