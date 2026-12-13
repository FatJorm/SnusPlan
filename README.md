# Snus Stopper

Snus Stopper is a native Android app written in Java. The Android Studio project is in `android/`; it does not use Python or Kivy.

## Build and run

1. Install Android Studio with Android SDK Platform 35 and a JDK 17 Gradle runtime.
2. Open the `android/` directory in Android Studio and allow Gradle sync to finish.
3. Connect a Pixel 10a with USB debugging enabled, select the `app` run configuration, and press **Run**.

From the `android/` directory, run `gradlew.bat test assembleDebug` on Windows or `./gradlew test assembleDebug` on macOS/Linux to run unit tests and build the debug APK. The APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`.

The repository includes a pre-commit hook that runs the Android unit tests. Enable it once per checkout with `git config core.hooksPath .githooks`; commits are blocked if tests fail.

## App behavior

- The default daily target is five doses.
- The next-dose interval is 16 hours divided by the target.
- The SNUS button is enabled when the next dose is due.
- Dose and next-dose time are saved using Android `SharedPreferences`.
- **New Day** makes the schedule immediately ready.

The project targets Android 15 (API 35) and runs on Pixel 10a devices, with Android 8.0 (API 26) as its minimum supported version.
