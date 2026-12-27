# Privacy

A modular Android messenger built with Kotlin and Jetpack Compose.

![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Hilt](https://img.shields.io/badge/Hilt-2196F3?style=flat-square)
![Room 3](https://img.shields.io/badge/Room_3-3DDC84?style=flat-square&logo=android&logoColor=white)
![DataStore](https://img.shields.io/badge/DataStore-008577?style=flat-square)
![Tink](https://img.shields.io/badge/Tink-4285F4?style=flat-square)
![Supabase](https://img.shields.io/badge/Supabase-3FCF8E?style=flat-square&logo=supabase&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-4169E1?style=flat-square&logo=postgresql&logoColor=white)
![Firebase Cloud Messaging](https://img.shields.io/badge/Firebase_Cloud_Messaging-FFCA28?style=flat-square&logo=firebase&logoColor=black)

![CameraX](https://img.shields.io/badge/CameraX-008577?style=flat-square)
![ML Kit](https://img.shields.io/badge/ML_Kit-4285F4?style=flat-square&logo=google&logoColor=white)
![ZXing](https://img.shields.io/badge/ZXing-222222?style=flat-square)
![Gradle](https://img.shields.io/badge/Gradle-02303A?style=flat-square&logo=gradle&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat-square&logo=docker&logoColor=white)
![JUnit 4](https://img.shields.io/badge/JUnit_4-25A162?style=flat-square&logo=junit4&logoColor=white)
![GitHub Actions](https://img.shields.io/badge/GitHub_Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white)

## Screenshots

| Chats | Direct chat | Privacy settings |
| :---: | :---: | :---: |
| <img src="docs/screenshots/chat-list.jpg" alt="Chat list with message previews and unread badges" width="220"> | <img src="docs/screenshots/direct-chat.jpg" alt="Direct chat with incoming and outgoing messages" width="220"> | <img src="docs/screenshots/privacy-settings.jpg" alt="Privacy controls for read receipts, typing, chat activity, and notification previews" width="220"> |

## Project status

**Milestone 4 — End-to-end encryption, phase A (complete)**

New direct text messages use signed, encrypted `a1-v1` envelopes. Older `none-v0` messages remain readable during Phase A. Room stores local chat history as plaintext, and Supabase still sees delivery metadata. **Educational and unaudited.** [Threat model](docs/security/thread-model.md)

### Available features

- Phone sign-in, profile setup, and device-local contacts added by username or QR code.
- Direct chats with paged history, unread counts, and delivery and read receipts.
- Unreadable incoming messages appear as placeholders while the rest of the inbox continues to sync.
- Open **Safety number** from a chat to compare digits or scan the peer’s QR code. A changed peer key pauses sending. Accepting the replacement clears the previous verification status.
- Offline sending with ordered retries and Realtime catch-up after reconnecting.
- Per-chat Online and typing indicators. Open **Privacy** from the chat list to control what you share and whether new notifications show previews.
- Grouped Android notifications open the matching chat. With the chat and peer key cached, a small encrypted push can notify without a Supabase fetch. Larger messages use inbox sync. Previews are hidden by default.
- Sign-out clears the local database, account preferences, and saved session.

Supabase installs the [server retention job](docs/adr/007-message-retention.md) paused by default.

## Technology

| Area | Technologies |
|---|---|
| Language and concurrency | Kotlin, coroutines, StateFlow |
| Interface | Jetpack Compose, Material 3, Navigation 3, Paging 3 |
| Dependency injection | Hilt, KSP |
| Local storage | Room 3, bundled SQLite, Preferences DataStore |
| Message encryption | Google Tink, HPKE with X25519, Ed25519 signatures, Android Keystore |
| Backend | Supabase, PostgreSQL, supabase-kt, Ktor/OkHttp |
| Synchronization | WorkManager, Supabase Realtime |
| Push notifications | Firebase Cloud Messaging, Supabase Edge Functions, Deno |
| QR codes | CameraX, bundled ML Kit barcode scanning, ZXing |
| Testing | JUnit 4, Turbine, coroutine tests, Compose tests, pgTAP, Deno tests |
| Build and quality | Gradle Kotlin DSL, convention plugins, Detekt, Spotless, ktlint |
| Automation | GitHub Actions, Android emulator database tests |

## Architecture

Features communicate through shared models, repositories, and navigation keys. Feature modules do not depend on one another.

| Module | Responsibility |
|---|---|
| `app` | Application entry point, root navigation, authentication gate, FCM service |
| `core:model` | User, session, conversation, message, safety-number, and privacy settings models |
| `core:common` | Results, errors, dispatchers, clock, username rules |
| `core:designsystem` | Theme, typography, reusable components |
| `core:testing` | Shared test utilities |
| `core:navigation` | Serializable navigation keys |
| `core:network` | Supabase client and Hilt setup, remote data sources grouped by backend area, DTOs, Realtime connection |
| `core:data` | Repositories, message and receipt queues, peer key pinning, safety-number verification, sign-out |
| `core:database` | Room chat history, peer key pins, migrations, exported schemas |
| `core:datastore` | Privacy preferences, wrapped identity keys, sign-out recovery flag |
| `core:domain` | Send-message, start-chat, and observe-conversations use cases |
| `core:crypto` | Message and envelope codecs, A1 cipher, identity keys, safety-number calculation |
| `core:ui` | Shared chat components |
| `core:notifications` | Notification channels, grouped notifications, tap intents, active chat tracking |
| `feature:auth` | Phone entry and OTP verification |
| `feature:onboarding` | Profile and username setup |
| `feature:contacts` | Contact list, username search, contact and safety-number QR codes |
| `feature:chatlist` | Conversations, previews, unread badges, contact picker |
| `feature:chat` | Message history, composer, retries, receipts, chat activity, and key-change warnings |
| `feature:settings` | Privacy controls and safety-number comparison |
| `sync` | Foreground Realtime bridge and account coordination, WorkManager jobs in `work`, notification handling and device state in `push` |
| `build-logic` | Shared Gradle convention plugins; an included build |

Backend configuration, migrations, and database tests live in `supabase/`.

## Development setup

### Requirements

- Android Studio and Android SDK **37**.
- Android device or emulator running API **26** or later.
- JDK **25** for the Gradle daemon.
- Docker Desktop with Linux containers.
- Node.js and npm for the pinned Supabase CLI.

The project uses Gradle **9.6.0**, `compileSdk` **37**, `targetSdk` **37**, and `minSdk` **26**.

### Start the local backend

Start Docker Desktop, then run from the repository root:

```powershell
npx.cmd --yes supabase@2.122.0 start
npx.cmd --yes supabase@2.122.0 status
```

Default service addresses:

| Service | Address |
|---|---|
| API | `http://127.0.0.1:54321` |
| Supabase Studio | `http://127.0.0.1:54323` |
| PostgreSQL | `127.0.0.1:54322` |

Use the addresses printed by `status` if they differ.

Set the local publishable key in your user-level Gradle properties file, `%USERPROFILE%\.gradle\gradle.properties`:

```properties
supabase.local.key=YOUR_LOCAL_PUBLISHABLE_KEY
```

The application has `local`, `dev`, and `demo` flavors. Use **localDebug** for the local backend.

### Run on a device or emulator

The local application connects to `http://127.0.0.1:54321`. Forward that port from the target device to your computer:

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb devices
& $adb -s DEVICE_SERIAL reverse tcp:54321 tcp:54321
```

Replace `DEVICE_SERIAL` with the identifier reported by `devices`.

In Android Studio, select the `app` configuration, the `localDebug` variant, and your target device, then click **Run**.

### Local test accounts

These accounts use fixed OTPs and require no real SMS delivery.

| Account | Phone number | OTP |
|---|---|---|
| Alice | `+16505550101` | `123456` |
| Bob | `+16505550102` | `123457` |
| Carol | `+16505550103` | `123458` |

The configuration is defined in `supabase/config.toml`. See [local backend notes](docs/notes/local-backend.md) for setup details.

### Test local push delivery

Use one installation per test account with Google Play services. Set `FIREBASE_SERVICE_ACCOUNT` and `PUSH_WEBHOOK_SECRET` in the ignored `supabase/functions/.env.local` file. Set the `push_webhook_url` and `push_webhook_secret` Vault entries to the function URL reachable from PostgreSQL and the matching secret. [Firebase project notes](docs/notes/firebase-fcm.md)

```powershell
npx.cmd --yes supabase@2.122.0 functions serve push-dispatch --env-file supabase/functions/.env.local
```

Allow notifications on Bob's device, press Home, and send a new message from Alice. Check that Bob receives the notification while Privacy is in the background and that tapping it opens Alice's chat.

## Build and test

Build the local debug APK:

```powershell
.\gradlew.bat :app:assembleLocalDebug --max-workers=2
```

Run project checks:

```powershell
.\gradlew.bat check --max-workers=2
```

Test the convention plugins:

```powershell
.\gradlew.bat -p build-logic :convention:check --max-workers=2
```

Run instrumentation tests with a connected device:

```powershell
.\gradlew.bat :core:database:connectedDebugAndroidTest :core:data:connectedLocalDebugAndroidTest --max-workers=2
.\gradlew.bat :sync:connectedLocalDebugAndroidTest :core:notifications:connectedDebugAndroidTest --max-workers=2
.\gradlew.bat :core:ui:connectedDebugAndroidTest :app:connectedLocalDebugAndroidTest --max-workers=2
```

Start local Supabase before running the Android network integration and PostgreSQL tests. The Android test also requires profiles for Alice and Bob.

```powershell
.\gradlew.bat :core:network:connectedLocalDebugAndroidTest --max-workers=2
npx.cmd --yes supabase@2.122.0 test db
```

CI builds the debug variants, runs unit, emulator, and PostgreSQL tests, and checks the Edge Function with Deno.

## Design decisions

- Contacts are stored on the device rather than uploaded as a server-side contact list.
- Profile discovery uses exact username lookup rather than general profile listing.
- The interface uses fixed light and dark palettes rather than dynamic color.
- Local databases, preferences, and DataStore files are excluded from backup and device transfer.

Architecture decisions:

- [ADR-001 — Supabase instead of Firebase](docs/adr/001-firebase-and-supabase.md)
- [ADR-002 — Project licensing](docs/adr/002-project-license.md)
- [ADR-003 — Device-local contacts](docs/adr/003-local-contacts.md)
- [ADR-004 — Sign-out policy](docs/adr/004-sign-out-policy.md)
- [ADR-005 — Outbox ordering and recovery](docs/adr/005-outbox-ordering.md)
- [ADR-006 — Push payloads](docs/adr/006-push-payloads.md)
- [ADR-007 — Server message retention](docs/adr/007-message-retention.md)
- [ADR-008 — Privacy settings](docs/adr/008-privacy-settings.md)
- [ADR-009 — Peer key changes](docs/adr/009-peer-key-changes.md)
- [ADR-010 — Encrypted push](docs/adr/010-encrypted-push.md)

## Author

[i-am-a-saw](https://github.com/i-am-a-saw)
