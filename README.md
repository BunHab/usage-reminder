# Usage Reminder

A standalone Android app that watches your OpenAI Codex usage limits and notifies you the moment your **5-hour** or **weekly** limit resets.

Built with Kotlin + Jetpack Compose, dark themed, and designed to run entirely on-device.

## Features

- **ChatGPT Codex sign-in** using OpenAI's OAuth device-code flow (no loopback server, no password shared with the app).
- **Live limit dashboard** with ring gauges for the 5-hour and weekly windows: percent used, status (Available / Near limit / Limit reached), countdown to reset, and exact reset time.
- **Reset notifications** — high-priority alerts when a window rolls over, with optional "only alert when the limit was hit" mode.
- **Reliable background tracking** — WorkManager periodic sync every 15 minutes plus exact `AlarmManager` alarms at each reset time, re-scheduled after reboot, app update, and clock/timezone changes.
- **Encrypted credentials** — tokens are encrypted with an AES/GCM key held in the Android Keystore; app backups are disabled.
- **Settings** — per-window reminder toggles, "only when limit was hit" mode, inverse display mode (free instead of used), test notification, and sign out.
- **Home-screen widgets** — one configurable widget for the 5-hour limit, weekly limit, or both, with the next reset time. Resize it to switch between wide cards and compact rings.
- **Extensible core** — parsing and state tracking are separated from the UI, so additional providers can be added later.

## Screens

1. **Welcome** — sign in with ChatGPT.
2. **Sign in** — shows a monospace device code, copy button, and a button that opens `auth.openai.com/codex/device`; polls until approved.
3. **Home** — plan badge, account email, permission prompts (notifications and exact alarms), usage cards, reset credits, last-updated time, manual refresh.
4. **Settings** — reminder preferences, inverse display mode, test notification, account info, sign out.

## Home-screen widgets

Add **Usage Reminder** from the launcher's widget picker. Each widget is configured in-app:

- **Limit shown** — 5-hour, weekly, or both.
- **Square ring center** (single-limit widgets) — the reset clock (e.g. `6:02 AM`) or the usage percentage. Either way the footer carries the other value.

The widget adapts to its size and aspect ratio:

- **Wide** — a horizontal card with the ring, status, and a large reset clock (or two columns when showing both limits).
- **Square** — compact small, regular, and large ring layouts; the ring center shows the reset time with "used/free" below, or the percent with the reset time below.

Ring fill and percentages follow **Inverse mode** in Settings (used by default, free when enabled). Tapping a widget opens the app; widgets refresh after every sync, settings change, sign-in/out, reboot, app update, and clock/timezone/locale change.

## Project structure

```
app/src/main/java/com/vizzy/usagereminder/
├── AppGraph.kt                  # Manual dependency graph
├── UsageReminderApp.kt          # Application: channel, periodic work, alarms
├── MainActivity.kt              # Edge-to-edge Compose host
├── alarms/
│   ├── ResetAlarmScheduler.kt   # Schedules reset (+ optional pre-check) alarms
│   ├── ResetAlarmReceiver.kt    # Marks reset notified, posts notification, triggers sync
│   └── BootReceiver.kt          # Reschedules after boot/time/package changes
├── data/
│   ├── Models.kt                # Window kinds, state, snapshot, settings, credential
│   ├── UsageStateMachine.kt     # Pure cycle-detection / reset-event logic
│   ├── CodexUsageParser.kt      # Pure `/wham/usage` payload parser
│   ├── TokenUtils.kt            # Pure JWT claim extraction
│   ├── AuthStore.kt             # Keystore AES/GCM encrypted credential storage
│   ├── UsageStore.kt            # Persisted usage snapshot + per-window state
│   └── SettingsStore.kt         # Reminder preferences
├── network/CodexApi.kt          # Device flow, token refresh, usage fetch (OkHttp)
├── notifications/ResetNotifier.kt
├── repository/
│   ├── CodexAuthRepository.kt   # Login + serialized token refresh
│   └── UsageRepository.kt       # Sync, state reduction, alarms, reset notifications
├── work/UsageSyncWorker.kt      # 15-minute periodic worker + one-time syncs
├── widget/
│   ├── WidgetModels.kt          # Widget config, layout selection, pure-JVM formatters
│   ├── WidgetConfigStore.kt     # Per-widget preferences
│   ├── WidgetRingRenderer.kt    # Cached ring bitmaps for RemoteViews
│   ├── WidgetRenderer.kt        # Binds snapshot/settings into each widget layout
│   ├── UsageWidgetProvider.kt   # Single AppWidgetProvider for every variant
│   └── UsageWidgetConfigActivity.kt  # Compose setup screen shown by the launcher
├── ui/                          # Compose theme, components, screens, ViewModel
└── util/Formatters.kt
```

## How reset detection works

Each sync runs the observed window through `UsageStateMachine`, which stores per window:

- `usedPercent`, `resetAtMs` — latest observed usage and upcoming reset time
- `notifiedResetAtMs` — the last reset time that has already been alerted
- `hitLimit` — whether 100% was reached during this cycle

A reset is considered complete when the previous reset time has passed, when a new reset timestamp (more than 60s different) is reported, or when the window disappears. The alarm receiver and background sync coordinate through `notifiedResetAtMs` so each reset produces at most one notification, even if both fire around the same time.

## API flow

- Device code: `POST https://auth.openai.com/api/accounts/deviceauth/usercode`
- Poll: `POST https://auth.openai.com/api/accounts/deviceauth/token` (403/404 = pending)
- Exchange: `POST https://auth.openai.com/oauth/token` (authorization code + PKCE verifier)
- Refresh: `POST https://auth.openai.com/oauth/token` (`grant_type=refresh_token`, rotated refresh token persisted)
- Usage: `GET https://chatgpt.com/backend-api/wham/usage` with `Authorization` and `ChatGPT-Account-Id` headers

## Building

Requirements: JDK 21 and the Android SDK with platform `android-37.2` (compileSdk 37.2) and build-tools `36.0.0`.

```bash
./gradlew testDebugUnitTest   # pure-JVM unit tests for parser, state machine, JWT utils, widget formatting
./gradlew assembleDebug       # debug APK → app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` must point at your SDK (`sdk.dir=...`) or `ANDROID_HOME` must be set.

## CI

`.github/workflows/build.yml` runs on pushes to `main`, pull requests, manual dispatch, and `v*` tags:

1. Installs JDK 21, the Android SDK, platform `android-37.2`, and build-tools `36.0.0`.
2. Runs unit tests and builds the debug APK.
3. Uploads `app-debug.apk` as a workflow artifact.
4. Publishes releases:
   - Every push to `main` creates/updates the rolling **Latest build** pre-release (tag `latest`) with `usage-reminder-debug.apk`.
   - Pushing a `v*` tag (e.g. `git tag v1.0.0 && git push origin v1.0.0`) creates a versioned release with the APK attached and marks it as the latest release.

## Notes

- `SCHEDULE_EXACT_ALARM` is granted by the user on Android 12+ ("Alarms & reminders"). Without it, the app falls back to inexact alarms, which can be delayed by a few minutes; the Home screen shows a card to grant access.
- Notifications on Android 13+ require the `POST_NOTIFICATIONS` runtime permission, requested from the Home screen card.
- The app is currently wired to OpenAI Codex only, but the provider-specific pieces (API, parser, state keys) are isolated so other providers can be added without touching the state machine or UI shell.
