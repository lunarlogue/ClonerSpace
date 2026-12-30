# Clone Space — BlackBox Virtual Container (Android 11 / API 30)

Standalone Material 3 Android app (`app.clonespace.container`) wired directly to **BlackBox** (`top.niunaijun.blackbox.BlackBoxCore`).

## Pre-Seeded Clones
- **Roblox Alt** (`com.roblox.client`)
- **Roblox Alt** (`com.roblox.client`)

## Required Dependencies & Manual Step (BlackBox AAR)
Dynamic JitPack builds of `FBlackBox/BlackBox` frequently fail because it is a multi-module NDK/CMake repository. To make your build deterministic on GitHub Actions, this project loads BlackBox via `app/libs/Bcore-release.aar`:

1. **Maven dependencies included in `app/build.gradle.kts`**
   - `fileTree("libs", ["*.aar", "*.jar"])` — loads `app/libs/Bcore-release.aar`
   - `org.lsposed.hiddenapibypass:hiddenapibypass:4.3` (Maven Central)
   - `androidx.compose:compose-bom:2025.02.00`, `material3`, `material-icons-core`, `activity-compose:1.10.0`, `core-ktx:1.15.0`, `kotlinx-coroutines-android:1.9.0`
   - Optional JitPack repository (`https://jitpack.io`) already enabled in `settings.gradle.kts` if you switch to a single-module fork (`com.github.FBlackBox:BlackBox:2.1.0`).

2. **Build or obtain `Bcore-release.aar`**
   - **Original (targets Android 11 / API 30 well):** `https://github.com/FBlackBox/BlackBox` (release `2.1.0`)
   - **Maintained forks (newer Android support):** `https://github.com/ALEX5402/NewBlackbox` or `https://github.com/Black00Z/Blacks-BlackBox`
   - Build the AAR locally: `./gradlew :Bcore:assembleRelease`
   - Copy `Bcore/build/outputs/aar/Bcore-release.aar` into `app/libs/Bcore-release.aar`.

## Android 11 (API 30) & ABI Configuration
- `targetSdk = 30`, `minSdk = 26`, `compileSdk = 35`
- `ndk.abiFilters` + `splits.abi` configured for **`arm64-v8a`**, **`armeabi-v7a`**, plus a universal APK.
- `packaging.jniLibs.useLegacyPackaging = true` and `android:extractNativeLibs="true"` so BlackBox resolves extracted `.so` libraries properly on Android 11.
- `QUERY_ALL_PACKAGES` and `requestLegacyExternalStorage="true"` enabled for Android 11 app discovery and legacy app compatibility.
- Manifest declares `:black` (`SystemCallProvider`, `DaemonService`) and primary `:p0`–`:p3` (`ProxyActivity$P0..P3`, `ProxyService$P0..P3`) with `tools:node="merge"` so all remaining `Bcore` entries merge cleanly.

## Anti-Cheat Compatibility Warning
Virtual containers like BlackBox do **not** preserve the original APK signature or hardware Keystore attestation. Strict anti-cheat apps (such as **Roblox**, Genshin Impact, PUBG, and COD Mobile) often block or terminate virtualized sessions. Use **Android Work Profile** if an app rejects the container.

## Building on GitHub Actions
Keep your repo's binary `gradlew` and `gradle/wrapper/gradle-wrapper.jar`, extract this ZIP, add `app/libs/Bcore-release.aar`, push to `main`, and download the APKs from Actions.
