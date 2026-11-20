# mworozi mobile: analysis and plan

Written for: the team building the Android app, and the people who will test it.

## 1. What the web app does today (registration)

The web wizard (`mworozi-frontend/features/onboarding`) has four steps:

1. **Category and role.** Categories come from `GET /categories` (piggery, poultry, apiculture). A role is `farmer`, or a business role such as hatchery, feed mill, vet, collector, processor or importer.
2. **About you.** Name, phone, email, password. Farmers also give a 16-digit national ID, gender, date of birth, education level (`GET /options/education-levels`) and disability. Then membership: is the person in an association, which one (`GET /associations?category=`), or a free-text name and member ID. Then RDB registration and TIN.
3. **Farms or sites.** One or more sites. Each has a name, a village (from a map pin), optional UPI, latitude and longitude, and answers to the questions for that category and role (`GET /categories/{c}/roles/{r}/questions`).
4. **Review and submit.** Optional data managers (poultry and apiculture only), a declaration, then `POST /registrations`.

Registration signs the person in with a session cookie. The web app also saves drafts on the server (`/registration-drafts`).

## 2. What the backend gives a mobile app

| Need | Endpoint | Notes |
| --- | --- | --- |
| Categories and roles | `GET /categories` | Roles have `type` FARMER or BUSINESS. |
| Questions per site | `GET /categories/{c}/roles/{r}/questions` | Types: number, text, choice, multi. Some are conditional (`when`). |
| Dropdown values | `GET /options/{list}` | e.g. `education-levels`. Send `value`, show `label`. |
| Village from a point | `GET /locations/locate?lat=&lng=` | Returns the path province → village. `exact` says whether the point is inside the village. This replaces the map pin. |
| Associations | `GET /associations?category=` | Use the `code`. |
| Register | `POST /registrations` | Sets the session cookie. |
| Status | `GET /registrations/{reference}` | Public, no personal data. |
| Sign-in | `POST /auth/sign-in`, `/auth/sign-in/verify` | Email and password. Two-step code may follow. |

Authentication is a **cookie** (`mworozi_session`, httpOnly). There is no bearer token. The Android client must keep and resend that cookie.

## 3. The blocking gaps for offline registration

These must be solved before the offline module can be trusted:

1. **Strict JSON.** The backend rejects unknown fields (`FAIL_ON_UNKNOWN_PROPERTIES` is on). The app must not send fields the API does not know.
2. **No idempotency on `POST /registrations`.** If the phone drops after the server saved the registration but before the app got the reply, a retry can fail with "already registered" or create confusion. The fix is a backend change: an optional `clientId` (UUID) on `CreateRegistration`, stored with a unique index, and a repeated request returns the existing registration. **This is the first backend task.** Until it lands, the app marks a conflicting retry as `NEEDS_CHECK` and does not resend it.
3. **Reference data offline.** Categories, questions and option lists must be cached on the phone. The app caches the last successful response and uses it when offline.
4. **Village.** Mobile users cannot browse the Rwanda admin tree comfortably. The app records the GPS point of each site, and finds the village with `/locations/locate`. That lookup needs a connection, so when the phone is offline the village is found when the registration is sent (the outbox stores the GPS point, not the village). A site whose point is in no village is marked FAILED with a clear message.
5. **Drafts.** The web drafts are server-side and need a network. Mobile drafts are local (Room). Sync the draft only on submit.

## 4. Architecture

Kotlin, Jetpack Compose (Material 3), single activity, MVVM, no DI framework (a small `AppContainer`).

| Layer | Choice | Why |
| --- | --- | --- |
| UI | Jetpack Compose, Navigation Compose | Standard for new Android apps. |
| State | ViewModel + StateFlow | Survives rotation; testable. |
| Network | Retrofit + OkHttp + kotlinx.serialization | Matches the JSON contract; strict or lenient per call. |
| Session | OkHttp interceptor, stored in SharedPreferences | Replace with encrypted storage before release. |
| Offline store | Room | Outbox of registrations, plus cached reference data. |
| Sync | WorkManager, network constraint, backoff | Survives app kill and reboot. |
| Location | Play Services fused location | GPS for the village and the site pin. |

Outbox pattern: every submission is written to Room first (`PENDING`), then WorkManager sends it when the phone is online. Statuses: `PENDING`, `SENDING`, `SENT`, `FAILED` (a validation error the user must fix), `NEEDS_CHECK` (a conflict; the user checks the portal).

## 5. Farm management (phase 2)

The web has farm screens for poultry (batches, records, sales, vet requests, quarterly reports) and apiculture (apiaries, inspections, harvests). The backend has them under `/me/farms/...`. Mobile phase 2 should start with the **daily records** that farmers enter every day, because those are offline-critical. Each record type becomes a Room table plus an outbox, as with registration.

## 6. Phases

1. **Phase 1 (this scaffold):** project, networking, session, reference-data cache, outbox, registration wizard (role, about you, sites, review), submit and sync, pending list.
2. **Phase 2:** sign-in (including two-step codes), status of registrations, data managers, all question types checked against the backend, photos.
3. **Phase 3:** farm management, starting with daily records, then sales and vet requests.
4. **Phase 4:** release: signing config, Play Store, encrypted session, crash reporting, UI tests.

## 7. Open decisions

- Backend `clientId` on registrations (blocks safe retries). Owner: backend.
- Which Android versions to support. This scaffold uses minSdk 26 (Android 8).
- Whether farmers need the same password rules as the web (at least 12 characters, letters and a number).
- Production API address for the release build: `https://mworozi.rw/api/v1` (from the frontend README).

## 8. Testing

- Emulator: the debug build reaches the PC's backend at `http://10.0.2.2:4001/api/v1/`.
- Physical phone: change the debug base URL to the PC's LAN address (for example `http://192.168.x.x:4001/api/v1/`) and allow it on the firewall.
- Offline test: turn on airplane mode, submit, then turn it off and watch the registration move from `PENDING` to `SENT`.
