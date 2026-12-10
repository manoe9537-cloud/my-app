# ES — Build & APK Guide

## 1. Requirements

- Android Studio with Android SDK Platform 36.
- JDK 17 (Android Studio's bundled JBR is suitable when configured for Gradle).
- Internet access for the first dependency and SDK download.

## 2. Important note about the Gradle wrapper

This source archive contains `gradlew` and `gradle/wrapper/gradle-wrapper.properties`, but it does **not** contain `gradle/wrapper/gradle-wrapper.jar`. Therefore `./gradlew` currently cannot run from this archive. The GitHub Actions workflow avoids that missing-JAR problem by installing Gradle 9.3.1 and invoking `gradle` directly. Do not rely on the wrapper until a valid wrapper JAR has been generated and checked in.

## 3. Build locally in Android Studio

1. Extract the project ZIP.
2. Open the extracted project root (the folder containing `settings.gradle.kts`) in Android Studio.
3. Set Gradle JDK to JDK 17 in **Settings → Build, Execution, Deployment → Build Tools → Gradle**.
4. Allow Android Studio to sync and install the requested Android SDK packages.
5. Select the `app` run configuration and run it on an Android 7.0+ device or emulator.

If you have Gradle 9.3.1 installed separately, run these from the project root:

```bash
gradle :app:testDebugUnitTest
gradle :app:lintDebug
gradle :app:assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## 4. Build an APK with GitHub Actions

1. Create a GitHub repository and upload the **contents** of this project folder.
2. Push the code to `main` or `master`.
3. Open the repository's **Actions** tab.
4. Select **ES Android CI**. The workflow also supports **Run workflow** for manual runs.
5. Wait for tests, lint, and the debug APK build to finish successfully.
6. Open the completed run and download the **ES-debug-apk** artifact.
7. Extract the downloaded artifact ZIP; it contains `app-debug.apk`.

The workflow runs on pushes to `main`/`master`, pull requests targeting those branches, and manual dispatch. It uses JDK 17, Gradle 9.3.1, and Android SDK Platform 36.

## 5. Install the APK on Android

1. Transfer `app-debug.apk` to your Android phone.
2. Open it using Files or another trusted file manager.
3. If Android asks, allow **Install unknown apps** for that file manager/browser.
4. Return to the APK and install it.
5. You can turn the unknown-app permission off again afterward.

Only install APKs you built yourself or trust.

## 6. Backend (optional)

The repository also contains a Node.js backend under `backend/`. It is separate from the Android APK build. To build it, install a current Node.js LTS release and run:

```bash
cd backend
npm install
npm run build
```

Configure backend environment variables using `backend/.env.example`. Never commit `.env`, SMTP credentials, JWT secrets, API keys, or signing keys. The backend must be deployed to a reachable HTTPS/WSS endpoint before remote features can use it.

## 7. Troubleshooting

- **Gradle wrapper JAR missing:** `./gradlew` will fail until a valid wrapper JAR is added. Use Android Studio sync or install Gradle 9.3.1 and run `gradle ...` directly. GitHub Actions is already configured to use installed Gradle.
- **Java/Gradle mismatch:** use JDK 17 and Gradle 9.3.1.
- **SDK/platform missing:** install Android SDK Platform 36 and Build Tools 36.0.0 through SDK Manager.
- **Workflow fails:** open the failed job step and read the first Gradle/compiler error; do not treat an artifact as built unless the job succeeds.
- **Artifact missing:** confirm `:app:assembleDebug` succeeded and the APK verification step passed.
- **APK installation blocked:** allow installation for the app used to open the APK, then disable that permission afterward if desired.
- **App crashes:** capture the Android Studio Logcat error and check whether required backend services are configured.

GitHub Actions free usage is subject to GitHub's current plan quotas and policies; unlimited free builds are not guaranteed.

## 8. Known limitations

- This environment did not contain the Gradle wrapper JAR, Android SDK, or an installed Gradle distribution, so a local Android compile/test could not be completed here.
- The GitHub Actions workflow is configured but has not been executed against your GitHub repository in this session. A successful cloud build is not yet verified.
- Review backend deployment, authentication/email delivery, and production security configuration before public release.

- **Existing local database during schema changes:** `AppDatabase` currently enables Room destructive fallback (`dropAllTables = true`). A database schema upgrade without a matching migration can erase locally stored app data. Add and test explicit Room migrations before shipping schema updates to real users.
- **Local Preview authentication:** without a configured remote mail backend, the app uses local preview verification codes. This is a development/demo mode, not production email verification.
