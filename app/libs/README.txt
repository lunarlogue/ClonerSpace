Place the compiled BlackBox core AAR here before running Gradle or GitHub Actions:

  app/libs/Bcore-release.aar

Where to obtain it:
1. Build :Bcore from source:
   - Original (Android 11 / API 30 compatible): https://github.com/FBlackBox/BlackBox (tag 2.1.0)
   - Maintained forks (newer Android versions): https://github.com/ALEX5402/NewBlackbox
                                                https://github.com/Black00Z/Blacks-BlackBox
2. Run: ./gradlew :Bcore:assembleRelease
3. Copy Bcore/build/outputs/aar/Bcore-release.aar into this folder (app/libs/).

Note: Dynamic JitPack builds of FBlackBox/BlackBox often fail due to multi-module NDK/CMake setup,
so bundling Bcore-release.aar locally in app/libs/ is the most reliable build path for GitHub Actions.
