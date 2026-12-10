# ES — Express Yourself

ES is a Kotlin + Jetpack Compose Android social/messaging application. The supplied project includes authentication flows, chats, social screens, mood/theme personalization, Secret Bloom, calls, local Room storage, and a companion Node.js backend. Actual availability of remote features depends on configuring and deploying the backend services.

## Project contents

- `app/` — native Android application (Kotlin, Jetpack Compose, Room, DataStore, CameraX).
- `backend/` — Node.js/TypeScript API and WebSocket backend.
- `gradle/` — Gradle version catalog and wrapper configuration.
- `.github/workflows/android-ci.yml` — GitHub Actions debug APK build and validation workflow.
- `BUILD_GUIDE.md` — beginner-friendly local and cloud APK instructions.
- `SECURITY.md` — security design notes and boundaries.

## Build status note

The uploaded archive is missing `gradle/wrapper/gradle-wrapper.jar`, so `./gradlew` cannot run as-is. The GitHub Actions workflow has been updated to install Gradle 9.3.1 directly and does not depend on the missing wrapper JAR. The workflow has not yet been run in your GitHub repository; therefore no APK build is claimed as verified. See `BUILD_GUIDE.md` for steps.

## Security

Do not commit credentials, private signing keys, `.env` files, or production secrets. Review `SECURITY.md` and the backend configuration before deploying publicly.

## Important pre-release risks

- `AppDatabase` currently uses Room destructive migration fallback (`dropAllTables = true`). Schema upgrades may erase local user data; implement and test explicit migrations before shipping updates.
- Without a configured remote mail backend, authentication uses Local Preview verification codes. Configure and verify production email delivery before public release.
