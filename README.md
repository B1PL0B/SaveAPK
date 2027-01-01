# SaveAPK

A lightweight, completely offline Android app for backing up installed apps (APK and split APK bundles) to a folder of your choice via Storage Access Framework (SAF) and restoring them later with `PackageInstaller`.

No ads. No trackers. No internet permission. No background services.

---

## Features

- **Installed tab**
  - Lists installed apps with icon, name, version, size, and last updated date.
  - Multi-select with checkboxes (tap or long-press), live search by name or package ID, and remembered sorting (Name A–Z / Z–A, Size, Last updated).
  - Optional **Show system apps** toggle (off by default; hides unmodified system apps while keeping updated system apps visible).
  - Shows an **Already backed up** badge when the same version is already saved in your backup folder.
- **Backup engine**
  - Sequential buffered copying on `Dispatchers.IO` with `.part` temporary files, byte-length verification, safe swap-before-delete overwrites, and cooperative cancellation.
  - Single-APK apps are saved as `.apk`; split-APK app bundles are saved as uncompressed `.apks` ZIP archives.
  - Keeps the screen awake **only** during an active backup — no foreground service or background work.
  - Displays wavy progress and a per-app result summary sheet (saved, skipped, failed, cancelled).
- **Archived tab**
  - Lists `.apk` and `.apks` files in your selected folder with lazy metadata/icon parsing backed by a self-pruning memory + disk cache.
  - Shows an **Installed** badge when the same or a newer version is currently installed.
  - **Restore** (via `PackageInstaller` sessions for both `.apk` and `.apks`, with unknown-sources flow and clear error messages), **Share** (SAF content URIs), and **Delete** (with confirmation dialog).
- **Settings**
  - Backup folder picker (SAF, no broad storage permissions).
  - Theme: System / Light / Dark (dynamic color on Android 12+, teal Material 3 fallback on older devices).
  - **Keep old version APKs** toggle (include version in filename or overwrite previous backup).
  - **Show system apps** toggle.
  - In-app **Privacy policy**.

## Privacy & Permissions

SaveAPK is fully offline and runs only while open on screen:

- `QUERY_ALL_PACKAGES` — required on Android 11+ to list installed apps.
- `REQUEST_INSTALL_PACKAGES` — required to restore backed-up APKs via `PackageInstaller`.
- **No** `INTERNET` permission.
- **No** storage permissions (`MANAGE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE`).
- **No** background services, WorkManager, JobScheduler, alarms, wake locks, notifications, or analytics SDKs.

Only one non-exported `BroadcastReceiver` (`InstallResultReceiver`) exists to receive `PackageInstaller` session results when you initiate a restore.

## Download

Prebuilt signed APKs are published on the [Releases](https://github.com/B1PL0B/SaveAPK/releases) page:

| APK | Architecture |
|---|---|
| `SaveAPK-arm64-v8a-release.apk` | Most modern Android phones (64-bit ARM) |
| `SaveAPK-armeabi-v7a-release.apk` | Older 32-bit ARM devices |
| `SaveAPK-x86_64-release.apk` | Emulators / x86_64 devices |
| `SaveAPK-universal-release.apk` | Works on all architectures |

Each release includes `SHA256SUMS.txt` for verifying downloads.

## Tech Stack

- **Language:** Kotlin
- **UI:** Jetpack Compose + Material 3 Expressive (`MaterialExpressiveTheme`, `MotionScheme.expressive()`, `LargeFlexibleTopAppBar`, `HorizontalFloatingToolbar`, `LinearWavyProgressIndicator`, `LoadingIndicator`)
- **Storage:** Storage Access Framework (`DocumentsContract` / `ContentResolver`) + `SharedPreferences`
- **Icons:** `PackageManager` + memory-bounded `LruCache` (trimmed automatically on memory pressure)
- **Min / Target SDK:** Android 8.0 (API 26) – Android 16 (API 36)
- **Optimization:** R8 minification, resource shrinking, and per-ABI splits (~1.5 MB release APK)

## Build From Source

### Requirements
- JDK 21
- Android SDK with `platforms;android-36.1` and `build-tools;36.0.0`
- Gradle 9.8.2

### Build Commands

1. Create `local.properties` pointing to your Android SDK:
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```
2. Run unit tests, lint, and builds:
   ```bash
   gradle clean testDebugUnitTest lintDebug assembleDebug assembleRelease
   ```
3. *(Optional)* To sign release builds locally, create a gitignored `keystore.properties` file:
   ```properties
   storeFile=release-keystore.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=YOUR_KEY_ALIAS
   keyPassword=YOUR_KEY_PASSWORD
   ```
   Or provide `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` as environment variables.

## Automated Releases (GitHub Actions)

Pushing a tag matching `v*` (for example, `v1.0`) triggers [.github/workflows/release.yml](.github/workflows/release.yml), which:

1. Runs unit tests (`testDebugUnitTest`).
2. Builds and signs all four ABI APKs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `universal`).
3. Renames them to `SaveAPK-<abi>-release.apk`, verifies signatures with `apksigner`, and generates `SHA256SUMS.txt`.
4. Publishes the APKs and checksums to a GitHub Release.
