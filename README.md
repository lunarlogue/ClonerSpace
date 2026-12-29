# Clone Space (Standalone Multi-Space Container Shell)

Independent Material 3 Android app (`app.clonespace.container`) separated from **KeepAlive Studio**.

## Pre-Seeded Clones
- **Roblox Alt** (`com.roblox.client`)
- **Roblox Alt** (`com.roblox.client`)

## Important Reality Check: Full VirtualApp vs Container Shell
A true Parallel Space / VirtualApp engine cannot be implemented purely in Kotlin inside a small exported ZIP. Running an unmodified third-party APK completely inside another app requires:
1. **NDK + CMake C/C++ Hook Core**: Native PLT/GOT or inline syscall hooks to redirect `/data/user/0/<pkg>` file I/O into the clone's private sandbox directory.
2. **Hidden-API Bypass**: e.g. `org.lsposed.hiddenapibypass:hiddenapibypass` to access restricted Android 12–15 `ActivityThread`, `LoadedApk`, and Binder APIs.
3. **Binder / IPC Proxies**: Full stubs for `ActivityManagerService`, `PackageManagerService`, `ContentProvider`, `NotificationManager`, and dozens of stub `Activity` / `Service` manifest slots.
4. **Native Hooking Libraries** (examples):
   - `com.bytedance:bytehook` (PLT hook) or `Dobby` (inline hook)
   - Or integrating a maintained open-source virtualization framework such as **BlackBox** / **Pine** (note: evaluate license, ABI support, and security carefully before shipping).

## What Works Out of the Box in This Project
- Material 3 Compose UI with **Clones** launcher grid, **Add Apps** installed-app picker (`PackageManager`), and **About** tab.
- Real per-clone isolated storage directories created, measured, cleared, and deleted on disk (`filesDir/virtual_spaces/<pkg>/slot_<n>/`).
- Dedicated Android process/task slots (`:virtual_slot_0`, `:virtual_slot_1`) for side-by-side task separation.
- Automatic anti-cheat sensitivity warnings (including **Roblox**, Genshin Impact, PUBG, COD Mobile) recommending **Android Work Profile** when strict attestation applies.
- Ready for GitHub Actions with **Gradle 8.10.2**, **AGP 8.8.0**, and **`android-actions/setup-android@v4`**.

## Building on GitHub Actions
Add your repository's `gradlew` and `gradle/wrapper/gradle-wrapper.jar` alongside the extracted files from this ZIP, push to `main`, and download `clone-space-debug.apk` from Actions.
