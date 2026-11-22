# Building UHabit Next

UHabit Next is an experimental Android project. The following commands build the current source; they do not provide a supported stable release.

## Requirements

- JDK 17, with `JAVA_HOME` set to the JDK directory.
- Android SDK Platform 36 and platform-tools, with the SDK configured through `ANDROID_HOME` or `local.properties` (`sdk.dir`). Accept the relevant SDK licenses using Android Studio or `sdkmanager --licenses`.
- The repository's Gradle wrapper. It uses Gradle 8.13, Android Gradle Plugin 8.13.2 and Kotlin 2.3.20.

## Debug build

```sh
git clone https://github.com/PalPalych5/uhabits-plus.git
cd uhabits-plus
./gradlew :uhabits-android:assembleDebug
```

On Windows run `gradlew.bat :uhabits-android:assembleDebug`. The debug APK is located in `uhabits-android/build/outputs/apk/debug/`. Cloning `uhabits-next-dev` requires authorized access to the private development repository (public repository references use `uhabits-plus`). A release build requires appropriate signing configuration; this project does not provide a supported signed release through these instructions.

## Local tests

```sh
./gradlew :uhabits-core:jvmTest
./gradlew :uhabits-android:testDebugUnitTest
```

Android instrumentation tests require an appropriately configured device or emulator. Select tests for the affected behavior and use isolated test data.

For the private development checkout, see [QA strategy and isolation](../tools/qa/README.md). Never run destructive test setup against a physical device or a dataset containing user data.

### Database integrity checks

For schema or persistence changes, select the tests for the affected transition. The current Next upgrade and legacy conversion rollback can be checked on the JVM with real SQLite files and bundled migration assets.

```powershell
.\gradlew.bat :uhabits-core:jvmTest --tests '*HabitDayAdjustmentsMigrationV35ToV36Test' --tests '*ProductionMigrationAtomicityTest'
.\gradlew.bat :uhabits-android:assembleDebug :uhabits-android:assembleDebugAndroidTest -PdueMigrationTest=true
```

The second command builds the app and test APKs for the database-only runner. Install both on an [owned offline disposable AVD](../tools/qa/README.md#active-vs-quarantined-runners). Run the following inside its owning action with the validated lease serial. The exact-alarm setting applies only to this disposable guest. It keeps an app-op broadcast from reaching the timer receiver while the runner uses a plain `Application`.

```powershell
adb -s $serial shell cmd appops set --user 0 org.isoron.uhabits.plus SCHEDULE_EXACT_ALARM deny
adb -s $serial shell am start -W -n org.isoron.uhabits.plus/org.isoron.uhabits.MainActivity
Start-Sleep -Seconds 6 # Let pending startup broadcasts drain in the normal app process.
adb -s $serial shell am force-stop org.isoron.uhabits.plus
$classes = 'org.isoron.uhabits.database.DatabaseUpgradeIntegrityAndroidTest,org.isoron.uhabits.database.TaskDueMigrationAndroidTest'
adb -s $serial shell am instrument -w -e class $classes org.isoron.uhabits.plus.test/org.isoron.uhabits.database.TaskDueMigrationRunner
```

Check for `OK (3 tests)` in the runner output. These tests exercise Android's SQLiteOpenHelper and backup restore with separate synthetic databases. Before updating a valuable local install, verify the relevant predecessor and current signed APKs with a synthetic dataset, then confirm the data after a process restart.

### Gradle feedback loop on Windows

Use the targeted test task when a test covers the edit. It compiles its dependencies automatically. For repeated compile-only checks, opt in to Configuration Cache with `.\gradlew.bat :uhabits-android:compileDebugKotlin --configuration-cache`. The first run stores the entry. Look for `Configuration cache entry reused.` on subsequent runs. On this project, the savings showed up in up-to-date builds, with little change when Kotlin, KSP, or a test worker had real work.

In Antigravity, invoke the wrapper in the foreground PowerShell terminal and use the command's exit status. If a run is asynchronous, wait on the wrapper's process handle with `Wait-Process` and read its exit code after completion. Keep Gradle invocations serial in the same checkout and inspect failure output when a build exits.

### Compose screenshot tests

Use Roborazzi when a change can affect a covered component's rendering. The screenshot suite is opt-in. The commands below use Windows PowerShell. On macOS or Linux, use `./gradlew` in place of `.\gradlew.bat`.

```powershell
.\gradlew.bat :uhabits-android:verifyRoborazziDebug -PscreenshotTests=true
.\gradlew.bat :uhabits-android:compareRoborazziDebug -PscreenshotTests=true
.\gradlew.bat :uhabits-android:recordRoborazziDebug -PscreenshotTests=true
```

Append `--tests 'TaskComponentsScreenshotTest.taskRow_amoled_multiline_320dp_200percent'` to any of these commands to select one capture. Run verify to check for regressions, compare to review proposed visual changes, and record once the change is intentional. Review and commit the relevant PNGs in `uhabits-android/src/test/snapshots/images/`. The HTML report is at `uhabits-android/build/reports/roborazzi/debug/index.html`. On mismatch, the actual and comparison PNGs are in `uhabits-android/build/outputs/roborazzi/`.

The tests render with Robolectric Native Graphics on API 34 using JDK 17. The initial run needs the Robolectric SDK artifact in addition to the regular Gradle dependencies. All 13 goldens (`TaskComponentsScreenshotTest` and `SettingsComponentsScreenshotTest`) live in `uhabits-android/src/test/snapshots/images/` and are verified on Windows.

### Fast Android UI spot-checks (Android CLI)

For quick, non-destructive verification of real Android interactions (opening drawers, long-pressing items, inspecting dialogs), prefer Android CLI on an already available development emulator or device over provisioning a temporary AVD:

```powershell
android emulator list
android emulator start --headless <dev_avd_name>
android run --device=<serial> uhabits-android\build\outputs\apk\debug\uhabits-android-debug.apk
android layout --device=<serial>
android screen capture --device=<serial> --output=<output.png>
```

Reuse the prebuilt debug APK only when it is known to match the current source revision and build configuration; otherwise run `.\gradlew.bat :uhabits-android:assembleDebug` first. Treat a persistent development AVD as a shared testing environment rather than a disposable sandbox — installing a newer build or triggering migrations can modify its existing app data. For destructive tests, clean fixtures, backup/restore, or instrumentation suites, use an isolated disposable offline AVD as documented in [QA strategy](../tools/qa/README.md).
