# mworozi mobile (Android)

The mobile app for mworozi, built in Kotlin with Jetpack Compose. It uses the same backend as the web app
([mworozi-backend](https://github.com/aZul-tech/mworozi-backend)) and works offline for registration.

Read [docs/ANALYSIS.md](docs/ANALYSIS.md) first: it covers the web flow, the API contract, the offline design
and the plan for the farm management screens.

## Status

Phase 1 (this commit) is a scaffold that has **not been compiled yet**. The Android SDK and Gradle were not
available on the machine where it was written. Open the project in Android Studio and build it before relying on it.

What is in place:

- **Registration wizard:** category and role, about you (personal details, membership, RDB), farms or sites
  (GPS point, village lookup, questions per role), review and send.
- **Offline outbox:** a registration is saved on the phone first (Room), then sent by WorkManager when there is a
  connection. Statuses: waiting, sending, sent, not sent (fix the details), check the portal (possible duplicate).
- **Cached reference data:** categories, questions, options and associations are kept on the phone after each
  successful load.
- **Validation:** the same checks as the API (phone, national ID, password, required questions), tested in
  `app/src/test`.

Not yet in place (phase 2 and later): sign-in and two-step codes, data managers, editing or deleting an item in
the outbox, the full village browser, farm management, encrypted session storage, release signing.

## Before the offline module is safe

The backend's `POST /registrations` needs an optional `clientId` (UUID) that is unique, so a retry after a dropped
connection cannot register the same person twice. Until that exists, the app shows a conflict as "check the portal"
and does not send it again. See the analysis, section 3.

## Running it

1. Install Android Studio (it brings the Android SDK and a JDK).
2. Start the backend on port 4001 (see the backend README) and the database.
3. Open this folder in Android Studio and let Gradle sync.
4. Run on an emulator. The debug build calls `http://10.0.2.2:4001/api/v1/`, which is the PC's localhost from inside
   the emulator. For a physical phone, change `API_BASE_URL` in `app/build.gradle.kts` to the PC's LAN address.
5. Tests: `./gradlew test`. This folder has no Gradle wrapper yet. Android Studio offers to create it on sync, or run
   `gradle wrapper` once Gradle is installed.

## Layout

```
app/src/main/java/rw/mworozi/mobile/
  MainActivity.kt          navigation (home, registration)
  MworoziApp.kt            application; holds the dependency container
  di/AppContainer.kt       builds the API client, database and repositories
  net/                     Retrofit API, DTOs (the API contract), session cookie
  db/                      Room outbox (PendingRegistration) and its DAO
  data/                    repositories: registrations, reference data, location
  sync/                    WorkManager sync worker and scheduler
  domain/RegistrationRules.kt   validation shared by the forms
  ui/                      Compose screens and the registration view model
```
