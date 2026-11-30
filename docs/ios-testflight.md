# Installing Mworozi on iPhones with TestFlight

TestFlight is Apple's way to give a test version of an app to people before it is in the App Store. Testers install
the free **TestFlight** app, open an invitation, and Mworozi appears on their home screen with its icon. Each new
build reaches them automatically.

The GitHub workflow **iOS TestFlight** (`.github/workflows/ios-testflight.yml`) builds, signs and uploads the app.
It needs the steps below once.

## 1. Apple Developer account (once, about 1–2 days for Apple to approve)

1. Go to <https://developer.apple.com/programs/enroll/> and enrol **as an organisation** (the company), not as an
   individual, so the app is published under the company's name. Apple asks for the company's D-U-N-S number
   (free from Dun & Bradstreet if the company does not have one yet). The fee is $99 per year.
2. When the account is active, open <https://developer.apple.com/account> → **Membership details** and copy the
   **Team ID** (10 characters, for example `A1B2C3D4E5`).

## 2. Create the app in App Store Connect (once, 5 minutes)

1. Open <https://appstoreconnect.apple.com> → **Apps** → **+** → **New App**.
2. Fill in:
   - Platform: **iOS**
   - Name: **Mworozi**
   - Primary language: English
   - Bundle ID: **rw.mworozi.mobile**. If it is not in the list, create it first at
     <https://developer.apple.com/account/resources/identifiers/list> (App IDs → App → Explicit →
     `rw.mworozi.mobile`, description "Mworozi"), then come back.
   - SKU: `mworozi-ios` (any unique text)
3. Click **Create**.

## 3. API key for GitHub (once, 2 minutes)

1. In App Store Connect: **Users and Access** → **Integrations** → **App Store Connect API** → **Team Keys** → **+**.
2. Name: `GitHub TestFlight`, Access: **Admin** (needed so the build can make its own signing certificate).
3. Click **Generate**, then:
   - copy the **Issuer ID** (shown above the list of keys),
   - copy the key's **Key ID**,
   - **Download API Key**: a file `AuthKey_XXXXXXXXXX.p8`. Apple lets you download it **only once**; keep it safe.

## 4. Put the details in GitHub (once, 3 minutes)

Do this yourself in the browser: the key is private, do not send it by chat or email.

Open <https://github.com/ro-na-rd/mworozi-mobile/settings/secrets/actions>.

- **Variables** tab → **New repository variable**: name `APPLE_TEAM_ID`, value: the Team ID.
- **Secrets** tab → **New repository secret**, three times:
  - `APP_STORE_CONNECT_KEY_ID`: the Key ID
  - `APP_STORE_CONNECT_ISSUER_ID`: the Issuer ID
  - `APP_STORE_CONNECT_KEY_P8`: open the `.p8` file in Notepad and paste **all** of it, including the
    `-----BEGIN PRIVATE KEY-----` and `-----END PRIVATE KEY-----` lines.

## 5. Build and upload

Push a tag starting with `ios-v` (or ask the developer to):

```
git tag ios-v0.1.0-2
git push origin ios-v0.1.0-2
```

Or, once the workflow is on the main branch: GitHub → **Actions** → **iOS TestFlight** → **Run workflow**.

The run takes about 20–40 minutes. Its summary says "Uploaded to TestFlight". Apple then processes the build for
5–30 minutes; App Store Connect emails the account holder when it is ready.

## 6. Invite testers

In App Store Connect → **Apps** → **Mworozi** → **TestFlight**:

- **Internal testing** (fastest, no review): people who are users of the company's App Store Connect account (up to
  100). Create a group, add them, and they get an email at once.
- **External testing** (clients, field staff, anyone with an email; up to 10,000): create an external group, add the
  build and the testers' emails, or turn on a **public link**. The first build of a version goes through a short
  Apple beta review (usually within a day); later builds of the same version usually do not.

Testers install **TestFlight** from the App Store, open the invitation email (or the public link) on the iPhone, tap
**Install**, and Mworozi is on the home screen. Builds expire after 90 days; a new upload replaces them.

## If the run fails

- *"No profiles for 'rw.mworozi.mobile' were found"* or *"Cloud signing permission error"*: the API key is not
  **Admin**, or the bundle ID is not registered (step 2).
- *"No suitable application records were found"*: the app is not created in App Store Connect (step 2), or its
  bundle ID is different.
- *"The bundle version must be higher"*: a build with this number was already uploaded; run the workflow again (each
  run has a new number).
