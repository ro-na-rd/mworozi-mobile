# Mworozi mobile

The Android app for Mworozi, built in Kotlin with Jetpack Compose. It uses the same backend as the web app
([mworozi-backend](https://github.com/aZul-tech/mworozi-backend)) and works offline for registration.

Read [docs/ANALYSIS.md](docs/ANALYSIS.md) first: it covers the web flow, the API contract, the offline design
and the farm management screens.

## Status

The Android app remains the production-ready client, with its existing Room/WorkManager registration and farm
management flows. A Kotlin Multiplatform `shared` module contains a shared Compose flow for registration and farmer
management. It includes server-backed registration drafts, manual association member entry, anchor-farmer management,
member operational status changes, association-user access management, vet-request assignment, training scheduling,
participant registration, attendance and cancellation, member communications, notification reading, extension
material sharing, existing-vet onboarding and provider access controls. Android association
administrators now enter the shared management UI after sign-in. The shared UI also supports report-run history and
report generation. Association administrators can check and import Excel member lists, edit association lists and
production rules, and send or assign service requests to eligible providers. The GIS panel filters valid member-site
coordinates by district and opens an interactive map with site details and map/satellite layers; registration lets a
farmer pin a site, use the device location, or enter coordinates. Both use OpenStreetMap tiles and Esri World Imagery
with attribution. Beekeeper dashboards can look up a honey batch's trace. The iOS app target uses this same Kotlin UI
and shared offline queues.

Every administrator role now has the web portal's actions in the shared UI (Android and iOS):

- **System administrators:** associations, national organisations, administrators (add or remove associations and
  national roles, transfer, suspend, delete), value chains and actor types, veterinarians and vet categories, report
  runs.
- **National administrators (RAB/MINAGRI):** the national dashboard; the Piggery, Poultry and Beekeeping sectors;
  registration approvals (approve, reject, request information, forward to an association); independent farmers
  (suspend, reactivate); associations; the national map, animal health, services, movements, regulated businesses,
  analytics and platform activity; veterinarians (view only).
- **Association administrators:** the value-chain lists with row actions (suspend, reactivate, activation link,
  provider sectors), veterinarians (approve, turn down, pause, resume, add new or existing vets, visit reports),
  member farms (approve or reject each farm, assign vets), anchor farmers' work and concerns, and analytics.
- **Everyone:** the reports library (read, acknowledge, sign, correct, email, save as PDF or Excel), notifications
  (archive, unread, delivery preferences) and My profile (name, email, password, sign-in codes, sessions). Pig and
  poultry farmers open their monthly reports from More.

"Add a member" sends the typed member through the live server's Excel import (a one-row workbook made on the phone),
so it gets the same checks as an imported file. Only endpoints that exist on mworozi.rw are used.

System administrators can manage associations, unions and cooperatives using the backend's directory API: add, edit,
turn off or delete records, with deletion offered only when there are no members or administrators. An audit-log
screen remains blocked because the backend currently exposes no audit-log read API. The current backend service
summary does include each request's `id`; the mobile dispatch flow uses it rather than guessing from the display code.
Authenticated production end-to-end testing on physical iOS and Android devices still requires the association's
test account and device sessions.

**iPhone support is in progress, not validated for release.** The macOS CI workflow builds and smoke-tests the iOS
simulator app and uploads it to Revyl; this does not verify authenticated production writes or TestFlight/App Store
distribution. Final iPhone validation and distribution require macOS and Xcode.

The shared registration flow saves submissions locally and syncs when online or when the user requests a sync.
It can also save a server-backed draft to finish later and reopen it with the same email and password; draft
save/resume requires a network connection, and the password is not kept in the local draft. Its reference data must
be loaded once while online before first-time offline registration; it does not yet share
the Android Room database or its WorkManager background sync. The shared farmer-management screen currently
supports farm selection, daily records, and an offline record queue; it is not yet equivalent to the full Android
farm-management feature set.

The GitHub Actions workflow at `.github/workflows/ios-kotlin-validation.yml` generates the Xcode project, builds
the iOS Simulator app and shared framework, and runs shared and Android tests on macOS. It uploads simulator builds
to the configured Revyl app for device testing; this is not App Store distribution. Check the repository's
**Actions** tab and Revyl dashboard for the latest uploaded build.

## Offline registration

The main Android flow saves each registration to its Room outbox first, then WorkManager sends it when a connection
is available. The shared flow saves to a platform preference-backed outbox and syncs when the shared screen is open.
Reference data is cached after it has loaded successfully, so connect once before relying on either flow offline.
The shared wizard supports multiple sites and caches village choices as they are browsed.
Map tiles require an internet connection. Current-location access is requested only when the user chooses that
action. Coordinates stay with the registration draft; if the phone cannot resolve the village while offline, the
user can select the administrative area manually and the backend checks the submitted location.

The backend does not yet provide an idempotency key for `POST /registrations`. If a send is interrupted and the
server may already have accepted it, the app marks it for a portal check instead of blindly resending it.

## Running it

1. Install Android Studio (it brings the Android SDK and a JDK).
2. Start the backend on port 4001 (see the backend README) and the database.
3. Open this folder in Android Studio and let Gradle sync.
4. Every build uses the live backend `https://mworozi.rw/api/v1/`, the same one as the web app:
   `.\gradlew.bat :app:assembleDebug`. Only to try a backend on this PC, pass
   `-PapiBaseUrl=http://10.0.2.2:4001/api/v1/` (emulator) or `-PapiBaseUrl=http://<PC-LAN-IP>:4001/api/v1/` (phone).
5. Run unit tests with `.\gradlew.bat testDebugUnitTest` on Windows or `./gradlew testDebugUnitTest` on macOS/Linux.
6. To build the iOS app, use a Mac with Xcode, install XcodeGen, run `xcodegen generate --spec iosApp/project.yml`,
   then build the generated project in Xcode.

### Backend port and logs

This section is only for trying a backend on this PC (`-PapiBaseUrl=...`); the app normally uses mworozi.rw.
The local backend listens on port **4001**. Its own default is 4000, so its `.env` must contain `PORT=4001`.
Run the backend in its own terminal, so its log is visible. The emulator reaches it at `http://10.0.2.2:4001/api/v1/`.

For local testing without email, blank the SMTP settings and enable dev codes. The backend then writes sign-in codes to
its log. Never do this against the real database.

```powershell
$env:SMTP_HOST=""; $env:SMTP_USERNAME=""; $env:SMTP_USER=""; $env:SMTP_PASSWORD=""; $env:SMTP_PASS=""
$env:MWOROZI_CODES_DEV_LOG="true"
.\mvnw.cmd spring-boot:run
```

### Emulator

Cold-boot the emulator headless if the first start hangs: `emulator -avd mworozi_api35 -no-window -no-snapshot`.
If the launcher shows "isn't responding", wait or force-stop it and reopen the app.

### iPhone (Kotlin Multiplatform, iOS target)

The iOS app reads its API address from `MWOROZI_API_BASE_URL` in `iosApp/project.yml`, set to
`https://mworozi.rw/api/v1/` (the CI jobs use the same address). Only to try a backend on this PC, set it to
`http://<PC-LAN-IP>:4001/api/v1/`; the iPhone must then be on the same Wi-Fi, and Windows Firewall must allow inbound
TCP 4001 on the Private network. Build the iOS app only on a Mac with Xcode (or from the macOS CI job).

To check that the phone can reach the backend, scan a QR code for `http://<PC-LAN-IP>:4001/docs` with the iPhone camera.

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
  domain/RegistrationRules.kt   Android translation wrapper around shared validation
  ui/                      Compose screens and the registration view model
shared/src/commonMain/     Kotlin Multiplatform API, offline queues and Compose screens
iosApp/                    SwiftUI host and XcodeGen project specification
```
