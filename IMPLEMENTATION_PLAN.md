# Fire TV Native Launcher Implementation Plan

## Goal and guardrails

Build a native Android TV launcher for the Fire TV Stick 4K Max (2nd generation), with an ad-free home surface, live discovery of launchable apps, user-managed favorites, and complete D-pad/remote navigation. Amazon's launcher remains installed and available as the fallback. Do not root the device, disable or remove packages, alter system settings, or install an APK on the Fire TV without explicit approval.

## Verified baseline

- ADB target: `10.0.0.26:5555`, state `device`.
- Model: `AFTKRT`; Android release/API: `11` / `30`; build: `RS8186.3977N`.
- Current HOME activity: `com.amazon.tv.launcher/.ui.HomeActivity_vNext`.
- The audit lists 12 GB storage with 7.5 GB available, about 452 MB memory available at capture, and elevated load averages (5.66 / 7.04 / 6.21). Keep rendering and background work light; avoid polling and large images.
- The audit's user-app section contains streaming, sports, and utility apps, including Netflix, Disney+, Hulu, Peacock, ESPN, and a downloader. Its disabled-app section is empty. Treat this only as a point-in-time inventory; discover apps dynamically at runtime.
- Host has ADB platform-tools 37.0.3. No working Java runtime, Gradle executable, or Android SDK was found; `java -version` cannot locate a runtime. The repository currently contains only `firetv-audit.txt`.

## Proposed implementation

1. **Create a native app skeleton.** Use Kotlin and AndroidX Leanback/TV-compatible widgets or Compose for TV if the local build setup supports it. Set `minSdk` to match the target baseline (API 30) unless broader compatibility is desired. Mark the app as TV-capable and declare a `MAIN`/`LEANBACK_LAUNCHER` entry point. Implement HOME intent support as a separately reviewable step because Fire OS may handle default-home selection differently from stock Android.
2. **Discover apps dynamically.** Query the package manager for launchable activities (including TV/Leanback entries and ordinary launcher entries), deduplicate by component, and show display name plus app icon. Refresh on resume and package add/remove/change broadcasts; do not hard-code the audit list. Handle missing launch intents and launch failures without crashing.
3. **Persist favorites.** Store ordered component identifiers in app-private preferences or DataStore. Provide add/remove and reorder controls from the remote. If a favorite is removed or no longer launchable, prune or gracefully mark it unavailable on the next refresh.
4. **Build the home screen.** Use a simple high-contrast layout with a favorites row, an all-apps grid, clear focus state, and optional lightweight clock/date. Keep content local and avoid network calls, recommendations, ads, telemetry, or background refresh services.
5. **Support remote navigation.** Make every control focusable and reachable with D-pad up/down/left/right, Select, Back, and Menu where appropriate. Keep focus visible, predictable on row/grid transitions, and restored when returning from an app. Provide a remote-only way to edit favorites and open launcher settings.
6. **Keep Amazon fallback intact.** Do not touch Amazon packages. Initially sideload only for direct testing/launch, after explicit approval. If HOME replacement is later approved, make it a separate change; verify returning to Amazon HOME before treating it as complete.

## Build and delivery sequence

1. Install/configure a JDK, Android SDK platform/build tools for API 30+, and Gradle on the development host. This changes the host only; no device changes are needed.
2. Create the project and build a debug APK locally.
3. Review the manifest, permissions, package queries, and APK contents. Keep permissions minimal; app discovery should need no special permission on API 30 when using the relevant launcher intent queries.
4. After explicit approval, install the APK and test app discovery, favorite persistence, remote focus, launch/return behavior, reboot behavior, and Amazon fallback on the Fire TV.
5. Consider HOME selection only after the app itself works. Obtain explicit approval before changing the default HOME handler.

## Proposed device commands and rollback

These are future commands only; none were run during the audit. Replace `com.example.firetvlauncher` and the APK path with the actual project values. Run device-changing commands only after explicit approval.

Install the app for a smoke test:

```sh
adb -s 10.0.0.26:5555 install -r app-debug.apk
```

Rollback the install (removes only the custom launcher package):

```sh
adb -s 10.0.0.26:5555 uninstall com.example.firetvlauncher
```

If default HOME is changed later, record the previous HOME first. The observed Amazon component is `com.amazon.tv.launcher/.ui.HomeActivity_vNext`; restore it with the package-manager HOME command supported by the Fire OS build, for example:

```sh
adb -s 10.0.0.26:5555 shell cmd package set-home-activity com.amazon.tv.launcher/.ui.HomeActivity_vNext
```

Confirm support with `adb shell cmd package help` before using that command. If Fire OS does not support it, restore HOME through the Fire TV's app/default-launcher UI instead. Verify the result with:

```sh
adb -s 10.0.0.26:5555 shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

## Open implementation decisions

- Kotlin with classic Leanback views versus Compose for TV: choose after setting up the host toolchain and confirming dependency/build availability.
- Scope of app discovery: include ordinary phone-style launcher activities alongside Leanback activities so sideloaded utilities remain visible.
- Whether to offer an optional HOME role: defer until the launcher is stable and separately approved.
